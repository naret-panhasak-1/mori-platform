package com.mori.coupon;

import com.mori.common.AppException;
import com.mori.common.RateLimiter;
import com.mori.coupon.CouponDtos.AppliedCoupon;
import com.mori.coupon.CouponDtos.CouponInfoDto;
import com.mori.coupon.CouponDtos.UserCouponDto;
import com.mori.order.OrderDtos.QuotedItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer-side coupons: claim a coupon into the wallet, list what can be claimed, and (through the pricing
 * service) apply a wallet coupon to an order. Claiming locks the coupon row, so the total usage limit and the
 * per-customer limit cannot be exceeded by two customers claiming at the same moment.
 */
@Service
public class CouponService {

    static final String COUPON_COLUMNS = "c.id, c.code, c.title, c.description, c.type, c.value, c.min_order, "
            + "c.starts_at, c.ends_at, c.usage_limit, c.per_user_limit, c.member_only, c.listed, c.active";

    private final JdbcTemplate jdbc;
    private final RateLimiter rateLimiter;

    public CouponService(JdbcTemplate jdbc, RateLimiter rateLimiter) {
        this.jdbc = jdbc;
        this.rateLimiter = rateLimiter;
    }

    /** A coupon definition as stored. */
    record CouponRow(UUID id, String code, String title, String description, CouponType type, BigDecimal value,
                     BigDecimal minOrder, Instant startsAt, Instant endsAt, Integer usageLimit, int perUserLimit,
                     boolean memberOnly, boolean listed, boolean active) {

        boolean runningAt(Instant now) {
            return active && !now.isBefore(startsAt) && !now.isAfter(endsAt);
        }
    }

    static CouponRow mapCoupon(ResultSet rs, int rowNum) throws SQLException {
        return new CouponRow(rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("title"),
                rs.getString("description"), CouponType.valueOf(rs.getString("type")), rs.getBigDecimal("value"),
                rs.getBigDecimal("min_order"), rs.getTimestamp("starts_at").toInstant(),
                rs.getTimestamp("ends_at").toInstant(), (Integer) rs.getObject("usage_limit"),
                rs.getInt("per_user_limit"), rs.getBoolean("member_only"), rs.getBoolean("listed"),
                rs.getBoolean("active"));
    }

    // ------------------------------------------------------------------ browse and claim

    /** Listed coupons the customer can claim right now (running, not sold out, below their own limit). */
    @Transactional(readOnly = true)
    public List<CouponInfoDto> available(UUID userId) {
        List<CouponRow> rows = new ArrayList<>();
        Map<UUID, long[]> counts = new HashMap<>();
        jdbc.query("select " + COUPON_COLUMNS + ", "
                + "(select count(*) from user_coupons x where x.coupon_id = c.id) as claimed, "
                + "(select count(*) from user_coupons x where x.coupon_id = c.id and x.user_id = ?) as mine "
                + "from coupons c where c.listed = true and c.active = true and c.starts_at <= now() "
                + "and c.ends_at >= now() order by c.ends_at asc", rs -> {
                    CouponRow row = mapCoupon(rs, 0);
                    rows.add(row);
                    counts.put(row.id(), new long[] {rs.getLong("claimed"), rs.getLong("mine")});
                }, userId);
        List<CouponRow> claimable = rows.stream()
                .filter(r -> r.usageLimit() == null || counts.get(r.id())[0] < r.usageLimit())
                .filter(r -> counts.get(r.id())[1] < r.perUserLimit())
                .toList();
        Restrictions restrictions = restrictions(claimable.stream().map(CouponRow::id).toList());
        return claimable.stream().map(r -> new CouponInfoDto(r.id(), r.code(), r.title(), r.description(),
                r.type().name(), r.value(), r.minOrder(), r.startsAt(), r.endsAt(), r.memberOnly(),
                restrictions.products(r.id()), restrictions.outlets(r.id()))).toList();
    }

    /** The customer's coupon wallet, newest first. */
    @Transactional(readOnly = true)
    public List<UserCouponDto> wallet(UUID userId) {
        List<WalletRow> rows = jdbc.query("select uc.id as user_coupon_id, uc.status as uc_status, uc.claimed_at, "
                + "uc.used_at, " + COUPON_COLUMNS + " from user_coupons uc join coupons c on c.id = uc.coupon_id "
                + "where uc.user_id = ? order by uc.claimed_at desc limit 100", (rs, i) -> new WalletRow(
                        rs.getObject("user_coupon_id", UUID.class), rs.getString("uc_status"),
                        rs.getTimestamp("claimed_at").toInstant(),
                        rs.getTimestamp("used_at") == null ? null : rs.getTimestamp("used_at").toInstant(),
                        mapCoupon(rs, i)), userId);
        return toWalletDtos(rows);
    }

