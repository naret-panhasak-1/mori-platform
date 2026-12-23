package com.mori.payment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mori.common.AppException;
import com.mori.payment.PaymentDtos.PaymentResponse;
import com.mori.payment.PaymentProvider.WebhookStatus;
import com.mori.security.AuthUser;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Development only (mori.payment.mock-enabled=true). Plays the role of the gateway by sending a correctly
 * signed webhook through the real webhook path, so the whole payment flow can be exercised without a provider.
 */
@RestController
@RequestMapping("/api/v1/dev/payments")
@ConditionalOnProperty(name = "mori.payment.mock-enabled", havingValue = "true")
@PreAuthorize("hasRole('CUSTOMER')")
public class DevPaymentController {

    private final PaymentService paymentService;
    private final ObjectProvider<MockPaymentProvider> mockProvider;
    private final ObjectMapper mapper;

    public DevPaymentController(PaymentService paymentService, ObjectProvider<MockPaymentProvider> mockProvider,
                                ObjectMapper mapper) {
        this.paymentService = paymentService;
        this.mockProvider = mockProvider;
        this.mapper = mapper;
    }

    @PostMapping("/{paymentId}/simulate")
    public PaymentResponse simulate(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID paymentId,
                                    @RequestParam(defaultValue = "SUCCESS") WebhookStatus status)
            throws JsonProcessingException {
        MockPaymentProvider provider = mockProvider.getIfAvailable();
        if (provider == null) {
            throw AppException.notFound("MOCK_PROVIDER_DISABLED", "The mock payment provider is not active");
        }
        PaymentResponse payment = paymentService.get(principal.id(), paymentId);
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", "evt-" + UUID.randomUUID());
        event.put("providerRef", payment.providerRef());
        event.put("status", status.name());
        event.put("amount", payment.amount());
        if (status == WebhookStatus.FAILED) {
            event.put("failureReason", "Simulated failure");
        }
        String body = mapper.writeValueAsString(event);
        paymentService.handleWebhook(provider.name(), body,
                Map.of(MockPaymentProvider.SIGNATURE_HEADER, provider.sign(body)));
        return paymentService.get(principal.id(), paymentId);
    }
}
