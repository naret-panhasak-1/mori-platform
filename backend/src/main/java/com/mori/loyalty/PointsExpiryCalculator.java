package com.mori.loyalty;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/**
 * Works out how many points have expired for one customer from their POINTS ledger.
 *
 * <p>Spending uses the points that expire first (first-expiring, first-out), so a customer is never
 * charged an expiry for points they already used. Points earned without an expiry never expire.
 * Points already removed by earlier EXPIRATION rows are not removed twice, which makes the daily job
 * safe to run repeatedly.
 */
public final class PointsExpiryCalculator {

    private PointsExpiryCalculator() {
    }

    /** @return points to expire now, never more than the current balance and never negative */
    public static int expirable(List<LoyaltyEntry> pointsEntries, Instant now, int currentBalance) {
        List<LoyaltyEntry> credits = pointsEntries.stream()
                .filter(PointsExpiryCalculator::isCredit)
                .sorted(Comparator
                        .comparing((LoyaltyEntry e) -> e.getExpiresAt() == null ? Instant.MAX : e.getExpiresAt())
                        .thenComparing(e -> e.getSeq() == null ? 0L : e.getSeq()))
                .toList();

        long spent = 0;
        long alreadyExpired = 0;
        for (LoyaltyEntry e : pointsEntries) {
            switch (e.getType()) {
                case REDEMPTION, REVERSAL -> spent -= e.getAmount();
                case MANUAL_ADJUSTMENT -> {
                    if (e.getAmount() < 0) {
                        spent -= e.getAmount();
                    }
                }
                case EXPIRATION -> alreadyExpired -= e.getAmount();
                default -> { }
            }
        }
        long remainingSpend = Math.max(0, spent);

        long expiredStillHeld = 0;
        for (LoyaltyEntry credit : credits) {
            long used = Math.min(credit.getAmount(), remainingSpend);
            remainingSpend -= used;
            long left = credit.getAmount() - used;
            if (credit.getExpiresAt() != null && !credit.getExpiresAt().isAfter(now)) {
                expiredStillHeld += left;
            }
        }
        long toExpire = Math.min(expiredStillHeld - alreadyExpired, currentBalance);
        return (int) Math.max(0, toExpire);
    }

    private static boolean isCredit(LoyaltyEntry e) {
        if (e.getAmount() <= 0) {
            return false;
        }
        return switch (e.getType()) {
            case PURCHASE, PROMOTION, BONUS, MANUAL_ADJUSTMENT -> true;
            default -> false;
        };
    }
}
