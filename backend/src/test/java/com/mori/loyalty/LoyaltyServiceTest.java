package com.mori.loyalty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

import com.mori.common.AppException;
import com.mori.membership.TierService;
import com.mori.notification.NotificationService;
import com.mori.order.OrderRepository;
import com.mori.promotion.PromotionRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class LoyaltyServiceTest {

    private final UUID userId = UUID.randomUUID();
    private LoyaltyService service;

    @BeforeEach
    void setUp() {
        service = spy(new LoyaltyService(mock(LoyaltyRepository.class), mock(OrderRepository.class),
                mock(PromotionRepository.class), mock(NotificationService.class), mock(TierService.class),
                mock(JdbcTemplate.class)));
        doReturn(100).when(service).redeemRate();
        doReturn(500).when(service).balance(userId, BalanceType.POINTS);
    }

    @Test
    void convertsPointsToMoneyAtTheConfiguredRate() {
        assertEquals(new BigDecimal("2.00"), service.pointsDiscount(userId, 200, new BigDecimal("8.50")));
    }

    @Test
    void zeroPointsMeansNoDiscount() {
        assertEquals(new BigDecimal("0.00"), service.pointsDiscount(userId, 0, new BigDecimal("8.50")));
    }

    @Test
    void pointsMustBeWholeMultiplesOfTheRate() {
        AppException ex = assertThrows(AppException.class,
                () -> service.pointsDiscount(userId, 150, new BigDecimal("8.50")));
        assertEquals("POINTS_INVALID_AMOUNT", ex.getCode());
    }

    @Test
    void cannotSpendMoreThanTheBalance() {
        AppException ex = assertThrows(AppException.class,
                () -> service.pointsDiscount(userId, 600, new BigDecimal("20.00")));
        assertEquals("INSUFFICIENT_POINTS", ex.getCode());
    }

    @Test
    void cannotRedeemMoreThanRemainsToPay() {
        AppException ex = assertThrows(AppException.class,
                () -> service.pointsDiscount(userId, 500, new BigDecimal("3.00")));
        assertEquals("POINTS_EXCEED_TOTAL", ex.getCode());
    }
}
