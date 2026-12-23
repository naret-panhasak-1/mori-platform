package com.mori.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mori.config.AppProperties;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class PickupCodeServiceTest {

    private static PickupCodeService serviceWithSecret(String secret) {
        AppProperties props = Mockito.mock(AppProperties.class);
        Mockito.when(props.jwt()).thenReturn(new AppProperties.Jwt(secret, 900, 2592000));
        return new PickupCodeService(props);
    }

    private final PickupCodeService service = serviceWithSecret("a-test-secret-that-is-long-enough-1234567890");

    @Test
    void aGenuineCodeGivesBackTheOrderId() {
        UUID orderId = UUID.randomUUID();
        assertEquals(orderId, service.verify(service.create(orderId)).orElseThrow());
    }

    @Test
    void surroundingWhitespaceFromAScannerIsIgnored() {
        UUID orderId = UUID.randomUUID();
        assertEquals(orderId, service.verify("  " + service.create(orderId) + "\n").orElseThrow());
    }

    @Test
    void aCodeForAnotherOrderCannotBeBuiltByEditingTheId() {
        String code = service.create(UUID.randomUUID());
        String signature = code.substring(code.lastIndexOf('.') + 1);
        String forged = PickupCodeService.PREFIX + "." + UUID.randomUUID() + "." + signature;
        assertTrue(service.verify(forged).isEmpty());
    }

    @Test
    void aTamperedSignatureIsRejected() {
        String code = service.create(UUID.randomUUID());
        String tampered = code.substring(0, code.length() - 1) + (code.endsWith("A") ? "B" : "A");
        assertTrue(service.verify(tampered).isEmpty());
    }

    @Test
    void aCodeMadeWithAnotherSecretIsRejected() {
        UUID orderId = UUID.randomUUID();
        String other = serviceWithSecret("a-completely-different-secret-9876543210abc").create(orderId);
        assertTrue(service.verify(other).isEmpty());
    }

    @Test
    void garbageIsRejectedWithoutAnError() {
        assertTrue(service.verify(null).isEmpty());
        assertTrue(service.verify("").isEmpty());
        assertTrue(service.verify("https://example.com").isEmpty());
        assertTrue(service.verify("MORI1.not-a-uuid.abc").isEmpty());
        assertTrue(service.verify("OTHER." + UUID.randomUUID() + ".abc").isEmpty());
    }
}
