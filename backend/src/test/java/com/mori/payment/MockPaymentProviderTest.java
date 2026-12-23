package com.mori.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mori.common.AppException;
import com.mori.config.AppProperties;
import com.mori.payment.PaymentProvider.WebhookEvent;
import com.mori.payment.PaymentProvider.WebhookStatus;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MockPaymentProviderTest {

    private final MockPaymentProvider provider = new MockPaymentProvider(
            new AppProperties(null, null, null, null,
                    new AppProperties.Payment("mock", "unit-test-webhook-secret", true)),
            new ObjectMapper());

    private static final String BODY =
            "{\"eventId\":\"evt-1\",\"providerRef\":\"MOCK-1\",\"status\":\"SUCCESS\",\"amount\":3.50}";

    @Test
    void acceptsCorrectlySignedWebhook() {
        WebhookEvent event = provider.parseWebhook(BODY,
                Map.of(MockPaymentProvider.SIGNATURE_HEADER, provider.sign(BODY)));

        assertEquals("evt-1", event.eventId());
        assertEquals("MOCK-1", event.providerRef());
        assertEquals(WebhookStatus.SUCCESS, event.status());
        assertEquals(0, new BigDecimal("3.50").compareTo(event.amount()));
    }

    @Test
    void headerNameIsCaseInsensitive() {
        WebhookEvent event = provider.parseWebhook(BODY, Map.of("x-mori-signature", provider.sign(BODY)));
        assertEquals("evt-1", event.eventId());
    }

    @Test
    void rejectsMissingSignature() {
        AppException ex = assertThrows(AppException.class, () -> provider.parseWebhook(BODY, Map.of()));
        assertEquals("INVALID_SIGNATURE", ex.getCode());
    }

    @Test
    void rejectsBodyChangedAfterSigning() {
        String signature = provider.sign(BODY);
        String tampered = BODY.replace("3.50", "0.01");
        AppException ex = assertThrows(AppException.class,
                () -> provider.parseWebhook(tampered, Map.of(MockPaymentProvider.SIGNATURE_HEADER, signature)));
        assertEquals("INVALID_SIGNATURE", ex.getCode());
    }

    @Test
    void rejectsWrongSignature() {
        AppException ex = assertThrows(AppException.class, () -> provider.parseWebhook(BODY,
                Map.of(MockPaymentProvider.SIGNATURE_HEADER, "deadbeef")));
        assertEquals("INVALID_SIGNATURE", ex.getCode());
    }

    @Test
    void rejectsSignedPayloadMissingFields() {
        String body = "{\"eventId\":\"evt-2\"}";
        AppException ex = assertThrows(AppException.class, () -> provider.parseWebhook(body,
                Map.of(MockPaymentProvider.SIGNATURE_HEADER, provider.sign(body))));
        assertEquals("INVALID_WEBHOOK_PAYLOAD", ex.getCode());
    }

    @Test
    void rejectsShortSecret() {
        assertThrows(IllegalStateException.class, () -> new MockPaymentProvider(
                new AppProperties(null, null, null, null, new AppProperties.Payment("mock", "short", true)),
                new ObjectMapper()));
    }
}
