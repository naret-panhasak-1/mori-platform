package com.mori.loyalty;

import java.time.Instant;
import java.util.UUID;

public final class LoyaltyDtos {

    private LoyaltyDtos() {
    }

    public record LoyaltySummary(int points, int bubbles, int redeemPointsPerUnit) {
    }

    public record LedgerEntryDto(UUID id, String balanceType, String type, int amount, int balanceAfter,
                                 String note, String refType, UUID refId, Instant expiresAt, Instant createdAt) {

        public static LedgerEntryDto from(LoyaltyEntry e) {
            return new LedgerEntryDto(e.getId(), e.getBalanceType().name(), e.getType().name(), e.getAmount(),
                    e.getBalanceAfter(), e.getNote(), e.getRefType(), e.getRefId(), e.getExpiresAt(),
                    e.getCreatedAt());
        }
    }
}
