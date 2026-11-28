package com.skillcraft.course;

import com.skillcraft.media.MediaFile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "learning_materials", schema = "dbo")
public class LearningMaterial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_version_id", nullable = false)
    private CourseVersion courseVersion;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", length = 1000)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "media_file_id", nullable = false)
    private MediaFile mediaFile;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected LearningMaterial() {
    }

    public LearningMaterial(
            CourseVersion courseVersion,
            String title,
            String description,
            MediaFile mediaFile,
            int displayOrder,
            Instant now
    ) {
        this.courseVersion = courseVersion;
        this.title = title.trim();
        this.description = trimNullable(description);
        this.mediaFile = mediaFile;
        this.displayOrder = displayOrder;
        this.createdAt = now;
    }

    public void updateMetadata(String title, String description) {
        this.title = title.trim();
        this.description = trimNullable(description);
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }

    private static String trimNullable(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public Long getId() { return id; }
    public CourseVersion getCourseVersion() { return courseVersion; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public MediaFile getMediaFile() { return mediaFile; }
    public int getDisplayOrder() { return displayOrder; }
    public Instant getCreatedAt() { return createdAt; }
}
