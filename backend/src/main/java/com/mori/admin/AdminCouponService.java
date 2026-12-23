package com.mori.admin;

import com.mori.admin.AdminCouponDtos.AdminCouponDto;
import com.mori.admin.AdminCouponDtos.CouponRequest;
import com.mori.audit.AuditService;
import com.mori.common.AppException;
import com.mori.coupon.CouponType;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Back-office management of coupons. Coupons are switched off, never deleted, so wallets keep their history. */
@Service
public class AdminCouponService {

    private static final String SELECT = "select c.id, c.code, c.title, c.description, c.type, c.value, "
            + "c.min_order, c.starts_at, c.ends_at, c.usage_limit, c.per_user_limit, c.member_only, c.listed, "
            + "c.active, (select count(*) from user_coupons x where x.coupon_id = c.id) as claim_count, "
            + "(select count(*) from user_coupons x where x.coupon_id = c.id and x.status = 'USED') as used_count "
            + "from coupons c";

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public AdminCouponService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<AdminCouponDto> list() {
        return jdbc.query(SELECT + " order by c.created_at desc", (rs, i) -> map(rs));
    }

    @Transactional
    public AdminCouponDto create(UUID actor, CouponRequest req) {
        validate(req);
        String code = req.code().trim().toUpperCase();
        requireCodeFree(code, null);
        Set<UUID> productIds = ids(req.productIds());
        Set<UUID> outletIds = ids(req.outletIds());
        requireExisting("products", productIds, "PRODUCT_NOT_FOUND", "One or more products do not exist");
        requireExisting("outlets", outletIds, "OUTLET_NOT_FOUND", "One or more outlets do not exist");
        UUID id = jdbc.queryForObject("insert into coupons (code, title, description, type, value, min_order, "
                + "starts_at, ends_at, usage_limit, per_user_limit, member_only, listed, active) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) returning id", UUID.class, code,
                req.title().trim(), blankToNull(req.description()), req.type().name(), req.value(),
                req.minOrder(), java.sql.Timestamp.from(req.startsAt()), java.sql.Timestamp.from(req.endsAt()),
                req.usageLimit(), req.perUserLimit(), req.memberOnly(), req.listed(), req.active());
        replaceTargets(id, productIds, outletIds);
        AdminCouponDto created = get(id);
        audit.record(actor, "COUPON_CREATE", "Coupon", id, null, created);
        return created;
    }

    @Transactional
    public AdminCouponDto update(UUID actor, UUID id, CouponRequest req) {
        AdminCouponDto before = get(id);
        validate(req);
        String code = req.code().trim().toUpperCase();
        if (!code.equals(before.code())) {
            if (before.claimCount() > 0) {
                throw AppException.conflict("COUPON_CODE_LOCKED",
                        "The code cannot change once customers have claimed the coupon");
            }
            requireCodeFree(code, id);
        }
        Set<UUID> productIds = ids(req.productIds());
        Set<UUID> outletIds = ids(req.outletIds());
        requireExisting("products", productIds, "PRODUCT_NOT_FOUND", "One or more products do not exist");
        requireExisting("outlets", outletIds, "OUTLET_NOT_FOUND", "One or more outlets do not exist");
        if (req.usageLimit() != null && req.usageLimit() < before.claimCount()) {
            throw AppException.badRequest("USAGE_LIMIT_TOO_LOW",
                    "Customers have already claimed " + before.claimCount() + " of this coupon");
        }
        jdbc.update("update coupons set code = ?, title = ?, description = ?, type = ?, value = ?, min_order = ?, "
                + "starts_at = ?, ends_at = ?, usage_limit = ?, per_user_limit = ?, member_only = ?, listed = ?, "
                + "active = ? where id = ?", code, req.title().trim(), blankToNull(req.description()),
                req.type().name(), req.value(), req.minOrder(), java.sql.Timestamp.from(req.startsAt()),
                java.sql.Timestamp.from(req.endsAt()), req.usageLimit(), req.perUserLimit(), req.memberOnly(),
                req.listed(), req.active(), id);
        replaceTargets(id, productIds, outletIds);
        AdminCouponDto after = get(id);
        audit.record(actor, "COUPON_UPDATE", "Coupon", id, before, after);
        return after;
    }

