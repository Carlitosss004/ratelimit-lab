package dev.ponos.ratelimit;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Approximate sliding window (as popularised by Cloudflare): the previous window's count is
 * weighted by how much of it still overlaps the sliding window. Two counters per key.
 */
public final class SlidingWindowCounterLimiter implements RateLimiter {
    private static final class State {
        long windowIndex = Long.MIN_VALUE;
        long current;
        long previous;
    }

    private final Config cfg;
    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public SlidingWindowCounterLimiter(Config cfg) {
        this.cfg = cfg;
    }

    @Override
    public Decision tryAcquire(String key, int permits) {
        cfg.checkPermits(permits);
        long now = cfg.clock().nanoTime();
        long w = cfg.windowNanos();
        long idx = Math.floorDiv(now, w);
        State s = states.computeIfAbsent(key, k -> new State());
        synchronized (s) {
            if (s.windowIndex != idx) {
                s.previous = (s.windowIndex == idx - 1) ? s.current : 0;
                s.current = 0;
                s.windowIndex = idx;
            }
            double elapsedFraction = (double) (now - idx * w) / w;
            double estimate = s.previous * (1.0 - elapsedFraction) + s.current;
            if (estimate + permits <= cfg.limit()) {
                s.current += permits;
                return Decision.allow((long) Math.floor(cfg.limit() - estimate - permits));
            }
            // Estimate decays linearly while previous > 0; otherwise wait until the next window has decayed enough.
            long retry;
            double excess = estimate + permits - cfg.limit();
            if (s.previous > 0 && excess <= s.previous * (1.0 - elapsedFraction)) {
                retry = (long) Math.ceil(excess / s.previous * w);
            } else {
                // Next window: today's count becomes the decaying "previous" count.
                double f = s.current == 0 ? 0 : Math.max(0, 1.0 - (double) (cfg.limit() - permits) / s.current);
                retry = (idx + 1) * w + (long) Math.ceil(f * w) - now;
            }
            return Decision.deny((long) Math.floor(cfg.limit() - estimate), retry);
        }
    }

    @Override
    public String name() {
        return "sliding-counter";
    }
}
