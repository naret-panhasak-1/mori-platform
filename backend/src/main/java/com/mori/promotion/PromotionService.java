package com.mori.promotion;

import com.mori.common.AppException;
import com.mori.order.OrderDtos.QuotedItem;
import com.mori.order.OrderDtos.QuotedOption;
import com.mori.promotion.PromotionDtos.Applied;
import com.mori.promotion.PromotionDtos.NamedRef;
import com.mori.promotion.PromotionDtos.PromotionDetailDto;
import com.mori.promotion.PromotionDtos.PromotionDto;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PromotionService {

    private final PromotionRepository promotions;
    private final JdbcTemplate jdbc;

    public PromotionService(PromotionRepository promotions, JdbcTemplate jdbc) {
        this.promotions = promotions;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<PromotionDto> list(UUID outletId) {
        return promotions.findActiveAt(Instant.now()).stream()
                .filter(p -> outletId == null || availableAt(p.getId(), outletId))
                .map(PromotionDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PromotionDetailDto get(UUID id) {
        Promotion promotion = promotions.findById(id)
                .filter(p -> isRunning(p, Instant.now()))
                .orElseThrow(() -> AppException.notFound("PROMOTION_NOT_FOUND", "Promotion not found"));
        return PromotionDetailDto.from(promotion, restrictedProducts(id), restrictedOutlets(id));
    }

    /** Active products the promotion is limited to; empty means it applies to every product. */
    private List<NamedRef> restrictedProducts(UUID promotionId) {
        return jdbc.query(
                "select p.id, p.name from promotion_products pp join products p on p.id = pp.product_id "
                        + "where pp.promotion_id = ? and p.active = true order by p.name",
                (rs, rowNum) -> new NamedRef(rs.getObject("id", UUID.class), rs.getString("name")),
                promotionId);
    }

    /** Active outlets the promotion is limited to; empty means it applies at every outlet. */
    private List<NamedRef> restrictedOutlets(UUID promotionId) {
        return jdbc.query(
                "select o.id, o.name from promotion_outlets po join outlets o on o.id = po.outlet_id "
                        + "where po.promotion_id = ? and o.status = 'ACTIVE' order by o.name",
                (rs, rowNum) -> new NamedRef(rs.getObject("id", UUID.class), rs.getString("name")),
                promotionId);
    }

    /** Validates eligibility and computes the discount for a priced cart. Throws if not applicable. */
    @Transactional(readOnly = true)
    public Applied evaluate(UUID userId, UUID outletId, BigDecimal subtotal, List<QuotedItem> items,
                            UUID promotionId) {
        Promotion promotion = promotions.findById(promotionId)
                .orElseThrow(() -> AppException.notFound("PROMOTION_NOT_FOUND", "Promotion not found"));
        if (!isRunning(promotion, Instant.now())) {
            throw AppException.badRequest("PROMOTION_INACTIVE", "This promotion is not currently active");
        }
        if (!availableAt(promotionId, outletId)) {
            throw AppException.badRequest("PROMOTION_NOT_AVAILABLE_AT_OUTLET",
                    "This promotion is not available at the selected outlet");
        }
        if (subtotal.compareTo(promotion.getMinOrder()) < 0) {
            throw AppException.badRequest("PROMOTION_MIN_ORDER",
                    "Spend at least " + promotion.getMinOrder().setScale(2, RoundingMode.HALF_UP)
                            + " to use this promotion");
        }
        if (promotion.isMemberOnly() && (userId == null || promotions.countActiveCards(userId) == 0)) {
            throw AppException.badRequest("PROMOTION_MEMBER_ONLY",
                    "This promotion is for MORI members with a linked card");
        }
        if (promotion.getUsageLimit() != null && promotions.countUsages(promotionId) >= promotion.getUsageLimit()) {
            throw AppException.badRequest("PROMOTION_EXHAUSTED", "This promotion has reached its usage limit");
        }

        Set<UUID> restrictedProducts = Set.copyOf(promotions.findProductIds(promotionId));
        List<QuotedItem> eligible = items.stream()
                .filter(i -> restrictedProducts.isEmpty() || restrictedProducts.contains(i.productId()))
                .toList();
        BigDecimal eligibleSubtotal = eligible.stream().map(QuotedItem::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (eligible.isEmpty()) {
            throw AppException.badRequest("PROMOTION_NOT_APPLICABLE",
                    "None of the items in your cart qualify for this promotion");
        }

        BigDecimal discount = switch (promotion.getType()) {
            case PERCENT_DISCOUNT -> eligibleSubtotal.multiply(promotion.getValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            case FIXED_DISCOUNT -> promotion.getValue();
            case FREE_TOPPING -> freeToppingValue(eligible);
            case BONUS_POINTS -> BigDecimal.ZERO;
        };
        if (promotion.getType() == PromotionType.FREE_TOPPING && discount.signum() == 0) {
            throw AppException.badRequest("PROMOTION_NOT_APPLICABLE",
                    "Add a topping to a drink to use this promotion");
        }
        discount = discount.min(eligibleSubtotal).min(subtotal).setScale(2, RoundingMode.HALF_UP);
        int bonusPoints = promotion.getType() == PromotionType.BONUS_POINTS ? promotion.getValue().intValue() : 0;
        return new Applied(promotionId, promotion.getTitle(), discount, bonusPoints);
    }

    /** Locks the promotion, re-checks the usage limit and records the usage for the order. */
    @Transactional
    public void reserve(UUID promotionId, UUID userId, UUID orderId) {
        Promotion promotion = promotions.findByIdForUpdate(promotionId)
                .orElseThrow(() -> AppException.notFound("PROMOTION_NOT_FOUND", "Promotion not found"));
        if (promotion.getUsageLimit() != null && promotions.countUsages(promotionId) >= promotion.getUsageLimit()) {
            throw AppException.badRequest("PROMOTION_EXHAUSTED", "This promotion has reached its usage limit");
        }
        jdbc.update("insert into promotion_usages (promotion_id, user_id, order_id) values (?, ?, ?)",
                promotionId, userId, orderId);
    }

    /** Frees the usage when an order is cancelled before it was paid. */
    @Transactional
    public void release(UUID orderId) {
        jdbc.update("delete from promotion_usages where order_id = ?", orderId);
    }

    private boolean availableAt(UUID promotionId, UUID outletId) {
        List<UUID> outlets = promotions.findOutletIds(promotionId);
        return outlets.isEmpty() || outlets.contains(outletId);
    }

    private static boolean isRunning(Promotion p, Instant now) {
        return p.isActive() && !now.isBefore(p.getStartsAt()) && !now.isAfter(p.getEndsAt());
    }

    /** One free topping per eligible drink: the most expensive topping on each line, times quantity. */
    private static BigDecimal freeToppingValue(List<QuotedItem> eligible) {
        BigDecimal total = BigDecimal.ZERO;
        for (QuotedItem item : eligible) {
            BigDecimal best = item.options().stream()
                    .filter(o -> "TOPPING".equals(o.groupType()))
                    .map(QuotedOption::priceDelta)
                    .max(BigDecimal::compareTo)
                    .orElse(BigDecimal.ZERO);
            total = total.add(best.multiply(BigDecimal.valueOf(item.quantity())));
        }
        return total;
    }
}
