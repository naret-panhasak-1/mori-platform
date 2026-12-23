package com.mori.notification;

import com.mori.common.AppException;
import com.mori.notification.NotificationDtos.NotificationDto;
import com.mori.notification.NotificationDtos.RegisterDeviceRequest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final DeviceTokenRepository devices;
    private final PushSender pushSender;

    public NotificationService(NotificationRepository notifications, DeviceTokenRepository devices,
                               PushSender pushSender) {
        this.notifications = notifications;
        this.devices = devices;
        this.pushSender = pushSender;
    }

    /** Stores an inbox message and attempts a push. A push failure never fails the caller. */
    @Transactional
    public void create(UUID userId, NotificationCategory category, String title, String body, String deepLink) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setCategory(category);
        n.setTitle(title);
        n.setBody(body);
        n.setDeepLink(deepLink);
        notifications.save(n);
        try {
            List<DeviceToken> tokens = devices.findByUserId(userId);
            if (!tokens.isEmpty()) {
                pushSender.send(tokens, title, body, deepLink);
            }
        } catch (RuntimeException e) {
            log.warn("Push delivery failed for user {}: {}", userId, e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> list(UUID userId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 50);
        return notifications.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(Math.max(page, 0), safeSize))
                .stream().map(NotificationDto::from).toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return notifications.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public NotificationDto markRead(UUID userId, UUID notificationId) {
        Notification n = notifications.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> AppException.notFound("NOTIFICATION_NOT_FOUND", "Notification not found"));
        if (n.getReadAt() == null) {
            n.setReadAt(Instant.now());
            notifications.save(n);
        }
        return NotificationDto.from(n);
    }

    @Transactional
    public void markAllRead(UUID userId) {
        notifications.markAllRead(userId, Instant.now());
    }

    @Transactional
    public void registerDevice(UUID userId, RegisterDeviceRequest req) {
        devices.deleteByFcmTokenAndUserIdNot(req.fcmToken(), userId);
        DeviceToken token = devices.findByUserIdAndDeviceId(userId, req.deviceId()).orElseGet(DeviceToken::new);
        token.setUserId(userId);
        token.setDeviceId(req.deviceId());
        token.setFcmToken(req.fcmToken());
        token.setPlatform(req.platform());
        devices.save(token);
    }
}
