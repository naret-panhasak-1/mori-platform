package com.mori.loyalty;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PointsExpiryCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-10-12T00:00:00Z");

    private long seq = 0;

    private LoyaltyEntry entry(LedgerType type, int amount, Instant expiresAt) {
        LoyaltyEntry e = new LoyaltyEntry();
        e.setType(type);
        e.setBalanceType(BalanceType.POINTS);
        e.setAmount(amount);
        e.setExpiresAt(expiresAt);
        e.setSeq(++seq);
        return e;
    }

    private static int balance(List<LoyaltyEntry> entries) {
        return entries.stream().mapToInt(LoyaltyEntry::getAmount).sum();
    }

    @Test
    void expiredUnspentPointsAreRemoved() {
        List<LoyaltyEntry> entries = List.of(entry(LedgerType.PURCHASE, 100, NOW.minus(Duration.ofDays(1))));
        assertEquals(100, PointsExpiryCalculator.expirable(entries, NOW, balance(entries)));
    }

    @Test
    void pointsWithoutExpiryOrNotYetExpiredAreKept() {
        List<LoyaltyEntry> entries = List.of(
                entry(LedgerType.PURCHASE, 100, null),
                entry(LedgerType.PURCHASE, 50, NOW.plus(Duration.ofDays(5))));
        assertEquals(0, PointsExpiryCalculator.expirable(entries, NOW, balance(entries)));
    }

    @Test
    void spendingUsesTheEarliestExpiringPointsFirst() {
        List<LoyaltyEntry> entries = new ArrayList<>();
        entries.add(entry(LedgerType.PURCHASE, 100, NOW.minus(Duration.ofDays(1))));
        entries.add(entry(LedgerType.PURCHASE, 100, NOW.plus(Duration.ofDays(30))));
        entries.add(entry(LedgerType.REDEMPTION, -100, null));
        assertEquals(0, PointsExpiryCalculator.expirable(entries, NOW, balance(entries)));
    }

    @Test
    void partlySpentExpiredBatchExpiresOnlyTheRest() {
        List<LoyaltyEntry> entries = new ArrayList<>();
        entries.add(entry(LedgerType.PURCHASE, 100, NOW.minus(Duration.ofDays(1))));
        entries.add(entry(LedgerType.REDEMPTION, -30, null));
        assertEquals(70, PointsExpiryCalculator.expirable(entries, NOW, balance(entries)));
    }

    @Test
    void anExpirationRowAlreadyRecordedIsNotRepeated() {
        List<LoyaltyEntry> entries = new ArrayList<>();
        entries.add(entry(LedgerType.PURCHASE, 100, NOW.minus(Duration.ofDays(1))));
        entries.add(entry(LedgerType.EXPIRATION, -100, null));
        assertEquals(0, PointsExpiryCalculator.expirable(entries, NOW, balance(entries)));
    }

    @Test
    void pointsReturnedFromACancelledOrderReduceWhatWasSpent() {
        List<LoyaltyEntry> entries = new ArrayList<>();
        entries.add(entry(LedgerType.PURCHASE, 100, NOW.minus(Duration.ofDays(1))));
        entries.add(entry(LedgerType.REDEMPTION, -100, null));
        entries.add(entry(LedgerType.REVERSAL, 100, null));
        assertEquals(100, PointsExpiryCalculator.expirable(entries, NOW, balance(entries)));
    }

    @Test
    void neverExpiresMoreThanTheBalance() {
        List<LoyaltyEntry> entries = List.of(entry(LedgerType.PURCHASE, 100, NOW.minus(Duration.ofDays(1))));
        assertEquals(40, PointsExpiryCalculator.expirable(entries, NOW, 40));
    }
}
