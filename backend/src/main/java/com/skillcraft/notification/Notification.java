package com.skillcraft.notification;

import com.skillcraft.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "notifications", schema = "dbo")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_user_id", nullable = false)
    private User recipient;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 40)
    private NotificationType notificationType;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "message", nullable = false, length = 1000)
    private String message;

    @Column(name = "reference_entity_type", length = 40)
    private String referenceEntityType;

    @Column(name = "reference_entity_id")
    private Long referenceEntityId;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Notification() {
    }

    public Notification(
            User recipient,
            NotificationType notificationType,
            String title,
            String message,
            String referenceEntityType,
            Long referenceEntityId,
            Instant createdAt
    ) {
        this.recipient = recipient;
        this.notificationType = notificationType;
        this.title = clamp(title, 200);
        this.message = clamp(message, 1000);
        this.referenceEntityType = referenceEntityType;
        this.referenceEntityId = referenceEntityId;
        this.read = false;
        this.createdAt = createdAt;
    }

    private static String clamp(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() <= maxLen) {
            return trimmed;
        }
        return trimmed.substring(0, maxLen - 3) + "...";
    }

    public void markRead(Instant now) {
        if (!this.read) {
            this.read = true;
            this.readAt = now;
        }
    }

    public Long getId() { return id; }
    public User getRecipient() { return recipient; }
    public NotificationType getNotificationType() { return notificationType; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getReferenceEntityType() { return referenceEntityType; }
    public Long getReferenceEntityId() { return referenceEntityId; }
    public boolean isRead() { return read; }
    public Instant getReadAt() { return readAt; }
    public Instant getCreatedAt() { return createdAt; }
}
