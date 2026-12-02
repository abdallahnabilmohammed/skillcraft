package com.skillcraft.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.skillcraft.auth.dto.CancelPendingRegistrationRequest;
import com.skillcraft.auth.dto.LoginRequest;
import com.skillcraft.auth.dto.RegisterRequest;
import com.skillcraft.auth.dto.ResendVerificationRequest;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.security.TokenHashUtil;
import com.skillcraft.user.User;
import com.skillcraft.user.UserProfileService;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
import com.skillcraft.user.dto.ChangePasswordRequest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Real Microsoft SQL Server integration & concurrency test suite for Batch 1 (C4, M1, A7, A2).
 *
 * <p>Strictly targets the isolated {@code SkillCraft_Test} database and is gated behind
 * {@code SKILLCRAFT_RUN_INTEGRATION_TESTS=true} so standard {@code mvn test} never touches
 * a database or fails when {@code SkillCraft_Test} is unavailable.</p>
 */
@SpringBootTest
@ActiveProfiles("integration-test")
@Tag("integration")
@EnabledIfEnvironmentVariable(named = "SKILLCRAFT_RUN_INTEGRATION_TESTS", matches = "true")
class Batch1PasswordSecurityIntegrationTest {

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserProfileService userProfileService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JavaMailSender javaMailSender;

    private final List<Long> createdUserIds = new CopyOnWriteArrayList<>();

    @BeforeEach
    void assertIsolatedTestDatabase() {
        assertThat(datasourceUrl)
                .as("Integration tests MUST target SkillCraft_Test exclusively, never the SkillCraft dev database.")
                .containsIgnoringCase("databaseName=SkillCraft_Test");
        assertThat(datasourceUrl.toLowerCase())
                .doesNotContain("databasename=skillcraft;");
    }

    @AfterEach
    void cleanupCreatedTestUsers() {
        for (Long userId : createdUserIds) {
            jdbcTemplate.update(
                    "DELETE FROM dbo.refresh_tokens WHERE session_id IN (SELECT id FROM dbo.user_sessions WHERE user_id = ?)",
                    userId
            );
            jdbcTemplate.update("DELETE FROM dbo.user_sessions WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM dbo.verification_tokens WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM dbo.instructor_applications WHERE instructor_user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM dbo.instructor_profiles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM dbo.student_profiles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM dbo.users WHERE id = ?", userId);
        }
        createdUserIds.clear();
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.skillcraft.local";
    }

    private User registerUserAndTrack(String email, String password, UserRole role) {
        authService.register(new RegisterRequest("Test User", email, password, password), role, "127.0.0.1");
        User user = userRepository.findByEmailNormalized(User.normalizeEmail(email)).orElseThrow();
        createdUserIds.add(user.getId());
        return user;
    }

    private void markVerifiedInDb(Long userId) {
        LocalDateTime utcNow = LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
        jdbcTemplate.update(
                "UPDATE dbo.users SET email_verified = 1, email_verified_at = ?, updated_at = ? WHERE id = ?",
                utcNow, utcNow, userId
        );
    }

