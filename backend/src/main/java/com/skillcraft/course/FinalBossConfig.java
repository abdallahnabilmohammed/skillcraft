package com.skillcraft.course;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "final_boss_configs", schema = "dbo")
public class FinalBossConfig {

    @Id
    @Column(name = "course_version_id")
    private Long courseVersionId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "course_version_id", nullable = false)
    private CourseVersion courseVersion;

    @Column(name = "questions_per_model", nullable = false)
    private int questionsPerModel;

    @Column(name = "passing_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal passingPercentage;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FinalBossConfig() {
    }

    public FinalBossConfig(
            CourseVersion courseVersion,
            int questionsPerModel,
            BigDecimal passingPercentage,
            Instant now
    ) {
        this.courseVersion = courseVersion;
        this.questionsPerModel = questionsPerModel;
        this.passingPercentage = passingPercentage;
        this.updatedAt = now;
    }

    public void update(int questionsPerModel, BigDecimal passingPercentage, Instant now) {
        this.questionsPerModel = questionsPerModel;
        this.passingPercentage = passingPercentage;
        this.updatedAt = now;
    }

    public Long getCourseVersionId() { return courseVersionId; }
    public CourseVersion getCourseVersion() { return courseVersion; }
    public int getQuestionsPerModel() { return questionsPerModel; }
    public BigDecimal getPassingPercentage() { return passingPercentage; }
    public Instant getUpdatedAt() { return updatedAt; }
}
