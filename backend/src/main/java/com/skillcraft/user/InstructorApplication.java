package com.skillcraft.user;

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
@Table(name = "instructor_applications", schema = "dbo")
public class InstructorApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "instructor_user_id", nullable = false)
    private User instructor;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ApplicationStatus status;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_admin_id")
    private User reviewedByAdmin;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    protected InstructorApplication() {
    }

    public InstructorApplication(User instructor, Instant submittedAt) {
        this.instructor = instructor;
        this.status = ApplicationStatus.PENDING;
        this.submittedAt = submittedAt;
    }

    public void approve(User admin, Instant now) {
        this.status = ApplicationStatus.APPROVED;
        this.reviewedByAdmin = admin;
        this.reviewedAt = now;
        this.rejectionReason = null;
    }

    public void reject(User admin, String reason, Instant now) {
        this.status = ApplicationStatus.REJECTED;
        this.reviewedByAdmin = admin;
        this.reviewedAt = now;
        this.rejectionReason = reason.trim();
    }

    public Long getId() { return id; }
    public User getInstructor() { return instructor; }
    public ApplicationStatus getStatus() { return status; }
    public Instant getSubmittedAt() { return submittedAt; }
    public User getReviewedByAdmin() { return reviewedByAdmin; }
    public Instant getReviewedAt() { return reviewedAt; }
    public String getRejectionReason() { return rejectionReason; }
}
