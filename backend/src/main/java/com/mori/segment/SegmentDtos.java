package com.mori.segment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class SegmentDtos {

    private SegmentDtos() {
    }

    public record SegmentRequest(
            @NotBlank @Size(max = 100) String name,
            @Size(max = 500) String description,
            @NotNull SegmentRules rules,
            boolean active) {
    }

    public record PreviewRequest(@NotNull SegmentRules rules) {
    }

    public record PreviewDto(long count) {
    }

    public record SegmentDto(UUID id, String name, String description, SegmentRules rules, boolean active,
                             long customerCount, Instant createdAt) {
    }

    public record SegmentCustomerDto(UUID id, String fullName, String phone, long orders, BigDecimal spend,
                                     Instant lastOrderAt, String tier) {
    }
}
