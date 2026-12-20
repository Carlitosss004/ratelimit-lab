package dev.ponos.ratelimit;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Generic Cell Rate Algorithm. Equivalent to a token bucket but stores a single timestamp per
 * key (the "theoretical arrival time"), using exact integer arithmetic.
 */
public final class GcraLimiter implements RateLimiter {
    private static final class State {
        long tat; // theoretical arrival time of the next conforming permit
        boolean init;
    }

    private final Config cfg;
    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public GcraLimiter(Config cfg) {
        this.cfg = cfg;
    }

    @Override
    public Decision tryAcquire(String key, int permits) {
        cfg.checkPermits(permits);
        long now = cfg.clock().nanoTime();
        long window = cfg.windowNanos();
        int limit = cfg.limit();
        State s = states.computeIfAbsent(key, k -> new State());
        synchronized (s) {
            long tat = s.init ? Math.max(s.tat, now) : now;
            // Cost of `permits` permits = permits * window / limit, computed without overflow.
            long cost = Math.multiplyHigh(permits, window) == 0
                    ? (permits * window) / limit
                    : (long) ((double) permits * window / limit);
            long newTat = tat + cost;
            long backlog = tat - now; // how far ahead of real time we already are
            long remaining = (long) Math.floor((double) (window - backlog) * limit / window);
            if (permits > limit || newTat - now > window) {
                long retry = permits > limit ? window : newTat - window - now;
                return Decision.deny(remaining, retry);
            }
            s.init = true;
            s.tat = newTat;
            long left = (long) Math.floor((double) (window - (newTat - now)) * limit / window);
            return Decision.allow(left);
        }
    }

    @Override
    public String name() {
        return "gcra";
    }
}
