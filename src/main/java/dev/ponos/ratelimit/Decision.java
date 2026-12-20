package dev.ponos.ratelimit;

/**
 * Outcome of a rate limit check.
 *
 * @param allowed          whether the request may proceed
 * @param remaining        approximate number of permits still available right now
 * @param retryAfterNanos  0 when allowed; otherwise how long to wait before a retry can succeed
 */
public record Decision(boolean allowed, long remaining, long retryAfterNanos) {
    public static Decision allow(long remaining) {
        return new Decision(true, Math.max(0, remaining), 0);
    }

    public static Decision deny(long remaining, long retryAfterNanos) {
        return new Decision(false, Math.max(0, remaining), Math.max(1, retryAfterNanos));
    }
}
