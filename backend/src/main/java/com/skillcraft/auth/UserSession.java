package com.skillcraft.auth;

import com.skillcraft.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "user_sessions", schema = "dbo")
public class UserSession {

    @Id
    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "id", nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "token_family_id", nullable = false, unique = true)
    private UUID tokenFamilyId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;

    @Column(name = "idle_expires_at", nullable = false)
    private Instant idleExpiresAt;

    @Column(name = "absolute_expires_at", nullable = false, updatable = false)
    private Instant absoluteExpiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "revocation_reason", length = 40)
    private SessionRevocationReason revocationReason;

    @Column(name = "user_agent", length = 300)
    private String userAgent;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    protected UserSession() {
    }

    public UserSession(
            UUID id,
            User user,
            UUID tokenFamilyId,
            Instant now,
            Instant idleExpiresAt,
            Instant absoluteExpiresAt,
            String userAgent,
            String ipAddress
    ) {
        this.id = id;
        this.user = user;
        this.tokenFamilyId = tokenFamilyId;
        this.createdAt = now;
        this.lastActivityAt = now;
        this.idleExpiresAt = idleExpiresAt.isAfter(absoluteExpiresAt) ? absoluteExpiresAt : idleExpiresAt;
        this.absoluteExpiresAt = absoluteExpiresAt;
        this.userAgent = truncate(userAgent, 300);
        this.ipAddress = truncate(ipAddress, 45);
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }

    public boolean isActiveAt(Instant now) {
        return revokedAt == null
                && now.isBefore(idleExpiresAt)
                && now.isBefore(absoluteExpiresAt);
    }

    public void slideActivity(Instant now, long idleTimeoutMinutes) {
        this.lastActivityAt = now;
        Instant candidateIdle = now.plusSeconds(idleTimeoutMinutes * 60L);
        this.idleExpiresAt = candidateIdle.isAfter(this.absoluteExpiresAt)
                ? this.absoluteExpiresAt
                : candidateIdle;
    }

    public void revoke(SessionRevocationReason reason, Instant now) {
        if (this.revokedAt == null) {
            this.revokedAt = now;
            this.revocationReason = reason;
        }
    }

    public UUID getId() { return id; }
    public User getUser() { return user; }
    public UUID getTokenFamilyId() { return tokenFamilyId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastActivityAt() { return lastActivityAt; }
    public Instant getIdleExpiresAt() { return idleExpiresAt; }
    public Instant getAbsoluteExpiresAt() { return absoluteExpiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public SessionRevocationReason getRevocationReason() { return revocationReason; }
    public String getUserAgent() { return userAgent; }
    public String getIpAddress() { return ipAddress; }
}
