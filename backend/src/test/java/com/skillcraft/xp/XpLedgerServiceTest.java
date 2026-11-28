package com.skillcraft.xp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.course.Course;
import com.skillcraft.enrollment.Enrollment;
import com.skillcraft.enrollment.EnrollmentCycle;
import com.skillcraft.user.StudentProfile;
import com.skillcraft.user.StudentProfileRepository;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRole;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class XpLedgerServiceTest {

    @Mock
    private StudentActivityXpStateRepository stateRepository;
    @Mock
    private XpLedgerEntryRepository ledgerRepository;
    @Mock
    private StudentProfileRepository studentProfileRepository;

    private XpLedgerService xpLedgerService;
    private Instant now;
    private User student;
    private StudentProfile profile;
    private Enrollment enrollment;
    private EnrollmentCycle cycle;

    @BeforeEach
    void setUp() {
        xpLedgerService = new XpLedgerService(stateRepository, ledgerRepository, studentProfileRepository);
        now = Instant.now();
        student = new User("stu@example.com", "hash", "Alex", UserRole.STUDENT, now);
        ReflectionTestUtils.setField(student, "id", 10L);
        profile = new StudentProfile(student, now);
        ReflectionTestUtils.setField(profile, "userId", 10L);

        User inst = new User("inst@example.com", "hash", "Prof", UserRole.INSTRUCTOR, now);
        ReflectionTestUtils.setField(inst, "id", 20L);
        Course course = new Course(inst, now);
        ReflectionTestUtils.setField(course, "id", 100L);
        enrollment = new Enrollment(student, course, now);
        ReflectionTestUtils.setField(enrollment, "id", 500L);
        cycle = new EnrollmentCycle(enrollment, 1, now);
        ReflectionTestUtils.setField(cycle, "id", 600L);
    }

    @Test
    void creditsFixedXpOnceAndDoesNotDoubleCountAcrossCycles() {
        UUID lessonKey = UUID.randomUUID();
        StudentActivityXpState state = new StudentActivityXpState(enrollment, XpActivityType.VIDEO_COMPLETION, lessonKey, now);
        ReflectionTestUtils.setField(state, "id", 700L);

        when(ledgerRepository.existsByIdempotencyKey("video:600:" + lessonKey)).thenReturn(false);
        when(stateRepository.findByStudentIdAndCourseIdAndActivityTypeAndLessonKey(
                10L, 100L, XpActivityType.VIDEO_COMPLETION, lessonKey
        )).thenReturn(Optional.of(state));
        when(stateRepository.saveAndFlush(state)).thenReturn(state);
        when(studentProfileRepository.findById(10L)).thenReturn(Optional.of(profile));

        int delta1 = xpLedgerService.creditActivityXp(
                enrollment, cycle, XpActivityType.VIDEO_COMPLETION, lessonKey,
                XpEventReason.INITIAL_COMPLETION, "video:600:" + lessonKey, null, null, now
        );
        assertThat(delta1).isEqualTo(10);
        assertThat(state.getCurrentNetXp()).isEqualTo(10);
        assertThat(profile.getCumulativeXp()).isEqualTo(10L);

        // Second cycle completion of same lesson video -> net XP already 10 -> 0 profile delta!
        when(ledgerRepository.existsByIdempotencyKey("video:601:" + lessonKey)).thenReturn(false);
        int delta2 = xpLedgerService.creditActivityXp(
                enrollment, cycle, XpActivityType.VIDEO_COMPLETION, lessonKey,
                XpEventReason.INITIAL_COMPLETION, "video:601:" + lessonKey, null, null, now
        );
        assertThat(delta2).isZero();
        assertThat(profile.getCumulativeXp()).isEqualTo(10L);
    }

    @Test
    void deductsAndRestoresXpCleanly() {
        UUID lessonKey = UUID.randomUUID();
        StudentActivityXpState state = new StudentActivityXpState(enrollment, XpActivityType.LESSON_EXERCISE_PASS, lessonKey, now);
        ReflectionTestUtils.setField(state, "id", 701L);
        state.applyCredit(now);
        profile.adjustCumulativeXp(20, now);

        when(ledgerRepository.existsByIdempotencyKey("suspend:1")).thenReturn(false);
        when(stateRepository.findByStudentIdAndCourseIdAndActivityTypeAndLessonKey(
                10L, 100L, XpActivityType.LESSON_EXERCISE_PASS, lessonKey
        )).thenReturn(Optional.of(state));
        when(stateRepository.saveAndFlush(state)).thenReturn(state);
        when(studentProfileRepository.findById(10L)).thenReturn(Optional.of(profile));

        int deduct = xpLedgerService.deductActivityXp(
                enrollment, cycle, XpActivityType.LESSON_EXERCISE_PASS, lessonKey,
                XpEventReason.PREREQUISITE_LOCK_SUSPEND, "suspend:1", null, 99L, now
        );
        assertThat(deduct).isEqualTo(-20);
        assertThat(state.getCurrentNetXp()).isZero();
        assertThat(profile.getCumulativeXp()).isZero();

        // Deducting again when already 0 does nothing
        when(ledgerRepository.existsByIdempotencyKey("suspend:2")).thenReturn(false);
        int deductAgain = xpLedgerService.deductActivityXp(
                enrollment, cycle, XpActivityType.LESSON_EXERCISE_PASS, lessonKey,
                XpEventReason.PREREQUISITE_LOCK_SUSPEND, "suspend:2", null, 100L, now
        );
        assertThat(deductAgain).isZero();
        verify(ledgerRepository).saveAndFlush(any(XpLedgerEntry.class));
    }

    @Test
    void skipsDuplicateIdempotencyKey() {
        when(ledgerRepository.existsByIdempotencyKey("dup-key")).thenReturn(true);
        int delta = xpLedgerService.creditActivityXp(
                enrollment, cycle, XpActivityType.FINAL_BOSS_BONUS, null,
                XpEventReason.INITIAL_COMPLETION, "dup-key", 1L, null, now
        );
        assertThat(delta).isZero();
        verify(stateRepository, never()).saveAndFlush(any());
    }
}
