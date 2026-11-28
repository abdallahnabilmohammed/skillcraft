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
}
