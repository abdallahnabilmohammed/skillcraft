package com.skillcraft.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.skillcraft.auth.EmailChangeRequestRepository;
import com.skillcraft.auth.SessionRevocationReason;
import com.skillcraft.auth.SessionService;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.media.MediaService;
import com.skillcraft.notification.AuthEmailEvent;
import com.skillcraft.user.dto.ChangePasswordRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class UserProfileServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private InstructorProfileRepository instructorProfileRepository;

    @Mock
    private InstructorApplicationRepository instructorApplicationRepository;

    @Mock
    private EmailChangeRequestRepository emailChangeRequestRepository;

    @Mock
    private MediaService mediaService;

    @Mock
    private SessionService sessionService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private MutableClock clock;
    private PasswordChangeRateLimiter rateLimiter;
    private UserProfileService userProfileService;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-11-30T12:00:00Z"));
        rateLimiter = new PasswordChangeRateLimiter(clock);
        userProfileService = new UserProfileService(
                userRepository,
                studentProfileRepository,
                instructorProfileRepository,
                instructorApplicationRepository,
                emailChangeRequestRepository,
                mediaService,
                sessionService,
                passwordEncoder,
                rateLimiter,
                eventPublisher
        );
    }

    @Test
    void fiveFailedAttemptsAllowedAndSixthReturns429WithoutRevokingSession() {
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, clock.instant());
        user.markEmailVerified(clock.instant());
        ReflectionTestUtils.setField(user, "id", 10L);

        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongCurrent", "$hash")).thenReturn(false);

        ChangePasswordRequest req = new ChangePasswordRequest("wrongCurrent", "NewPass123!", "NewPass123!");

        // Attempts 1..5 fail with 400 INVALID_CURRENT_PASSWORD
        for (int i = 1; i <= 5; i++) {
            assertThatThrownBy(() -> userProfileService.changePassword(10L, req))
                    .isInstanceOf(SkillCraftException.class)
                    .satisfies(ex -> {
                        SkillCraftException sce = (SkillCraftException) ex;
                        assertThat(sce.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(sce.getErrorCode()).isEqualTo("INVALID_CURRENT_PASSWORD");
                    });
        }

        // 6th attempt within 15 minutes returns 429 PASSWORD_CHANGE_RATE_LIMIT before BCrypt
        assertThatThrownBy(() -> userProfileService.changePassword(10L, req))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(sce.getErrorCode()).isEqualTo("PASSWORD_CHANGE_RATE_LIMIT");
                });

        verify(passwordEncoder, times(5)).matches("wrongCurrent", "$hash");
        verify(sessionService, never()).revokeSession(any(), any(), any());
        verify(sessionService, never()).revokeAllUserSessions(any(), any(), any());

        // Advancing clock past 15-minute window permits verification again
        clock.advanceSeconds(15 * 60L + 1);
        when(passwordEncoder.matches("rightCurrent", "$hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass123!")).thenReturn("$newHash");

        userProfileService.changePassword(10L, new ChangePasswordRequest("rightCurrent", "NewPass123!", "NewPass123!"));

        assertThat(user.getPasswordHash()).isEqualTo("$newHash");
        assertThat(rateLimiter.trackedUserCount()).isEqualTo(0);
        verify(sessionService).revokeAllUserSessions(eq(10L), eq(SessionRevocationReason.PASSWORD_CHANGED), any(Instant.class));
        verify(eventPublisher).publishEvent(any(AuthEmailEvent.class));
    }

    @Test
    void oversizedCurrentPasswordOver72BytesFailsWithoutBcryptAndCountsTowardLimit() {
        User user = new User("student@example.com", "$realHash", "Student", UserRole.STUDENT, clock.instant());
        user.markEmailVerified(clock.instant());
        ReflectionTestUtils.setField(user, "id", 11L);
        String oversized = "a".repeat(73);

        when(userRepository.findById(11L)).thenReturn(Optional.of(user));

        ChangePasswordRequest req = new ChangePasswordRequest(oversized, "NewPass123!", "NewPass123!");
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> userProfileService.changePassword(11L, req))
                    .isInstanceOf(SkillCraftException.class)
                    .satisfies(ex -> assertThat(((SkillCraftException) ex).getErrorCode()).isEqualTo("INVALID_CURRENT_PASSWORD"));
        }

        // 6th hits 429
        assertThatThrownBy(() -> userProfileService.changePassword(11L, req))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(sce.getErrorCode()).isEqualTo("PASSWORD_CHANGE_RATE_LIMIT");
                });

        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void concurrentAttemptsCannotBypassFiveAttemptLimit() throws Exception {
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, clock.instant());
        user.markEmailVerified(clock.instant());
        ReflectionTestUtils.setField(user, "id", 12L);

        when(userRepository.findById(12L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongCurrent", "$hash")).thenAnswer(inv -> {
            Thread.sleep(30);
            return false;
        });

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger badRequestCount = new AtomicInteger(0);
        AtomicInteger rateLimitedCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        ChangePasswordRequest req = new ChangePasswordRequest("wrongCurrent", "NewPass123!", "NewPass123!");
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    userProfileService.changePassword(12L, req);
                } catch (SkillCraftException ex) {
                    if (ex.getStatus() == HttpStatus.BAD_REQUEST) {
                        badRequestCount.incrementAndGet();
                    } else if (ex.getStatus() == HttpStatus.TOO_MANY_REQUESTS) {
                        rateLimitedCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        ready.await();
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdownNow();

        assertThat(badRequestCount.get()).isEqualTo(5);
        assertThat(rateLimitedCount.get()).isEqualTo(5);
        verify(passwordEncoder, times(5)).matches("wrongCurrent", "$hash");
        verify(sessionService, never()).revokeAllUserSessions(any(), any(), any());
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
