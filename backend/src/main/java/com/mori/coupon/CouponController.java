package com.mori.coupon;

import com.mori.coupon.CouponDtos.ClaimCouponRequest;
import com.mori.coupon.CouponDtos.CouponInfoDto;
import com.mori.coupon.CouponDtos.UserCouponDto;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/coupons")
@PreAuthorize("hasRole('CUSTOMER')")
public class CouponController {

    private final CouponService couponService;

    public CouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    @GetMapping("/available")
    public List<CouponInfoDto> available(@AuthenticationPrincipal AuthUser principal) {
        return couponService.available(principal.id());
    }

    @GetMapping("/mine")
    public List<UserCouponDto> mine(@AuthenticationPrincipal AuthUser principal) {
        return couponService.wallet(principal.id());
    }

    @PostMapping("/claim")
    @ResponseStatus(HttpStatus.CREATED)
    public UserCouponDto claim(@AuthenticationPrincipal AuthUser principal,
                               @Valid @RequestBody ClaimCouponRequest request) {
        return couponService.claim(principal.id(), request.code());
    }
}
