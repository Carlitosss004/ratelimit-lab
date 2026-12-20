package dev.ponos.ratelimit;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Classic token bucket: capacity {@code limit}, refilled continuously at limit/window.
 * Allows bursts up to the capacity, then smooths to the refill rate.
 */
public final class TokenBucketLimiter implements RateLimiter {
    private static final class State {
        double tokens;
        long last;
        boolean init;
    }

    private final Config cfg;
    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    public TokenBucketLimiter(Config cfg) {
        this.cfg = cfg;
    }

    @Override
    public Decision tryAcquire(String key, int permits) {
        cfg.checkPermits(permits);
        long now = cfg.clock().nanoTime();
        double ratePerNano = (double) cfg.limit() / cfg.windowNanos();
        State s = states.computeIfAbsent(key, k -> new State());
        synchronized (s) {
            if (!s.init) {
                s.init = true;
                s.tokens = cfg.limit();
                s.last = now;
            }
            s.tokens = Math.min(cfg.limit(), s.tokens + (now - s.last) * ratePerNano);
            s.last = now;
            if (permits <= s.tokens) {
                s.tokens -= permits;
                return Decision.allow((long) Math.floor(s.tokens));
            }
            if (permits > cfg.limit()) {
                // Can never succeed; report a full window.
                return Decision.deny((long) Math.floor(s.tokens), cfg.windowNanos());
            }
            long retry = (long) Math.ceil((permits - s.tokens) / ratePerNano);
            return Decision.deny((long) Math.floor(s.tokens), retry);
        }
    }

    @Override
    public String name() {
        return "token-bucket";
    }
}
