package com.skillcraft.user;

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
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Locale;

@Entity
@Table(name = "users", schema = "dbo")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "email_normalized", nullable = false, length = 255, unique = true)
    private String emailNormalized;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private UserRole role;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deactivated_by_user_id")
    private User deactivatedBy;

    @Column(name = "failed_login_attempts", nullable = false)
    private byte failedLoginAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected User() {
    }

    public User(String email, String passwordHash, String displayName, UserRole role, Instant now) {
        this.email = email.trim();
        this.emailNormalized = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.displayName = displayName.trim();
        this.role = role;
        this.emailVerified = false;
        this.accountStatus = AccountStatus.ACTIVE;
        this.failedLoginAttempts = 0;
        this.tokenVersion = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public void markEmailVerified(Instant now) {
        this.emailVerified = true;
        this.emailVerifiedAt = now;
        this.updatedAt = now;
    }

    public void updateDisplayName(String newDisplayName, Instant now) {
        this.displayName = newDisplayName.trim();
        this.updatedAt = now;
    }

    public void updateEmail(String newEmail, Instant now) {
        this.email = newEmail.trim();
        this.emailNormalized = normalizeEmail(newEmail);
        this.updatedAt = now;
    }

    public void changePasswordAndBumpTokenVersion(String newPasswordHash, Instant now) {
        this.passwordHash = newPasswordHash;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.tokenVersion++;
        this.updatedAt = now;
    }

    public void recordFailedLogin(Instant now, int maxAttempts, long lockoutMinutes) {
        if (this.lockedUntil != null && !this.lockedUntil.isAfter(now)) {
            this.failedLoginAttempts = 0;
            this.lockedUntil = null;
        }
        int next = this.failedLoginAttempts + 1;
        if (next >= maxAttempts) {
            this.failedLoginAttempts = (byte) maxAttempts;
            this.lockedUntil = now.plusSeconds(lockoutMinutes * 60L);
        } else {
            this.failedLoginAttempts = (byte) next;
        }
        this.updatedAt = now;
    }

    public void clearLoginFailures(Instant now) {
        if (this.failedLoginAttempts != 0 || this.lockedUntil != null) {
            this.failedLoginAttempts = 0;
            this.lockedUntil = null;
            this.updatedAt = now;
        }
    }

    public boolean isLocked(Instant now) {
        return this.lockedUntil != null && this.lockedUntil.isAfter(now);
    }

    public void deactivate(User adminActor, Instant now) {
        this.accountStatus = AccountStatus.DEACTIVATED;
        this.deactivatedAt = now;
        this.deactivatedBy = adminActor;
        this.tokenVersion++;
        this.updatedAt = now;
    }

    public void reactivate(Instant now) {
        this.accountStatus = AccountStatus.ACTIVE;
        this.deactivatedAt = null;
        this.deactivatedBy = null;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getEmailNormalized() { return emailNormalized; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public UserRole getRole() { return role; }
    public boolean isEmailVerified() { return emailVerified; }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public AccountStatus getAccountStatus() { return accountStatus; }
    public Instant getDeactivatedAt() { return deactivatedAt; }
    public User getDeactivatedBy() { return deactivatedBy; }
    public byte getFailedLoginAttempts() { return failedLoginAttempts; }
    public Instant getLockedUntil() { return lockedUntil; }
    public int getTokenVersion() { return tokenVersion; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
