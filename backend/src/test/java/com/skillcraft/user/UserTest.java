package com.skillcraft.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class UserTest {

    @Test
    void fiveConsecutiveFailedLoginsLockAccountForFifteenMinutes() {
        Instant t0 = Instant.parse("2026-11-30T10:00:00Z");
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, t0);

        for (int i = 1; i <= 4; i++) {
            user.recordFailedLogin(t0.plusSeconds(i), 5, 15);
            assertThat(user.getFailedLoginAttempts()).isEqualTo((byte) i);
            assertThat(user.isLocked(t0.plusSeconds(i))).isFalse();
        }

        Instant fifthAttemptAt = t0.plusSeconds(5);
        user.recordFailedLogin(fifthAttemptAt, 5, 15);
        assertThat(user.getFailedLoginAttempts()).isEqualTo((byte) 5);
        assertThat(user.getLockedUntil()).isEqualTo(fifthAttemptAt.plusSeconds(15 * 60L));
        assertThat(user.isLocked(fifthAttemptAt.plusSeconds(60))).isTrue();
    }

    @Test
    void failedLoginAfterLockExpiryResetsCounterToOneInsteadOfImmediateRelock() {
        Instant t0 = Instant.parse("2026-11-30T10:00:00Z");
        User user = new User("student@example.com", "$hash", "Student", UserRole.STUDENT, t0);

        for (int i = 0; i < 5; i++) {
            user.recordFailedLogin(t0, 5, 15);
        }
        assertThat(user.isLocked(t0.plusSeconds(60))).isTrue();

        // Advance past 15-minute lock expiry
        Instant afterExpiry = t0.plusSeconds(15 * 60L + 1);
        assertThat(user.isLocked(afterExpiry)).isFalse();

        // 1st failure after expiry must start a fresh count at 1 and NOT immediately relock
        user.recordFailedLogin(afterExpiry, 5, 15);
        assertThat(user.getFailedLoginAttempts()).isEqualTo((byte) 1);
        assertThat(user.getLockedUntil()).isNull();
        assertThat(user.isLocked(afterExpiry)).isFalse();

        // 3 more failures (total 4) still unlocked
        for (int i = 2; i <= 4; i++) {
            user.recordFailedLogin(afterExpiry.plusSeconds(i), 5, 15);
            assertThat(user.getFailedLoginAttempts()).isEqualTo((byte) i);
            assertThat(user.isLocked(afterExpiry.plusSeconds(i))).isFalse();
        }

        // 5th failure in the new window locks again for 15 minutes
        Instant relockAt = afterExpiry.plusSeconds(5);
        user.recordFailedLogin(relockAt, 5, 15);
        assertThat(user.getFailedLoginAttempts()).isEqualTo((byte) 5);
        assertThat(user.getLockedUntil()).isEqualTo(relockAt.plusSeconds(15 * 60L));
        assertThat(user.isLocked(relockAt.plusSeconds(1))).isTrue();
    }
}
