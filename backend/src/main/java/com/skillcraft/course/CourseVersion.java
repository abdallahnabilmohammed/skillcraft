package com.skillcraft.course;

import com.skillcraft.media.MediaFile;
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
import jakarta.persistence.Version;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "course_versions", schema = "dbo")
public class CourseVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 25)
    private CourseVersionApprovalStatus approvalStatus;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @JdbcTypeCode(SqlTypes.LONGNVARCHAR)
    @Column(name = "description", nullable = false, columnDefinition = "NVARCHAR(MAX)")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(name = "target_audience", nullable = false, length = 500)
    private String targetAudience;

    @Column(name = "difficulty_level", nullable = false)
    private byte difficultyLevel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_image_media_id")
    private MediaFile courseImageMedia;

    @Column(name = "total_required_lesson_xp", nullable = false)
    private int totalRequiredLessonXp;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_admin_id")
    private User reviewedByAdmin;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CourseVersion() {
    }

    public CourseVersion(
            Course course,
            int versionNumber,
            String name,
            String description,
            Category category,
            String targetAudience,
            byte difficultyLevel,
            MediaFile courseImageMedia,
            int totalRequiredLessonXp,
            Instant now
    ) {
        this.course = course;
        this.versionNumber = versionNumber;
        this.approvalStatus = CourseVersionApprovalStatus.DRAFT;
        this.name = name.trim();
        this.description = description.trim();
        this.category = category;
        this.targetAudience = targetAudience.trim();
        this.difficultyLevel = difficultyLevel;
        this.courseImageMedia = courseImageMedia;
        this.totalRequiredLessonXp = totalRequiredLessonXp;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public boolean isEditable() {
        return this.approvalStatus == CourseVersionApprovalStatus.DRAFT
                || this.approvalStatus == CourseVersionApprovalStatus.REJECTED;
    }

    public void updateMetadata(
            String name,
            String description,
            Category category,
            String targetAudience,
            byte difficultyLevel,
            Instant now
    ) {
        this.name = name.trim();
        this.description = description.trim();
        this.category = category;
        this.targetAudience = targetAudience.trim();
        this.difficultyLevel = difficultyLevel;
        this.updatedAt = now;
    }

    public void setCourseImageMedia(MediaFile courseImageMedia, Instant now) {
        this.courseImageMedia = courseImageMedia;
        this.updatedAt = now;
    }

    public void updateTotalRequiredLessonXp(int totalRequiredLessonXp, Instant now) {
        this.totalRequiredLessonXp = totalRequiredLessonXp;
        this.updatedAt = now;
    }

    public void submitForApproval(int totalRequiredLessonXp, Instant now) {
        this.approvalStatus = CourseVersionApprovalStatus.PENDING;
        this.totalRequiredLessonXp = totalRequiredLessonXp;
        this.submittedAt = now;
        this.reviewedByAdmin = null;
        this.reviewedAt = null;
        this.rejectionReason = null;
        this.updatedAt = now;
    }

    public void approve(User admin, int totalRequiredLessonXp, Instant now) {
        Instant effectiveReviewedAt = (this.submittedAt != null && now.isBefore(this.submittedAt))
                ? this.submittedAt
                : now;
        this.approvalStatus = CourseVersionApprovalStatus.APPROVED_PUBLISHED;
        this.totalRequiredLessonXp = totalRequiredLessonXp;
        this.reviewedByAdmin = admin;
        this.reviewedAt = effectiveReviewedAt;
        this.rejectionReason = null;
        this.updatedAt = effectiveReviewedAt;
    }

    public void archivePublished(Instant now) {
        this.approvalStatus = CourseVersionApprovalStatus.ARCHIVED_PUBLISHED;
        this.updatedAt = now;
    }

    public void reject(User admin, String reason, Instant now) {
        Instant effectiveReviewedAt = (this.submittedAt != null && now.isBefore(this.submittedAt))
                ? this.submittedAt
                : now;
        this.approvalStatus = CourseVersionApprovalStatus.REJECTED;
        this.reviewedByAdmin = admin;
        this.reviewedAt = effectiveReviewedAt;
        this.rejectionReason = reason.trim();
        this.updatedAt = effectiveReviewedAt;
    }

    public Long getId() { return id; }
    public Course getCourse() { return course; }
    public int getVersionNumber() { return versionNumber; }
    public CourseVersionApprovalStatus getApprovalStatus() { return approvalStatus; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public Category getCategory() { return category; }
    public String getTargetAudience() { return targetAudience; }
    public byte getDifficultyLevel() { return difficultyLevel; }
    public MediaFile getCourseImageMedia() { return courseImageMedia; }
    public int getTotalRequiredLessonXp() { return totalRequiredLessonXp; }
    public Instant getSubmittedAt() { return submittedAt; }
    public User getReviewedByAdmin() { return reviewedByAdmin; }
    public Instant getReviewedAt() { return reviewedAt; }
    public String getRejectionReason() { return rejectionReason; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
