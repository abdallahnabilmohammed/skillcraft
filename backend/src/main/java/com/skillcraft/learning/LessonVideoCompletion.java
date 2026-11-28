package com.skillcraft.learning;

import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.Lesson;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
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
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "lesson_video_completions", schema = "dbo")
public class LessonVideoCompletion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_cycle_id", nullable = false)
    private EnrollmentCycle enrollmentCycle;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_version_id", nullable = false)
    private CourseVersion courseVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false)
    private Lesson lesson;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "lesson_key", nullable = false)
    private UUID lessonKey;

    @Column(name = "completed_at", nullable = false, updatable = false)
    private Instant completedAt;

    protected LessonVideoCompletion() {
    }

    public LessonVideoCompletion(
            Enrollment enrollment,
            EnrollmentCycle enrollmentCycle,
            CourseVersion courseVersion,
            Lesson lesson,
            Instant now
    ) {
        this.enrollment = enrollment;
        this.enrollmentCycle = enrollmentCycle;
        this.courseId = enrollment.getCourse().getId();
        this.courseVersion = courseVersion;
        this.lesson = lesson;
        this.lessonKey = lesson.getLessonKey();
        this.completedAt = now;
    }

    public Long getId() { return id; }
    public Enrollment getEnrollment() { return enrollment; }
    public EnrollmentCycle getEnrollmentCycle() { return enrollmentCycle; }
    public Long getCourseId() { return courseId; }
    public CourseVersion getCourseVersion() { return courseVersion; }
    public Lesson getLesson() { return lesson; }
    public UUID getLessonKey() { return lessonKey; }
    public Instant getCompletedAt() { return completedAt; }
}
