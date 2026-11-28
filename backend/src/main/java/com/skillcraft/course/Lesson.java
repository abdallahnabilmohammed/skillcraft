package com.skillcraft.course;

import com.skillcraft.media.MediaFile;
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
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "lessons", schema = "dbo")
public class Lesson {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_version_id", nullable = false)
    private CourseVersion courseVersion;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "lesson_key", nullable = false)
    private UUID lessonKey;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", length = 2000)
    private String description;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "video_source_type", nullable = false, length = 20)
    private VideoSourceType videoSourceType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "video_media_id")
    private MediaFile videoMedia;

    @Enumerated(EnumType.STRING)
    @Column(name = "external_video_provider", length = 20)
    private ExternalVideoProvider externalVideoProvider;

    @Column(name = "external_video_id", length = 64)
    private String externalVideoId;

    @Column(name = "external_video_embed_url", length = 500)
    private String externalVideoEmbedUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Lesson() {
    }

    public static Lesson withUploadedVideo(
            CourseVersion courseVersion,
            UUID lessonKey,
            String title,
            String description,
            int displayOrder,
            MediaFile videoMedia,
            Instant now
    ) {
        Lesson lesson = new Lesson();
        lesson.courseVersion = courseVersion;
        lesson.lessonKey = lessonKey != null ? lessonKey : UUID.randomUUID();
        lesson.title = title.trim();
        lesson.description = trimNullable(description);
        lesson.displayOrder = displayOrder;
        lesson.videoSourceType = VideoSourceType.UPLOADED_FILE;
        lesson.videoMedia = videoMedia;
        lesson.createdAt = now;
        lesson.updatedAt = now;
        return lesson;
    }

    public static Lesson withExternalVideo(
            CourseVersion courseVersion,
            UUID lessonKey,
            String title,
            String description,
            int displayOrder,
            ExternalVideoProvider provider,
            String externalVideoId,
            String embedUrl,
            Instant now
    ) {
        Lesson lesson = new Lesson();
        lesson.courseVersion = courseVersion;
        lesson.lessonKey = lessonKey != null ? lessonKey : UUID.randomUUID();
        lesson.title = title.trim();
        lesson.description = trimNullable(description);
        lesson.displayOrder = displayOrder;
        lesson.videoSourceType = VideoSourceType.EXTERNAL_URL;
        lesson.externalVideoProvider = provider;
        lesson.externalVideoId = externalVideoId;
        lesson.externalVideoEmbedUrl = embedUrl;
        lesson.createdAt = now;
        lesson.updatedAt = now;
        return lesson;
    }

    public void updateTitleAndDescription(String title, String description, Instant now) {
        this.title = title.trim();
        this.description = trimNullable(description);
        this.updatedAt = now;
    }

    public void setDisplayOrder(int displayOrder, Instant now) {
        this.displayOrder = displayOrder;
        this.updatedAt = now;
    }

    public void setUploadedVideo(MediaFile videoMedia, Instant now) {
        this.videoSourceType = VideoSourceType.UPLOADED_FILE;
        this.videoMedia = videoMedia;
        this.externalVideoProvider = null;
        this.externalVideoId = null;
        this.externalVideoEmbedUrl = null;
        this.updatedAt = now;
    }

    public void setExternalVideo(
            ExternalVideoProvider provider,
            String externalVideoId,
            String embedUrl,
            Instant now
    ) {
        this.videoSourceType = VideoSourceType.EXTERNAL_URL;
        this.videoMedia = null;
        this.externalVideoProvider = provider;
        this.externalVideoId = externalVideoId;
        this.externalVideoEmbedUrl = embedUrl;
        this.updatedAt = now;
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
    public UUID getLessonKey() { return lessonKey; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public int getDisplayOrder() { return displayOrder; }
    public VideoSourceType getVideoSourceType() { return videoSourceType; }
    public MediaFile getVideoMedia() { return videoMedia; }
    public ExternalVideoProvider getExternalVideoProvider() { return externalVideoProvider; }
    public String getExternalVideoId() { return externalVideoId; }
    public String getExternalVideoEmbedUrl() { return externalVideoEmbedUrl; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
