package com.mori.admin;

import com.mori.admin.AdminDtos.CustomerDetail;
import com.mori.admin.AdminDtos.CustomerListItem;
import com.mori.admin.AdminDtos.CustomerStatusRequest;
import com.mori.admin.AdminDtos.LoyaltyAdjustmentRequest;
import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.common.PageResponse;
import com.mori.security.AuthUser;
import com.mori.user.UserStatus;
import jakarta.validation.Valid;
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

@RestController
@RequestMapping("/api/v1/admin/customers")
@PreAuthorize("hasAuthority('PERM_MANAGE_CUSTOMERS')")
public class AdminCustomerController {

    private final AdminCustomerService service;

    public AdminCustomerController(AdminCustomerService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<CustomerListItem> search(@RequestParam(required = false) String q,
                                                 @RequestParam(required = false) UserStatus status,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return service.search(q, status, page, size);
    }

    @GetMapping("/{id}")
    public CustomerDetail detail(@PathVariable UUID id) {
        return service.detail(id);
    }

    @PostMapping("/{id}/status")
    public CustomerListItem setStatus(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                      @Valid @RequestBody CustomerStatusRequest req) {
        return service.setStatus(actor.id(), id, req);
    }

    @PreAuthorize("hasAuthority('PERM_MANAGE_LOYALTY')")
    @PostMapping("/{id}/loyalty-adjustments")
    public MessageResponse adjustLoyalty(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                         @Valid @RequestBody LoyaltyAdjustmentRequest req) {
        service.adjustLoyalty(actor.id(), id, req);
        return new MessageResponse("Balance adjusted");
    }
}
