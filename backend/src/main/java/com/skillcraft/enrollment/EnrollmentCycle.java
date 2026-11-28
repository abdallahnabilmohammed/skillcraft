package com.skillcraft.enrollment;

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

@Entity
@Table(name = "enrollment_cycles", schema = "dbo")
public class EnrollmentCycle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @Column(name = "cycle_number", nullable = false)
    private int cycleNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EnrollmentCycleStatus status;

    @Column(name = "final_boss_attempts_used", nullable = false)
    private byte finalBossAttemptsUsed;

    @Column(name = "used_model_slot_1", nullable = false)
    private boolean usedModelSlot1;

    @Column(name = "used_model_slot_2", nullable = false)
    private boolean usedModelSlot2;

    @Column(name = "used_model_slot_3", nullable = false)
    private boolean usedModelSlot3;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected EnrollmentCycle() {
    }

    public EnrollmentCycle(Enrollment enrollment, int cycleNumber, Instant now) {
        this.enrollment = enrollment;
        this.cycleNumber = cycleNumber;
        this.status = EnrollmentCycleStatus.ACTIVE;
        this.finalBossAttemptsUsed = 0;
        this.usedModelSlot1 = false;
        this.usedModelSlot2 = false;
        this.usedModelSlot3 = false;
        this.startedAt = now;
    }

    public Long getId() { return id; }
    public Enrollment getEnrollment() { return enrollment; }
    public int getCycleNumber() { return cycleNumber; }
    public EnrollmentCycleStatus getStatus() { return status; }
    public byte getFinalBossAttemptsUsed() { return finalBossAttemptsUsed; }
    public boolean isUsedModelSlot1() { return usedModelSlot1; }
    public boolean isUsedModelSlot2() { return usedModelSlot2; }
    public boolean isUsedModelSlot3() { return usedModelSlot3; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getEndedAt() { return endedAt; }
    public long getVersion() { return version; }
}
