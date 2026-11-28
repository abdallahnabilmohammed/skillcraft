package com.skillcraft.learning;

import com.skillcraft.course.Assessment;
import com.skillcraft.course.AssessmentType;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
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
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "assessment_attempts", schema = "dbo")
public class AssessmentAttempt {

    private static final BigDecimal HUNDRED = new BigDecimal("100.00");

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
    @JoinColumn(name = "assessment_id", nullable = false)
    private Assessment assessment;

    @Enumerated(EnumType.STRING)
    @Column(name = "assessment_type", nullable = false, length = 25)
    private AssessmentType assessmentType;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "lesson_key")
    private UUID lessonKey;

    @Column(name = "model_slot")
    private Byte modelSlot;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber;

    @Column(name = "is_review_practice", nullable = false)
    private boolean reviewPractice;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AttemptStatus status;

    @Column(name = "total_questions", nullable = false)
    private int totalQuestions;

    @Column(name = "passing_correct_count_snapshot")
    private Integer passingCorrectCountSnapshot;

    @Column(name = "passing_percentage_snapshot", precision = 5, scale = 2)
    private BigDecimal passingPercentageSnapshot;

    @Column(name = "auto_correct_count")
    private Integer autoCorrectCount;

    @Column(name = "effective_correct_count")
    private Integer effectiveCorrectCount;

    @Column(name = "effective_score_percentage", precision = 5, scale = 2)
    private BigDecimal effectiveScorePercentage;

    @Column(name = "passed")
    private Boolean passed;

    @Column(name = "is_grade_overridden", nullable = false)
    private boolean gradeOverridden;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected AssessmentAttempt() {
    }

    public static AssessmentAttempt submittedLessonAssessment(
            Enrollment enrollment,
            EnrollmentCycle cycle,
            CourseVersion version,
            Assessment assessment,
            int attemptNumber,
            boolean reviewPractice,
            int totalQuestions,
            int passingCorrectCountSnapshot,
            int correctCount,
            Instant now
    ) {
        AssessmentAttempt a = new AssessmentAttempt();
        a.enrollment = enrollment;
        a.enrollmentCycle = cycle;
        a.courseId = enrollment.getCourse().getId();
        a.courseVersion = version;
        a.assessment = assessment;
        a.assessmentType = assessment.getAssessmentType();
        a.lessonKey = assessment.getLessonKey();
        a.modelSlot = null;
        a.attemptNumber = attemptNumber;
        a.reviewPractice = reviewPractice;
        a.status = AttemptStatus.SUBMITTED;
        a.totalQuestions = totalQuestions;
        a.passingCorrectCountSnapshot = passingCorrectCountSnapshot;
        a.passingPercentageSnapshot = null;
        a.autoCorrectCount = correctCount;
        a.effectiveCorrectCount = correctCount;
        a.effectiveScorePercentage = computePercentage(correctCount, totalQuestions);
        a.passed = correctCount >= passingCorrectCountSnapshot;
        a.gradeOverridden = false;
        a.startedAt = now;
        a.submittedAt = now;
        return a;
    }

    public static AssessmentAttempt startedFinalBossAttempt(
            Enrollment enrollment,
            EnrollmentCycle cycle,
            CourseVersion version,
            Assessment bossModelAssessment,
            int attemptNumber,
            int totalQuestions,
            BigDecimal passingPercentageSnapshot,
            Instant now
    ) {
        AssessmentAttempt a = new AssessmentAttempt();
        a.enrollment = enrollment;
        a.enrollmentCycle = cycle;
        a.courseId = enrollment.getCourse().getId();
        a.courseVersion = version;
        a.assessment = bossModelAssessment;
        a.assessmentType = AssessmentType.FINAL_BOSS_MODEL;
        a.lessonKey = null;
        a.modelSlot = bossModelAssessment.getModelSlot();
        a.attemptNumber = attemptNumber;
        a.reviewPractice = false;
        a.status = AttemptStatus.IN_PROGRESS;
        a.totalQuestions = totalQuestions;
        a.passingCorrectCountSnapshot = null;
        a.passingPercentageSnapshot = passingPercentageSnapshot;
        a.gradeOverridden = false;
        a.startedAt = now;
        return a;
    }

    public void submitFinalBoss(int correctCount, Instant now) {
        Instant effectiveSubmitted = now.isBefore(this.startedAt) ? this.startedAt : now;
        BigDecimal scorePct = computePercentage(correctCount, this.totalQuestions);
        this.status = AttemptStatus.SUBMITTED;
        this.autoCorrectCount = correctCount;
        this.effectiveCorrectCount = correctCount;
        this.effectiveScorePercentage = scorePct;
        this.passed = scorePct.compareTo(this.passingPercentageSnapshot) >= 0;
        this.submittedAt = effectiveSubmitted;
    }

    public void applyInstructorGradeOverride(int newCorrectCount) {
        BigDecimal newScorePct = computePercentage(newCorrectCount, this.totalQuestions);
        this.effectiveCorrectCount = newCorrectCount;
        this.effectiveScorePercentage = newScorePct;
        if (this.assessmentType == AssessmentType.FINAL_BOSS_MODEL) {
            this.passed = newScorePct.compareTo(this.passingPercentageSnapshot) >= 0;
        } else {
            this.passed = newCorrectCount >= this.passingCorrectCountSnapshot;
        }
        this.gradeOverridden = true;
    }

    public static BigDecimal computePercentage(int correctCount, int totalQuestions) {
        if (totalQuestions <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(correctCount)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(totalQuestions), 2, RoundingMode.HALF_UP);
    }

    public Long getId() { return id; }
    public Enrollment getEnrollment() { return enrollment; }
    public EnrollmentCycle getEnrollmentCycle() { return enrollmentCycle; }
    public Long getCourseId() { return courseId; }
    public CourseVersion getCourseVersion() { return courseVersion; }
    public Assessment getAssessment() { return assessment; }
    public AssessmentType getAssessmentType() { return assessmentType; }
    public UUID getLessonKey() { return lessonKey; }
    public Byte getModelSlot() { return modelSlot; }
    public int getAttemptNumber() { return attemptNumber; }
    public boolean isReviewPractice() { return reviewPractice; }
    public AttemptStatus getStatus() { return status; }
    public int getTotalQuestions() { return totalQuestions; }
    public Integer getPassingCorrectCountSnapshot() { return passingCorrectCountSnapshot; }
    public BigDecimal getPassingPercentageSnapshot() { return passingPercentageSnapshot; }
    public Integer getAutoCorrectCount() { return autoCorrectCount; }
    public Integer getEffectiveCorrectCount() { return effectiveCorrectCount; }
    public BigDecimal getEffectiveScorePercentage() { return effectiveScorePercentage; }
    public Boolean getPassed() { return passed; }
    public boolean isGradeOverridden() { return gradeOverridden; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getSubmittedAt() { return submittedAt; }
    public long getVersion() { return version; }
}