    /** Claims the coupon with this code into the wallet. */
    @Transactional
    public UserCouponDto claim(UUID userId, String rawCode) {
        rateLimiter.hit("coupon-claim:" + userId, 15, Duration.ofHours(1), "COUPON_RATE_LIMITED");
        String code = rawCode == null ? "" : rawCode.trim();
        if (code.isEmpty()) {
            throw AppException.badRequest("COUPON_CODE_REQUIRED", "Enter a coupon code");
        }
        // The row lock serialises every claim of this coupon.
        List<CouponRow> found = jdbc.query("select " + COUPON_COLUMNS + " from coupons c "
                + "where upper(c.code) = upper(?) for update", CouponService::mapCoupon, code);
        if (found.isEmpty()) {
            throw AppException.notFound("COUPON_NOT_FOUND", "This coupon code is not valid");
        }
        CouponRow coupon = found.get(0);
        Instant now = Instant.now();
        if (!coupon.active()) {
            throw AppException.notFound("COUPON_NOT_FOUND", "This coupon code is not valid");
        }
        if (now.isBefore(coupon.startsAt())) {
            throw AppException.badRequest("COUPON_NOT_STARTED", "This coupon is not active yet");
        }
        if (now.isAfter(coupon.endsAt())) {
            throw AppException.badRequest("COUPON_EXPIRED", "This coupon has expired");
        }
        if (coupon.memberOnly() && !hasActiveCard(userId)) {
            throw AppException.badRequest("COUPON_MEMBER_ONLY", "This coupon is for MORI members with a linked card");
        }
        Long mine = jdbc.queryForObject("select count(*) from user_coupons where user_id = ? and coupon_id = ?",
                Long.class, userId, coupon.id());
        if (mine != null && mine >= coupon.perUserLimit()) {
            throw AppException.conflict("COUPON_ALREADY_CLAIMED", "You have already claimed this coupon");
        }
        if (coupon.usageLimit() != null) {
            Long total = jdbc.queryForObject("select count(*) from user_coupons where coupon_id = ?", Long.class,
                    coupon.id());
            if (total != null && total >= coupon.usageLimit()) {
                throw AppException.conflict("COUPON_EXHAUSTED", "This coupon has been fully claimed");
            }
        }
        UUID walletId = jdbc.queryForObject("insert into user_coupons (user_id, coupon_id) values (?, ?) "
                + "returning id", UUID.class, userId, coupon.id());
        return wallet(userId).stream().filter(c -> c.id().equals(walletId)).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ applying to an order

    /** Validates a wallet coupon against a priced cart and computes its discount. Does not change anything. */
    @Transactional(readOnly = true)
    public AppliedCoupon evaluate(UUID userId, UUID outletId, BigDecimal subtotal, List<QuotedItem> items,
                                  UUID userCouponId, BigDecimal remaining) {
        List<WalletRow> rows = jdbc.query("select uc.id as user_coupon_id, uc.status as uc_status, uc.claimed_at, "
                + "uc.used_at, " + COUPON_COLUMNS + " from user_coupons uc join coupons c on c.id = uc.coupon_id "
                + "where uc.id = ? and uc.user_id = ?", (rs, i) -> new WalletRow(
                        rs.getObject("user_coupon_id", UUID.class), rs.getString("uc_status"),
                        rs.getTimestamp("claimed_at").toInstant(),
                        rs.getTimestamp("used_at") == null ? null : rs.getTimestamp("used_at").toInstant(),
                        mapCoupon(rs, i)), userCouponId, userId);
        if (rows.isEmpty()) {
            throw AppException.notFound("COUPON_NOT_FOUND", "Coupon not found");
        }
        WalletRow wallet = rows.get(0);
        CouponRow coupon = wallet.coupon();
        if (!"AVAILABLE".equals(wallet.status()) || !coupon.runningAt(Instant.now())) {
            throw AppException.conflict("COUPON_NOT_USABLE", "This coupon has already been used or has expired");
        }
        List<UUID> outletIds = jdbc.queryForList("select outlet_id from coupon_outlets where coupon_id = ?",
                UUID.class, coupon.id());
        if (!outletIds.isEmpty() && !outletIds.contains(outletId)) {
            throw AppException.badRequest("COUPON_NOT_AVAILABLE_AT_OUTLET",
                    "This coupon is not available at the selected outlet");
        }
        if (subtotal.compareTo(coupon.minOrder()) < 0) {
            throw AppException.badRequest("COUPON_MIN_ORDER", "Spend at least "
                    + coupon.minOrder().setScale(2, RoundingMode.HALF_UP) + " to use this coupon");
        }
        if (coupon.memberOnly() && !hasActiveCard(userId)) {
            throw AppException.badRequest("COUPON_MEMBER_ONLY", "This coupon is for MORI members with a linked card");
        }
        Set<UUID> restricted = new HashSet<>(jdbc.queryForList(
                "select product_id from coupon_products where coupon_id = ?", UUID.class, coupon.id()));
        BigDecimal discount = CouponCalculator.discount(coupon.type(), coupon.value(), restricted, items, remaining);
        if (discount.signum() <= 0) {
            boolean noEligibleItem = CouponCalculator.eligibleSubtotal(restricted, items).signum() <= 0;
            throw AppException.badRequest("COUPON_NOT_APPLICABLE", noEligibleItem
                    ? "None of the items in your cart qualify for this coupon"
                    : "This coupon cannot be applied to your order");
        }
        return new AppliedCoupon(wallet.id(), coupon.title(), discount);
    }

    /** Locks the wallet entry and marks it as spent on the order. */
    @Transactional
    public void reserve(UUID userCouponId, UUID userId, UUID orderId) {
        List<String> status = jdbc.query("select status from user_coupons where id = ? and user_id = ? for update",
                (rs, i) -> rs.getString(1), userCouponId, userId);
        if (status.isEmpty()) {
            throw AppException.notFound("COUPON_NOT_FOUND", "Coupon not found");
        }
        if (!"AVAILABLE".equals(status.get(0))) {
            throw AppException.conflict("COUPON_NOT_USABLE", "This coupon has already been used or has expired");
        }
        jdbc.update("update user_coupons set status = 'USED', used_order_id = ?, used_at = now() where id = ?",
                orderId, userCouponId);
    }

    /** Gives the coupon back when the order that used it is cancelled. */
    @Transactional
    public void release(UUID orderId) {
        jdbc.update("update user_coupons set status = 'AVAILABLE', used_order_id = null, used_at = null "
                + "where used_order_id = ? and status = 'USED'", orderId);
    }

    // ------------------------------------------------------------------ helpers

    private boolean hasActiveCard(UUID userId) {
        Long cards = jdbc.queryForObject("select count(*) from membership_cards where user_id = ? "
                + "and status = 'ACTIVE'", Long.class, userId);
        return cards != null && cards > 0;
    }

    private record WalletRow(UUID id, String status, Instant claimedAt, Instant usedAt, CouponRow coupon) {
    }

    private List<UserCouponDto> toWalletDtos(List<WalletRow> rows) {
        Restrictions restrictions = restrictions(rows.stream().map(r -> r.coupon().id()).distinct().toList());
        Instant now = Instant.now();
        return rows.stream().map(r -> {
            CouponRow c = r.coupon();
            String status = "AVAILABLE".equals(r.status()) && !c.runningAt(now) ? "EXPIRED" : r.status();
            return new UserCouponDto(r.id(), c.id(), c.code(), c.title(), c.description(), c.type().name(),
                    c.value(), c.minOrder(), c.endsAt(), c.memberOnly(), status, r.claimedAt(), r.usedAt(),
                    restrictions.products(c.id()), restrictions.outlets(c.id()));
        }).toList();
    }

    /** Names of the products and outlets coupons are limited to, loaded for many coupons at once. */
    private record Restrictions(Map<UUID, List<String>> productNames, Map<UUID, List<String>> outletNames) {

        List<String> products(UUID couponId) {
            return productNames.getOrDefault(couponId, List.of());
        }

        List<String> outlets(UUID couponId) {
            return outletNames.getOrDefault(couponId, List.of());
        }
    }

    private Restrictions restrictions(Collection<UUID> couponIds) {
        Map<UUID, List<String>> products = new HashMap<>();
        Map<UUID, List<String>> outlets = new HashMap<>();
        if (couponIds.isEmpty()) {
            return new Restrictions(products, outlets);
        }
        String placeholders = String.join(",", Collections.nCopies(couponIds.size(), "?"));
        Object[] args = new LinkedHashSet<>(couponIds).toArray();
        jdbc.query("select cp.coupon_id, p.name from coupon_products cp join products p on p.id = cp.product_id "
                + "where p.active = true and cp.coupon_id in (" + placeholders + ") order by p.name", rs -> {
                    products.computeIfAbsent(rs.getObject("coupon_id", UUID.class), k -> new ArrayList<>())
                            .add(rs.getString("name"));
                }, args);
        jdbc.query("select co.coupon_id, o.name from coupon_outlets co join outlets o on o.id = co.outlet_id "
                + "where o.status = 'ACTIVE' and co.coupon_id in (" + placeholders + ") order by o.name", rs -> {
                    outlets.computeIfAbsent(rs.getObject("coupon_id", UUID.class), k -> new ArrayList<>())
                            .add(rs.getString("name"));
                }, args);
        return new Restrictions(products, outlets);
    }
}