    @Test
    void c4FailedAttemptPersistsAcrossTransactionBoundary() {
        String email = uniqueEmail("c4-persist");
        User user = registerUserAndTrack(email, "CorrectPass123!", UserRole.STUDENT);

        assertThatThrownBy(() -> authService.cancelPendingRegistration(
                new CancelPendingRegistrationRequest(email, "WrongPass123!", null)))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(sce.getErrorCode()).isEqualTo("INVALID_CREDENTIALS");
                });

        Integer persistedAttempts = jdbcTemplate.queryForObject(
                "SELECT CAST(failed_login_attempts AS INT) FROM dbo.users WHERE id = ?",
                Integer.class,
                user.getId()
        );
        assertThat(persistedAttempts).isEqualTo(1);
    }

    @Test
    void m1TenConcurrentFailedLoginsSerializeWithoutOptimisticLock500() throws Exception {
        String email = uniqueEmail("m1-concurrent");
        User user = registerUserAndTrack(email, "CorrectPass123!", UserRole.STUDENT);
        markVerifiedInDb(user.getId());

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger expectedAuthErrors = new AtomicInteger(0);
        List<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    authService.login(new LoginRequest(email, "WrongPass123!", null), "IT-Agent", "127.0.0.1");
                } catch (SkillCraftException ex) {
                    if (ex.getStatus() == HttpStatus.UNAUTHORIZED || ex.getStatus() == HttpStatus.LOCKED) {
                        expectedAuthErrors.incrementAndGet();
                    } else {
                        unexpectedErrors.add(ex);
                    }
                } catch (Throwable t) {
                    unexpectedErrors.add(t);
                }
            }));
        }

        ready.await();
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdownNow();

        assertThat(unexpectedErrors).isEmpty();
        assertThat(expectedAuthErrors.get()).isEqualTo(threads);

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getFailedLoginAttempts()).isEqualTo((byte) 5);
        assertThat(reloaded.isLocked(Instant.now())).isTrue();
        assertThat(reloaded.getVersion()).isGreaterThanOrEqualTo(5L);
    }

    @Test
    void m1ExpiredLockFollowedByFailedLoginResetsCounterToOne() {
        String email = uniqueEmail("m1-expired");
        User user = registerUserAndTrack(email, "CorrectPass123!", UserRole.STUDENT);
        markVerifiedInDb(user.getId());

        LocalDateTime expiredAt = LocalDateTime.ofInstant(Instant.now().minusSeconds(10), ZoneOffset.UTC);
        jdbcTemplate.update(
                "UPDATE dbo.users SET failed_login_attempts = 5, locked_until = ? WHERE id = ?",
                expiredAt, user.getId()
        );

        assertThatThrownBy(() -> authService.login(new LoginRequest(email, "WrongPass123!", null), "IT-Agent", "127.0.0.1"))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> assertThat(((SkillCraftException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getFailedLoginAttempts()).isEqualTo((byte) 1);
        assertThat(reloaded.getLockedUntil()).isNull();
        assertThat(reloaded.isLocked(Instant.now())).isFalse();
    }

    @Test
    void a7StudentPendingCancellationDeletesChildAndUserWithRealForeignKeys() {
        // Path 1: email + password with multiple verification tokens
        String email1 = uniqueEmail("a7-stu-pwd");
        User s1 = registerUserAndTrack(email1, "CorrectPass123!", UserRole.STUDENT);
        LocalDateTime older = LocalDateTime.ofInstant(Instant.now().minusSeconds(120), ZoneOffset.UTC);
        jdbcTemplate.update("UPDATE dbo.verification_tokens SET created_at = ? WHERE user_id = ?", older, s1.getId());
        authService.resendVerificationEmail(new ResendVerificationRequest(email1), "127.0.0.1");

        authService.cancelPendingRegistration(new CancelPendingRegistrationRequest(email1, "CorrectPass123!", null));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.users WHERE id = ?", Integer.class, s1.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.student_profiles WHERE user_id = ?", Integer.class, s1.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.verification_tokens WHERE user_id = ?", Integer.class, s1.getId())).isZero();
        createdUserIds.remove(s1.getId());

        // Path 2: active verification token
        String email2 = uniqueEmail("a7-stu-tok");
        User s2 = registerUserAndTrack(email2, "CorrectPass123!", UserRole.STUDENT);
        String rawToken = "it-stu-cancel-" + UUID.randomUUID();
        jdbcTemplate.update(
                "UPDATE dbo.verification_tokens SET token_hash = ? WHERE user_id = ? AND invalidated_at IS NULL",
                TokenHashUtil.sha256Hex(rawToken), s2.getId()
        );

        authService.cancelPendingRegistration(new CancelPendingRegistrationRequest(null, null, rawToken));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.users WHERE id = ?", Integer.class, s2.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.student_profiles WHERE user_id = ?", Integer.class, s2.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.verification_tokens WHERE user_id = ?", Integer.class, s2.getId())).isZero();
        createdUserIds.remove(s2.getId());
    }

    @Test
    void a7InstructorPendingCancellationDeletesChildAndUserWithRealForeignKeys() {
        String email = uniqueEmail("a7-inst-pwd");
        User inst = registerUserAndTrack(email, "CorrectPass123!", UserRole.INSTRUCTOR);
        LocalDateTime older = LocalDateTime.ofInstant(Instant.now().minusSeconds(120), ZoneOffset.UTC);
        jdbcTemplate.update("UPDATE dbo.verification_tokens SET created_at = ? WHERE user_id = ?", older, inst.getId());
        authService.resendVerificationEmail(new ResendVerificationRequest(email), "127.0.0.1");

        authService.cancelPendingRegistration(new CancelPendingRegistrationRequest(email, "CorrectPass123!", null));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.users WHERE id = ?", Integer.class, inst.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.instructor_profiles WHERE user_id = ?", Integer.class, inst.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.instructor_applications WHERE instructor_user_id = ?", Integer.class, inst.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dbo.verification_tokens WHERE user_id = ?", Integer.class, inst.getId())).isZero();
        createdUserIds.remove(inst.getId());
    }

    @Test
    void a2ConcurrentCurrentPasswordAttemptsEnforceFiveAttemptLimitWithoutRevokingSession() throws Exception {
        String email = uniqueEmail("a2-concurrent");
        User user = registerUserAndTrack(email, "CorrectPass123!", UserRole.STUDENT);
        markVerifiedInDb(user.getId());

        // Create an active login session to verify it is NOT revoked on 429
        authService.login(new LoginRequest(email, "CorrectPass123!", null), "IT-Agent", "127.0.0.1");

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger badRequestCount = new AtomicInteger(0);
        AtomicInteger rateLimitedCount = new AtomicInteger(0);
        List<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

        ChangePasswordRequest badReq = new ChangePasswordRequest("WrongCurrent123!", "NewPass123!", "NewPass123!");
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    userProfileService.changePassword(user.getId(), badReq);
                } catch (SkillCraftException ex) {
                    if (ex.getStatus() == HttpStatus.BAD_REQUEST) {
                        badRequestCount.incrementAndGet();
                    } else if (ex.getStatus() == HttpStatus.TOO_MANY_REQUESTS) {
                        rateLimitedCount.incrementAndGet();
                    } else {
                        unexpectedErrors.add(ex);
                    }
                } catch (Throwable t) {
                    unexpectedErrors.add(t);
                }
            }));
        }

        ready.await();
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdownNow();

        assertThat(unexpectedErrors).isEmpty();
        assertThat(badRequestCount.get()).isEqualTo(5);
        assertThat(rateLimitedCount.get()).isEqualTo(5);

        Integer activeSessions = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dbo.user_sessions WHERE user_id = ? AND revoked_at IS NULL",
                Integer.class,
                user.getId()
        );
        assertThat(activeSessions).isEqualTo(1);
    }
}
