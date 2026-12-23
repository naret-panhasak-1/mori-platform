package com.mori.order;

import com.mori.order.OrderDtos.CreateOrderRequest;
import com.mori.order.OrderDtos.OrderResponse;
import com.mori.order.OrderDtos.OrderSummary;
import com.mori.order.OrderDtos.Quote;
import com.mori.order.OrderDtos.QuoteRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@PreAuthorize("hasRole('CUSTOMER')")
@Validated
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/quote")
    public Quote quote(@AuthenticationPrincipal AuthUser principal, @Valid @RequestBody QuoteRequest request) {
        return orderService.quote(principal.id(), request.outletId(), request.type(), request.items(),
                request.promotionId(), request.userRewardId(), request.userCouponId(), request.pointsToRedeem());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(@AuthenticationPrincipal AuthUser principal,
                                @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String idempotencyKey,
                                @Valid @RequestBody CreateOrderRequest request) {
        return orderService.create(principal.id(), idempotencyKey, request);
    }

    @GetMapping
    public List<OrderSummary> list(@AuthenticationPrincipal AuthUser principal,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        return orderService.list(principal.id(), page, size);
    }

    @GetMapping("/{orderId}")
    public OrderResponse get(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID orderId) {
        return orderService.get(principal.id(), orderId);
    }

    @PostMapping("/{orderId}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID orderId) {
        return orderService.cancelByCustomer(principal.id(), orderId);
    }
}
