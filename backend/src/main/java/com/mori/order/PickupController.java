package com.mori.order;

import com.mori.order.PickupService.PickupCode;
import com.mori.order.PickupService.PickupLookup;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PickupController {

    public record LookupRequest(@NotBlank @Size(max = 200) String code) {
    }

    private final PickupService pickup;

    public PickupController(PickupService pickup) {
        this.pickup = pickup;
    }

    /** Customer: the content of the pickup QR for one of their orders. */
    @GetMapping("/api/v1/orders/{orderId}/pickup-code")
    @PreAuthorize("hasRole('CUSTOMER')")
    public PickupCode code(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID orderId) {
        return pickup.codeFor(principal.id(), orderId);
    }

    /** Outlet staff: scan result for a customer's pickup QR. */
    @PostMapping("/api/v1/kitchen/pickup/lookup")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','OUTLET_MANAGER','OUTLET_STAFF')")
    public PickupLookup lookup(@AuthenticationPrincipal AuthUser principal, @Valid @RequestBody LookupRequest request) {
        return pickup.lookup(principal, request.code());
    }
}
