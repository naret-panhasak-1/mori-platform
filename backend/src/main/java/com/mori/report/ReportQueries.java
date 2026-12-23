package com.mori.report;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The SQL behind each report. Time grouping comes from {@link ReportPeriod} (fixed values only); everything a
 * user supplies is bound as a parameter. "Sales" always means paid orders that were not cancelled or refunded.
 */
public final class ReportQueries {

    private ReportQueries() {
    }

    /** A statement and its parameters, in order. */
    public record Sql(String text, List<Object> args) {
    }

    /** Paid orders that still count as revenue. */
    static final String SALE = "o.paid_at is not null and o.status not in ('CANCELLED', 'REFUNDED')";

    private static Sql build(String text, List<Object> args) {
        return new Sql(text, args);
    }

    private static List<Object> range(ReportPeriod p, UUID outletId) {
        List<Object> args = new ArrayList<>();
        args.add(Timestamp.from(p.start()));
        args.add(Timestamp.from(p.endExclusive()));
        if (outletId != null) {
            args.add(outletId);
        }
        return args;
    }

    private static String outletFilter(UUID outletId) {
        return outletId == null ? "" : " and o.outlet_id = ?";
    }

    /** period, orders, revenue, discounts */
    public static Sql sales(ReportPeriod p, UUID outletId) {
        return build("select " + p.bucketSql("o.paid_at") + " as bucket, count(*) as orders, "
                + "coalesce(sum(o.total), 0) as revenue, "
                + "coalesce(sum(o.discount_total + o.points_discount), 0) as discounts "
                + "from orders o where " + SALE + " and o.paid_at >= ? and o.paid_at < ?" + outletFilter(outletId)
                + " group by 1 order by 1", range(p, outletId));
    }

    /** outlet id, name, orders, revenue (every outlet, even without sales) */
    public static Sql salesByOutlet(ReportPeriod p) {
        List<Object> args = new ArrayList<>();
        args.add(Timestamp.from(p.start()));
        args.add(Timestamp.from(p.endExclusive()));
        return build("select ou.id, ou.name, count(o.id) as orders, coalesce(sum(o.total), 0) as revenue "
                + "from outlets ou left join orders o on o.outlet_id = ou.id and " + SALE
                + " and o.paid_at >= ? and o.paid_at < ? group by ou.id, ou.name order by revenue desc, ou.name asc",
                args);
    }

    /** product id, name, quantity, revenue (line totals before order-level discounts) */
    public static Sql salesByProduct(ReportPeriod p, UUID outletId) {
        return build("select i.product_id, max(i.product_name) as name, sum(i.quantity) as quantity, "
                + "coalesce(sum(i.line_total), 0) as revenue from order_items i join orders o on o.id = i.order_id "
                + "where " + SALE + " and o.paid_at >= ? and o.paid_at < ?" + outletFilter(outletId)
                + " group by i.product_id order by revenue desc, quantity desc limit 100", range(p, outletId));
    }

    /** period, placed, pickup, self order, completed, cancelled, refunded, paid orders, paid total */
    public static Sql orders(ReportPeriod p, UUID outletId) {
        return build("select " + p.bucketSql("o.created_at") + " as bucket, count(*) as placed, "
                + "count(*) filter (where o.type = 'PICKUP') as pickup, "
                + "count(*) filter (where o.type = 'SELF_ORDER') as self_order, "
                + "count(*) filter (where o.status = 'COMPLETED') as completed, "
                + "count(*) filter (where o.status = 'CANCELLED') as cancelled, "
                + "count(*) filter (where o.status = 'REFUNDED') as refunded, "
                + "count(*) filter (where " + SALE + ") as paid_orders, "
                + "coalesce(sum(o.total) filter (where " + SALE + "), 0) as paid_total "
                + "from orders o where o.created_at >= ? and o.created_at < ?" + outletFilter(outletId)
                + " group by 1 order by 1", range(p, outletId));
    }

    /** period, new customers */
    public static Sql newCustomers(ReportPeriod p) {
        return build("select " + p.bucketSql("u.created_at") + " as bucket, count(*) as new_customers "
                + "from users u where u.role = 'CUSTOMER' and u.created_at >= ? and u.created_at < ? "
                + "group by 1 order by 1", range(p, null));
    }

    /** period, active customers, returning customers (first ever order was before the period began) */
    public static Sql activeCustomers(ReportPeriod p) {
        String bucket = p.bucketSql("o.paid_at");
        return build("with first_order as (select o.user_id, min(o.paid_at) as first_paid from orders o where "
                + SALE + " group by o.user_id) select " + bucket + " as bucket, "
                + "count(distinct o.user_id) as active_customers, "
                + "count(distinct o.user_id) filter (where " + p.bucketSql("f.first_paid") + " < " + bucket
                + ") as returning_customers from orders o join first_order f on f.user_id = o.user_id "
                + "where " + SALE + " and o.paid_at >= ? and o.paid_at < ? group by 1 order by 1", range(p, null));
    }

    /** active customers, active customers with an active card */
    public static Sql membershipAdoption() {
        return build("select count(*) as customers, count(*) filter (where exists (select 1 from membership_cards m "
                + "where m.user_id = u.id and m.status = 'ACTIVE')) as members from users u "
                + "where u.role = 'CUSTOMER' and u.status = 'ACTIVE'", new ArrayList<>());
    }

    /** period, points issued/redeemed/expired, bubbles issued/redeemed */
    public static Sql loyalty(ReportPeriod p) {
        String issued = "l.amount > 0 and l.type in ('PURCHASE', 'BONUS', 'PROMOTION', 'MANUAL_ADJUSTMENT')";
        return build("select " + p.bucketSql("l.created_at") + " as bucket, "
                + "coalesce(sum(l.amount) filter (where l.balance_type = 'POINTS' and " + issued + "), 0) as pts_issued, "
                + "coalesce(-sum(l.amount) filter (where l.balance_type = 'POINTS' and l.type = 'REDEMPTION'), 0) as pts_redeemed, "
                + "coalesce(-sum(l.amount) filter (where l.balance_type = 'POINTS' and l.type = 'EXPIRATION'), 0) as pts_expired, "
                + "coalesce(sum(l.amount) filter (where l.balance_type = 'BUBBLES' and " + issued + "), 0) as bub_issued, "
                + "coalesce(-sum(l.amount) filter (where l.balance_type = 'BUBBLES' and l.type = 'REDEMPTION'), 0) as bub_redeemed "
                + "from loyalty_ledger l where l.created_at >= ? and l.created_at < ? group by 1 order by 1",
                range(p, null));
    }

    /** promotion id, title, orders using it, sales of those orders, discounts on those orders */
    public static Sql promotions(ReportPeriod p, UUID outletId) {
        return build("select pr.id, pr.title, count(o.id) as uses, coalesce(sum(o.total), 0) as sales, "
                + "coalesce(sum(o.discount_total), 0) as discounts from promotions pr "
                + "join orders o on o.promotion_id = pr.id where " + SALE + " and o.paid_at >= ? and o.paid_at < ?"
                + outletFilter(outletId) + " group by pr.id, pr.title order by uses desc, sales desc",
                range(p, outletId));
    }

    /** number of sales in the range, the base for "share of orders" */
    public static Sql saleCount(ReportPeriod p, UUID outletId) {
        return build("select count(*) from orders o where " + SALE + " and o.paid_at >= ? and o.paid_at < ?"
                + outletFilter(outletId), range(p, outletId));
    }
}
