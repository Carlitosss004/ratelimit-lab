package dev.ponos.ratelimit;

/** A per-key rate limiter. Implementations are thread-safe. */
public interface RateLimiter {
    /** Try to take {@code permits} permits for {@code key}. Denied requests consume nothing. */
    Decision tryAcquire(String key, int permits);

    default Decision tryAcquire(String key) {
        return tryAcquire(key, 1);
    }

    /** Short algorithm name for reports. */
    String name();
}
