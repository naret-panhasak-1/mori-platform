package com.mori.admin;

import com.mori.coupon.CouponType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AdminCouponDtos {

    private AdminCouponDtos() {
    }

    public record CouponRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,40}$",
                    message = "Use 3-40 letters, digits, dashes or underscores") String code,
            @NotBlank @Size(max = 150) String title,
            @Size(max = 1000) String description,
            @NotNull CouponType type,
            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal value,
            @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal minOrder,
            @NotNull Instant startsAt,
            @NotNull Instant endsAt,
            @Min(1) Integer usageLimit,
            @Min(1) @Max(100) int perUserLimit,
            boolean memberOnly,
            boolean listed,
            boolean active,
            List<UUID> productIds,
            List<UUID> outletIds) {
    }

    public record AdminCouponDto(UUID id, String code, String title, String description, CouponType type,
                                 BigDecimal value, BigDecimal minOrder, Instant startsAt, Instant endsAt,
                                 Integer usageLimit, int perUserLimit, boolean memberOnly, boolean listed,
                                 boolean active, List<UUID> productIds, List<UUID> outletIds, long claimCount,
                                 long usedCount) {
    }
}
