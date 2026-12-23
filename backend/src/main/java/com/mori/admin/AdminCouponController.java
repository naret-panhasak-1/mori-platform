package com.mori.admin;

import com.mori.admin.AdminCouponDtos.AdminCouponDto;
import com.mori.admin.AdminCouponDtos.CouponRequest;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/coupons")
@PreAuthorize("hasAuthority('PERM_MANAGE_PROMOTIONS')")
public class AdminCouponController {

    private final AdminCouponService service;

    public AdminCouponController(AdminCouponService service) {
        this.service = service;
    }

    @GetMapping
    public List<AdminCouponDto> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminCouponDto create(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody CouponRequest req) {
        return service.create(actor.id(), req);
    }

    @PutMapping("/{id}")
    public AdminCouponDto update(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                                 @Valid @RequestBody CouponRequest req) {
        return service.update(actor.id(), id, req);
    }
}
