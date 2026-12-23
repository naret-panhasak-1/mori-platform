package com.mori.segment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Turns segment rules into one SQL query that returns the ids of the matching active customers. Values are always
 * bound as parameters, never concatenated into the SQL. The result can be used on its own, wrapped in a count, or
 * as a "u.id in (...)" filter by the campaign sender.
 */
public final class SegmentQueryBuilder {

    private SegmentQueryBuilder() {
    }

    /** The per-customer order aggregate every condition is written against. Alias it as {@code s}. */
    public static final String ORDER_STATS = "left join lateral (select count(*) as orders, "
            + "coalesce(sum(o.total), 0) as spend, max(o.paid_at) as last_order from orders o "
            + "where o.user_id = c.id and o.paid_at is not null and o.status not in ('CANCELLED', 'REFUNDED')) s on true";

    public record Query(String sql, List<Object> args) {
    }

    /** "select c.id from users c ..." for the rules. The rules must already have passed {@link SegmentRules#problem()}. */
    public static Query customerIds(SegmentRules rules) {
        StringBuilder sql = new StringBuilder("select c.id from users c " + ORDER_STATS
                + " where c.role = 'CUSTOMER' and c.status = 'ACTIVE'");
        List<Object> args = new ArrayList<>();
        if (rules.minOrders() != null) {
            sql.append(" and s.orders >= ?");
            args.add(rules.minOrders());
        }
        if (rules.maxOrders() != null) {
            sql.append(" and s.orders <= ?");
            args.add(rules.maxOrders());
        }
        if (rules.minSpend() != null) {
            sql.append(" and s.spend >= ?");
            args.add(rules.minSpend());
        }
        if (rules.maxSpend() != null) {
            sql.append(" and s.spend <= ?");
            args.add(rules.maxSpend());
        }
        if (rules.orderedWithinDays() != null) {
            sql.append(" and s.last_order >= now() - make_interval(days => ?)");
            args.add(rules.orderedWithinDays());
        }
        if (rules.inactiveDays() != null) {
            sql.append(" and (s.last_order is null or s.last_order < now() - make_interval(days => ?))"
                    + " and c.created_at < now() - make_interval(days => ?)");
            args.add(rules.inactiveDays());
            args.add(rules.inactiveDays());
        }
        if (rules.joinedWithinDays() != null) {
            sql.append(" and c.created_at >= now() - make_interval(days => ?)");
            args.add(rules.joinedWithinDays());
        }
        if (rules.hasMembershipCard() != null) {
            sql.append(rules.hasMembershipCard() ? " and exists" : " and not exists")
                    .append(" (select 1 from membership_cards m where m.user_id = c.id and m.status = 'ACTIVE')");
        }
        if (rules.tierIds() != null && !rules.tierIds().isEmpty()) {
            String placeholders = String.join(",", Collections.nCopies(rules.tierIds().size(), "?"));
            sql.append(" and (select t.id from membership_tiers t where t.active = true and t.min_spend <= s.spend "
                    + "order by t.min_spend desc limit 1) in (").append(placeholders).append(")");
            args.addAll(rules.tierIds());
        }
        if (rules.orderedAtOutletId() != null) {
            sql.append(" and exists (select 1 from orders x where x.user_id = c.id and x.outlet_id = ? "
                    + "and x.paid_at is not null and x.status not in ('CANCELLED', 'REFUNDED'))");
            args.add(rules.orderedAtOutletId());
        }
        return new Query(sql.toString(), args);
    }
}
