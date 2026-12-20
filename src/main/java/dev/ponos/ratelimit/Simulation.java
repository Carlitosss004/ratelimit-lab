package dev.ponos.ratelimit;

import java.util.List;

/** Replays a workload against a limiter on a manual clock and measures what got through. */
public final class Simulation {
    /**
     * @param algorithm   limiter name
     * @param total       requests offered
     * @param allowed     requests admitted
     * @param peakInWindow most admitted requests inside any half-open interval of one window length
     * @param limit       configured limit
     */
    public record Result(String algorithm, int total, int allowed, int peakInWindow, int limit) {
        public int denied() {
            return total - allowed;
        }

        /** Worst-case admitted load relative to the limit; above 1.0 means the limit was violated. */
        public double overshoot() {
            return (double) peakInWindow / limit;
        }
    }

    private Simulation() {}

    public static Result run(String algorithm, Config base, List<Workload.Request> requests) {
        ManualClock clock = new ManualClock(0);
        RateLimiter limiter = Limiters.create(algorithm, base.withClock(clock));
        long[] admitted = new long[requests.size()];
        int n = 0;
        for (Workload.Request r : requests) {
            clock.set(Math.max(r.timeNanos(), clock.nanoTime()));
            if (limiter.tryAcquire(r.key()).allowed()) admitted[n++] = r.timeNanos();
        }
        return new Result(algorithm, requests.size(), n, peak(admitted, n, base.windowNanos()), base.limit());
    }

    /** Two-pointer scan for the densest window [t, t + window) over sorted timestamps. */
    static int peak(long[] times, int n, long window) {
        int best = 0;
        int lo = 0;
        for (int hi = 0; hi < n; hi++) {
            while (times[hi] - times[lo] >= window) lo++;
            best = Math.max(best, hi - lo + 1);
        }
        return best;
    }
}
