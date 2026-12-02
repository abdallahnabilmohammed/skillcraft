package com.skillcraft.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.skillcraft.auth.dto.LoginRequest;
import com.skillcraft.auth.dto.RegisterRequest;
import com.skillcraft.common.LikePatternUtil;
import com.skillcraft.exception.SkillCraftException;
import com.skillcraft.security.TokenHashUtil;
import com.skillcraft.user.User;
import com.skillcraft.user.UserRepository;
import com.skillcraft.user.UserRole;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Real Microsoft SQL Server reliability & concurrency integration tests for Priority 6 (M6.1, H4, H6, H1.2, M5.11).
 *
 * <p>Strictly targets the isolated {@code SkillCraft_Test} database and is gated behind
 * {@code SKILLCRAFT_RUN_INTEGRATION_TESTS=true}.</p>
 */
@SpringBootTest
@ActiveProfiles("integration-test")
@Tag("integration")
@EnabledIfEnvironmentVariable(named = "SKILLCRAFT_RUN_INTEGRATION_TESTS", matches = "true")
class Priority6SqlServerReliabilityIntegrationTest {

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Autowired
    private AuthService authService;

    @Autowired
    private SessionService sessionService;

    @Autowired
    private EmailChangeService emailChangeService;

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
            jdbcTemplate.update("DELETE FROM dbo.email_change_requests WHERE user_id = ?", userId);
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

    private User registerVerifiedStudent(String email, String displayName) {
        authService.register(new RegisterRequest(displayName, email, "ValidPass123!", "ValidPass123!"), UserRole.STUDENT, "127.0.0.1");
        User user = userRepository.findByEmailNormalized(User.normalizeEmail(email)).orElseThrow();
        createdUserIds.add(user.getId());
        LocalDateTime utcNow = LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
        jdbcTemplate.update(
                "UPDATE dbo.users SET email_verified = 1, email_verified_at = ?, updated_at = ? WHERE id = ?",
                utcNow, utcNow, user.getId()
        );
        return userRepository.findById(user.getId()).orElseThrow();
    }

    @Test
    void h4EmailChangeCommitsExpiredAndCancelledStatesOnSqlServerReleasingReservationIndex() {
        User u1 = registerVerifiedStudent(uniqueEmail("h4-u1"), "H4 User 1");
        String targetEmail = uniqueEmail("h4-target");

        // 1. Create pending request and backdate created_at + expires_at so it is expired while satisfying CK_email_change_valid (expires_at > created_at)
        emailChangeService.requestEmailChange(u1.getId(), targetEmail);
        String expiredRaw = "it-expired-token-" + UUID.randomUUID();
        LocalDateTime createdPast = LocalDateTime.ofInstant(Instant.now().minusSeconds(7200), ZoneOffset.UTC);
        LocalDateTime expiresPast = LocalDateTime.ofInstant(Instant.now().minusSeconds(60), ZoneOffset.UTC);
        jdbcTemplate.update(
                "UPDATE dbo.email_change_requests SET token_hash = ?, created_at = ?, expires_at = ? WHERE user_id = ? AND status = N'PENDING'",
                TokenHashUtil.sha256Hex(expiredRaw), createdPast, expiresPast, u1.getId()
        );

        assertThatThrownBy(() -> emailChangeService.verifyEmailChange(expiredRaw))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> assertThat(((SkillCraftException) ex).getErrorCode()).isEqualTo("EXPIRED_EMAIL_CHANGE_TOKEN"));

        String statusAfterExpire = jdbcTemplate.queryForObject(
                "SELECT TOP 1 status FROM dbo.email_change_requests WHERE user_id = ? ORDER BY id DESC",
                String.class,
                u1.getId()
        );
        assertThat(statusAfterExpire).isEqualTo("EXPIRED");

        // 2. Create another pending request whose target email is then taken by u2 -> verify must commit CANCELLED
        String conflictEmail = uniqueEmail("h4-conflict");
        emailChangeService.requestEmailChange(u1.getId(), conflictEmail);
        String conflictRaw = "it-conflict-token-" + UUID.randomUUID();
        jdbcTemplate.update(
                "UPDATE dbo.email_change_requests SET token_hash = ? WHERE user_id = ? AND status = N'PENDING'",
                TokenHashUtil.sha256Hex(conflictRaw), u1.getId()
        );
        registerVerifiedStudent(conflictEmail, "H4 Competing User");

        assertThatThrownBy(() -> emailChangeService.verifyEmailChange(conflictRaw))
                .isInstanceOf(SkillCraftException.class)
                .satisfies(ex -> {
                    SkillCraftException sce = (SkillCraftException) ex;
                    assertThat(sce.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(sce.getErrorCode()).isEqualTo("EMAIL_ALREADY_REGISTERED");
                });

        String statusAfterConflict = jdbcTemplate.queryForObject(
                "SELECT TOP 1 status FROM dbo.email_change_requests WHERE user_id = ? ORDER BY id DESC",
                String.class,
                u1.getId()
        );
        assertThat(statusAfterConflict).isEqualTo("CANCELLED");
    }

    @Test
    void h6ConcurrentRefreshTokenRotationPermitsAtMostOneWinnerWithoutForking() throws Exception {
        String email = uniqueEmail("h6-race");
        registerVerifiedStudent(email, "H6 Race User");
        SessionService.IssuedSession initial = authService.login(
                new LoginRequest(email, "ValidPass123!", null), "IT-Agent", "127.0.0.1"
        );

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger winners = new AtomicInteger(0);
        AtomicInteger rejectedAuth = new AtomicInteger(0);
        List<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    sessionService.rotateRefreshToken(initial.rawRefreshToken(), Instant.now());
                    winners.incrementAndGet();
                } catch (SkillCraftException ex) {
                    if (ex.getStatus() == HttpStatus.UNAUTHORIZED) {
                        rejectedAuth.incrementAndGet();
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
        assertThat(winners.get()).isEqualTo(1);
        assertThat(rejectedAuth.get()).isEqualTo(threads - 1);
    }

    @Test
    void m511SqlServerLikeEscapeMatchesLiteralWildcardsOnly() {
        String marker = UUID.randomUUID().toString().substring(0, 6);
        registerVerifiedStudent(uniqueEmail("m511-lit"), "Literal 100%_Match " + marker);
        registerVerifiedStudent(uniqueEmail("m511-other"), "Regular 1000XMatch " + marker);

        Page<User> found = userRepository.searchUsers(
                LikePatternUtil.toLowerContainsPattern("100%_Match " + marker),
                UserRole.STUDENT,
                null,
                PageRequest.of(0, 20)
        );
        assertThat(found.getContent()).hasSize(1);
        assertThat(found.getContent().getFirst().getDisplayName()).contains("100%_Match");
    }

    @Test
    void h12DuplicateEmailConstraintThrowsDataIntegrityViolationOnSqlServer() {
        String email = uniqueEmail("h12-dup");
        registerVerifiedStudent(email, "First User");

        User duplicate = new User(email, "$2a$12$dummyhashdummyhashdummyhashdummyhashdummyhashdummyha", "Second User", UserRole.STUDENT, Instant.now());
        assertThatThrownBy(() -> userRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
