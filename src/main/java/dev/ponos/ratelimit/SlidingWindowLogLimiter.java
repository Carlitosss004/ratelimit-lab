package dev.ponos.ratelimit;

import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Exact sliding window: remembers the timestamp of every admitted permit. Never exceeds the
 * limit in any window, at O(limit) memory per key.
 */
public final class SlidingWindowLogLimiter implements RateLimiter {
    private final Config cfg;
    private final ConcurrentHashMap<String, ArrayDeque<Long>> logs = new ConcurrentHashMap<>();

    public SlidingWindowLogLimiter(Config cfg) {
        this.cfg = cfg;
    }

    @Override
    public Decision tryAcquire(String key, int permits) {
        cfg.checkPermits(permits);
        long now = cfg.clock().nanoTime();
        ArrayDeque<Long> log = logs.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (log) {
            while (!log.isEmpty() && log.peekFirst() <= now - cfg.windowNanos()) {
                log.pollFirst();
            }
            int size = log.size();
            if (size + permits <= cfg.limit()) {
                for (int i = 0; i < permits; i++) log.addLast(now);
                return Decision.allow(cfg.limit() - size - permits);
            }
            // Need (size + permits - limit) oldest entries to expire.
            int needed = size + permits - cfg.limit();
            long expiring = 0;
            int i = 0;
            for (long t : log) {
                if (++i == needed) {
                    expiring = t;
                    break;
                }
            }
            return Decision.deny(cfg.limit() - size, expiring + cfg.windowNanos() - now);
        }
    }

    @Override
    public String name() {
        return "sliding-log";
    }
}
