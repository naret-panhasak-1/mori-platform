package com.mori.admin;

import com.mori.admin.AdminDtos.DashboardResponse;
import com.mori.admin.AdminDtos.DayPoint;
import com.mori.admin.AdminDtos.LoyaltyActivity;
import com.mori.admin.AdminDtos.NamedAmount;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only aggregates for the admin home screen. Revenue counts paid orders that were not cancelled/refunded. */
@Service
public class AdminDashboardService {

    private static final String REVENUE_FILTER =
            " o.paid_at >= ? and o.status not in ('CANCELLED', 'REFUNDED')";

    private final JdbcTemplate jdbc;

    public AdminDashboardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public DashboardResponse dashboard(int days, UUID outletId) {
        int period = Math.min(Math.max(days, 1), 365);
        Timestamp from = Timestamp.from(Instant.now().minus(Duration.ofDays(period)));
        String outletClause = outletId == null ? "" : " and o.outlet_id = ?";
        List<Object> args = args(from, outletId);

        Map<String, Object> revenue = jdbc.queryForMap("select coalesce(sum(o.total), 0) as sales, count(*) as cnt "
                + "from orders o where" + REVENUE_FILTER + outletClause, args.toArray());

        Map<String, Long> byStatus = new LinkedHashMap<>();
        jdbc.query("select o.status, count(*) as cnt from orders o where o.created_at >= ?" + outletClause
                + " group by o.status order by o.status", rs -> {
                    byStatus.put(rs.getString("status"), rs.getLong("cnt"));
                }, args.toArray());

        List<Object> activeArgs = outletId == null ? List.of() : List.of(outletId);
        Long active = jdbc.queryForObject("select count(*) from orders o where o.status in "
                + "('PAID', 'ACCEPTED', 'PREPARING', 'READY')" + outletClause, Long.class, activeArgs.toArray());

        Long totalCustomers = jdbc.queryForObject(
                "select count(*) from users where role = 'CUSTOMER' and status <> 'DELETED'", Long.class);
        Long newCustomers = jdbc.queryForObject(
                "select count(*) from users where role = 'CUSTOMER' and created_at >= ?", Long.class, from);

        List<DayPoint> salesByDay = jdbc.query("select (o.paid_at at time zone 'Asia/Phnom_Penh')::date as day, "
                + "sum(o.total) as sales, count(*) as cnt from orders o where" + REVENUE_FILTER + outletClause
                + " group by 1 order by 1", (rs, i) -> new DayPoint(rs.getDate("day").toLocalDate(),
                        rs.getBigDecimal("sales"), rs.getLong("cnt")), args.toArray());

        List<NamedAmount> salesByOutlet = jdbc.query("select ou.name as name, count(*) as qty, "
                + "sum(o.total) as amount from orders o join outlets ou on ou.id = o.outlet_id where"
                + REVENUE_FILTER + outletClause + " group by ou.name order by amount desc",
                (rs, i) -> new NamedAmount(rs.getString("name"), rs.getLong("qty"), rs.getBigDecimal("amount")),
                args.toArray());

        List<NamedAmount> topProducts = jdbc.query("select oi.product_name as name, sum(oi.quantity) as qty, "
                + "sum(oi.line_total) as amount from order_items oi join orders o on o.id = oi.order_id where"
                + REVENUE_FILTER + outletClause + " group by oi.product_name order by qty desc, amount desc limit 5",
                (rs, i) -> new NamedAmount(rs.getString("name"), rs.getLong("qty"), rs.getBigDecimal("amount")),
                args.toArray());

        LoyaltyActivity loyalty = jdbc.queryForObject("select "
                + "coalesce(sum(case when balance_type = 'POINTS' and amount > 0 then amount end), 0) as points_issued, "
                + "coalesce(sum(case when balance_type = 'POINTS' and type = 'REDEMPTION' then -amount end), 0) as points_redeemed, "
                + "coalesce(sum(case when balance_type = 'BUBBLES' and amount > 0 then amount end), 0) as bubbles_issued, "
                + "coalesce(sum(case when balance_type = 'BUBBLES' and type = 'REDEMPTION' then -amount end), 0) as bubbles_redeemed "
                + "from loyalty_ledger where created_at >= ?",
                (rs, i) -> new LoyaltyActivity(rs.getLong("points_issued"), rs.getLong("points_redeemed"),
                        rs.getLong("bubbles_issued"), rs.getLong("bubbles_redeemed")), from);

        long cancelled = byStatus.getOrDefault("CANCELLED", 0L);
        return new DashboardResponse(period, (BigDecimal) revenue.get("sales"), ((Number) revenue.get("cnt")).longValue(),
                active == null ? 0 : active, cancelled, totalCustomers == null ? 0 : totalCustomers,
                newCustomers == null ? 0 : newCustomers, byStatus, salesByDay, salesByOutlet, topProducts, loyalty);
    }

    private static List<Object> args(Timestamp from, UUID outletId) {
        List<Object> list = new ArrayList<>();
        list.add(from);
        if (outletId != null) {
            list.add(outletId);
        }
        return list;
    }
}
