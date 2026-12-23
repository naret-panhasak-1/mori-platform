package com.mori.order;

import com.mori.order.OrderDtos.OrderResponse;
import com.mori.order.OrderDtos.StatusChangeRequest;
import com.mori.outlet.OutletAccessService;
import com.mori.outlet.OutletAccessService.OutletRef;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Outlet / kitchen operations. Staff may only act on outlets they are assigned to. */
@RestController
@RequestMapping("/api/v1/kitchen")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','OUTLET_MANAGER','OUTLET_STAFF')")
public class KitchenController {

    private final OrderService orderService;
    private final OutletAccessService outletAccess;

    public KitchenController(OrderService orderService, OutletAccessService outletAccess) {
        this.orderService = orderService;
        this.outletAccess = outletAccess;
    }

    /** Outlets the signed-in user may operate (drives the outlet picker in the kitchen screen). */
    @GetMapping("/outlets")
    public List<OutletRef> outlets(@AuthenticationPrincipal AuthUser principal) {
        return outletAccess.operableOutlets(principal);
    }

    @GetMapping("/orders")
    public List<OrderResponse> orders(@AuthenticationPrincipal AuthUser principal,
                                      @RequestParam UUID outletId,
                                      @RequestParam(required = false) List<OrderStatus> status) {
        return orderService.kitchenOrders(principal, outletId, status);
    }

    @PostMapping("/orders/{orderId}/status")
    public OrderResponse changeStatus(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID orderId,
                                      @Valid @RequestBody StatusChangeRequest request) {
        return orderService.staffTransition(principal, orderId, request.status());
    }
}
