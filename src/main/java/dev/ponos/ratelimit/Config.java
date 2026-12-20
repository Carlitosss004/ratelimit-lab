package dev.ponos.ratelimit;

import java.util.Objects;

/**
 * Shared limiter configuration: at most {@code limit} permits per {@code windowNanos}.
 */
public record Config(int limit, long windowNanos, Clock clock) {
    public Config {
        if (limit <= 0) throw new IllegalArgumentException("limit must be positive: " + limit);
        if (windowNanos <= 0) throw new IllegalArgumentException("window must be positive: " + windowNanos);
        Objects.requireNonNull(clock, "clock");
    }

    public static Config of(int limit, long windowNanos) {
        return new Config(limit, windowNanos, Clock.SYSTEM);
    }

    public Config withClock(Clock c) {
        return new Config(limit, windowNanos, c);
    }

    void checkPermits(int permits) {
        if (permits <= 0) throw new IllegalArgumentException("permits must be positive: " + permits);
    }
}
