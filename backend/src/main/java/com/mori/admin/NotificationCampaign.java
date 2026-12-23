package com.mori.admin;

import com.mori.notification.NotificationCategory;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "notification_campaigns")
@Getter
@Setter
public class NotificationCampaign {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String title;
    private String body;

    @Enumerated(EnumType.STRING)
    private NotificationCategory category = NotificationCategory.PROMOTION;

    private String deepLink;

    @Enumerated(EnumType.STRING)
    private CampaignAudience audience = CampaignAudience.ALL;

    private UUID segmentId;

    private Instant scheduledAt;

    @Enumerated(EnumType.STRING)
    private CampaignStatus status = CampaignStatus.SCHEDULED;

    private Instant sentAt;
    private Integer recipientCount;
    private UUID createdBy;
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
