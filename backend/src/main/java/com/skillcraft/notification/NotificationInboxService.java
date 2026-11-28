package com.skillcraft.notification;

import com.skillcraft.common.PageResponse;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.notification.dto.MarkAllReadResponse;
import com.skillcraft.notification.dto.NotificationResponse;
import com.skillcraft.notification.dto.UnreadCountResponse;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationInboxService {

    private final NotificationRepository notificationRepository;

    public NotificationInboxService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listMyNotifications(
            Long userId,
            boolean unreadOnly,
            Pageable pageable
    ) {
        Page<Notification> page = unreadOnly
                ? notificationRepository.findByRecipientIdAndReadFalseOrderByCreatedAtDesc(userId, pageable)
                : notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId, pageable);
        return PageResponse.from(page.map(NotificationResponse::from));
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(Long userId) {
        return new UnreadCountResponse(notificationRepository.countByRecipientIdAndReadFalse(userId));
    }

    @Transactional
    public NotificationResponse markAsRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, userId)
                .orElseThrow(() -> DomainExceptions.notFound("NOTIFICATION_NOT_FOUND", "Notification not found."));
        notification.markRead(Instant.now());
        notification = notificationRepository.save(notification);
        return NotificationResponse.from(notification);
    }

    @Transactional
    public MarkAllReadResponse markAllAsRead(Long userId) {
        int updated = notificationRepository.markAllReadByRecipientId(userId, Instant.now());
        return new MarkAllReadResponse(updated);
    }
}
