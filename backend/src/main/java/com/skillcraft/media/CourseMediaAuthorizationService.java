package com.skillcraft.media;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Fast, indexed authorization checks for enrolled student access to COURSE_VIDEO and LEARNING_MATERIAL
 * files (FR-LEARN-01..02). Only students with IN_PROGRESS or COMPLETED enrollments may access course media.
 */
@Service
public class CourseMediaAuthorizationService {

    private final JdbcTemplate jdbcTemplate;

    public CourseMediaAuthorizationService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean canStudentAccessCourseVideo(Long studentId, Long mediaFileId) {
        Integer found = jdbcTemplate.queryForObject(
                """
                SELECT CASE WHEN EXISTS (
                    SELECT 1
                      FROM dbo.enrollments e
                      INNER JOIN dbo.courses c ON c.id = e.course_id
                      INNER JOIN dbo.lessons l
                              ON l.course_version_id = CASE
                                     WHEN e.status = 'COMPLETED' AND e.completed_course_version_id IS NOT NULL
                                         THEN e.completed_course_version_id
                                     ELSE c.current_published_version_id
                                 END
                     WHERE e.student_id = ?
                       AND e.status IN ('IN_PROGRESS', 'COMPLETED')
                       AND l.video_media_id = ?
                ) THEN 1 ELSE 0 END
                """,
                Integer.class,
                studentId,
                mediaFileId
        );
        return Integer.valueOf(1).equals(found);
    }

    public boolean canStudentAccessLearningMaterial(Long studentId, Long mediaFileId) {
        Integer found = jdbcTemplate.queryForObject(
                """
                SELECT CASE WHEN EXISTS (
                    SELECT 1
                      FROM dbo.enrollments e
                      INNER JOIN dbo.courses c ON c.id = e.course_id
                      INNER JOIN dbo.learning_materials lm
                              ON lm.course_version_id = CASE
                                     WHEN e.status = 'COMPLETED' AND e.completed_course_version_id IS NOT NULL
                                         THEN e.completed_course_version_id
                                     ELSE c.current_published_version_id
                                 END
                     WHERE e.student_id = ?
                       AND e.status IN ('IN_PROGRESS', 'COMPLETED')
                       AND lm.media_file_id = ?
                ) THEN 1 ELSE 0 END
                """,
                Integer.class,
                studentId,
                mediaFileId
        );
        return Integer.valueOf(1).equals(found);
    }

    /**
     * M5.3: Enrolled students (NOT_STARTED, IN_PROGRESS, COMPLETED) retain cover image access
     * even when a course is later UNPUBLISHED.
     */
    public boolean canStudentAccessCourseImage(Long studentId, Long mediaFileId) {
        Integer found = jdbcTemplate.queryForObject(
                """
                SELECT CASE WHEN EXISTS (
                    SELECT 1
                      FROM dbo.enrollments e
                      INNER JOIN dbo.courses c ON c.id = e.course_id
                      INNER JOIN dbo.course_versions cv
                              ON cv.id = CASE
                                     WHEN e.status = 'COMPLETED' AND e.completed_course_version_id IS NOT NULL
                                         THEN e.completed_course_version_id
                                     ELSE c.current_published_version_id
                                 END
                     WHERE e.student_id = ?
                       AND e.status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED')
                       AND cv.course_image_media_id = ?
                ) THEN 1 ELSE 0 END
                """,
                Integer.class,
                studentId,
                mediaFileId
        );
        return Integer.valueOf(1).equals(found);
    }

    /**
     * M5.3: Only currently active avatar files belonging to ACTIVE, email-verified, APPROVED instructors
     * are readable by other authenticated users (blocks unapproved/rejected/deactivated and orphaned uploads).
     */
    public boolean isActiveApprovedInstructorAvatar(Long mediaFileId) {
        Integer found = jdbcTemplate.queryForObject(
                """
                SELECT CASE WHEN EXISTS (
                    SELECT 1
                      FROM dbo.instructor_profiles ip
                      INNER JOIN dbo.users u ON u.id = ip.user_id
                     WHERE ip.avatar_media_id = ?
                       AND ip.approval_status = 'APPROVED'
                       AND u.account_status = 'ACTIVE'
                       AND u.email_verified = ?
                ) THEN 1 ELSE 0 END
                """,
                Integer.class,
                mediaFileId,
                Boolean.TRUE
        );
        return Integer.valueOf(1).equals(found);
    }

    /**
     * M5.3: Instructors may view the active avatar of students who have a pending or active/completed
     * enrollment in one of the instructor's courses.
     */
    public boolean canInstructorAccessStudentAvatar(Long instructorId, Long mediaFileId) {
        Integer found = jdbcTemplate.queryForObject(
                """
                SELECT CASE WHEN EXISTS (
                    SELECT 1
                      FROM dbo.student_profiles sp
                      INNER JOIN dbo.enrollments e ON e.student_id = sp.user_id
                      INNER JOIN dbo.courses c ON c.id = e.course_id
                     WHERE sp.avatar_media_id = ?
                       AND c.instructor_id = ?
                       AND e.status IN ('PENDING', 'NOT_STARTED', 'IN_PROGRESS', 'COMPLETED')
                ) THEN 1 ELSE 0 END
                """,
                Integer.class,
                mediaFileId,
                instructorId
        );
        return Integer.valueOf(1).equals(found);
    }
}
