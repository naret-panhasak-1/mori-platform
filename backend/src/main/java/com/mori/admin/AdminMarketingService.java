package com.mori.admin;

import com.mori.admin.AdminDtos.AdminPromotionDto;
import com.mori.admin.AdminDtos.AdminRewardDto;
import com.mori.admin.AdminDtos.BannerAdminDto;
import com.mori.admin.AdminDtos.BannerRequest;
import com.mori.admin.AdminDtos.LoyaltyRulesDto;
import com.mori.admin.AdminDtos.LoyaltyRulesRequest;
import com.mori.admin.AdminDtos.PromotionRequest;
import com.mori.admin.AdminDtos.RewardRequest;
import com.mori.audit.AuditService;
import com.mori.catalog.ProductRepository;
import com.mori.common.AppException;
import com.mori.home.Banner;
import com.mori.home.BannerRepository;
import com.mori.outlet.OutletRepository;
import com.mori.promotion.Promotion;
import com.mori.promotion.PromotionRepository;
import com.mori.promotion.PromotionType;
import com.mori.reward.Reward;
import com.mori.reward.RewardRepository;
import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Promotions, rewards, home banners and loyalty rules. */
@Service
public class AdminMarketingService {

    private final PromotionRepository promotions;
    private final RewardRepository rewards;
    private final BannerRepository banners;
    private final ProductRepository products;
    private final OutletRepository outlets;
    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public AdminMarketingService(PromotionRepository promotions, RewardRepository rewards, BannerRepository banners,
                                 ProductRepository products, OutletRepository outlets, JdbcTemplate jdbc,
                                 AuditService audit) {
        this.promotions = promotions;
        this.rewards = rewards;
        this.banners = banners;
        this.products = products;
        this.outlets = outlets;
        this.jdbc = jdbc;
        this.audit = audit;
    }

    // ---------- promotions ----------
    @Transactional(readOnly = true)
    public List<AdminPromotionDto> listPromotions() {
        return promotions.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream().map(this::promotionDto).toList();
    }

    @Transactional
    public AdminPromotionDto createPromotion(UUID actor, PromotionRequest req) {
        Promotion p = new Promotion();
        applyPromotion(p, req);
        p = promotions.saveAndFlush(p);
        replaceTargets(p.getId(), req);
        AdminPromotionDto created = promotionDto(p);
        audit.record(actor, "PROMOTION_CREATE", "Promotion", p.getId(), null, created);
        return created;
    }

    @Transactional
    public AdminPromotionDto updatePromotion(UUID actor, UUID id, PromotionRequest req) {
        Promotion p = promotions.findById(id)
                .orElseThrow(() -> AppException.notFound("PROMOTION_NOT_FOUND", "Promotion not found"));
        AdminPromotionDto before = promotionDto(p);
        applyPromotion(p, req);
        p = promotions.saveAndFlush(p);
        replaceTargets(id, req);
        AdminPromotionDto after = promotionDto(p);
        audit.record(actor, "PROMOTION_UPDATE", "Promotion", id, before, after);
        return after;
    }

    // ---------- rewards ----------
    @Transactional(readOnly = true)
    public List<AdminRewardDto> listRewards() {
        return rewards.findAll(Sort.by("costBubbles")).stream().map(AdminMarketingService::rewardDto).toList();
    }

    @Transactional
    public AdminRewardDto createReward(UUID actor, RewardRequest req) {
        Reward r = new Reward();
        applyReward(r, req);
        r = rewards.save(r);
        audit.record(actor, "REWARD_CREATE", "Reward", r.getId(), null, audit.snapshot(r));
        return rewardDto(r);
    }

    @Transactional
    public AdminRewardDto updateReward(UUID actor, UUID id, RewardRequest req) {
        Reward r = rewards.findById(id).orElseThrow(() -> AppException.notFound("REWARD_NOT_FOUND", "Reward not found"));
        Map<String, Object> before = audit.snapshot(r);
        applyReward(r, req);
        r = rewards.save(r);
        audit.record(actor, "REWARD_UPDATE", "Reward", id, before, audit.snapshot(r));
        return rewardDto(r);
    }

