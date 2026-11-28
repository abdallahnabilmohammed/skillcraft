package com.skillcraft.gradebook;

import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.learning.AssessmentAttempt;
import com.skillcraft.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "grade_audit_logs", schema = "dbo")
public class GradeAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attempt_id", nullable = false)
    private AssessmentAttempt attempt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_user_id", nullable = false)
    private User actorUser;

    @Column(name = "old_correct_count", nullable = false)
    private int oldCorrectCount;

    @Column(name = "new_correct_count", nullable = false)
    private int newCorrectCount;

    @Column(name = "old_score_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal oldScorePercentage;

    @Column(name = "new_score_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal newScorePercentage;

    @Column(name = "old_passed", nullable = false)
    private boolean oldPassed;

    @Column(name = "new_passed", nullable = false)
    private boolean newPassed;

    @Column(name = "reason", length = 1000)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected GradeAuditLog() {
    }

    public GradeAuditLog(
            AssessmentAttempt attempt,
            Enrollment enrollment,
            User actorUser,
            int oldCorrectCount,
            int newCorrectCount,
            BigDecimal oldScorePercentage,
            BigDecimal newScorePercentage,
            boolean oldPassed,
            boolean newPassed,
            String reason,
            Instant now
    ) {
        this.attempt = attempt;
        this.enrollment = enrollment;
        this.actorUser = actorUser;
        this.oldCorrectCount = oldCorrectCount;
        this.newCorrectCount = newCorrectCount;
        this.oldScorePercentage = oldScorePercentage;
        this.newScorePercentage = newScorePercentage;
        this.oldPassed = oldPassed;
        this.newPassed = newPassed;
        this.reason = (reason == null || reason.isBlank()) ? null : reason.trim();
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public AssessmentAttempt getAttempt() { return attempt; }
    public Enrollment getEnrollment() { return enrollment; }
    public User getActorUser() { return actorUser; }
    public int getOldCorrectCount() { return oldCorrectCount; }
    public int getNewCorrectCount() { return newCorrectCount; }
    public BigDecimal getOldScorePercentage() { return oldScorePercentage; }
    public BigDecimal getNewScorePercentage() { return newScorePercentage; }
    public boolean isOldPassed() { return oldPassed; }
    public boolean isNewPassed() { return newPassed; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
