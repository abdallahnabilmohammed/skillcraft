package com.skillcraft.course;

import com.skillcraft.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "favorite_courses", schema = "dbo")
public class FavoriteCourse {

    @EmbeddedId
    private FavoriteCourseId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("studentId")
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("courseId")
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FavoriteCourse() {
    }

    public FavoriteCourse(User student, Course course, Instant now) {
        this.id = new FavoriteCourseId(student.getId(), course.getId());
        this.student = student;
        this.course = course;
        this.createdAt = now;
    }

    public FavoriteCourseId getId() { return id; }
    public User getStudent() { return student; }
    public Course getCourse() { return course; }
    public Instant getCreatedAt() { return createdAt; }
}
