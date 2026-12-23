package com.mori.favorite;

import com.mori.catalog.CatalogDtos.ProductSummary;
import com.mori.common.AppException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A customer's favourite drinks. Only the product is remembered; prices and options come from the live menu. */
@Service
public class FavoriteService {

    static final int MAX_FAVORITES = 100;

    private final JdbcTemplate jdbc;

    public FavoriteService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Favourite drinks that are still on sale, newest first. Drinks switched off at [outletId] are left out. */
    @Transactional(readOnly = true)
    public List<ProductSummary> list(UUID userId, UUID outletId) {
        StringBuilder sql = new StringBuilder("select p.id, p.category_id, p.name, p.description, p.image_url, "
                + "p.base_price, p.featured from favorites f join products p on p.id = f.product_id "
                + "where f.user_id = ? and p.active = true");
        List<Object> args = new ArrayList<>();
        args.add(userId);
        if (outletId != null) {
            sql.append(" and not exists (select 1 from outlet_product_availability a where a.outlet_id = ? "
                    + "and a.product_id = p.id and a.available = false)");
            args.add(outletId);
        }
        sql.append(" order by f.created_at desc");
        return jdbc.query(sql.toString(), (rs, i) -> new ProductSummary(rs.getObject("id", UUID.class),
                rs.getObject("category_id", UUID.class), rs.getString("name"), rs.getString("description"),
                rs.getString("image_url"), rs.getBigDecimal("base_price"), rs.getBoolean("featured")),
                args.toArray());
    }

    /** Ids of every favourite, so the menu can show filled hearts without loading full products. */
    @Transactional(readOnly = true)
    public List<UUID> ids(UUID userId) {
        return jdbc.queryForList("select product_id from favorites where user_id = ?", UUID.class, userId);
    }

    /** Adds a favourite. Adding the same drink twice is not an error. */
    @Transactional
    public void add(UUID userId, UUID productId) {
        Long active = jdbc.queryForObject("select count(*) from products where id = ? and active = true",
                Long.class, productId);
        if (active == null || active == 0) {
            throw AppException.notFound("PRODUCT_NOT_FOUND", "Product not found");
        }
        // Serialise a customer's own writes so the limit cannot be passed by two parallel taps.
        jdbc.queryForObject("select id from users where id = ? for update", UUID.class, userId);
        Long existing = jdbc.queryForObject("select count(*) from favorites where user_id = ?", Long.class, userId);
        Long already = jdbc.queryForObject("select count(*) from favorites where user_id = ? and product_id = ?",
                Long.class, userId, productId);
        if (already != null && already > 0) {
            return;
        }
        if (existing != null && existing >= MAX_FAVORITES) {
            throw AppException.conflict("FAVORITE_LIMIT", "You can keep up to " + MAX_FAVORITES + " favourites");
        }
        jdbc.update("insert into favorites (user_id, product_id) values (?, ?) on conflict do nothing",
                userId, productId);
    }

    @Transactional
    public void remove(UUID userId, UUID productId) {
        jdbc.update("delete from favorites where user_id = ? and product_id = ?", userId, productId);
    }
}
