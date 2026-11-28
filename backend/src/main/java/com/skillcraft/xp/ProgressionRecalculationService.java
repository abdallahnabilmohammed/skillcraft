package com.skillcraft.xp;

import com.skillcraft.course.AssessmentType;
import com.skillcraft.course.CourseVersion;
import com.skillcraft.course.Lesson;
import com.skillcraft.course.LessonRepository;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.enrollment.EnrollmentRepository;
import com.skillcraft.enrollment.EnrollmentStatus;
import com.skillcraft.learning.AssessmentAttempt;
import com.skillcraft.learning.AssessmentAttemptRepository;
import com.skillcraft.learning.AttemptStatus;
import com.skillcraft.learning.LessonVideoCompletion;
import com.skillcraft.learning.LessonVideoCompletionRepository;
import com.skillcraft.notification.NotificationType;
import com.skillcraft.notification.NotificationWriter;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deterministically recalculates an IN_PROGRESS enrollment's active-cycle course XP,
 * progress percentage, and Final Boss unlock status from active cycle completions and
 * currently passing graded assessments (respecting Check -> Exercise prerequisite gating per D3).
 */
@Service
public class ProgressionRecalculationService {

    private final LessonRepository lessonRepository;
    private final LessonVideoCompletionRepository videoCompletionRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final NotificationWriter notificationWriter;

    public ProgressionRecalculationService(
            LessonRepository lessonRepository,
            LessonVideoCompletionRepository videoCompletionRepository,
            AssessmentAttemptRepository attemptRepository,
            EnrollmentRepository enrollmentRepository,
            NotificationWriter notificationWriter
    ) {
        this.lessonRepository = lessonRepository;
        this.videoCompletionRepository = videoCompletionRepository;
        this.attemptRepository = attemptRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.notificationWriter = notificationWriter;
    }

    @Transactional
    public Enrollment recalculateActiveCourseProgress(
            Enrollment enrollment,
            EnrollmentCycle activeCycle,
            CourseVersion currentVersion,
            Instant now
    ) {
        if (enrollment.getStatus() != EnrollmentStatus.IN_PROGRESS) {
            return enrollment;
        }

        boolean wasBossUnlocked = enrollment.isFinalBossUnlocked();

        Set<UUID> activeLessonKeys = lessonRepository
                .findByCourseVersionIdOrderByDisplayOrderAsc(currentVersion.getId())
                .stream()
                .map(Lesson::getLessonKey)
                .collect(Collectors.toSet());

        Set<UUID> completedVideos = videoCompletionRepository.findByEnrollmentCycleId(activeCycle.getId())
                .stream()
                .map(LessonVideoCompletion::getLessonKey)
                .filter(activeLessonKeys::contains)
                .collect(Collectors.toSet());

        List<AssessmentAttempt> submittedAttempts = attemptRepository
                .findByEnrollmentCycleIdAndStatus(activeCycle.getId(), AttemptStatus.SUBMITTED);

        Set<UUID> passedChecks = new HashSet<>();
        Set<UUID> passedExercises = new HashSet<>();

        for (AssessmentAttempt attempt : submittedAttempts) {
            if (attempt.isReviewPractice() || !Boolean.TRUE.equals(attempt.getPassed()) || attempt.getLessonKey() == null) {
                continue;
            }
            if (!activeLessonKeys.contains(attempt.getLessonKey())) {
                continue;
            }
            if (attempt.getAssessmentType() == AssessmentType.LESSON_CHECK) {
                passedChecks.add(attempt.getLessonKey());
            } else if (attempt.getAssessmentType() == AssessmentType.LESSON_EXERCISE) {
                passedExercises.add(attempt.getLessonKey());
            }
        }

        // D3: An exercise only contributes 20 XP while its prerequisite Lesson Check is also passed
        int activeXp = 0;
        for (UUID key : activeLessonKeys) {
            if (completedVideos.contains(key)) {
                activeXp += XpActivityType.VIDEO_COMPLETION.fixedXp();
            }
            boolean checkPassed = passedChecks.contains(key);
            if (checkPassed) {
                activeXp += XpActivityType.LESSON_CHECK_PASS.fixedXp();
                if (passedExercises.contains(key)) {
                    activeXp += XpActivityType.LESSON_EXERCISE_PASS.fixedXp();
                }
            }
        }

        enrollment.updateActiveProgress(activeXp, currentVersion.getTotalRequiredLessonXp(), now);
        enrollment = enrollmentRepository.saveAndFlush(enrollment);

        // FR-NOTIF-05: Notify student the moment Final Boss unlocks
        if (!wasBossUnlocked && enrollment.isFinalBossUnlocked()) {
            notificationWriter.write(
                    enrollment.getStudent(),
                    NotificationType.FINAL_BOSS_UNLOCKED,
                    "Final Boss Unlocked!",
                    "You reached 100% progress in '" + currentVersion.getName()
                            + "'. The Final Boss exam is now unlocked!",
                    "COURSE",
                    enrollment.getCourse().getId(),
                    now
            );
        }

        return enrollment;
    }
}
