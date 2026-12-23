package com.mori.saved;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SavedDrinkDtos {

    private SavedDrinkDtos() {
    }

    public record SavedDrinkRequest(
            @NotNull UUID productId,
            @NotBlank @Size(max = 100) String name,
            List<UUID> optionIds,
            @Min(1) @Max(50) int quantity,
            @Size(max = 255) String note) {
    }

    /**
     * A saved customisation. unitPrice is today's price for it (an estimate: the order is always re-priced),
     * and available is false when the drink or one of its options has since been switched off.
     */
    public record SavedDrinkDto(UUID id, UUID productId, String productName, String imageUrl, String name,
                                List<UUID> optionIds, List<String> optionLabels, int quantity, String note,
                                BigDecimal unitPrice, boolean available, Instant createdAt) {
    }
}
