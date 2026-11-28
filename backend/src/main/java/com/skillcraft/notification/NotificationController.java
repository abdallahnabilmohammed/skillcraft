package com.skillcraft.notification;

import com.skillcraft.common.PageResponse;
import com.skillcraft.notification.dto.MarkAllReadResponse;
import com.skillcraft.notification.dto.NotificationResponse;
import com.skillcraft.notification.dto.UnreadCountResponse;
import com.skillcraft.security.SkillCraftPrincipal;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/notifications")
public class NotificationController {

    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationInboxService inboxService;

    public NotificationController(NotificationInboxService inboxService) {
        this.inboxService = inboxService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<NotificationResponse>> listNotifications(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size));
        return ResponseEntity.ok(inboxService.listMyNotifications(principal.userId(), unreadOnly, pageable));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCountResponse> getUnreadCount(
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        return ResponseEntity.ok(inboxService.getUnreadCount(principal.userId()));
    }

    @PostMapping("/{notificationId}/read")
    public ResponseEntity<NotificationResponse> markAsRead(
            @AuthenticationPrincipal SkillCraftPrincipal principal,
            @PathVariable Long notificationId
    ) {
        return ResponseEntity.ok(inboxService.markAsRead(principal.userId(), notificationId));
    }

    @PostMapping("/read-all")
    public ResponseEntity<MarkAllReadResponse> markAllAsRead(
            @AuthenticationPrincipal SkillCraftPrincipal principal
    ) {
        return ResponseEntity.ok(inboxService.markAllAsRead(principal.userId()));
    }

    private static int clampSize(int size) {
        if (size < 1) {
            return 20;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }
}
