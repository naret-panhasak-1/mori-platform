package com.mori.admin;

import com.mori.admin.AdminDtos.AdminOrderDetail;
import com.mori.admin.AdminDtos.AdminOrderRow;
import com.mori.admin.AdminDtos.AdminStatusRequest;
import com.mori.admin.AdminDtos.RefundRequest;
import com.mori.common.PageResponse;
import com.mori.order.OrderDtos.OrderResponse;
import com.mori.order.OrderStatus;
import com.mori.order.OrderType;
import com.mori.payment.PaymentDtos.PaymentResponse;
import com.mori.payment.PaymentStatus;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminOrderController {

    private final AdminOrderService service;

    public AdminOrderController(AdminOrderService service) {
        this.service = service;
    }

    @PreAuthorize("hasAuthority('PERM_VIEW_ORDERS')")
    @GetMapping("/orders")
    public PageResponse<AdminOrderRow> search(@RequestParam(required = false) OrderStatus status,
                                              @RequestParam(required = false) UUID outletId,
                                              @RequestParam(required = false) OrderType type,
                                              @RequestParam(required = false) UUID userId,
                                              @RequestParam(required = false) String q,
                                              @RequestParam(required = false)
                                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                              @RequestParam(required = false)
                                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return service.search(status, outletId, type, userId, q, from, to, page, size);
    }

    @PreAuthorize("hasAuthority('PERM_VIEW_ORDERS')")
    @GetMapping("/orders/{id}")
    public AdminOrderDetail detail(@PathVariable UUID id) {
        return service.detail(id);
    }

    @PreAuthorize("hasAuthority('PERM_UPDATE_ORDER')")
    @PostMapping("/orders/{id}/status")
    public OrderResponse changeStatus(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                      @Valid @RequestBody AdminStatusRequest req) {
        return service.changeStatus(actor.id(), id, req.status());
    }

    @PreAuthorize("hasAuthority('PERM_UPDATE_ORDER')")
    @PostMapping("/orders/{id}/refund")
    public OrderResponse refund(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                @Valid @RequestBody RefundRequest req) {
        return service.refund(actor.id(), id, req.reason());
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_PAYMENTS')")
    @GetMapping("/payments")
    public PageResponse<PaymentResponse> payments(@RequestParam(required = false) PaymentStatus status,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return service.searchPayments(status, page, size);
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_PAYMENTS')")
    @PostMapping("/payments/{id}/mark-refunded")
    public PaymentResponse markRefunded(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id) {
        return service.markRefunded(actor.id(), id);
    }
}
