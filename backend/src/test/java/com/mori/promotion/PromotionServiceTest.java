package com.mori.promotion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mori.common.AppException;
import com.mori.order.OrderDtos.QuotedItem;
import com.mori.order.OrderDtos.QuotedOption;
import com.mori.promotion.PromotionDtos.Applied;
import com.mori.promotion.PromotionDtos.PromotionDetailDto;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class PromotionServiceTest {

    private final PromotionRepository repository = mock(PromotionRepository.class);
    private final PromotionService service = new PromotionService(repository, mock(JdbcTemplate.class));

    private final UUID userId = UUID.randomUUID();
    private final UUID outletId = UUID.randomUUID();
    private final UUID productA = UUID.randomUUID();
    private final UUID productB = UUID.randomUUID();
    private Promotion promo;

    @BeforeEach
    void setUp() {
        promo = new Promotion();
        promo.setId(UUID.randomUUID());
        promo.setTitle("Test promo");
        promo.setType(PromotionType.PERCENT_DISCOUNT);
        promo.setValue(new BigDecimal("10"));
        promo.setMinOrder(new BigDecimal("5.00"));
        promo.setActive(true);
        promo.setStartsAt(Instant.now().minus(Duration.ofDays(1)));
        promo.setEndsAt(Instant.now().plus(Duration.ofDays(1)));
        when(repository.findById(promo.getId())).thenReturn(Optional.of(promo));
    }

    private QuotedItem item(UUID product, String lineTotal, int quantity, List<QuotedOption> options) {
        return new QuotedItem(product, "Drink", quantity, new BigDecimal(lineTotal), new BigDecimal(lineTotal),
                options, null);
    }

    private Applied evaluate(String subtotal, QuotedItem... items) {
        return service.evaluate(userId, outletId, new BigDecimal(subtotal), List.of(items), promo.getId());
    }

    @Test
    void percentDiscountIsCalculatedOnEligibleSubtotal() {
        Applied applied = evaluate("7.00", item(productA, "7.00", 1, List.of()));
        assertEquals(new BigDecimal("0.70"), applied.discount());
    }

    @Test
    void fixedDiscountNeverExceedsTheSubtotal() {
        promo.setType(PromotionType.FIXED_DISCOUNT);
        promo.setValue(new BigDecimal("10.00"));
        Applied applied = evaluate("7.00", item(productA, "7.00", 1, List.of()));
        assertEquals(new BigDecimal("7.00"), applied.discount());
    }

    @Test
    void rejectsBelowMinimumOrder() {
        promo.setMinOrder(new BigDecimal("10.00"));
        AppException ex = assertThrows(AppException.class,
                () -> evaluate("7.00", item(productA, "7.00", 1, List.of())));
        assertEquals("PROMOTION_MIN_ORDER", ex.getCode());
    }

    @Test
    void rejectsWhenNoItemMatchesProductRestriction() {
        when(repository.findProductIds(promo.getId())).thenReturn(List.of(productB));
        AppException ex = assertThrows(AppException.class,
                () -> evaluate("7.00", item(productA, "7.00", 1, List.of())));
        assertEquals("PROMOTION_NOT_APPLICABLE", ex.getCode());
    }

    @Test
    void discountOnlyCoversEligibleProducts() {
        when(repository.findProductIds(promo.getId())).thenReturn(List.of(productA));
        Applied applied = evaluate("10.00", item(productA, "5.00", 1, List.of()), item(productB, "5.00", 1, List.of()));
        assertEquals(new BigDecimal("0.50"), applied.discount());
    }

    @Test
    void rejectsMemberOnlyPromotionWithoutActiveCard() {
        promo.setMemberOnly(true);
        AppException ex = assertThrows(AppException.class,
                () -> evaluate("7.00", item(productA, "7.00", 1, List.of())));
        assertEquals("PROMOTION_MEMBER_ONLY", ex.getCode());
    }

    @Test
    void allowsMemberOnlyPromotionWithActiveCard() {
        promo.setMemberOnly(true);
        when(repository.countActiveCards(userId)).thenReturn(1L);
        assertEquals(new BigDecimal("0.70"), evaluate("7.00", item(productA, "7.00", 1, List.of())).discount());
    }

    @Test
    void rejectsOutletOutsideRestriction() {
        when(repository.findOutletIds(promo.getId())).thenReturn(List.of(UUID.randomUUID()));
        AppException ex = assertThrows(AppException.class,
                () -> evaluate("7.00", item(productA, "7.00", 1, List.of())));
        assertEquals("PROMOTION_NOT_AVAILABLE_AT_OUTLET", ex.getCode());
    }

    @Test
    void rejectsExhaustedPromotion() {
        promo.setUsageLimit(5);
        when(repository.countUsages(promo.getId())).thenReturn(5L);
        AppException ex = assertThrows(AppException.class,
                () -> evaluate("7.00", item(productA, "7.00", 1, List.of())));
        assertEquals("PROMOTION_EXHAUSTED", ex.getCode());
    }

    @Test
    void rejectsExpiredPromotion() {
        promo.setEndsAt(Instant.now().minus(Duration.ofHours(1)));
        AppException ex = assertThrows(AppException.class,
                () -> evaluate("7.00", item(productA, "7.00", 1, List.of())));
        assertEquals("PROMOTION_INACTIVE", ex.getCode());
    }

    @Test
    void freeToppingDiscountsTheMostExpensiveToppingPerDrink() {
        promo.setType(PromotionType.FREE_TOPPING);
        promo.setValue(BigDecimal.ZERO);
        promo.setMinOrder(BigDecimal.ZERO);
        List<QuotedOption> options = List.of(
                new QuotedOption(UUID.randomUUID(), "Toppings", "TOPPING", "Pearl", new BigDecimal("0.50")),
                new QuotedOption(UUID.randomUUID(), "Toppings", "TOPPING", "Pudding", new BigDecimal("0.75")));
        Applied applied = evaluate("8.00", item(productA, "8.00", 2, options));
        assertEquals(new BigDecimal("1.50"), applied.discount());
    }

    @Test
    void freeToppingRequiresATopping() {
        promo.setType(PromotionType.FREE_TOPPING);
        promo.setMinOrder(BigDecimal.ZERO);
        AppException ex = assertThrows(AppException.class,
                () -> evaluate("7.00", item(productA, "7.00", 1, List.of())));
        assertEquals("PROMOTION_NOT_APPLICABLE", ex.getCode());
    }

    @Test
    void bonusPointsPromotionHasNoPriceDiscount() {
        promo.setType(PromotionType.BONUS_POINTS);
        promo.setValue(new BigDecimal("50"));
        Applied applied = evaluate("7.00", item(productA, "7.00", 1, List.of()));
        assertEquals(new BigDecimal("0.00"), applied.discount());
        assertEquals(50, applied.bonusPoints());
    }

    @Test
    void detailShowsTheRunningPromotionAndItsRestrictions() {
        promo.setDescription("Weekend deal");
        PromotionDetailDto detail = service.get(promo.getId());
        assertEquals(promo.getId(), detail.id());
        assertEquals("PERCENT_DISCOUNT", detail.type());
        assertEquals("Weekend deal", detail.description());
        assertEquals(promo.getStartsAt(), detail.startsAt());
        assertEquals(List.of(), detail.products());
        assertEquals(List.of(), detail.outlets());
    }

    @Test
    void detailIsNotFoundWhenThePromotionHasEnded() {
        promo.setEndsAt(Instant.now().minus(Duration.ofHours(1)));
        AppException ex = assertThrows(AppException.class, () -> service.get(promo.getId()));
        assertEquals("PROMOTION_NOT_FOUND", ex.getCode());
    }
}
