package com.skillcraft.notification;

import com.skillcraft.user.User;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class NotificationWriter {

    private final NotificationRepository notificationRepository;

    public NotificationWriter(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    public Notification write(
            User recipient,
            NotificationType type,
            String title,
            String message,
            String referenceEntityType,
            Long referenceEntityId,
            Instant now
    ) {
        Notification notification = new Notification(
                recipient,
                type,
                title,
                message,
                referenceEntityType,
                referenceEntityId,
                now
        );
        return notificationRepository.save(notification);
    }
}
