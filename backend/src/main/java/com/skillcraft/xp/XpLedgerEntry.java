package com.skillcraft.xp;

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
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "xp_ledger_entries", schema = "dbo")
public class XpLedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "activity_xp_state_id", nullable = false)
    private StudentActivityXpState activityXpState;

    @Column(name = "activity_seq", nullable = false)
    private int activitySeq;

    @Column(name = "idempotency_key", nullable = false, length = 160, unique = true)
    private String idempotencyKey;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_cycle_id", nullable = false)
    private EnrollmentCycle enrollmentCycle;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 25)
    private XpActivityType activityType;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "lesson_key")
    private UUID lessonKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_reason", nullable = false, length = 40)
    private XpEventReason eventReason;

    @Column(name = "xp_delta", nullable = false)
    private int xpDelta;

    @Column(name = "resulting_net_xp", nullable = false)
    private int resultingNetXp;

    @Column(name = "reference_attempt_id")
    private Long referenceAttemptId;

    @Column(name = "reference_audit_log_id")
    private Long referenceAuditLogId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected XpLedgerEntry() {
    }

    public XpLedgerEntry(
            StudentActivityXpState state,
            int activitySeq,
            String idempotencyKey,
            EnrollmentCycle cycle,
            XpEventReason eventReason,
            int xpDelta,
            int resultingNetXp,
            Long referenceAttemptId,
            Long referenceAuditLogId,
            Instant now
    ) {
        this.activityXpState = state;
        this.activitySeq = activitySeq;
        this.idempotencyKey = idempotencyKey;
        this.studentId = state.getStudentId();
        this.enrollment = state.getEnrollment();
        this.enrollmentCycle = cycle;
        this.courseId = state.getCourseId();
        this.activityType = state.getActivityType();
        this.lessonKey = state.getLessonKey();
        this.eventReason = eventReason;
        this.xpDelta = xpDelta;
        this.resultingNetXp = resultingNetXp;
        this.referenceAttemptId = referenceAttemptId;
        this.referenceAuditLogId = referenceAuditLogId;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public StudentActivityXpState getActivityXpState() { return activityXpState; }
    public int getActivitySeq() { return activitySeq; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Long getStudentId() { return studentId; }
    public Enrollment getEnrollment() { return enrollment; }
    public EnrollmentCycle getEnrollmentCycle() { return enrollmentCycle; }
    public Long getCourseId() { return courseId; }
    public XpActivityType getActivityType() { return activityType; }
    public UUID getLessonKey() { return lessonKey; }
    public XpEventReason getEventReason() { return eventReason; }
    public int getXpDelta() { return xpDelta; }
    public int getResultingNetXp() { return resultingNetXp; }
    public Long getReferenceAttemptId() { return referenceAttemptId; }
    public Long getReferenceAuditLogId() { return referenceAuditLogId; }
    public Instant getCreatedAt() { return createdAt; }
}
