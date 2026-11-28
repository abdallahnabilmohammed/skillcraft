package com.skillcraft.user;

import com.skillcraft.media.MediaFile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "instructor_profiles", schema = "dbo")
public class InstructorProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "avatar_media_id")
    private MediaFile avatarMedia;

    @Column(name = "bio", length = 500)
    private String bio;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 25)
    private InstructorApprovalStatus approvalStatus;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InstructorProfile() {
    }

    public InstructorProfile(User user, Instant now) {
        this.user = user;
        this.approvalStatus = InstructorApprovalStatus.PENDING_VERIFICATION;
        this.updatedAt = now;
    }

    public void markPendingApproval(Instant now) {
        this.approvalStatus = InstructorApprovalStatus.PENDING_APPROVAL;
        this.approvedAt = null;
        this.updatedAt = now;
    }

    public void markApproved(Instant now) {
        this.approvalStatus = InstructorApprovalStatus.APPROVED;
        this.approvedAt = now;
        this.updatedAt = now;
    }

    public void markRejected(Instant now) {
        this.approvalStatus = InstructorApprovalStatus.REJECTED;
        this.approvedAt = null;
        this.updatedAt = now;
    }

    public void updateBio(String bio, Instant now) {
        this.bio = (bio == null || bio.isBlank()) ? null : bio.trim();
        this.updatedAt = now;
    }

    public void updateAvatar(MediaFile avatarMedia, Instant now) {
        this.avatarMedia = avatarMedia;
        this.updatedAt = now;
    }

    public Long getUserId() { return userId; }
    public User getUser() { return user; }
    public MediaFile getAvatarMedia() { return avatarMedia; }
    public String getBio() { return bio; }
    public InstructorApprovalStatus getApprovalStatus() { return approvalStatus; }
    public Instant getApprovedAt() { return approvedAt; }
    public long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
}