    private AdminCouponDto get(UUID id) {
        List<AdminCouponDto> rows = jdbc.query(SELECT + " where c.id = ?", (rs, i) -> map(rs), id);
        if (rows.isEmpty()) {
            throw AppException.notFound("COUPON_NOT_FOUND", "Coupon not found");
        }
        return rows.get(0);
    }

    private AdminCouponDto map(java.sql.ResultSet rs) throws java.sql.SQLException {
        UUID id = rs.getObject("id", UUID.class);
        return new AdminCouponDto(id, rs.getString("code"), rs.getString("title"), rs.getString("description"),
                CouponType.valueOf(rs.getString("type")), rs.getBigDecimal("value"), rs.getBigDecimal("min_order"),
                rs.getTimestamp("starts_at").toInstant(), rs.getTimestamp("ends_at").toInstant(),
                (Integer) rs.getObject("usage_limit"), rs.getInt("per_user_limit"), rs.getBoolean("member_only"),
                rs.getBoolean("listed"), rs.getBoolean("active"),
                jdbc.queryForList("select product_id from coupon_products where coupon_id = ?", UUID.class, id),
                jdbc.queryForList("select outlet_id from coupon_outlets where coupon_id = ?", UUID.class, id),
                rs.getLong("claim_count"), rs.getLong("used_count"));
    }

    private static void validate(CouponRequest req) {
        if (!req.endsAt().isAfter(req.startsAt())) {
            throw AppException.badRequest("INVALID_DATES", "The end date must be after the start date");
        }
        if (req.type() == CouponType.PERCENT_DISCOUNT && req.value().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw AppException.badRequest("INVALID_VALUE", "A percentage discount cannot be more than 100");
        }
    }

    private void requireCodeFree(String code, UUID selfId) {
        Long taken = selfId == null
                ? jdbc.queryForObject("select count(*) from coupons where upper(code) = upper(?)", Long.class, code)
                : jdbc.queryForObject("select count(*) from coupons where upper(code) = upper(?) and id <> ?",
                        Long.class, code, selfId);
        if (taken != null && taken > 0) {
            throw AppException.conflict("COUPON_CODE_TAKEN", "Another coupon already uses this code");
        }
    }

    private void requireExisting(String table, Set<UUID> ids, String errorCode, String message) {
        if (ids.isEmpty()) {
            return;
        }
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        Long found = jdbc.queryForObject("select count(*) from " + table + " where id in (" + placeholders + ")",
                Long.class, ids.toArray());
        if (found == null || found != ids.size()) {
            throw AppException.badRequest(errorCode, message);
        }
    }

    private void replaceTargets(UUID couponId, Set<UUID> productIds, Set<UUID> outletIds) {
        jdbc.update("delete from coupon_products where coupon_id = ?", couponId);
        jdbc.update("delete from coupon_outlets where coupon_id = ?", couponId);
        jdbc.batchUpdate("insert into coupon_products (coupon_id, product_id) values (?, ?)",
                List.copyOf(productIds), 100, (ps, productId) -> {
                    ps.setObject(1, couponId);
                    ps.setObject(2, productId);
                });
        jdbc.batchUpdate("insert into coupon_outlets (coupon_id, outlet_id) values (?, ?)",
                List.copyOf(outletIds), 100, (ps, outletId) -> {
                    ps.setObject(1, couponId);
                    ps.setObject(2, outletId);
                });
    }

    private static Set<UUID> ids(List<UUID> list) {
        return new LinkedHashSet<>(list == null ? List.of() : list);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
