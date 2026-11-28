package com.skillcraft.xp;

import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.exception.DomainExceptions;
import com.skillcraft.user.StudentProfile;
import com.skillcraft.user.StudentProfileRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Option A application-level XP Ledger Engine (D3 & Phase 3 Rev 3 Decision 2).
 * Enforces exact per-activity net XP bounds [0, fixedXp] on student_activity_xp_states
 * with @Version optimistic locking, appends immutable xp_ledger_entries, and keeps
 * student_profiles.cumulative_xp strictly synchronized.
 */
@Service
public class XpLedgerService {

    private final StudentActivityXpStateRepository stateRepository;
    private final XpLedgerEntryRepository ledgerRepository;
    private final StudentProfileRepository studentProfileRepository;

    public XpLedgerService(
            StudentActivityXpStateRepository stateRepository,
            XpLedgerEntryRepository ledgerRepository,
            StudentProfileRepository studentProfileRepository
    ) {
        this.stateRepository = stateRepository;
        this.ledgerRepository = ledgerRepository;
        this.studentProfileRepository = studentProfileRepository;
    }

    /**
     * Credits fixed XP for an activity if its current net XP is 0.
     * Idempotent across retakes and learning cycles (prevents double-counting Cumulative Profile XP).
     *
     * @return the actual profile XP delta applied (fixedXp or 0 if already credited).
     */
    @Transactional
    public int creditActivityXp(
            Enrollment enrollment,
            EnrollmentCycle cycle,
            XpActivityType activityType,
            UUID lessonKey,
            XpEventReason reason,
            String idempotencyKey,
            Long referenceAttemptId,
            Long referenceAuditLogId,
            Instant now
    ) {
        if (ledgerRepository.existsByIdempotencyKey(idempotencyKey)) {
            return 0;
        }

        StudentActivityXpState state = findOrCreateState(enrollment, activityType, lessonKey, now);
        if (state.getCurrentNetXp() >= activityType.fixedXp()) {
            return 0;
        }

        int seq = state.applyCredit(now);
        state = stateRepository.saveAndFlush(state);

        int delta = activityType.fixedXp();
        ledgerRepository.saveAndFlush(new XpLedgerEntry(
                state,
                seq,
                idempotencyKey,
                cycle,
                reason,
                delta,
                state.getCurrentNetXp(),
                referenceAttemptId,
                referenceAuditLogId,
                now
        ));

        StudentProfile profile = studentProfileRepository.findById(enrollment.getStudent().getId())
                .orElseThrow(() -> DomainExceptions.notFound("STUDENT_PROFILE_NOT_FOUND", "Student profile not found."));
        profile.adjustCumulativeXp(delta, now);
        studentProfileRepository.saveAndFlush(profile);

        return delta;
    }

    /**
     * Deducts/suspends fixed XP for an activity if its current net XP is currently credited.
     *
     * @return the actual profile XP delta applied (-fixedXp or 0 if already at 0).
     */
    @Transactional
    public int deductActivityXp(
            Enrollment enrollment,
            EnrollmentCycle cycle,
            XpActivityType activityType,
            UUID lessonKey,
            XpEventReason reason,
            String idempotencyKey,
            Long referenceAttemptId,
            Long referenceAuditLogId,
            Instant now
    ) {
        if (ledgerRepository.existsByIdempotencyKey(idempotencyKey)) {
            return 0;
        }

        Optional<StudentActivityXpState> stateOpt = findState(
                enrollment.getStudent().getId(),
                enrollment.getCourse().getId(),
                activityType,
                lessonKey
        );
        if (stateOpt.isEmpty() || stateOpt.get().getCurrentNetXp() == 0) {
            return 0;
        }

        StudentActivityXpState state = stateOpt.get();
        int seq = state.applyDeduction(now);
        state = stateRepository.saveAndFlush(state);

        int delta = -activityType.fixedXp();
        ledgerRepository.saveAndFlush(new XpLedgerEntry(
                state,
                seq,
                idempotencyKey,
                cycle,
                reason,
                delta,
                state.getCurrentNetXp(),
                referenceAttemptId,
                referenceAuditLogId,
                now
        ));

        StudentProfile profile = studentProfileRepository.findById(enrollment.getStudent().getId())
                .orElseThrow(() -> DomainExceptions.notFound("STUDENT_PROFILE_NOT_FOUND", "Student profile not found."));
        profile.adjustCumulativeXp(delta, now);
        studentProfileRepository.saveAndFlush(profile);

        return delta;
    }

    private StudentActivityXpState findOrCreateState(
            Enrollment enrollment,
            XpActivityType activityType,
            UUID lessonKey,
            Instant now
    ) {
        return findState(enrollment.getStudent().getId(), enrollment.getCourse().getId(), activityType, lessonKey)
                .orElseGet(() -> stateRepository.saveAndFlush(
                        new StudentActivityXpState(enrollment, activityType, lessonKey, now)
                ));
    }

    private Optional<StudentActivityXpState> findState(
            Long studentId,
            Long courseId,
            XpActivityType activityType,
            UUID lessonKey
    ) {
        if (lessonKey == null) {
            return stateRepository.findByStudentIdAndCourseIdAndActivityTypeAndLessonKeyIsNull(
                    studentId, courseId, activityType
            );
        }
        return stateRepository.findByStudentIdAndCourseIdAndActivityTypeAndLessonKey(
                studentId, courseId, activityType, lessonKey
        );
    }
}
