package com.mori.saved;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mori.common.AppException;
import com.mori.saved.OptionSelectionValidator.GroupRule;
import com.mori.saved.OptionSelectionValidator.OptionRef;
import com.mori.saved.SavedDrinkDtos.SavedDrinkDto;
import com.mori.saved.SavedDrinkDtos.SavedDrinkRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Customised drinks a customer wants to order again. Prices are never stored, only the choices. */
@Service
public class SavedDrinkService {

    static final int MAX_SAVED = 30;
    private static final TypeReference<List<UUID>> UUID_LIST = new TypeReference<>() { };

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public SavedDrinkService(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    private record Row(UUID id, UUID productId, String productName, String imageUrl, boolean productActive,
                       BigDecimal basePrice, String name, List<UUID> optionIds, int quantity, String note,
                       java.time.Instant createdAt) {
    }

    private record OptionInfo(String name, BigDecimal priceDelta, boolean active) {
    }

    @Transactional(readOnly = true)
    public List<SavedDrinkDto> list(UUID userId) {
        List<Row> rows = jdbc.query("select s.id, s.product_id, p.name as product_name, p.image_url, "
                + "p.active as product_active, p.base_price, s.name, s.option_ids::text as option_ids, "
                + "s.quantity, s.note, s.created_at from saved_drinks s join products p on p.id = s.product_id "
                + "where s.user_id = ? order by s.created_at desc", (rs, i) -> new Row(
                        rs.getObject("id", UUID.class), rs.getObject("product_id", UUID.class),
                        rs.getString("product_name"), rs.getString("image_url"), rs.getBoolean("product_active"),
                        rs.getBigDecimal("base_price"), rs.getString("name"), parseIds(rs.getString("option_ids")),
                        rs.getInt("quantity"), rs.getString("note"), rs.getTimestamp("created_at").toInstant()),
                userId);
        Set<UUID> allOptionIds = new LinkedHashSet<>();
        rows.forEach(r -> allOptionIds.addAll(r.optionIds()));
        Map<UUID, OptionInfo> options = optionInfo(allOptionIds);
        return rows.stream().map(r -> toDto(r, options)).toList();
    }

    @Transactional
    public SavedDrinkDto create(UUID userId, SavedDrinkRequest req) {
        Boolean active = jdbc.query("select active from products where id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : null, req.productId());
        if (active == null || !active) {
            throw AppException.notFound("PRODUCT_NOT_FOUND", "Product not found");
        }
        List<UUID> chosen = req.optionIds() == null ? List.of() : req.optionIds();
        String problem = OptionSelectionValidator.problem(groupRules(req.productId()), chosen, catalog(chosen));
        if (problem != null) {
            throw AppException.badRequest("OPTION_SELECTION_INVALID", problem);
        }
        // Serialise this customer's writes so the limit cannot be passed by two parallel taps.
        jdbc.queryForObject("select id from users where id = ? for update", UUID.class, userId);
        Long saved = jdbc.queryForObject("select count(*) from saved_drinks where user_id = ?", Long.class, userId);
        if (saved != null && saved >= MAX_SAVED) {
            throw AppException.conflict("SAVED_DRINK_LIMIT", "You can save up to " + MAX_SAVED + " drinks");
        }
        UUID id = jdbc.queryForObject("insert into saved_drinks (user_id, product_id, name, option_ids, quantity, "
                + "note) values (?, ?, ?, ?::jsonb, ?, ?) returning id", UUID.class, userId, req.productId(),
                req.name().trim(), json(chosen), req.quantity(),
                req.note() == null || req.note().isBlank() ? null : req.note().trim());
        return list(userId).stream().filter(d -> d.id().equals(id)).findFirst().orElseThrow();
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        int removed = jdbc.update("delete from saved_drinks where id = ? and user_id = ?", id, userId);
        if (removed == 0) {
            throw AppException.notFound("SAVED_DRINK_NOT_FOUND", "Saved drink not found");
        }
    }

    // ------------------------------------------------------------------ helpers

    private List<GroupRule> groupRules(UUID productId) {
        return jdbc.query("select g.id, g.name, g.min_select, g.max_select from product_option_groups pog "
                + "join option_groups g on g.id = pog.group_id where pog.product_id = ?",
                (rs, i) -> new GroupRule(rs.getObject("id", UUID.class), rs.getString("name"),
                        rs.getInt("min_select"), rs.getInt("max_select")), productId);
    }

    private Map<UUID, OptionRef> catalog(List<UUID> optionIds) {
        Map<UUID, OptionRef> found = new HashMap<>();
        if (optionIds.isEmpty()) {
            return found;
        }
        String placeholders = String.join(",", Collections.nCopies(optionIds.size(), "?"));
        jdbc.query("select id, group_id, name, active from options where id in (" + placeholders + ")", rs -> {
            UUID id = rs.getObject("id", UUID.class);
            found.put(id, new OptionRef(id, rs.getObject("group_id", UUID.class), rs.getString("name"),
                    rs.getBoolean("active")));
        }, optionIds.toArray());
        return found;
    }

    private Map<UUID, OptionInfo> optionInfo(Set<UUID> optionIds) {
        Map<UUID, OptionInfo> found = new HashMap<>();
        if (optionIds.isEmpty()) {
            return found;
        }
        String placeholders = String.join(",", Collections.nCopies(optionIds.size(), "?"));
        jdbc.query("select id, name, price_delta, active from options where id in (" + placeholders + ")", rs -> {
            found.put(rs.getObject("id", UUID.class), new OptionInfo(rs.getString("name"),
                    rs.getBigDecimal("price_delta"), rs.getBoolean("active")));
        }, optionIds.toArray());
        return found;
    }

    private static SavedDrinkDto toDto(Row r, Map<UUID, OptionInfo> options) {
        BigDecimal price = r.basePrice();
        List<String> labels = new ArrayList<>();
        boolean available = r.productActive();
        for (UUID optionId : r.optionIds()) {
            OptionInfo info = options.get(optionId);
            if (info == null || !info.active()) {
                available = false;
                continue;
            }
            price = price.add(info.priceDelta());
            labels.add(info.name());
        }
        return new SavedDrinkDto(r.id(), r.productId(), r.productName(), r.imageUrl(), r.name(), r.optionIds(),
                labels, r.quantity(), r.note(), price.setScale(2, RoundingMode.HALF_UP), available, r.createdAt());
    }

    private List<UUID> parseIds(String json) {
        try {
            return mapper.readValue(json, UUID_LIST);
        } catch (JsonProcessingException e) {
            return List.of();
        }
    }

    private String json(List<UUID> ids) {
        try {
            return mapper.writeValueAsString(ids);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise option ids", e);
        }
    }
}
