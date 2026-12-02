package com.skillcraft.user;

import com.skillcraft.exception.DomainExceptions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Thread-safe, bounded in-memory sliding-window rate limiter for current-password verification
 * on {@code PUT /api/v1/me/password} (Batch 1 - A2, Alternative 2).
 *
 * <p>Limits each user to 5 failed {@code currentPassword} verification attempts within a
 * 15-minute rolling window. Tracks in-flight verification permits atomically alongside recorded
 * failures so concurrent request bursts cannot bypass the 5-attempt cap. Does not terminate
 * or revoke the user's active session when triggered.</p>
 *
 * <p><strong>Deployment note:</strong> This limiter is designed for SkillCraft's current
 * single-instance deployment. In-memory state resets on application restart; horizontal scaling
 * across multiple application instances would require a shared store (e.g. Redis or DB-backed
 * rate-limit table).</p>
 */
@Component
public class PasswordChangeRateLimiter {

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final Duration WINDOW = Duration.ofMinutes(15);
    static final int MAX_TRACKED_USERS = 10_000;
    private static final int CLEANUP_INTERVAL = 100;

    private final ConcurrentHashMap<Long, UserAttemptBucket> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger acquireCounter = new AtomicInteger(0);
    private final Clock clock;

    @Autowired
    public PasswordChangeRateLimiter() {
        this(Clock.systemUTC());
    }

    PasswordChangeRateLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Atomically checks the user's rolling 15-minute window and reserves an in-flight verification
     * permit. Throws HTTP 429 {@code PASSWORD_CHANGE_RATE_LIMIT} if {@code failures + inFlight >= 5}.
     */
    public void acquireAttemptPermit(Long userId) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(WINDOW);

        if (acquireCounter.incrementAndGet() % CLEANUP_INTERVAL == 0 || buckets.size() > MAX_TRACKED_USERS) {
            cleanupExpiredAndEnforceBound(cutoff);
        }

        boolean[] rejected = {false};
        buckets.compute(userId, (key, existing) -> {
            UserAttemptBucket bucket = existing != null ? existing : new UserAttemptBucket();
            bucket.evictExpired(cutoff);
            if (bucket.failureTimestamps.size() + bucket.inFlightCount >= MAX_FAILED_ATTEMPTS) {
                rejected[0] = true;
                return bucket;
            }
            bucket.inFlightCount++;
            bucket.lastTouchedAt = now;
            return bucket;
        });

        if (rejected[0]) {
            throw DomainExceptions.tooManyRequests(
                    "PASSWORD_CHANGE_RATE_LIMIT",
                    "Too many failed password change attempts. Please try again in 15 minutes."
            );
        }
    }

    /**
     * Converts a held in-flight permit into a recorded failed attempt timestamp.
     */
    public void recordFailure(Long userId) {
        Instant now = clock.instant();
        Instant cutoff = now.minus(WINDOW);

        buckets.compute(userId, (key, existing) -> {
            UserAttemptBucket bucket = existing != null ? existing : new UserAttemptBucket();
            bucket.evictExpired(cutoff);
            if (bucket.inFlightCount > 0) {
                bucket.inFlightCount--;
            }
            bucket.failureTimestamps.addLast(now);
            bucket.lastTouchedAt = now;
            return bucket;
        });
    }

    /**
     * Releases a held in-flight permit and clears prior failed attempts upon valid verification.
     */
    public void recordSuccess(Long userId) {
        buckets.computeIfPresent(userId, (key, bucket) -> {
            if (bucket.inFlightCount > 0) {
                bucket.inFlightCount--;
            }
            bucket.failureTimestamps.clear();
            return bucket.inFlightCount == 0 ? null : bucket;
        });
    }

    /**
     * Releases a held in-flight permit if verification aborted unexpectedly before settling.
     */
    public void releaseAbortedPermit(Long userId) {
        Instant cutoff = clock.instant().minus(WINDOW);
        buckets.computeIfPresent(userId, (key, bucket) -> {
            if (bucket.inFlightCount > 0) {
                bucket.inFlightCount--;
            }
            bucket.evictExpired(cutoff);
            return (bucket.inFlightCount == 0 && bucket.failureTimestamps.isEmpty()) ? null : bucket;
        });
    }

    /**
     * Package-private helper for test cleanup / inspection.
     */
    void clearAll() {
        buckets.clear();
    }

    int trackedUserCount() {
        return buckets.size();
    }

    private void cleanupExpiredAndEnforceBound(Instant cutoff) {
        for (Long userId : buckets.keySet()) {
            buckets.computeIfPresent(userId, (key, bucket) -> {
                bucket.evictExpired(cutoff);
                return (bucket.inFlightCount == 0 && bucket.failureTimestamps.isEmpty()) ? null : bucket;
            });
        }

        if (buckets.size() > MAX_TRACKED_USERS) {
            int excess = buckets.size() - MAX_TRACKED_USERS;
            buckets.entrySet().stream()
                    .filter(e -> e.getValue().inFlightCount == 0)
                    .sorted(Comparator.comparing(e -> e.getValue().lastTouchedAt))
                    .limit(excess)
                    .map(Map.Entry::getKey)
                    .forEach(userId -> buckets.computeIfPresent(userId, (k, b) -> b.inFlightCount == 0 ? null : b));
        }
    }

    private static final class UserAttemptBucket {
        private final Deque<Instant> failureTimestamps = new ArrayDeque<>();
        private int inFlightCount;
        private Instant lastTouchedAt = Instant.EPOCH;

        private void evictExpired(Instant cutoff) {
            while (!failureTimestamps.isEmpty() && !failureTimestamps.peekFirst().isAfter(cutoff)) {
                failureTimestamps.removeFirst();
            }
        }
    }
}
