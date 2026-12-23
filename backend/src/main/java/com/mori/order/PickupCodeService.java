package com.mori.order;

import com.mori.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Creates and checks the code in a customer's pickup QR.
 *
 * <p>The code is {@code MORI1.<order id>.<signature>}. The signature is an HMAC of the order id made with a key derived
 * from the server secret, so a code cannot be invented or edited, and nothing needs to be stored. Whether the order may
 * be handed over is decided from the order's current status when staff scan it, never from the code itself.
 */
@Component
public class PickupCodeService {

    static final String PREFIX = "MORI1";

    private final byte[] key;

    public PickupCodeService(AppProperties props) {
        // A separate key per purpose, so the pickup signature can never double as anything else signed with the secret.
        this.key = hmac(props.jwt().secret().getBytes(StandardCharsets.UTF_8), "mori-pickup-code-v1");
    }

    public String create(UUID orderId) {
        return PREFIX + "." + orderId + "." + signature(orderId);
    }

    /** @return the order id if the code is well formed and the signature is genuine, otherwise empty */
    public Optional<UUID> verify(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String[] parts = code.trim().split("\\.");
        if (parts.length != 3 || !PREFIX.equals(parts[0])) {
            return Optional.empty();
        }
        UUID orderId;
        try {
            orderId = UUID.fromString(parts[1]);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        boolean genuine = MessageDigest.isEqual(signature(orderId).getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8));
        return genuine ? Optional.of(orderId) : Optional.empty();
    }

    private String signature(UUID orderId) {
        byte[] mac = hmac(key, "pickup:" + orderId);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(java.util.Arrays.copyOf(mac, 16));
    }

    private static byte[] hmac(byte[] secret, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }
}
