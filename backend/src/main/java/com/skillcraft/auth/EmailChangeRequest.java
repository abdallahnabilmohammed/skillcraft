package com.skillcraft.auth;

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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "email_change_requests", schema = "dbo")
public class EmailChangeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "new_email", nullable = false, length = 255)
    private String newEmail;

    @Column(name = "new_email_normalized", nullable = false, length = 255)
    private String newEmailNormalized;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, length = 64, unique = true, columnDefinition = "CHAR(64)")
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EmailChangeStatus status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected EmailChangeRequest() {
    }

    public EmailChangeRequest(
            User user,
            String newEmail,
            String tokenHash,
            Instant createdAt,
            Instant expiresAt
    ) {
        this.user = user;
        this.newEmail = newEmail.trim();
        this.newEmailNormalized = User.normalizeEmail(newEmail);
        this.tokenHash = tokenHash;
        this.status = EmailChangeStatus.PENDING;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public void markVerified(Instant now) {
        this.status = EmailChangeStatus.VERIFIED;
        this.completedAt = now;
    }

    public void markCancelled(Instant now) {
        this.status = EmailChangeStatus.CANCELLED;
        this.completedAt = now;
    }

    public void markExpired(Instant now) {
        this.status = EmailChangeStatus.EXPIRED;
        this.completedAt = now;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getNewEmail() { return newEmail; }
    public String getNewEmailNormalized() { return newEmailNormalized; }
    public String getTokenHash() { return tokenHash; }
    public EmailChangeStatus getStatus() { return status; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
