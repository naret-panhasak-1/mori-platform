package com.mori.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationDto(UUID id, String category, String title, String body, String deepLink,
                                  boolean read, Instant createdAt) {

        public static NotificationDto from(Notification n) {
            return new NotificationDto(n.getId(), n.getCategory().name(), n.getTitle(), n.getBody(),
                    n.getDeepLink(), n.getReadAt() != null, n.getCreatedAt());
        }
    }

    public record UnreadCount(long unread) {
    }

    public record RegisterDeviceRequest(
            @NotBlank @Size(max = 100) String deviceId,
            @NotBlank @Size(max = 500) String fcmToken,
            @NotBlank @Pattern(regexp = "ANDROID|IOS|WEB", message = "must be ANDROID, IOS or WEB") String platform) {
    }
}
