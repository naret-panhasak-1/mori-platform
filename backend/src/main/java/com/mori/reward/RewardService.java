package com.mori.reward;

import com.mori.common.AppException;
import com.mori.loyalty.BalanceType;
import com.mori.loyalty.LedgerType;
import com.mori.loyalty.LoyaltyService;
import com.mori.notification.NotificationCategory;
import com.mori.notification.NotificationService;
import com.mori.order.OrderDtos.QuotedItem;
import com.mori.reward.RewardDtos.AppliedReward;
import com.mori.reward.RewardDtos.RewardDto;
import com.mori.reward.RewardDtos.UserRewardDto;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RewardService {

    private final RewardRepository rewards;
    private final UserRewardRepository userRewards;
    private final LoyaltyService loyalty;
    private final NotificationService notifications;
    private final JdbcTemplate jdbc;

    public RewardService(RewardRepository rewards, UserRewardRepository userRewards, LoyaltyService loyalty,
                         NotificationService notifications, JdbcTemplate jdbc) {
        this.rewards = rewards;
        this.userRewards = userRewards;
        this.loyalty = loyalty;
        this.notifications = notifications;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<RewardDto> catalog() {
        return rewards.findByActiveTrueOrderByCostBubblesAsc().stream().map(RewardDto::from).toList();
    }

    /** Spends Reward Bubbles and issues a voucher. Both happen in one transaction. */
    @Transactional
    public UserRewardDto redeem(UUID userId, UUID rewardId) {
        Reward reward = rewards.findById(rewardId).filter(Reward::isActive)
                .orElseThrow(() -> AppException.notFound("REWARD_NOT_FOUND", "Reward not found"));
        UserReward voucher = new UserReward();
        voucher.setUserId(userId);
        voucher.setRewardId(reward.getId());
        voucher.setExpiresAt(Instant.now().plus(Duration.ofDays(reward.getValidityDays())));
        voucher = userRewards.save(voucher);
        loyalty.append(userId, BalanceType.BUBBLES, LedgerType.REDEMPTION, -reward.getCostBubbles(), "REWARD",
                voucher.getId(), "Redeemed " + reward.getName(), null, null);
        notifications.create(userId, NotificationCategory.LOYALTY, "Reward redeemed",
                "You redeemed \"" + reward.getName() + "\". Use it on your next order.", "mori://rewards");
        return toDto(voucher, reward);
    }

    @Transactional(readOnly = true)
    public List<UserRewardDto> mine(UUID userId) {
        List<UserReward> vouchers = userRewards.findByUserIdOrderByRedeemedAtDesc(userId, PageRequest.of(0, 100));
        Map<UUID, Reward> byId = rewards.findAllById(vouchers.stream().map(UserReward::getRewardId).toList())
                .stream().collect(Collectors.toMap(Reward::getId, Function.identity()));
        return vouchers.stream().map(v -> toDto(v, byId.get(v.getRewardId()))).toList();
    }

    /** Validates ownership and state, then computes the discount against what is left to pay. */
    @Transactional(readOnly = true)
    public AppliedReward evaluate(UUID userId, UUID userRewardId, List<QuotedItem> items, BigDecimal remaining) {
        UserReward voucher = userRewards.findById(userRewardId)
                .filter(v -> v.getUserId().equals(userId))
                .orElseThrow(() -> AppException.notFound("REWARD_NOT_FOUND", "Reward not found"));
        requireUsable(voucher);
        Reward reward = rewards.findById(voucher.getRewardId()).orElseThrow();
        BigDecimal discount = switch (reward.getType()) {
            case FIXED_DISCOUNT -> reward.getValue();
            case FREE_TOPPING -> items.stream().flatMap(i -> i.options().stream())
                    .filter(o -> "TOPPING".equals(o.groupType()))
                    .map(o -> o.priceDelta()).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
            case FREE_DRINK -> items.stream().map(QuotedItem::unitPrice).min(BigDecimal::compareTo)
                    .orElse(BigDecimal.ZERO);
        };
        discount = discount.min(remaining).setScale(2, RoundingMode.HALF_UP);
        if (discount.signum() <= 0) {
            throw AppException.badRequest("REWARD_NOT_APPLICABLE",
                    reward.getType() == RewardType.FREE_TOPPING ? "Add a topping to use this reward"
                            : "This reward cannot be applied to your order");
        }
        return new AppliedReward(voucher.getId(), reward.getName(), discount);
    }

    /** Locks the voucher and marks it used by the order. */
    @Transactional
    public void reserve(UUID userRewardId, UUID userId, UUID orderId) {
        UserReward voucher = userRewards.findByIdForUpdate(userRewardId)
                .filter(v -> v.getUserId().equals(userId))
                .orElseThrow(() -> AppException.notFound("REWARD_NOT_FOUND", "Reward not found"));
        requireUsable(voucher);
        voucher.setStatus(UserRewardStatus.USED);
        voucher.setUsedOrderId(orderId);
        voucher.setUsedAt(Instant.now());
        userRewards.save(voucher);
    }

    /** Gives the voucher back when the order that used it is cancelled. */
    @Transactional
    public void release(UUID orderId) {
        jdbc.update("update user_rewards set status = 'AVAILABLE', used_order_id = null, used_at = null "
                + "where used_order_id = ? and status = 'USED'", orderId);
    }

    private static void requireUsable(UserReward voucher) {
        if (voucher.getStatus() != UserRewardStatus.AVAILABLE || !voucher.getExpiresAt().isAfter(Instant.now())) {
            throw AppException.conflict("REWARD_NOT_USABLE", "This reward has already been used or has expired");
        }
    }

    private static UserRewardDto toDto(UserReward v, Reward r) {
        UserRewardStatus effective = v.getStatus() == UserRewardStatus.AVAILABLE
                && !v.getExpiresAt().isAfter(Instant.now()) ? UserRewardStatus.EXPIRED : v.getStatus();
        return new UserRewardDto(v.getId(), v.getRewardId(), r == null ? null : r.getName(),
                r == null ? null : r.getDescription(), r == null ? null : r.getType().name(),
                r == null ? null : r.getValue(), effective.name(), v.getExpiresAt(), v.getRedeemedAt());
    }
}