    // ---------- banners ----------
    @Transactional(readOnly = true)
    public List<BannerAdminDto> listBanners() {
        return banners.findAll(Sort.by("sortOrder")).stream().map(AdminMarketingService::bannerDto).toList();
    }

    @Transactional
    public BannerAdminDto createBanner(UUID actor, BannerRequest req) {
        Banner b = new Banner();
        applyBanner(b, req);
        b = banners.save(b);
        audit.record(actor, "BANNER_CREATE", "Banner", b.getId(), null, audit.snapshot(b));
        return bannerDto(b);
    }

    @Transactional
    public BannerAdminDto updateBanner(UUID actor, UUID id, BannerRequest req) {
        Banner b = banners.findById(id).orElseThrow(() -> AppException.notFound("BANNER_NOT_FOUND", "Banner not found"));
        Map<String, Object> before = audit.snapshot(b);
        applyBanner(b, req);
        b = banners.save(b);
        audit.record(actor, "BANNER_UPDATE", "Banner", id, before, audit.snapshot(b));
        return bannerDto(b);
    }

    @Transactional
    public void deleteBanner(UUID actor, UUID id) {
        Banner b = banners.findById(id).orElseThrow(() -> AppException.notFound("BANNER_NOT_FOUND", "Banner not found"));
        Map<String, Object> before = audit.snapshot(b);
        banners.delete(b);
        audit.record(actor, "BANNER_DELETE", "Banner", id, before, null);
    }

    // ---------- loyalty rules ----------
    @Transactional(readOnly = true)
    public LoyaltyRulesDto loyaltyRules() {
        return jdbc.queryForObject("select points_per_unit, bubbles_per_unit, redeem_points_per_unit, "
                + "points_expiry_days from loyalty_rules where active = true order by updated_at desc limit 1",
                (rs, i) -> new LoyaltyRulesDto(rs.getInt("points_per_unit"), rs.getInt("bubbles_per_unit"),
                        rs.getInt("redeem_points_per_unit"), (Integer) rs.getObject("points_expiry_days")));
    }

    @Transactional
    public LoyaltyRulesDto updateLoyaltyRules(UUID actor, LoyaltyRulesRequest req) {
        LoyaltyRulesDto before = loyaltyRules();
        jdbc.update("update loyalty_rules set points_per_unit = ?, bubbles_per_unit = ?, redeem_points_per_unit = ?, "
                + "points_expiry_days = ?, updated_at = now() where id = (select id from loyalty_rules "
                + "where active = true order by updated_at desc limit 1)",
                req.pointsPerUnit(), req.bubblesPerUnit(), req.redeemPointsPerUnit(), req.pointsExpiryDays());
        LoyaltyRulesDto after = loyaltyRules();
        audit.record(actor, "LOYALTY_RULES_UPDATE", "LoyaltyRules", "active", before, after);
        return after;
    }

