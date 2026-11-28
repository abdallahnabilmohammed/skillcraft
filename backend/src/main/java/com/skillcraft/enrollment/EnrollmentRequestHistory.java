package com.skillcraft.enrollment;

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
import java.time.Instant;

@Entity
@Table(name = "enrollment_request_history", schema = "dbo")
public class EnrollmentRequestHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private EnrollmentHistoryEventType eventType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    private User actorUser;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected EnrollmentRequestHistory() {
    }

    public EnrollmentRequestHistory(
            Enrollment enrollment,
            EnrollmentHistoryEventType eventType,
            User actorUser,
            String notes,
            Instant now
    ) {
        this.enrollment = enrollment;
        this.eventType = eventType;
        this.actorUser = actorUser;
        this.notes = (notes == null || notes.isBlank()) ? null : notes.trim();
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public Enrollment getEnrollment() { return enrollment; }
    public EnrollmentHistoryEventType getEventType() { return eventType; }
    public User getActorUser() { return actorUser; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
}
