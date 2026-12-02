package com.skillcraft.media;

import java.util.List;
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
        List<Integer> rows = jdbcTemplate.queryForList(
                """
                SELECT TOP 1 1
                  FROM dbo.enrollments e
                  INNER JOIN dbo.courses c ON c.id = e.course_id
                  INNER JOIN dbo.lessons l
                          ON l.course_version_id = CASE
                                 WHEN e.status = N'COMPLETED' AND e.completed_course_version_id IS NOT NULL
                                     THEN e.completed_course_version_id
                                 ELSE c.current_published_version_id
                             END
                 WHERE e.student_id = ?
                   AND e.status IN (N'IN_PROGRESS', N'COMPLETED')
                   AND l.video_media_id = ?
                """,
                Integer.class,
                studentId,
                mediaFileId
        );
        return !rows.isEmpty();
    }

    public boolean canStudentAccessLearningMaterial(Long studentId, Long mediaFileId) {
        List<Integer> rows = jdbcTemplate.queryForList(
                """
                SELECT TOP 1 1
                  FROM dbo.enrollments e
                  INNER JOIN dbo.courses c ON c.id = e.course_id
                  INNER JOIN dbo.learning_materials lm
                          ON lm.course_version_id = CASE
                                 WHEN e.status = N'COMPLETED' AND e.completed_course_version_id IS NOT NULL
                                     THEN e.completed_course_version_id
                                 ELSE c.current_published_version_id
                             END
                 WHERE e.student_id = ?
                   AND e.status IN (N'IN_PROGRESS', N'COMPLETED')
                   AND lm.media_file_id = ?
                """,
                Integer.class,
                studentId,
                mediaFileId
        );
        return !rows.isEmpty();
    }

    /**
     * M5.3: Enrolled students (NOT_STARTED, IN_PROGRESS, COMPLETED) retain cover image access
     * even when a course is later UNPUBLISHED.
     */
    public boolean canStudentAccessCourseImage(Long studentId, Long mediaFileId) {
        List<Integer> rows = jdbcTemplate.queryForList(
                """
                SELECT TOP 1 1
                  FROM dbo.enrollments e
                  INNER JOIN dbo.courses c ON c.id = e.course_id
                  INNER JOIN dbo.course_versions cv
                          ON cv.id = CASE
                                 WHEN e.status = N'COMPLETED' AND e.completed_course_version_id IS NOT NULL
                                     THEN e.completed_course_version_id
                                 ELSE c.current_published_version_id
                             END
                 WHERE e.student_id = ?
                   AND e.status IN (N'NOT_STARTED', N'IN_PROGRESS', N'COMPLETED')
                   AND cv.course_image_media_id = ?
                """,
                Integer.class,
                studentId,
                mediaFileId
        );
        return !rows.isEmpty();
    }

    /**
     * M5.3: Only currently active avatar files belonging to ACTIVE, email-verified, APPROVED instructors
     * are readable by other authenticated users (blocks unapproved/rejected/deactivated and orphaned uploads).
     */
    public boolean isActiveApprovedInstructorAvatar(Long mediaFileId) {
        List<Integer> rows = jdbcTemplate.queryForList(
                """
                SELECT TOP 1 1
                  FROM dbo.instructor_profiles ip
                  INNER JOIN dbo.users u ON u.id = ip.user_id
                 WHERE ip.avatar_media_id = ?
                   AND ip.approval_status = N'APPROVED'
                   AND u.account_status = N'ACTIVE'
                   AND u.email_verified = 1
                """,
                Integer.class,
                mediaFileId
        );
        return !rows.isEmpty();
    }

    /**
     * M5.3: Instructors may view the active avatar of students who have a pending or active/completed
     * enrollment in one of the instructor's courses.
     */
    public boolean canInstructorAccessStudentAvatar(Long instructorId, Long mediaFileId) {
        List<Integer> rows = jdbcTemplate.queryForList(
                """
                SELECT TOP 1 1
                  FROM dbo.student_profiles sp
                  INNER JOIN dbo.enrollments e ON e.student_id = sp.user_id
                  INNER JOIN dbo.courses c ON c.id = e.course_id
                 WHERE sp.avatar_media_id = ?
                   AND c.instructor_id = ?
                   AND e.status IN (N'PENDING', N'NOT_STARTED', N'IN_PROGRESS', N'COMPLETED')
                """,
                Integer.class,
                mediaFileId,
                instructorId
        );
        return !rows.isEmpty();
    }
}
