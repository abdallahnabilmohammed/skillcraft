package com.skillcraft.rating;

import com.skillcraft.course.Course;
import com.skillcraft.enrollment.Enrollment;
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
import java.time.Instant;

/**
 * FR-RATE-01..04: One-time immutable 1..10 numeric rating submitted after course completion
 * (no written reviews in Release 1; row immutability enforced by TR_course_ratings_immutable).
 */
@Entity
@Table(name = "course_ratings", schema = "dbo")
public class CourseRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "enrollment_id", nullable = false)
    private Enrollment enrollment;

    @Column(name = "rating", nullable = false)
    private byte rating;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CourseRating() {
    }

    public CourseRating(User student, Course course, Enrollment enrollment, byte rating, Instant now) {
        this.student = student;
        this.course = course;
        this.enrollment = enrollment;
        this.rating = rating;
        this.createdAt = now;
    }

    public Long getId() { return id; }
    public User getStudent() { return student; }
    public Course getCourse() { return course; }
    public Enrollment getEnrollment() { return enrollment; }
    public byte getRating() { return rating; }
    public Instant getCreatedAt() { return createdAt; }
}
