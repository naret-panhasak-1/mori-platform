package com.mori.report;

import com.mori.common.AppException;
import com.mori.report.ReportDtos.Column;
import com.mori.report.ReportDtos.Metric;
import com.mori.report.ReportDtos.ReportTable;
import com.mori.report.ReportQueries.Sql;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds the back-office reports as tables. All figures are read-only aggregates of existing data. */
@Service
public class ReportService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final JdbcTemplate jdbc;

    public ReportService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public ReportTable build(String key, ReportPeriod period, UUID outletId) {
        return switch (key) {
            case "sales" -> sales(period, outletId);
            case "sales-by-outlet" -> salesByOutlet(period);
            case "sales-by-product" -> salesByProduct(period, outletId);
            case "orders" -> orders(period, outletId);
            case "customers" -> customers(period);
            case "loyalty" -> loyalty(period);
            case "promotions" -> promotions(period, outletId);
            default -> throw AppException.notFound("REPORT_NOT_FOUND", "Unknown report");
        };
    }

    // ------------------------------------------------------------------ sales

    private record SalesAgg(long orders, BigDecimal revenue, BigDecimal discounts) {
        static final SalesAgg EMPTY = new SalesAgg(0, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    private ReportTable sales(ReportPeriod p, UUID outletId) {
        Map<LocalDate, SalesAgg> data = new HashMap<>();
        Sql q = ReportQueries.sales(p, outletId);
        jdbc.query(q.text(), rs -> {
            data.put(rs.getDate("bucket").toLocalDate(), new SalesAgg(rs.getLong("orders"),
                    rs.getBigDecimal("revenue"), rs.getBigDecimal("discounts")));
        }, q.args().toArray());
        List<List<Object>> rows = new ArrayList<>();
        long orders = 0;
        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal discounts = BigDecimal.ZERO;
        for (LocalDate bucket : p.buckets()) {
            SalesAgg a = data.getOrDefault(bucket, SalesAgg.EMPTY);
            rows.add(Arrays.asList(bucket, a.orders(), money(a.revenue()), average(a.revenue(), a.orders()),
                    money(a.discounts())));
            orders += a.orders();
            revenue = revenue.add(a.revenue());
            discounts = discounts.add(a.discounts());
        }
        List<Column> columns = List.of(new Column("period", "Period", "date"),
                new Column("orders", "Orders", "integer"), new Column("revenue", "Revenue", "money"),
                new Column("averageOrderValue", "Average order value", "money"),
                new Column("discounts", "Discounts given", "money"));
        List<Object> totals = Arrays.asList("Total", orders, money(revenue), average(revenue, orders),
                money(discounts));
        List<Metric> summary = List.of(new Metric("Revenue", money(revenue), "money"),
                new Metric("Orders", orders, "integer"),
                new Metric("Average order value", average(revenue, orders), "money"));
        return table("sales", "Sales", p, columns, rows, totals, summary);
    }

    private ReportTable salesByOutlet(ReportPeriod p) {
        Sql q = ReportQueries.salesByOutlet(p);
        List<List<Object>> rows = new ArrayList<>();
        long orders = 0;
        BigDecimal revenue = BigDecimal.ZERO;
        List<Object[]> raw = jdbc.query(q.text(), (rs, i) -> new Object[] {rs.getString("name"),
                rs.getLong("orders"), rs.getBigDecimal("revenue")}, q.args().toArray());
        for (Object[] r : raw) {
            long count = (Long) r[1];
            BigDecimal total = (BigDecimal) r[2];
            rows.add(Arrays.asList(r[0], count, money(total), average(total, count)));
            orders += count;
            revenue = revenue.add(total);
        }
        List<Column> columns = List.of(new Column("outlet", "Outlet", "text"),
                new Column("orders", "Orders", "integer"), new Column("revenue", "Revenue", "money"),
                new Column("averageOrderValue", "Average order value", "money"));
        List<Object> totals = Arrays.asList("Total", orders, money(revenue), average(revenue, orders));
        return table("sales-by-outlet", "Sales by outlet", p, columns, rows, totals, List.of());
    }

    private ReportTable salesByProduct(ReportPeriod p, UUID outletId) {
        Sql q = ReportQueries.salesByProduct(p, outletId);
        List<Object[]> raw = jdbc.query(q.text(), (rs, i) -> new Object[] {rs.getString("name"),
                rs.getLong("quantity"), rs.getBigDecimal("revenue")}, q.args().toArray());
        List<List<Object>> rows = new ArrayList<>();
        long quantity = 0;
        BigDecimal revenue = BigDecimal.ZERO;
        for (Object[] r : raw) {
            rows.add(Arrays.asList(r[0], r[1], money((BigDecimal) r[2])));
            quantity += (Long) r[1];
            revenue = revenue.add((BigDecimal) r[2]);
        }
        List<Column> columns = List.of(new Column("product", "Product", "text"),
                new Column("quantity", "Cups sold", "integer"), new Column("revenue", "Revenue", "money"));
        List<Object> totals = Arrays.asList("Total", quantity, money(revenue));
        return table("sales-by-product", "Sales by product (top 100)", p, columns, rows, totals, List.of());
    }

    // ------------------------------------------------------------------ orders

    private record OrderAgg(long placed, long pickup, long selfOrder, long completed, long cancelled, long refunded,
                            long paidOrders, BigDecimal paidTotal) {
        static final OrderAgg EMPTY = new OrderAgg(0, 0, 0, 0, 0, 0, 0, BigDecimal.ZERO);
    }

    private ReportTable orders(ReportPeriod p, UUID outletId) {
        Map<LocalDate, OrderAgg> data = new HashMap<>();
        Sql q = ReportQueries.orders(p, outletId);
        jdbc.query(q.text(), rs -> {
            data.put(rs.getDate("bucket").toLocalDate(), new OrderAgg(rs.getLong("placed"), rs.getLong("pickup"),
                    rs.getLong("self_order"), rs.getLong("completed"), rs.getLong("cancelled"),
                    rs.getLong("refunded"), rs.getLong("paid_orders"), rs.getBigDecimal("paid_total")));
        }, q.args().toArray());
        List<List<Object>> rows = new ArrayList<>();
        long[] sums = new long[7];
        BigDecimal paidTotal = BigDecimal.ZERO;
        for (LocalDate bucket : p.buckets()) {
            OrderAgg a = data.getOrDefault(bucket, OrderAgg.EMPTY);
            rows.add(Arrays.asList(bucket, a.placed(), a.pickup(), a.selfOrder(), a.completed(), a.cancelled(),
                    a.refunded(), average(a.paidTotal(), a.paidOrders())));
            long[] values = {a.placed(), a.pickup(), a.selfOrder(), a.completed(), a.cancelled(), a.refunded(),
                    a.paidOrders()};
            for (int i = 0; i < sums.length; i++) {
                sums[i] += values[i];
            }
            paidTotal = paidTotal.add(a.paidTotal());
        }
        List<Column> columns = List.of(new Column("period", "Period", "date"),
                new Column("placed", "Orders placed", "integer"), new Column("pickup", "Pickup", "integer"),
                new Column("selfOrder", "Self Order", "integer"), new Column("completed", "Completed", "integer"),
                new Column("cancelled", "Cancelled", "integer"), new Column("refunded", "Refunded", "integer"),
                new Column("averageOrderValue", "Average order value", "money"));
        List<Object> totals = Arrays.asList("Total", sums[0], sums[1], sums[2], sums[3], sums[4], sums[5],
                average(paidTotal, sums[6]));
        List<Metric> summary = List.of(new Metric("Orders placed", sums[0], "integer"),
                new Metric("Cancelled", sums[4], "integer"),
                new Metric("Average order value", average(paidTotal, sums[6]), "money"));
        return table("orders", "Orders", p, columns, rows, totals, summary);
    }

    // ------------------------------------------------------------------ customers

    private ReportTable customers(ReportPeriod p) {
        Map<LocalDate, Long> fresh = new HashMap<>();
        Sql newQuery = ReportQueries.newCustomers(p);
        jdbc.query(newQuery.text(), rs -> {
            fresh.put(rs.getDate("bucket").toLocalDate(), rs.getLong("new_customers"));
        }, newQuery.args().toArray());
        Map<LocalDate, long[]> activity = new HashMap<>();
        Sql activeQuery = ReportQueries.activeCustomers(p);
        jdbc.query(activeQuery.text(), rs -> {
            activity.put(rs.getDate("bucket").toLocalDate(),
                    new long[] {rs.getLong("active_customers"), rs.getLong("returning_customers")});
        }, activeQuery.args().toArray());
        List<List<Object>> rows = new ArrayList<>();
        long newTotal = 0;
        for (LocalDate bucket : p.buckets()) {
            long created = fresh.getOrDefault(bucket, 0L);
            long[] a = activity.getOrDefault(bucket, new long[] {0, 0});
            rows.add(Arrays.asList(bucket, created, a[0], a[1]));
            newTotal += created;
        }
        Sql adoption = ReportQueries.membershipAdoption();
        long[] counts = jdbc.queryForObject(adoption.text(),
                (rs, i) -> new long[] {rs.getLong("customers"), rs.getLong("members")});
        BigDecimal adoptionRate = counts[0] == 0 ? BigDecimal.ZERO.setScale(1)
                : BigDecimal.valueOf(counts[1]).multiply(HUNDRED).divide(BigDecimal.valueOf(counts[0]), 1,
                        RoundingMode.HALF_UP);
        List<Column> columns = List.of(new Column("period", "Period", "date"),
                new Column("newCustomers", "New customers", "integer"),
                new Column("activeCustomers", "Active customers", "integer"),
                new Column("returningCustomers", "Returning customers", "integer"));
        // Distinct customers cannot be added up across periods, so only new customers get a total.
        List<Object> totals = Arrays.asList("Total", newTotal, null, null);
        List<Metric> summary = List.of(new Metric("Customers", counts[0], "integer"),
                new Metric("With a membership card", counts[1], "integer"),
                new Metric("Membership adoption", adoptionRate, "percent"));
        return table("customers", "Customers", p, columns, rows, totals, summary);
    }

    // ------------------------------------------------------------------ loyalty

    private ReportTable loyalty(ReportPeriod p) {
        Map<LocalDate, long[]> data = new HashMap<>();
        Sql q = ReportQueries.loyalty(p);
        jdbc.query(q.text(), rs -> {
            data.put(rs.getDate("bucket").toLocalDate(), new long[] {rs.getLong("pts_issued"),
                    rs.getLong("pts_redeemed"), rs.getLong("pts_expired"), rs.getLong("bub_issued"),
                    rs.getLong("bub_redeemed")});
        }, q.args().toArray());
        List<List<Object>> rows = new ArrayList<>();
        long[] sums = new long[5];
        for (LocalDate bucket : p.buckets()) {
            long[] a = data.getOrDefault(bucket, new long[5]);
            rows.add(Arrays.asList(bucket, a[0], a[1], a[2], a[3], a[4]));
            for (int i = 0; i < sums.length; i++) {
                sums[i] += a[i];
            }
        }
        List<Column> columns = List.of(new Column("period", "Period", "date"),
                new Column("pointsIssued", "Points issued", "integer"),
                new Column("pointsRedeemed", "Points redeemed", "integer"),
                new Column("pointsExpired", "Points expired", "integer"),
                new Column("bubblesIssued", "Reward Bubbles issued", "integer"),
                new Column("bubblesRedeemed", "Reward Bubbles redeemed", "integer"));
        List<Object> totals = Arrays.asList("Total", sums[0], sums[1], sums[2], sums[3], sums[4]);
        return table("loyalty", "Loyalty", p, columns, rows, totals, List.of());
    }

    // ------------------------------------------------------------------ promotions

    private ReportTable promotions(ReportPeriod p, UUID outletId) {
        Sql countQuery = ReportQueries.saleCount(p, outletId);
        Long allSales = jdbc.queryForObject(countQuery.text(), Long.class, countQuery.args().toArray());
        long saleCount = allSales == null ? 0 : allSales;
        Sql q = ReportQueries.promotions(p, outletId);
        List<Object[]> raw = jdbc.query(q.text(), (rs, i) -> new Object[] {rs.getString("title"),
                rs.getLong("uses"), rs.getBigDecimal("sales"), rs.getBigDecimal("discounts")}, q.args().toArray());
        List<List<Object>> rows = new ArrayList<>();
        long uses = 0;
        BigDecimal sales = BigDecimal.ZERO;
        BigDecimal discounts = BigDecimal.ZERO;
        for (Object[] r : raw) {
            long count = (Long) r[1];
            rows.add(Arrays.asList(r[0], count, money((BigDecimal) r[2]), money((BigDecimal) r[3]),
                    share(count, saleCount)));
            uses += count;
            sales = sales.add((BigDecimal) r[2]);
            discounts = discounts.add((BigDecimal) r[3]);
        }
        List<Column> columns = List.of(new Column("promotion", "Promotion", "text"),
                new Column("uses", "Orders using it", "integer"),
                new Column("sales", "Sales of those orders", "money"),
                new Column("orderDiscounts", "Discounts on those orders", "money"),
                new Column("shareOfOrders", "Share of all orders (%)", "percent"));
        // An order carries at most one promotion, so the uses add up.
        List<Object> totals = Arrays.asList("Total", uses, money(sales), money(discounts), share(uses, saleCount));
        return table("promotions", "Promotions", p, columns, rows, totals, List.of());
    }

    // ------------------------------------------------------------------ helpers

    private static ReportTable table(String key, String title, ReportPeriod p, List<Column> columns,
                                     List<List<Object>> rows, List<Object> totals, List<Metric> summary) {
        boolean byPeriod = !columns.isEmpty() && "period".equals(columns.get(0).key());
        return new ReportTable(key, title, p.from(), p.to(), byPeriod ? p.granularity().name() : null, columns, rows,
                totals, summary);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal average(BigDecimal total, long count) {
        return count == 0 ? BigDecimal.ZERO.setScale(2)
                : total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal share(long part, long whole) {
        return whole == 0 ? BigDecimal.ZERO.setScale(1)
                : BigDecimal.valueOf(part).multiply(HUNDRED).divide(BigDecimal.valueOf(whole), 1,
                        RoundingMode.HALF_UP);
    }
}
