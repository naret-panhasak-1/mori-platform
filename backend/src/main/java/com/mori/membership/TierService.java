package com.mori.membership;

import com.mori.membership.TierDtos.TierStandingDto;
import com.mori.membership.TierResolver.Standing;
import com.mori.membership.TierResolver.Tier;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Membership tiers are derived, never stored: a customer's tier follows from how much they have spent on paid
 * orders that were not cancelled or refunded, so a refund can lower it and nothing can drift out of date.
 */
@Service
public class TierService {

    private final JdbcTemplate jdbc;

    public TierService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Active tiers, lowest threshold first. */
    @Transactional(readOnly = true)
    public List<Tier> activeTiers() {
        return jdbc.query("select id, name, min_spend, bonus_points_percent, benefits from membership_tiers "
                + "where active = true order by min_spend asc",
                (rs, i) -> new Tier(rs.getObject("id", UUID.class), rs.getString("name"),
                        rs.getBigDecimal("min_spend"), rs.getInt("bonus_points_percent"),
                        rs.getString("benefits")));
    }

    /** Total of the customer's qualifying orders, optionally leaving one order out. */
    @Transactional(readOnly = true)
    public BigDecimal spend(UUID userId, UUID excludeOrderId) {
        String sql = "select coalesce(sum(total), 0) from orders where user_id = ? and paid_at is not null "
                + "and status not in ('CANCELLED', 'REFUNDED')";
        BigDecimal total = excludeOrderId == null
                ? jdbc.queryForObject(sql, BigDecimal.class, userId)
                : jdbc.queryForObject(sql + " and id <> ?", BigDecimal.class, userId, excludeOrderId);
        return total == null ? BigDecimal.ZERO : total;
    }

    @Transactional(readOnly = true)
    public TierStandingDto standing(UUID userId) {
        List<Tier> ladder = activeTiers();
        Standing standing = TierResolver.resolve(ladder, spend(userId, null));
        return TierStandingDto.from(standing, ladder);
    }

    /**
     * The points bonus (in percent) the customer's tier gave at the moment of this purchase. The purchase itself
     * is left out of the spend, so a tier applies from the order after the one that reached it.
     */
    @Transactional(readOnly = true)
    public int bonusPercentFor(UUID userId, UUID purchaseOrderId) {
        Tier current = TierResolver.resolve(activeTiers(), spend(userId, purchaseOrderId)).current();
        return current == null ? 0 : current.bonusPointsPercent();
    }
}
