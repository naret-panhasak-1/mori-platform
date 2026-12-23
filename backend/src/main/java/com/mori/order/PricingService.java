package com.mori.order;

import com.mori.catalog.OptionGroup;
import com.mori.catalog.Product;
import com.mori.catalog.ProductOption;
import com.mori.catalog.ProductOptionRepository;
import com.mori.catalog.ProductRepository;
import com.mori.common.AppException;
import com.mori.order.OrderDtos.OrderItemRequest;
import com.mori.order.OrderDtos.Quote;
import com.mori.order.OrderDtos.QuotedItem;
import com.mori.order.OrderDtos.QuotedOption;
import com.mori.coupon.CouponDtos.AppliedCoupon;
import com.mori.coupon.CouponService;
import com.mori.loyalty.LoyaltyService;
import com.mori.outlet.Outlet;
import com.mori.outlet.OutletRepository;
import com.mori.outlet.OutletStatus;
import com.mori.promotion.PromotionDtos.Applied;
import com.mori.promotion.PromotionService;
import com.mori.reward.RewardDtos.AppliedReward;
import com.mori.reward.RewardService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The single source of truth for prices. Clients never send prices. */
@Service
public class PricingService {

    static final String CURRENCY = "USD";

    private final OutletRepository outlets;
    private final ProductRepository products;
    private final ProductOptionRepository options;
    private final PromotionService promotions;
    private final RewardService rewards;
    private final CouponService coupons;
    private final LoyaltyService loyalty;

    public PricingService(OutletRepository outlets, ProductRepository products, ProductOptionRepository options,
                          PromotionService promotions, RewardService rewards, CouponService coupons,
                          LoyaltyService loyalty) {
        this.outlets = outlets;
        this.products = products;
        this.options = options;
        this.promotions = promotions;
        this.rewards = rewards;
        this.coupons = coupons;
        this.loyalty = loyalty;
    }

    @Transactional(readOnly = true)
    public Quote quote(UUID userId, UUID outletId, OrderType type, List<OrderItemRequest> items, UUID promotionId,
                       UUID userRewardId, UUID userCouponId, int pointsToRedeem) {
        return price(requireOrderableOutlet(outletId, type), type, items, userId, promotionId, userRewardId,
                userCouponId, pointsToRedeem);
    }

    public Outlet requireOrderableOutlet(UUID outletId, OrderType type) {
        Outlet outlet = outlets.findById(outletId)
                .orElseThrow(() -> AppException.notFound("OUTLET_NOT_FOUND", "Outlet not found"));
        if (outlet.getStatus() != OutletStatus.ACTIVE) {
            throw AppException.badRequest("OUTLET_UNAVAILABLE", "This outlet is not accepting orders right now");
        }
        if (type == OrderType.PICKUP && !outlet.isPickupEnabled()) {
            throw AppException.badRequest("PICKUP_UNAVAILABLE", "Pickup is not available at this outlet");
        }
        if (type == OrderType.SELF_ORDER && !outlet.isSelfOrderEnabled()) {
            throw AppException.badRequest("SELF_ORDER_UNAVAILABLE", "Self order is not available at this outlet");
        }
        return outlet;
    }

    /** Prices the items without any promotion. */
    @Transactional(readOnly = true)
    public Quote price(Outlet outlet, OrderType type, List<OrderItemRequest> items) {
        return price(outlet, type, items, null, null, null, null, 0);
    }

