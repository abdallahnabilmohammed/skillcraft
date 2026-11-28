package com.skillcraft.xp;

import com.skillcraft.enrollment.Enrollment;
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
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "student_activity_xp_states", schema = "dbo")
public class StudentActivityXpState {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 25)
    private XpActivityType activityType;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "lesson_key")
    private UUID lessonKey;

    @Column(name = "current_net_xp", nullable = false)
    private int currentNetXp;

    @Column(name = "last_activity_seq", nullable = false)
    private int lastActivitySeq;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudentActivityXpState() {
    }

    public StudentActivityXpState(
            Enrollment enrollment,
            XpActivityType activityType,
            UUID lessonKey,
            Instant now
    ) {
        this.studentId = enrollment.getStudent().getId();
        this.enrollment = enrollment;
        this.courseId = enrollment.getCourse().getId();
        this.activityType = activityType;
        this.lessonKey = lessonKey;
        this.currentNetXp = 0;
        this.lastActivitySeq = 0;
        this.updatedAt = now;
    }

    public int applyCredit(Instant now) {
        this.currentNetXp = this.activityType.fixedXp();
        this.lastActivitySeq++;
        this.updatedAt = now;
        return this.lastActivitySeq;
    }

    public int applyDeduction(Instant now) {
        this.currentNetXp = 0;
        this.lastActivitySeq++;
        this.updatedAt = now;
        return this.lastActivitySeq;
    }

    public Long getId() { return id; }
    public Long getStudentId() { return studentId; }
    public Enrollment getEnrollment() { return enrollment; }
    public Long getCourseId() { return courseId; }
    public XpActivityType getActivityType() { return activityType; }
    public UUID getLessonKey() { return lessonKey; }
    public int getCurrentNetXp() { return currentNetXp; }
    public int getLastActivitySeq() { return lastActivitySeq; }
    public long getVersion() { return version; }
    public Instant getUpdatedAt() { return updatedAt; }
}
