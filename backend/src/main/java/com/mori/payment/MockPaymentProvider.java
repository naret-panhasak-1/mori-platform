package com.mori.payment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mori.common.AppException;
import com.mori.config.AppProperties;
import com.mori.order.Order;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Development gateway. Webhooks are authenticated with HMAC-SHA256 of the raw body in the
 * X-Mori-Signature header, exactly like a production gateway would do.
 */
@Component
@ConditionalOnProperty(name = "mori.payment.provider", havingValue = "mock")
public class MockPaymentProvider implements PaymentProvider {

    public static final String SIGNATURE_HEADER = "X-Mori-Signature";

    private final byte[] secret;
    private final ObjectMapper mapper;

    public MockPaymentProvider(AppProperties props, ObjectMapper mapper) {
        String webhookSecret = props.payment().webhookSecret();
        if (webhookSecret == null || webhookSecret.length() < 16) {
            throw new IllegalStateException("mori.payment.webhook-secret must be at least 16 characters");
        }
        this.secret = webhookSecret.getBytes(StandardCharsets.UTF_8);
        this.mapper = mapper;
    }

    @Override
    public String name() {
        return "mock";
    }

    @Override
    public Initiation initiate(Payment payment, Order order) {
        String ref = "MOCK-" + UUID.randomUUID();
        return new Initiation(ref, "MORIMOCKPAY|" + ref + "|" + payment.getAmount() + "|" + payment.getCurrency());
    }

    @Override
    public WebhookEvent parseWebhook(String rawBody, Map<String, String> headers) {
        Map<String, String> ci = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        ci.putAll(headers);
        String signature = ci.get(SIGNATURE_HEADER);
        if (signature == null || !MessageDigest.isEqual(
                sign(rawBody).getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8))) {
            throw AppException.unauthorized("INVALID_SIGNATURE", "Webhook signature is invalid");
        }
        try {
            JsonNode node = mapper.readTree(rawBody);
            String eventId = required(node, "eventId");
            String providerRef = required(node, "providerRef");
            WebhookStatus status = WebhookStatus.valueOf(required(node, "status"));
            BigDecimal amount = node.hasNonNull("amount") ? node.get("amount").decimalValue() : null;
            String reason = node.hasNonNull("failureReason") ? node.get("failureReason").asText() : null;
            return new WebhookEvent(eventId, providerRef, status, amount, reason);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw AppException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Webhook payload could not be parsed");
        }
    }

    public String sign(String rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }

    private static String required(JsonNode node, String field) {
        if (!node.hasNonNull(field) || node.get(field).asText().isBlank()) {
            throw new IllegalArgumentException("Missing field " + field);
        }
        return node.get(field).asText();
    }
}
