package com.skillcraft.course;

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
@Table(name = "assessments", schema = "dbo")
public class Assessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_version_id", nullable = false)
    private CourseVersion courseVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "assessment_type", nullable = false, length = 25)
    private AssessmentType assessmentType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lesson_id")
    private Lesson lesson;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "lesson_key")
    private UUID lessonKey;

    @Column(name = "model_slot")
    private Byte modelSlot;

    @Column(name = "passing_correct_count")
    private Integer passingCorrectCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Assessment() {
    }

    public static Assessment lessonCheck(CourseVersion version, Lesson lesson, Instant now) {
        Assessment a = new Assessment();
        a.courseVersion = version;
        a.assessmentType = AssessmentType.LESSON_CHECK;
        a.lesson = lesson;
        a.lessonKey = lesson.getLessonKey();
        a.passingCorrectCount = 4;
        a.createdAt = now;
        a.updatedAt = now;
        return a;
    }

    public static Assessment lessonExercise(
            CourseVersion version,
            Lesson lesson,
            int passingCorrectCount,
            Instant now
    ) {
        Assessment a = new Assessment();
        a.courseVersion = version;
        a.assessmentType = AssessmentType.LESSON_EXERCISE;
        a.lesson = lesson;
        a.lessonKey = lesson.getLessonKey();
        a.passingCorrectCount = passingCorrectCount;
        a.createdAt = now;
        a.updatedAt = now;
        return a;
    }

    public static Assessment finalBossModel(CourseVersion version, byte modelSlot, Instant now) {
        Assessment a = new Assessment();
        a.courseVersion = version;
        a.assessmentType = AssessmentType.FINAL_BOSS_MODEL;
        a.modelSlot = modelSlot;
        a.createdAt = now;
        a.updatedAt = now;
        return a;
    }

    public void updatePassingCorrectCount(int passingCorrectCount, Instant now) {
        this.passingCorrectCount = passingCorrectCount;
        this.updatedAt = now;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public CourseVersion getCourseVersion() { return courseVersion; }
    public AssessmentType getAssessmentType() { return assessmentType; }
    public Lesson getLesson() { return lesson; }
    public UUID getLessonKey() { return lessonKey; }
    public Byte getModelSlot() { return modelSlot; }
    public Integer getPassingCorrectCount() { return passingCorrectCount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
