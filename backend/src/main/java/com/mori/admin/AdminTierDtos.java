package com.mori.admin;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public final class AdminTierDtos {

    private AdminTierDtos() {
    }

    public record TierRequest(
            @NotBlank @Size(max = 60) String name,
            @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal minSpend,
            @Min(0) @Max(100) int bonusPointsPercent,
            @Size(max = 500) String benefits,
            boolean active) {
    }

    public record AdminTierDto(UUID id, String name, BigDecimal minSpend, int bonusPointsPercent, String benefits,
                               boolean active) {
    }
}
