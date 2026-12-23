package com.mori.payment;

import com.mori.order.Order;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Integration point for a payment gateway. A real Cambodian gateway implements this interface:
 * initiate() creates the charge / QR at the gateway and parseWebhook() authenticates and decodes its callback.
 * The mobile app is never trusted for payment success; only a verified webhook moves an order to PAID.
 */
public interface PaymentProvider {

    String name();

    Initiation initiate(Payment payment, Order order);

    /** Verifies the callback's authenticity (signature) and decodes it. Must throw if it cannot be verified. */
    WebhookEvent parseWebhook(String rawBody, Map<String, String> headers);

    record Initiation(String providerRef, String qrPayload) {
    }

    enum WebhookStatus {
        SUCCESS, FAILED
    }

    record WebhookEvent(String eventId, String providerRef, WebhookStatus status, BigDecimal amount,
                        String failureReason) {
    }
}
