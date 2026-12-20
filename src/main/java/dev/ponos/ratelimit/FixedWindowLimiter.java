package dev.ponos.ratelimit;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts requests in aligned windows. Cheapest option (two longs per key) but allows up to
 * 2x the limit across a window boundary.
 */
public final class FixedWindowLimiter implements RateLimiter {
    private static final class State {
        long windowIndex = Long.MIN_VALUE;
        long count;
    }

    private final Config cfg;
    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public FixedWindowLimiter(Config cfg) {
        this.cfg = cfg;
    }

    @Override
    public Decision tryAcquire(String key, int permits) {
        cfg.checkPermits(permits);
        long now = cfg.clock().nanoTime();
        long idx = Math.floorDiv(now, cfg.windowNanos());
        State s = states.computeIfAbsent(key, k -> new State());
        synchronized (s) {
            if (s.windowIndex != idx) {
                s.windowIndex = idx;
                s.count = 0;
            }
            if (s.count + permits <= cfg.limit()) {
                s.count += permits;
                return Decision.allow(cfg.limit() - s.count);
            }
            long windowEnd = (idx + 1) * cfg.windowNanos();
            return Decision.deny(cfg.limit() - s.count, windowEnd - now);
        }
    }

    @Override
    public String name() {
        return "fixed-window";
    }
}
