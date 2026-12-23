package com.mori.membership;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class MembershipDtos {

    private MembershipDtos() {
    }

    public record LinkCardRequest(
            @NotBlank @Pattern(regexp = "[0-9 \\-]{12,25}", message = "must be a valid card number") String cardNumber,
            @NotBlank @Pattern(regexp = "\\d{4,6}", message = "must be 4 to 6 digits") String pin) {
    }

    public record CardDto(UUID id, String last4, String status, BigDecimal balance, boolean defaultCard,
                          Instant linkedAt) {

        public static CardDto from(MembershipCard c) {
            return new CardDto(c.getId(), c.getLast4(), c.getStatus().name(), c.getBalance(), c.isDefaultCard(),
                    c.getLinkedAt());
        }
    }

    public record CardTransactionDto(UUID id, String type, BigDecimal amount, BigDecimal balanceAfter,
                                     UUID orderId, String note, Instant createdAt) {

        public static CardTransactionDto from(CardTransaction t) {
            return new CardTransactionDto(t.getId(), t.getType().name(), t.getAmount(), t.getBalanceAfter(),
                    t.getOrderId(), t.getNote(), t.getCreatedAt());
        }
    }
}
