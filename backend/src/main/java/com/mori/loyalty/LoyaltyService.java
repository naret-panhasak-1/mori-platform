package com.mori.loyalty;

import com.mori.common.AppException;
import com.mori.loyalty.LoyaltyDtos.LedgerEntryDto;
import com.mori.loyalty.LoyaltyDtos.LoyaltySummary;
import com.mori.membership.TierResolver;
import com.mori.membership.TierService;
import com.mori.notification.NotificationCategory;
import com.mori.notification.NotificationService;
import com.mori.order.Order;
import com.mori.order.OrderRepository;
import com.mori.promotion.PromotionRepository;
import com.mori.promotion.PromotionType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Points and Reward Bubbles. Every change is an appended ledger row carrying the resulting balance.
 * The user row is locked while appending so balances cannot race.
 */
@Service
public class LoyaltyService {

    static final String ORDER_REF = "ORDER";
    static final String ORDER_REDEMPTION_REF = "ORDER_REDEMPTION";

    private final LoyaltyRepository ledger;
    private final OrderRepository orders;
    private final PromotionRepository promotions;
    private final NotificationService notifications;
    private final TierService tiers;
    private final JdbcTemplate jdbc;

    public LoyaltyService(LoyaltyRepository ledger, OrderRepository orders, PromotionRepository promotions,
                          NotificationService notifications, TierService tiers, JdbcTemplate jdbc) {
        this.ledger = ledger;
        this.orders = orders;
        this.promotions = promotions;
        this.notifications = notifications;
        this.tiers = tiers;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public LoyaltySummary summary(UUID userId) {
        return new LoyaltySummary(balance(userId, BalanceType.POINTS), balance(userId, BalanceType.BUBBLES),
                redeemRate());
    }

    @Transactional(readOnly = true)
    public List<LedgerEntryDto> history(UUID userId, BalanceType type, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ledger.findByUserIdAndBalanceTypeOrderBySeqDesc(userId, type,
                PageRequest.of(Math.max(page, 0), safeSize)).stream().map(LedgerEntryDto::from).toList();
    }

    /** How many points equal one currency unit when redeeming points against an order. */
    public int redeemRate() {
        List<Integer> rates = jdbc.query("select redeem_points_per_unit from loyalty_rules where active = true "
                + "order by updated_at desc limit 1", (rs, i) -> rs.getInt(1));
        return rates.isEmpty() ? 100 : rates.get(0);
    }

    /** Validates a points redemption for a quote and returns its money value. Does not change any balance. */
    @Transactional(readOnly = true)
    public BigDecimal pointsDiscount(UUID userId, int points, BigDecimal remaining) {
        if (points <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        int rate = redeemRate();
        if (points % rate != 0) {
            throw AppException.badRequest("POINTS_INVALID_AMOUNT", "Points must be redeemed in multiples of " + rate);
        }
        if (points > balance(userId, BalanceType.POINTS)) {
            throw AppException.badRequest("INSUFFICIENT_POINTS", "You do not have enough points");
        }
        BigDecimal value = BigDecimal.valueOf(points).divide(BigDecimal.valueOf(rate), 2, RoundingMode.HALF_UP);
        if (value.compareTo(remaining) > 0) {
            long max = remaining.setScale(0, RoundingMode.DOWN).longValue() * rate;
            throw AppException.badRequest("POINTS_EXCEED_TOTAL",
                    "You can redeem at most " + max + " points on this order");
        }
        return value;
    }

    /** Spends points on an order (called inside the order-creation transaction). */
    @Transactional
    public void redeemPointsForOrder(UUID userId, UUID orderId, int points, String orderNumber) {
        append(userId, BalanceType.POINTS, LedgerType.REDEMPTION, -points, ORDER_REDEMPTION_REF, orderId,
                "Points used on order " + orderNumber, null, null);
    }

    /** Gives redeemed points back when an order is cancelled or refunded. Idempotent. */
    @Transactional
    public void returnRedeemedPoints(UUID orderId) {
        Order order = orders.findById(orderId).orElse(null);
        if (order == null || order.getPointsRedeemed() <= 0
                || ledger.existsByRefTypeAndRefIdAndType(ORDER_REDEMPTION_REF, orderId, LedgerType.REVERSAL)) {
            return;
        }
        append(order.getUserId(), BalanceType.POINTS, LedgerType.REVERSAL, order.getPointsRedeemed(),
                ORDER_REDEMPTION_REF, orderId, "Points returned for order " + order.getOrderNumber(), null, null);
    }

    /** Current balance for one balance type (public entry point for back-office use). */
    @Transactional(readOnly = true)
    public int summaryFor(UUID userId, BalanceType type) {
        return balance(userId, type);
    }

    int balance(UUID userId, BalanceType type) {
        return ledger.findFirstByUserIdAndBalanceTypeOrderBySeqDesc(userId, type)
                .map(LoyaltyEntry::getBalanceAfter).orElse(0);
    }

    /** Appends one ledger row. Positive amounts credit, negative amounts debit; the balance never goes below 0. */
    @Transactional
    public LoyaltyEntry append(UUID userId, BalanceType balanceType, LedgerType type, int signedAmount,
                               String refType, UUID refId, String note, Instant expiresAt, UUID createdBy) {
        jdbc.queryForObject("select id from users where id = ? for update", UUID.class, userId);
        int next = balance(userId, balanceType) + signedAmount;
        if (next < 0) {
            throw AppException.conflict("INSUFFICIENT_BALANCE", "Not enough " + balanceType.name().toLowerCase());
        }
        LoyaltyEntry entry = new LoyaltyEntry();
        entry.setUserId(userId);
        entry.setBalanceType(balanceType);
        entry.setType(type);
        entry.setAmount(signedAmount);
        entry.setBalanceAfter(next);
        entry.setRefType(refType);
        entry.setRefId(refId);
        entry.setNote(note);
        entry.setExpiresAt(expiresAt);
        entry.setCreatedBy(createdBy);
        return ledger.save(entry);
    }

    /** Credits points/bubbles (and any bonus-points promotion) for a paid order. Safe to call more than once. */
    @Transactional
    public void earnForPaidOrder(UUID orderId) {
        Order order = orders.findById(orderId).orElse(null);
        if (order == null || order.getPaidAt() == null
                || ledger.existsByRefTypeAndRefIdAndType(ORDER_REF, orderId, LedgerType.PURCHASE)
                || ledger.existsByRefTypeAndRefIdAndType(ORDER_REF, orderId, LedgerType.PROMOTION)) {
            return;
        }
        Map<String, Object> rule = jdbc.queryForMap("select points_per_unit, bubbles_per_unit, points_expiry_days "
                + "from loyalty_rules where active = true order by updated_at desc limit 1");
        int basePoints = earned(order.getTotal(), ((Number) rule.get("points_per_unit")).intValue());
        int bubbles = earned(order.getTotal(), ((Number) rule.get("bubbles_per_unit")).intValue());
        // The customer's membership tier adds a percentage on top of the points this purchase earned.
        int tierPercent = basePoints > 0 ? tiers.bonusPercentFor(order.getUserId(), orderId) : 0;
        int tierBonus = TierResolver.bonusPoints(basePoints, tierPercent);
        int points = basePoints + tierBonus;
        Object expiryDays = rule.get("points_expiry_days");
        Instant expiresAt = expiryDays == null ? null
                : Instant.now().plus(Duration.ofDays(((Number) expiryDays).longValue()));
        String note = "Order " + order.getOrderNumber() + (tierBonus > 0 ? " (incl. " + tierPercent + "% tier bonus)" : "");

        if (points > 0) {
            append(order.getUserId(), BalanceType.POINTS, LedgerType.PURCHASE, points, ORDER_REF, orderId, note,
                    expiresAt, null);
        }
        if (bubbles > 0) {
            append(order.getUserId(), BalanceType.BUBBLES, LedgerType.PURCHASE, bubbles, ORDER_REF, orderId, note,
                    null, null);
        }
        int bonus = 0;
        if (order.getPromotionId() != null) {
            var promotion = promotions.findById(order.getPromotionId()).orElse(null);
            if (promotion != null && promotion.getType() == PromotionType.BONUS_POINTS) {
                bonus = promotion.getValue().intValue();
                if (bonus > 0) {
                    append(order.getUserId(), BalanceType.POINTS, LedgerType.PROMOTION, bonus, ORDER_REF, orderId,
                            promotion.getTitle(), expiresAt, null);
                }
            }
        }
        int totalPoints = points + bonus;
        if (totalPoints > 0 || bubbles > 0) {
            notifications.create(order.getUserId(), NotificationCategory.LOYALTY, "Rewards earned",
                    "You earned " + totalPoints + " points and " + bubbles + " Reward Bubbles from order "
                            + order.getOrderNumber() + ".", "mori://rewards");
        }
    }

    /** Takes back what an order earned when it is refunded (never below a zero balance). */
    @Transactional
    public void reverseForRefundedOrder(UUID orderId) {
        Order order = orders.findById(orderId).orElse(null);
        if (order == null || ledger.existsByRefTypeAndRefIdAndType(ORDER_REF, orderId, LedgerType.REVERSAL)) {
            return;
        }
        Map<BalanceType, Integer> earned = new EnumMap<>(BalanceType.class);
        for (LoyaltyEntry entry : ledger.findByRefTypeAndRefId(ORDER_REF, orderId)) {
            if (entry.getType() == LedgerType.PURCHASE || entry.getType() == LedgerType.PROMOTION) {
                earned.merge(entry.getBalanceType(), entry.getAmount(), Integer::sum);
            }
        }
        earned.forEach((balanceType, amount) -> {
            int reversible = Math.min(amount, balance(order.getUserId(), balanceType));
            if (reversible > 0) {
                append(order.getUserId(), balanceType, LedgerType.REVERSAL, -reversible, ORDER_REF, orderId,
                        "Refund of order " + order.getOrderNumber(), null, null);
            }
        });
    }

    /**
     * Removes points whose expiry date has passed and that the customer has not spent. Appends one EXPIRATION
     * row and tells the customer. Returns the number of points removed (0 when nothing had expired).
     */
    @Transactional
    public int expirePointsFor(UUID userId, Instant now) {
        jdbc.queryForObject("select id from users where id = ? for update", UUID.class, userId);
        List<LoyaltyEntry> entries = ledger.findByUserIdAndBalanceTypeOrderBySeqAsc(userId, BalanceType.POINTS);
        int balance = entries.isEmpty() ? 0 : entries.get(entries.size() - 1).getBalanceAfter();
        int toExpire = PointsExpiryCalculator.expirable(entries, now, balance);
        if (toExpire <= 0) {
            return 0;
        }
        append(userId, BalanceType.POINTS, LedgerType.EXPIRATION, -toExpire, "EXPIRY", null,
                "Points expired", null, null);
        notifications.create(userId, NotificationCategory.LOYALTY, "Points expired",
                toExpire + " points have expired.", "mori://rewards");
        return toExpire;
    }

    private static int earned(BigDecimal total, int perUnit) {
        return total.multiply(BigDecimal.valueOf(perUnit)).setScale(0, RoundingMode.DOWN).intValue();
    }
}
