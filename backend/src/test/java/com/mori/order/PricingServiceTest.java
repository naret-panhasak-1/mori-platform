package com.mori.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mori.catalog.OptionGroup;
import com.mori.catalog.OptionGroupType;
import com.mori.catalog.Product;
import com.mori.catalog.ProductOption;
import com.mori.catalog.ProductOptionRepository;
import com.mori.catalog.ProductRepository;
import com.mori.common.AppException;
import com.mori.coupon.CouponService;
import com.mori.order.OrderDtos.OrderItemRequest;
import com.mori.order.OrderDtos.Quote;
import com.mori.loyalty.LoyaltyService;
import com.mori.outlet.Outlet;
import com.mori.outlet.OutletRepository;
import com.mori.promotion.PromotionService;
import com.mori.reward.RewardDtos.AppliedReward;
import com.mori.reward.RewardService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PricingServiceTest {

    private final OutletRepository outlets = mock(OutletRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final ProductOptionRepository options = mock(ProductOptionRepository.class);
    private final RewardService rewards = mock(RewardService.class);
    private final LoyaltyService loyalty = mock(LoyaltyService.class);

    private PricingService service;
    private Outlet outlet;
    private Product product;
    private ProductOption regular;
    private ProductOption large;

    @BeforeEach
    void setUp() {
        service = new PricingService(outlets, products, options, mock(PromotionService.class), rewards,
                mock(CouponService.class), loyalty);
        outlet = new Outlet();
        outlet.setId(UUID.randomUUID());

        OptionGroup size = new OptionGroup();
        size.setId(UUID.randomUUID());
        size.setName("Size");
        size.setType(OptionGroupType.SIZE);
        size.setMinSelect(1);
        size.setMaxSelect(1);
        regular = option(size, "Regular", "0.00");
        large = option(size, "Large", "0.75");

        product = new Product();
        product.setId(UUID.randomUUID());
        product.setName("Milk Tea");
        product.setBasePrice(new BigDecimal("3.50"));
        product.getOptionGroups().add(size);

        when(products.findAllById(any())).thenReturn(List.of(product));
        when(products.findUnavailableProductIds(outlet.getId())).thenReturn(List.of());
        when(options.findAllById(any())).thenReturn(List.of(regular, large));
    }

    @Test
    void pricesOptionsAndQuantityOnTheServer() {
        Quote quote = service.price(outlet, OrderType.PICKUP,
                List.of(new OrderItemRequest(product.getId(), 2, List.of(large.getId()), null)));

        assertEquals(new BigDecimal("4.25"), quote.items().get(0).unitPrice());
        assertEquals(new BigDecimal("8.50"), quote.items().get(0).lineTotal());
        assertEquals(new BigDecimal("8.50"), quote.subtotal());
        assertEquals(new BigDecimal("8.50"), quote.total());
    }

    @Test
    void rejectsMissingRequiredOption() {
        AppException ex = assertThrows(AppException.class, () -> service.price(outlet, OrderType.PICKUP,
                List.of(new OrderItemRequest(product.getId(), 1, List.of(), null))));
        assertEquals("OPTION_SELECTION_INVALID", ex.getCode());
    }

    @Test
    void rejectsTwoOptionsInASingleChoiceGroup() {
        AppException ex = assertThrows(AppException.class, () -> service.price(outlet, OrderType.PICKUP,
                List.of(new OrderItemRequest(product.getId(), 1, List.of(regular.getId(), large.getId()), null))));
        assertEquals("OPTION_SELECTION_INVALID", ex.getCode());
    }

    @Test
    void rejectsOptionFromAnotherProduct() {
        OptionGroup foreignGroup = new OptionGroup();
        foreignGroup.setId(UUID.randomUUID());
        foreignGroup.setName("Other");
        ProductOption foreign = option(foreignGroup, "Foreign", "1.00");
        when(options.findAllById(any())).thenReturn(List.of(regular, foreign));

        AppException ex = assertThrows(AppException.class, () -> service.price(outlet, OrderType.PICKUP,
                List.of(new OrderItemRequest(product.getId(), 1, List.of(regular.getId(), foreign.getId()), null))));
        assertEquals("OPTION_NOT_ALLOWED", ex.getCode());
    }

    @Test
    void rejectsProductUnavailableAtOutlet() {
        when(products.findUnavailableProductIds(outlet.getId())).thenReturn(List.of(product.getId()));

        AppException ex = assertThrows(AppException.class, () -> service.price(outlet, OrderType.PICKUP,
                List.of(new OrderItemRequest(product.getId(), 1, List.of(regular.getId()), null))));
        assertEquals("PRODUCT_UNAVAILABLE", ex.getCode());
    }

    @Test
    void appliesRewardThenPointsAndTotalsCorrectly() {
        UUID userId = UUID.randomUUID();
        UUID rewardId = UUID.randomUUID();
        when(rewards.evaluate(eq(userId), eq(rewardId), any(), any()))
                .thenReturn(new AppliedReward(rewardId, "Free topping", new BigDecimal("0.50")));
        when(loyalty.pointsDiscount(eq(userId), eq(100), any())).thenReturn(new BigDecimal("1.00"));

        Quote quote = service.price(outlet, OrderType.PICKUP,
                List.of(new OrderItemRequest(product.getId(), 2, List.of(large.getId()), null)),
                userId, null, rewardId, null, 100);

        assertEquals(new BigDecimal("8.50"), quote.subtotal());
        assertEquals(new BigDecimal("0.50"), quote.discountTotal());
        assertEquals(new BigDecimal("1.00"), quote.pointsDiscount());
        assertEquals(new BigDecimal("7.00"), quote.total());
        assertEquals(100, quote.pointsRedeemed());
        assertEquals(rewardId, quote.userRewardId());
    }

    private static ProductOption option(OptionGroup group, String name, String delta) {
        ProductOption o = new ProductOption();
        o.setId(UUID.randomUUID());
        o.setGroupId(group.getId());
        o.setName(name);
        o.setPriceDelta(new BigDecimal(delta));
        return o;
    }
}
