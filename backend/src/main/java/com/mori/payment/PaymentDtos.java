package com.mori.payment;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record InitiatePaymentRequest(@NotNull PaymentMethod method, UUID cardId) {
    }

    public record PaymentResponse(UUID id, UUID orderId, String provider, PaymentMethod method,
                                  PaymentStatus status, BigDecimal amount, String currency, String qrPayload,
                                  String providerRef, String failureReason, Instant createdAt) {

        public static PaymentResponse from(Payment p) {
            return new PaymentResponse(p.getId(), p.getOrderId(), p.getProvider(), p.getMethod(), p.getStatus(),
                    p.getAmount(), p.getCurrency(), p.getQrPayload(), p.getProviderRef(), p.getFailureReason(),
                    p.getCreatedAt());
        }
    }
}
