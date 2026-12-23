package com.mori.membership;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mori.membership.TierResolver.Standing;
import com.mori.membership.TierResolver.Tier;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TierResolverTest {

    private static Tier tier(String name, String minSpend, int bonus) {
        return new Tier(UUID.randomUUID(), name, new BigDecimal(minSpend), bonus, null);
    }

    private final Tier bronze = tier("Bronze", "0", 0);
    private final Tier silver = tier("Silver", "100", 5);
    private final Tier gold = tier("Gold", "300", 10);
    // Deliberately out of order: the resolver must not depend on the order it is given.
    private final List<Tier> ladder = List.of(gold, bronze, silver);

    @Test
    void picksTheHighestTierReached() {
        Standing standing = TierResolver.resolve(ladder, new BigDecimal("150.00"));
        assertEquals("Silver", standing.current().name());
        assertEquals("Gold", standing.next().name());
        assertEquals(new BigDecimal("150.00"), standing.remainingToNext());
    }

    @Test
    void exactlyOnAThresholdReachesThatTier() {
        assertEquals("Silver", TierResolver.resolve(ladder, new BigDecimal("100")).current().name());
        assertEquals("Gold", TierResolver.resolve(ladder, new BigDecimal("300")).current().name());
    }

    @Test
    void topTierHasNoNextTier() {
        Standing standing = TierResolver.resolve(ladder, new BigDecimal("999"));
        assertEquals("Gold", standing.current().name());
        assertNull(standing.next());
        assertNull(standing.remainingToNext());
    }

    @Test
    void belowEveryTierHasNoCurrentTierButANextOne() {
        Standing standing = TierResolver.resolve(List.of(silver, gold), new BigDecimal("40"));
        assertNull(standing.current());
        assertEquals("Silver", standing.next().name());
        assertEquals(new BigDecimal("60.00"), standing.remainingToNext());
    }

    @Test
    void noTiersMeansNoStanding() {
        Standing standing = TierResolver.resolve(List.of(), new BigDecimal("50"));
        assertNull(standing.current());
        assertNull(standing.next());
        assertNotNull(standing.spend());
    }

    @Test
    void nullOrNegativeSpendCountsAsZero() {
        assertEquals("Bronze", TierResolver.resolve(ladder, null).current().name());
        assertEquals(new BigDecimal("0.00"), TierResolver.resolve(ladder, new BigDecimal("-5")).spend());
    }

    @Test
    void bonusPointsRoundDown() {
        assertEquals(0, TierResolver.bonusPoints(0, 10));
        assertEquals(0, TierResolver.bonusPoints(100, 0));
        assertEquals(10, TierResolver.bonusPoints(100, 10));
        assertEquals(1, TierResolver.bonusPoints(20, 5));
        assertEquals(0, TierResolver.bonusPoints(19, 5));
        assertEquals(1, TierResolver.bonusPoints(39, 5));
    }
}
