package com.skillcraft.rating;

import com.skillcraft.course.Course;
import com.skillcraft.course.CourseRepository;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.enrollment.EnrollmentStatus;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.rating.dto.CourseRatingResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourseRatingService {

    private final CourseRatingRepository ratingRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final CourseRepository courseRepository;

    public CourseRatingService(
            CourseRatingRepository ratingRepository,
            EnrollmentRepository enrollmentRepository,
            CourseRepository courseRepository
    ) {
        this.ratingRepository = ratingRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.courseRepository = courseRepository;
    }

    /**
     * FR-RATE-01..05: Submit a one-time immutable 1..10 rating after completing a course,
     * and atomically recalculate courses.average_rating & courses.rating_count.
     */
    @Transactional
    public CourseRatingResponse submitRating(Long studentId, Long courseId, int ratingValue) {
        if (ratingValue < 1 || ratingValue > 10) {
            throw DomainExceptions.badRequest("INVALID_RATING_VALUE", "Course rating must be between 1 and 10.");
        }

        Enrollment enrollment = enrollmentRepository.findDetailedByStudentIdAndCourseId(studentId, courseId)
                .orElseThrow(() -> DomainExceptions.forbidden(
                        "COURSE_NOT_COMPLETED",
                        "You must complete this course before submitting a rating."
                ));

        if (enrollment.getStatus() != EnrollmentStatus.COMPLETED) {
            throw DomainExceptions.forbidden(
                    "COURSE_NOT_COMPLETED",
                    "You can only rate a course after completing it."
            );
        }

        if (ratingRepository.existsByStudentIdAndCourseId(studentId, courseId)) {
            throw DomainExceptions.conflict(
                    "COURSE_ALREADY_RATED",
                    "You have already submitted a rating for this course. Ratings cannot be modified."
            );
        }

        Instant now = Instant.now();
        Course course = enrollment.getCourse();

        CourseRating saved = ratingRepository.saveAndFlush(new CourseRating(
                enrollment.getStudent(),
                course,
                enrollment,
                (byte) ratingValue,
                now
        ));

        long count = ratingRepository.countByCourseId(course.getId());
        Long sum = ratingRepository.sumRatingsByCourseId(course.getId());
        BigDecimal average = BigDecimal.valueOf(sum != null ? sum : ratingValue)
                .divide(BigDecimal.valueOf(Math.max(count, 1L)), 2, RoundingMode.HALF_UP);

        course.updateRatingSummary(average, (int) count, now);
        courseRepository.saveAndFlush(course);

        return new CourseRatingResponse(
                saved.getId(),
                course.getId(),
                Byte.toUnsignedInt(saved.getRating()),
                course.getAverageRating(),
                course.getRatingCount(),
                saved.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public CourseRatingResponse getMyRating(Long studentId, Long courseId) {
        CourseRating rating = ratingRepository.findByStudentIdAndCourseId(studentId, courseId)
                .orElseThrow(() -> DomainExceptions.notFound("RATING_NOT_FOUND", "You have not rated this course yet."));
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> DomainExceptions.notFound("COURSE_NOT_FOUND", "Course not found."));
        return new CourseRatingResponse(
                rating.getId(),
                course.getId(),
                Byte.toUnsignedInt(rating.getRating()),
                course.getAverageRating(),
                course.getRatingCount(),
                rating.getCreatedAt()
        );
    }
}
