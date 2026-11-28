package com.skillcraft.enrollment;

import com.skillcraft.course.Course;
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
import java.math.RoundingMode;
import java.time.Instant;

@Entity
@Table(name = "enrollments", schema = "dbo")
public class Enrollment {

    private static final BigDecimal HUNDRED = new BigDecimal("100.00");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EnrollmentStatus status;

    @Column(name = "has_started", nullable = false)
    private boolean hasStarted;

    @Column(name = "active_cycle_number")
    private Integer activeCycleNumber;

    @Column(name = "current_course_xp", nullable = false)
    private int currentCourseXp;

    @Column(name = "progress_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal progressPercentage;

    @Column(name = "final_boss_unlocked", nullable = false)
    private boolean finalBossUnlocked;

    @Column(name = "grades_locked", nullable = false)
    private boolean gradesLocked;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "completed_course_version_id")
    private Long completedCourseVersionId;

    @Column(name = "completed_course_xp")
    private Integer completedCourseXp;

    @Column(name = "completed_final_boss_attempt_id")
    private Long completedFinalBossAttemptId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Enrollment() {
    }

    public Enrollment(User student, Course course, Instant now) {
        this.student = student;
        this.course = course;
        this.status = EnrollmentStatus.PENDING;
        this.hasStarted = false;
        this.currentCourseXp = 0;
        this.progressPercentage = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.finalBossUnlocked = false;
        this.gradesLocked = false;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markPendingRequest(Instant now) {
        this.status = EnrollmentStatus.PENDING;
        this.finalBossUnlocked = false;
        this.updatedAt = now;
    }

    public void cancelPending(Instant now) {
        this.status = EnrollmentStatus.CANCELLED;
        this.finalBossUnlocked = false;
        this.updatedAt = now;
    }

    public void rejectPending(Instant now) {
        this.status = EnrollmentStatus.REJECTED;
        this.finalBossUnlocked = false;
        this.updatedAt = now;
    }

    public void approveInitial(Instant now) {
        this.status = EnrollmentStatus.NOT_STARTED;
        this.finalBossUnlocked = false;
        this.updatedAt = now;
    }

    /**
     * FR-ENR-08: Restores a previously started enrollment to IN_PROGRESS, recalculating
     * progress percentage against the course's current published totalRequiredLessonXp.
     */
    public void approveAndRestoreInProgress(int currentTotalRequiredLessonXp, Instant now) {
        this.status = EnrollmentStatus.IN_PROGRESS;
        recalculateProgress(currentTotalRequiredLessonXp, now);
    }

    /**
     * Rev 3 Decision 5: Called AFTER Cycle 1 has been inserted and flushed in enrollment_cycles.
     */
    public void startAdventure(int cycleNumber, Instant now) {
        this.status = EnrollmentStatus.IN_PROGRESS;
        this.hasStarted = true;
        this.activeCycleNumber = cycleNumber;
        this.startedAt = now;
        this.finalBossUnlocked = false;
        this.updatedAt = now;
    }

    /**
     * FR-ENR-07: Unenroll from NOT_STARTED or IN_PROGRESS while preserving prior XP/progress/cycle.
     * Clears final_boss_unlocked to satisfy CK_enrollments_boss_unlock_gate.
     */
    public void unenroll(Instant now) {
        this.status = EnrollmentStatus.UNENROLLED;
        this.finalBossUnlocked = false;
        this.updatedAt = now;
    }

    public void updateActiveProgress(int activeCourseXp, int totalRequiredLessonXp, Instant now) {
        this.currentCourseXp = Math.max(0, activeCourseXp);
        recalculateProgress(totalRequiredLessonXp, now);
    }

    /**
     * P3-C3 & Rev 3 Decision 4: Permanently completes the enrollment, locks all grades,
     * and records completion snapshots. Protected thereafter by TR_enrollments_protect_completed.
     */
    public void completeCourse(Long versionId, int totalCompletedXp, Long passingBossAttemptId, Instant now) {
        Instant effectiveCompletedAt = (this.startedAt != null && now.isBefore(this.startedAt))
                ? this.startedAt
                : now;
        this.status = EnrollmentStatus.COMPLETED;
        this.currentCourseXp = totalCompletedXp;
        this.progressPercentage = HUNDRED;
        this.finalBossUnlocked = false;
        this.gradesLocked = true;
        this.completedAt = effectiveCompletedAt;
        this.completedCourseVersionId = versionId;
        this.completedCourseXp = totalCompletedXp;
        this.completedFinalBossAttemptId = passingBossAttemptId;
        this.updatedAt = effectiveCompletedAt;
    }

    /**
     * FR-EXAM-09..10: Resets active course progress upon 3rd Final Boss failure.
     * Must be called AFTER Cycle N+1 has been inserted and flushed in enrollment_cycles.
     */
    public void resetForNewCycle(int nextCycleNumber, Instant now) {
        this.activeCycleNumber = nextCycleNumber;
        this.currentCourseXp = 0;
        this.progressPercentage = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        this.finalBossUnlocked = false;
        this.updatedAt = now;
    }

    public void recalculateProgress(int totalRequiredLessonXp, Instant now) {
        if (totalRequiredLessonXp <= 0) {
            this.progressPercentage = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            this.finalBossUnlocked = false;
        } else if (this.currentCourseXp >= totalRequiredLessonXp) {
            this.progressPercentage = HUNDRED;
            this.finalBossUnlocked = (this.status == EnrollmentStatus.IN_PROGRESS);
        } else {
            BigDecimal pct = BigDecimal.valueOf(this.currentCourseXp)
                    .multiply(HUNDRED)
                    .divide(BigDecimal.valueOf(totalRequiredLessonXp), 2, RoundingMode.HALF_UP);
            this.progressPercentage = pct;
            this.finalBossUnlocked = false;
        }
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public User getStudent() { return student; }
    public Course getCourse() { return course; }
    public EnrollmentStatus getStatus() { return status; }
    public boolean isHasStarted() { return hasStarted; }
    public Integer getActiveCycleNumber() { return activeCycleNumber; }
    public int getCurrentCourseXp() { return currentCourseXp; }
    public BigDecimal getProgressPercentage() { return progressPercentage; }
    public boolean isFinalBossUnlocked() { return finalBossUnlocked; }
    public boolean isGradesLocked() { return gradesLocked; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public Long getCompletedCourseVersionId() { return completedCourseVersionId; }
    public Integer getCompletedCourseXp() { return completedCourseXp; }
    public Long getCompletedFinalBossAttemptId() { return completedFinalBossAttemptId; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
