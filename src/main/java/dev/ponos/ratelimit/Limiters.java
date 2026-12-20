package dev.ponos.ratelimit;

import java.util.List;
import java.util.function.Function;

/** Registry of the available algorithms. */
public final class Limiters {
    private Limiters() {}

    public static final List<String> NAMES =
            List.of("fixed-window", "sliding-log", "sliding-counter", "token-bucket", "gcra");

    public static RateLimiter create(String name, Config cfg) {
        return factory(name).apply(cfg);
    }

    public static Function<Config, RateLimiter> factory(String name) {
        return switch (name) {
            case "fixed-window" -> FixedWindowLimiter::new;
            case "sliding-log" -> SlidingWindowLogLimiter::new;
            case "sliding-counter" -> SlidingWindowCounterLimiter::new;
            case "token-bucket" -> TokenBucketLimiter::new;
            case "gcra" -> GcraLimiter::new;
            default -> throw new IllegalArgumentException(
                    "unknown algorithm '" + name + "', expected one of " + NAMES);
        };
    }
}