    /** Prices the items for the outlet. Must run inside a transaction (product option groups are lazy). */
    @Transactional(readOnly = true)
    public Quote price(Outlet outlet, OrderType type, List<OrderItemRequest> items, UUID userId, UUID promotionId,
                       UUID userRewardId, UUID userCouponId, int pointsToRedeem) {
        Set<UUID> productIds = items.stream().map(OrderItemRequest::productId).collect(Collectors.toSet());
        Map<UUID, Product> productMap = products.findAllById(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Set<UUID> unavailable = new HashSet<>(products.findUnavailableProductIds(outlet.getId()));
        Set<UUID> optionIds = items.stream()
                .flatMap(i -> safe(i.optionIds()).stream())
                .collect(Collectors.toSet());
        Map<UUID, ProductOption> optionMap = options.findAllById(optionIds).stream()
                .collect(Collectors.toMap(ProductOption::getId, Function.identity()));

        List<QuotedItem> quoted = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (OrderItemRequest item : items) {
            QuotedItem line = priceLine(item, productMap.get(item.productId()), unavailable, optionMap);
            quoted.add(line);
            subtotal = subtotal.add(line.lineTotal());
        }
        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        BigDecimal promotionDiscount = zero;
        UUID appliedPromotionId = null;
        String promotionTitle = null;
        int bonusPoints = 0;
        if (promotionId != null) {
            Applied applied = promotions.evaluate(userId, outlet.getId(), subtotal, quoted, promotionId);
            promotionDiscount = applied.discount();
            appliedPromotionId = applied.promotionId();
            promotionTitle = applied.title();
            bonusPoints = applied.bonusPoints();
        }
        BigDecimal rewardDiscount = zero;
        UUID appliedRewardId = null;
        String rewardTitle = null;
        if (userRewardId != null) {
            AppliedReward reward = rewards.evaluate(userId, userRewardId, quoted, subtotal.subtract(promotionDiscount));
            rewardDiscount = reward.discount();
            appliedRewardId = reward.userRewardId();
            rewardTitle = reward.title();
        }
        BigDecimal couponDiscount = zero;
        UUID appliedCouponId = null;
        String couponTitle = null;
        if (userCouponId != null) {
            AppliedCoupon coupon = coupons.evaluate(userId, outlet.getId(), subtotal, quoted, userCouponId,
                    subtotal.subtract(promotionDiscount).subtract(rewardDiscount));
            couponDiscount = coupon.discount();
            appliedCouponId = coupon.userCouponId();
            couponTitle = coupon.title();
        }
        BigDecimal discount = promotionDiscount.add(rewardDiscount).add(couponDiscount);
        BigDecimal remaining = subtotal.subtract(discount);
        int redeemedPoints = Math.max(pointsToRedeem, 0);
        BigDecimal pointsDiscount = redeemedPoints > 0 ? loyalty.pointsDiscount(userId, redeemedPoints, remaining) : zero;
        BigDecimal total = remaining.subtract(pointsDiscount).max(zero);
        return new Quote(outlet.getId(), type, quoted, subtotal, discount, pointsDiscount, total, CURRENCY,
                appliedPromotionId, promotionTitle, bonusPoints, appliedRewardId, rewardTitle, redeemedPoints,
                appliedCouponId, couponTitle);
    }

    private QuotedItem priceLine(OrderItemRequest item, Product product, Set<UUID> unavailable,
                                 Map<UUID, ProductOption> optionMap) {
        if (product == null || !product.isActive() || unavailable.contains(product.getId())) {
            throw AppException.badRequest("PRODUCT_UNAVAILABLE", "An item in your cart is no longer available");
        }
        List<UUID> requested = safe(item.optionIds());
        Set<UUID> unique = new LinkedHashSet<>(requested);
        if (unique.size() != requested.size()) {
            throw AppException.badRequest("DUPLICATE_OPTION", "An option was selected more than once");
        }
        Map<UUID, OptionGroup> groups = product.getOptionGroups().stream()
                .collect(Collectors.toMap(OptionGroup::getId, Function.identity()));
        Map<UUID, Integer> selectedPerGroup = new HashMap<>();
        List<QuotedOption> chosen = new ArrayList<>();
        BigDecimal delta = BigDecimal.ZERO;
        for (UUID optionId : unique) {
            ProductOption option = optionMap.get(optionId);
            if (option == null || !option.isActive()) {
                throw AppException.badRequest("OPTION_UNAVAILABLE", "A selected option is no longer available");
            }
            OptionGroup group = groups.get(option.getGroupId());
            if (group == null) {
                throw AppException.badRequest("OPTION_NOT_ALLOWED",
                        "Option '" + option.getName() + "' cannot be used with " + product.getName());
            }
            selectedPerGroup.merge(group.getId(), 1, Integer::sum);
            chosen.add(new QuotedOption(option.getId(), group.getName(), group.getType().name(), option.getName(),
                    option.getPriceDelta()));
            delta = delta.add(option.getPriceDelta());
        }
        for (OptionGroup group : groups.values()) {
            int count = selectedPerGroup.getOrDefault(group.getId(), 0);
            if (count < group.getMinSelect() || count > group.getMaxSelect()) {
                throw AppException.badRequest("OPTION_SELECTION_INVALID", "Choose between " + group.getMinSelect()
                        + " and " + group.getMaxSelect() + " option(s) for " + group.getName());
            }
        }
        BigDecimal unitPrice = product.getBasePrice().add(delta).setScale(2, RoundingMode.HALF_UP);
        BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(item.quantity()));
        return new QuotedItem(product.getId(), product.getName(), item.quantity(), unitPrice, lineTotal,
                chosen, item.note());
    }

    private static List<UUID> safe(List<UUID> ids) {
        return ids == null ? List.of() : ids;
    }
}
