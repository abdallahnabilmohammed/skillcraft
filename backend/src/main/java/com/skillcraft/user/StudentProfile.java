package com.skillcraft.user;

import com.skillcraft.media.MediaFile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "student_profiles", schema = "dbo")
public class StudentProfile {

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

    @Column(name = "completed_courses_count", nullable = false)
    private int completedCoursesCount;

    @Column(name = "profile_level")
    private Byte profileLevel;

    @Column(name = "cumulative_xp", nullable = false)
    private long cumulativeXp;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudentProfile() {
    }

    public StudentProfile(User user, Instant now) {
        this.user = user;
        this.completedCoursesCount = 0;
        this.profileLevel = null;
        this.cumulativeXp = 0L;
        this.updatedAt = now;
    }

    public void updateAvatar(MediaFile avatarMedia, Instant now) {
        this.avatarMedia = avatarMedia;
        this.updatedAt = now;
    }

    public void adjustCumulativeXp(long delta, Instant now) {
        long next = this.cumulativeXp + delta;
        if (next < 0L) {
            next = 0L;
        }
        this.cumulativeXp = next;
        this.updatedAt = now;
    }

    /**
     * D8: Strictly numeric Profile Levels 1..21 (NULL before 1st completion; +1 per completed course capped at 21).
     */
    public void recordCompletedCourse(Instant now) {
        this.completedCoursesCount++;
        int cappedLevel = Math.min(this.completedCoursesCount, 21);
        this.profileLevel = (byte) cappedLevel;
        this.updatedAt = now;
    }

    public Long getUserId() { return userId; }
    public User getUser() { return user; }
    public MediaFile getAvatarMedia() { return avatarMedia; }
    public int getCompletedCoursesCount() { return completedCoursesCount; }
    public Byte getProfileLevel() { return profileLevel; }
    public long getCumulativeXp() { return cumulativeXp; }
    public long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
}