    // ---------- helpers ----------
    private void applyPromotion(Promotion p, PromotionRequest req) {
        if (!req.endsAt().isAfter(req.startsAt())) {
            throw AppException.badRequest("INVALID_DATES", "The end date must be after the start date");
        }
        if (req.type() == PromotionType.PERCENT_DISCOUNT
                && (req.value().signum() <= 0 || req.value().compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw AppException.badRequest("INVALID_VALUE", "A percentage discount must be between 0 and 100");
        }
        if (req.type() == PromotionType.FIXED_DISCOUNT && req.value().signum() <= 0) {
            throw AppException.badRequest("INVALID_VALUE", "A fixed discount must be greater than 0");
        }
        if (req.type() == PromotionType.BONUS_POINTS
                && (req.value().signum() <= 0 || req.value().stripTrailingZeros().scale() > 0)) {
            throw AppException.badRequest("INVALID_VALUE", "Bonus points must be a whole number greater than 0");
        }
        p.setTitle(req.title().trim());
        p.setDescription(req.description());
        p.setBannerUrl(req.bannerUrl());
        p.setType(req.type());
        p.setValue(req.value());
        p.setMinOrder(req.minOrder());
        p.setMemberOnly(req.memberOnly());
        p.setUsageLimit(req.usageLimit());
        p.setStartsAt(req.startsAt());
        p.setEndsAt(req.endsAt());
        p.setActive(req.active());
    }

    private void replaceTargets(UUID promotionId, PromotionRequest req) {
        Set<UUID> productIds = new LinkedHashSet<>(req.productIds() == null ? List.of() : req.productIds());
        Set<UUID> outletIds = new LinkedHashSet<>(req.outletIds() == null ? List.of() : req.outletIds());
        if (products.findAllById(productIds).size() != productIds.size()) {
            throw AppException.badRequest("PRODUCT_NOT_FOUND", "One or more products do not exist");
        }
        if (outlets.findAllById(outletIds).size() != outletIds.size()) {
            throw AppException.badRequest("OUTLET_NOT_FOUND", "One or more outlets do not exist");
        }
        jdbc.update("delete from promotion_products where promotion_id = ?", promotionId);
        jdbc.update("delete from promotion_outlets where promotion_id = ?", promotionId);
        jdbc.batchUpdate("insert into promotion_products (promotion_id, product_id) values (?, ?)",
                List.copyOf(productIds), 100, (ps, productId) -> {
                    ps.setObject(1, promotionId);
                    ps.setObject(2, productId);
                });
        jdbc.batchUpdate("insert into promotion_outlets (promotion_id, outlet_id) values (?, ?)",
                List.copyOf(outletIds), 100, (ps, outletId) -> {
                    ps.setObject(1, promotionId);
                    ps.setObject(2, outletId);
                });
    }

    private static void applyReward(Reward r, RewardRequest req) {
        r.setName(req.name().trim());
        r.setDescription(req.description());
        r.setCostBubbles(req.costBubbles());
        r.setType(req.type());
        r.setValue(req.value());
        r.setValidityDays(req.validityDays());
        if (req.active() != null) {
            r.setActive(req.active());
        }
    }

    private static void applyBanner(Banner b, BannerRequest req) {
        if (req.startsAt() != null && req.endsAt() != null && !req.endsAt().isAfter(req.startsAt())) {
            throw AppException.badRequest("INVALID_DATES", "The end date must be after the start date");
        }
        b.setTitle(req.title().trim());
        b.setText(req.text());
        b.setImageUrl(req.imageUrl());
        b.setDestination(req.destination());
        b.setSortOrder(req.sortOrder());
        b.setActive(req.active());
        b.setStartsAt(req.startsAt());
        b.setEndsAt(req.endsAt());
    }

    private AdminPromotionDto promotionDto(Promotion p) {
        return new AdminPromotionDto(p.getId(), p.getTitle(), p.getDescription(), p.getBannerUrl(), p.getType(),
                p.getValue(), p.getMinOrder(), p.isMemberOnly(), p.getUsageLimit(), p.getStartsAt(), p.getEndsAt(),
                p.isActive(), promotions.findProductIds(p.getId()), promotions.findOutletIds(p.getId()),
                promotions.countUsages(p.getId()));
    }

    private static AdminRewardDto rewardDto(Reward r) {
        return new AdminRewardDto(r.getId(), r.getName(), r.getDescription(), r.getCostBubbles(), r.getType(),
                r.getValue(), r.getValidityDays(), r.isActive());
    }

    private static BannerAdminDto bannerDto(Banner b) {
        return new BannerAdminDto(b.getId(), b.getTitle(), b.getText(), b.getImageUrl(), b.getDestination(),
                b.getSortOrder(), b.isActive(), b.getStartsAt(), b.getEndsAt());
    }
}
