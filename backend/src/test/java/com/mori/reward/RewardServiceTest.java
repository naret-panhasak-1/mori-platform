package com.mori.reward;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.mori.common.AppException;
import com.mori.loyalty.LoyaltyService;
import com.mori.notification.NotificationService;
import com.mori.order.OrderDtos.QuotedItem;
import com.mori.order.OrderDtos.QuotedOption;
import com.mori.reward.RewardDtos.AppliedReward;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class RewardServiceTest {

    private final RewardRepository rewards = mock(RewardRepository.class);
    private final UserRewardRepository userRewards = mock(UserRewardRepository.class);
    private final RewardService service = new RewardService(rewards, userRewards, mock(LoyaltyService.class),
            mock(NotificationService.class), mock(JdbcTemplate.class));

    private final UUID userId = UUID.randomUUID();
    private Reward reward;
    private UserReward voucher;

    @BeforeEach
    void setUp() {
        reward = new Reward();
        reward.setId(UUID.randomUUID());
        reward.setName("Test reward");
        reward.setType(RewardType.FIXED_DISCOUNT);
        reward.setValue(new BigDecimal("2.00"));

        voucher = new UserReward();
        voucher.setId(UUID.randomUUID());
        voucher.setUserId(userId);
        voucher.setRewardId(reward.getId());
        voucher.setStatus(UserRewardStatus.AVAILABLE);
        voucher.setExpiresAt(Instant.now().plus(Duration.ofDays(10)));

        when(userRewards.findById(voucher.getId())).thenReturn(Optional.of(voucher));
        when(rewards.findById(reward.getId())).thenReturn(Optional.of(reward));
    }

    private static QuotedItem drink(String unitPrice, List<QuotedOption> options) {
        BigDecimal price = new BigDecimal(unitPrice);
        return new QuotedItem(UUID.randomUUID(), "Drink", 1, price, price, options, null);
    }

    private static QuotedOption topping(String name, String delta) {
        return new QuotedOption(UUID.randomUUID(), "Toppings", "TOPPING", name, new BigDecimal(delta));
    }

    private AppliedReward evaluate(String remaining, QuotedItem... items) {
        return service.evaluate(userId, voucher.getId(), List.of(items), new BigDecimal(remaining));
    }

    @Test
    void fixedDiscountIsCappedByWhatIsLeftToPay() {
        assertEquals(new BigDecimal("2.00"), evaluate("10.00", drink("5.00", List.of())).discount());
        assertEquals(new BigDecimal("1.50"), evaluate("1.50", drink("5.00", List.of())).discount());
    }

    @Test
    void freeDrinkTakesTheCheapestUnitPrice() {
        reward.setType(RewardType.FREE_DRINK);
        assertEquals(new BigDecimal("3.00"), evaluate("10.00", drink("5.00", List.of()), drink("3.00", List.of())).discount());
    }

    @Test
    void freeToppingTakesTheMostExpensiveTopping() {
        reward.setType(RewardType.FREE_TOPPING);
        QuotedItem item = drink("5.00", List.of(topping("Pearl", "0.50"), topping("Pudding", "0.75")));
        assertEquals(new BigDecimal("0.75"), evaluate("10.00", item).discount());
    }

    @Test
    void freeToppingNeedsATopping() {
        reward.setType(RewardType.FREE_TOPPING);
        AppException ex = assertThrows(AppException.class, () -> evaluate("10.00", drink("5.00", List.of())));
        assertEquals("REWARD_NOT_APPLICABLE", ex.getCode());
    }

    @Test
    void rejectsSomeoneElsesVoucher() {
        voucher.setUserId(UUID.randomUUID());
        AppException ex = assertThrows(AppException.class, () -> evaluate("10.00", drink("5.00", List.of())));
        assertEquals("REWARD_NOT_FOUND", ex.getCode());
    }

    @Test
    void rejectsUsedVoucher() {
        voucher.setStatus(UserRewardStatus.USED);
        AppException ex = assertThrows(AppException.class, () -> evaluate("10.00", drink("5.00", List.of())));
        assertEquals("REWARD_NOT_USABLE", ex.getCode());
    }

    @Test
    void rejectsExpiredVoucher() {
        voucher.setExpiresAt(Instant.now().minus(Duration.ofMinutes(1)));
        AppException ex = assertThrows(AppException.class, () -> evaluate("10.00", drink("5.00", List.of())));
        assertEquals("REWARD_NOT_USABLE", ex.getCode());
    }
}
