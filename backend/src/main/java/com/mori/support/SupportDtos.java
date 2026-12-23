package com.mori.support;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SupportDtos {

    private SupportDtos() {
    }

    public record CreateTicketRequest(
            @NotNull SupportCategory category,
            @NotBlank @Size(max = 150) String subject,
            @NotBlank @Size(max = 2000) String message,
            UUID orderId) {
    }

    public record ReplyRequest(@NotBlank @Size(max = 2000) String body) {
    }

    public record TicketSummaryDto(UUID id, String ticketNumber, SupportCategory category, String subject,
                                   SupportStatus status, String orderNumber, Instant createdAt, Instant updatedAt) {
    }

    /** authorType is CUSTOMER or STAFF. */
    public record MessageDto(UUID id, String authorType, String body, Instant createdAt) {
    }

    public record TicketDetailDto(UUID id, String ticketNumber, SupportCategory category, String subject,
                                  SupportStatus status, UUID orderId, String orderNumber, Instant createdAt,
                                  Instant updatedAt, List<MessageDto> messages) {
    }

    public record FaqDto(UUID id, String question, String answer) {
    }

    public record ContactDto(String phone, String email, String hours) {
    }
}
