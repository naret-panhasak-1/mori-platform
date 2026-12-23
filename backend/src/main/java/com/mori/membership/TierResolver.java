package com.mori.membership;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Pure rules for membership tiers: which tier a spend level reaches, how far the next one is, and the points
 * bonus a tier gives. Kept free of any I/O so the rules are easy to test.
 */
public final class TierResolver {

    private TierResolver() {
    }

    /** One active tier. */
    public record Tier(UUID id, String name, BigDecimal minSpend, int bonusPointsPercent, String benefits) {
    }

    /** Where a customer stands: the tier reached (null when below every tier) and the next one to aim for. */
    public record Standing(Tier current, Tier next, BigDecimal spend, BigDecimal remainingToNext) {
    }

    /** @param tiers the active tiers, in any order */
    public static Standing resolve(List<Tier> tiers, BigDecimal spend) {
        BigDecimal safeSpend = spend == null ? BigDecimal.ZERO : spend.max(BigDecimal.ZERO);
        List<Tier> ordered = tiers.stream().sorted(Comparator.comparing(Tier::minSpend)).toList();
        Tier current = null;
        Tier next = null;
        for (Tier tier : ordered) {
            if (tier.minSpend().compareTo(safeSpend) <= 0) {
                current = tier;
            } else {
                next = tier;
                break;
            }
        }
        BigDecimal remaining = next == null ? null
                : next.minSpend().subtract(safeSpend).setScale(2, RoundingMode.HALF_UP);
        return new Standing(current, next, safeSpend.setScale(2, RoundingMode.HALF_UP), remaining);
    }

    /** Extra points a tier adds on top of the points a purchase earned; rounded down. */
    public static int bonusPoints(int basePoints, int bonusPercent) {
        if (basePoints <= 0 || bonusPercent <= 0) {
            return 0;
        }
        return (int) (((long) basePoints * bonusPercent) / 100);
    }
}
