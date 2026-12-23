package com.mori.coupon;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class CouponDtos {

    private CouponDtos() {
    }

    /** A coupon the customer can still claim. */
    public record CouponInfoDto(UUID id, String code, String title, String description, String type,
                                BigDecimal value, BigDecimal minOrder, Instant startsAt, Instant endsAt,
                                boolean memberOnly, List<String> products, List<String> outlets) {
    }

    /** A coupon in the customer's wallet. status is AVAILABLE, USED or EXPIRED. */
    public record UserCouponDto(UUID id, UUID couponId, String code, String title, String description, String type,
                                BigDecimal value, BigDecimal minOrder, Instant endsAt, boolean memberOnly,
                                String status, Instant claimedAt, Instant usedAt, List<String> products,
                                List<String> outlets) {
    }

    public record ClaimCouponRequest(@NotBlank @Size(max = 40) String code) {
    }

    /** The result of applying a wallet coupon to a priced cart. */
    public record AppliedCoupon(UUID userCouponId, String title, BigDecimal discount) {
    }
}
