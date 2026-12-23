package com.mori.payment;

import com.mori.payment.PaymentDtos.InitiatePaymentRequest;
import com.mori.payment.PaymentDtos.PaymentResponse;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasRole('CUSTOMER')")
@Validated
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/orders/{orderId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse initiate(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID orderId,
                                    @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
                                    @Valid @RequestBody InitiatePaymentRequest request) {
        return paymentService.initiate(principal.id(), orderId, request.method(), request.cardId(), idempotencyKey);
    }

    @GetMapping("/orders/{orderId}/payments")
    public List<PaymentResponse> forOrder(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID orderId) {
        return paymentService.listForOrder(principal.id(), orderId);
    }

    @GetMapping("/payments/{paymentId}")
    public PaymentResponse get(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID paymentId) {
        return paymentService.get(principal.id(), paymentId);
    }
}
