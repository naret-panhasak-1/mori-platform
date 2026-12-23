package com.mori.notification;

import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.notification.NotificationDtos.NotificationDto;
import com.mori.notification.NotificationDtos.RegisterDeviceRequest;
import com.mori.notification.NotificationDtos.UnreadCount;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public List<NotificationDto> list(@AuthenticationPrincipal AuthUser principal,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return notificationService.list(principal.id(), page, size);
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount(@AuthenticationPrincipal AuthUser principal) {
        return new UnreadCount(notificationService.unreadCount(principal.id()));
    }

    @PostMapping("/{id}/read")
    public NotificationDto markRead(@AuthenticationPrincipal AuthUser principal, @PathVariable UUID id) {
        return notificationService.markRead(principal.id(), id);
    }

    @PostMapping("/read-all")
    public MessageResponse markAllRead(@AuthenticationPrincipal AuthUser principal) {
        notificationService.markAllRead(principal.id());
        return new MessageResponse("All notifications marked as read");
    }

    /** Registers the FCM token of the current device so it can receive push notifications. */
    @PostMapping("/devices")
    public MessageResponse registerDevice(@AuthenticationPrincipal AuthUser principal,
                                          @Valid @RequestBody RegisterDeviceRequest request) {
        notificationService.registerDevice(principal.id(), request);
        return new MessageResponse("Device registered");
    }
}
