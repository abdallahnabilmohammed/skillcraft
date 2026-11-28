package com.skillcraft.course;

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
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "courses", schema = "dbo")
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instructor_id", nullable = false)
    private User instructor;

    @Enumerated(EnumType.STRING)
    @Column(name = "publication_status", nullable = false, length = 20)
    private CoursePublicationStatus publicationStatus;

    @Column(name = "current_published_version_id")
    private Long currentPublishedVersionId;

    @Column(name = "has_ever_been_published", nullable = false)
    private boolean hasEverBeenPublished;

    @Column(name = "average_rating", precision = 4, scale = 2)
    private BigDecimal averageRating;

    @Column(name = "rating_count", nullable = false)
    private int ratingCount;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "unpublished_at")
    private Instant unpublishedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Course() {
    }

    public Course(User instructor, Instant now) {
        this.instructor = instructor;
        this.publicationStatus = CoursePublicationStatus.DRAFT_ONLY;
        this.hasEverBeenPublished = false;
        this.ratingCount = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void publishInitialVersion(Long versionId, Instant now) {
        this.publicationStatus = CoursePublicationStatus.PUBLISHED;
        this.currentPublishedVersionId = versionId;
        this.hasEverBeenPublished = true;
        this.publishedAt = now;
        this.unpublishedAt = null;
        this.updatedAt = now;
    }

    public void updateCurrentPublishedVersion(Long versionId, Instant now) {
        this.currentPublishedVersionId = versionId;
        this.updatedAt = now;
    }

    public void unpublish(Instant now) {
        this.publicationStatus = CoursePublicationStatus.UNPUBLISHED;
        this.unpublishedAt = now;
        this.updatedAt = now;
    }

    public void republish(Instant now) {
        this.publicationStatus = CoursePublicationStatus.PUBLISHED;
        this.unpublishedAt = null;
        this.updatedAt = now;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public void updateRatingSummary(BigDecimal averageRating, int ratingCount, Instant now) {
        this.averageRating = averageRating;
        this.ratingCount = ratingCount;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public User getInstructor() { return instructor; }
    public CoursePublicationStatus getPublicationStatus() { return publicationStatus; }
    public Long getCurrentPublishedVersionId() { return currentPublishedVersionId; }
    public boolean isHasEverBeenPublished() { return hasEverBeenPublished; }
    public BigDecimal getAverageRating() { return averageRating; }
    public int getRatingCount() { return ratingCount; }
    public Instant getPublishedAt() { return publishedAt; }
    public Instant getUnpublishedAt() { return unpublishedAt; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
