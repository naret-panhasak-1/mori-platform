package com.mori.admin;

import com.mori.support.SupportCategory;
import com.mori.support.SupportDtos.MessageDto;
import com.mori.support.SupportStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AdminSupportDtos {

    private AdminSupportDtos() {
    }

    public record AdminTicketRow(UUID id, String ticketNumber, SupportCategory category, String subject,
                                 SupportStatus status, String customerName, String customerPhone,
                                 Instant createdAt, Instant updatedAt) {
    }

    public record AdminTicketDetail(UUID id, String ticketNumber, SupportCategory category, String subject,
                                    SupportStatus status, UUID customerId, String customerName,
                                    String customerPhone, UUID orderId, String orderNumber, Instant createdAt,
                                    Instant updatedAt, List<MessageDto> messages) {
    }

    public record TicketStatusRequest(@NotNull SupportStatus status) {
    }

    public record FaqRequest(
            @NotBlank @Size(max = 300) String question,
            @NotBlank @Size(max = 3000) String answer,
            int sortOrder,
            boolean active) {
    }

    public record AdminFaqDto(UUID id, String question, String answer, int sortOrder, boolean active) {
    }

    public record ContactRequest(
            @Size(max = 40) String phone,
            @Size(max = 120) String email,
            @Size(max = 200) String hours) {
    }
}
