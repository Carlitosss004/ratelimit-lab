package dev.ponos.ratelimit;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LimiterTest {
    private static final long MS = 1_000_000L;
    private static final long WINDOW = 1000 * MS;

    private static RateLimiter make(String algo, int limit, ManualClock clock) {
        return Limiters.create(algo, Config.of(limit, WINDOW).withClock(clock));
    }

    @ParameterizedTest
    @ValueSource(strings = {"fixed-window", "sliding-log", "sliding-counter", "token-bucket", "gcra"})
    void admitsExactlyLimitThenDenies(String algo) {
        ManualClock clock = new ManualClock(10 * WINDOW);
        RateLimiter l = make(algo, 5, clock);
        for (int i = 0; i < 5; i++) assertTrue(l.tryAcquire("k").allowed(), algo + " #" + i);
        Decision d = l.tryAcquire("k");
        assertFalse(d.allowed());
        assertTrue(d.retryAfterNanos() > 0);
        assertTrue(d.retryAfterNanos() <= 2 * WINDOW); // sliding-counter is approximate
    }

    @ParameterizedTest
    @ValueSource(strings = {"fixed-window", "sliding-log", "sliding-counter", "token-bucket", "gcra"})
    void retryAfterIsHonest(String algo) {
        ManualClock clock = new ManualClock(10 * WINDOW + 123);
        RateLimiter l = make(algo, 4, clock);
        for (int i = 0; i < 4; i++) l.tryAcquire("k");
        clock.advance(WINDOW / 10);
        Decision d = l.tryAcquire("k");
        assertFalse(d.allowed());
        clock.advance(d.retryAfterNanos() + 1000);
        assertTrue(l.tryAcquire("k").allowed(), algo + " should admit after retryAfter");
    }

    @ParameterizedTest
    @ValueSource(strings = {"fixed-window", "sliding-log", "sliding-counter", "token-bucket", "gcra"})
    void keysAreIndependent(String algo) {
        ManualClock clock = new ManualClock(5 * WINDOW);
        RateLimiter l = make(algo, 1, clock);
        assertTrue(l.tryAcquire("a").allowed());
        assertFalse(l.tryAcquire("a").allowed());
        assertTrue(l.tryAcquire("b").allowed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"fixed-window", "sliding-log", "sliding-counter", "token-bucket", "gcra"})
    void deniedRequestsConsumeNothingAndMultiPermitWorks(String algo) {
        ManualClock clock = new ManualClock(5 * WINDOW);
        RateLimiter l = make(algo, 10, clock);
        assertTrue(l.tryAcquire("k", 8).allowed());
        assertFalse(l.tryAcquire("k", 5).allowed());
        assertTrue(l.tryAcquire("k", 2).allowed());
        assertFalse(l.tryAcquire("k", 1).allowed());
        assertFalse(l.tryAcquire("k", 11).allowed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"fixed-window", "sliding-log", "sliding-counter", "token-bucket", "gcra"})
    void fullyRecoversAfterIdleWindow(String algo) {
        ManualClock clock = new ManualClock(5 * WINDOW);
        RateLimiter l = make(algo, 3, clock);
        for (int i = 0; i < 3; i++) l.tryAcquire("k");
        clock.advance(2 * WINDOW);
        for (int i = 0; i < 3; i++) assertTrue(l.tryAcquire("k").allowed(), algo);
    }

    @Test
    void fixedWindowAllowsDoubleAcrossBoundary() {
        ManualClock clock = new ManualClock(WINDOW - MS);
        RateLimiter l = make("fixed-window", 10, clock);
        int ok = 0;
        for (int i = 0; i < 10; i++) if (l.tryAcquire("k").allowed()) ok++;
        clock.advance(2 * MS);
        for (int i = 0; i < 10; i++) if (l.tryAcquire("k").allowed()) ok++;
        assertEquals(20, ok);
    }

    @Test
    void slidingLogNeverExceedsLimitAcrossBoundary() {
        ManualClock clock = new ManualClock(WINDOW - MS);
        RateLimiter l = make("sliding-log", 10, clock);
        int ok = 0;
        for (int i = 0; i < 10; i++) if (l.tryAcquire("k").allowed()) ok++;
        clock.advance(2 * MS);
        for (int i = 0; i < 10; i++) if (l.tryAcquire("k").allowed()) ok++;
        assertEquals(10, ok);
    }

    @Test
    void slidingCounterWeightsPreviousWindow() {
        ManualClock clock = new ManualClock(WINDOW); // start of window 1
        RateLimiter l = make("sliding-counter", 10, clock);
        clock.set(WINDOW + WINDOW - 1); // end of window 1
        for (int i = 0; i < 10; i++) assertTrue(l.tryAcquire("k").allowed());
        clock.set(2 * WINDOW + WINDOW / 2); // halfway through window 2: half of 10 still counts
        int ok = 0;
        for (int i = 0; i < 10; i++) if (l.tryAcquire("k").allowed()) ok++;
        assertEquals(5, ok);
    }

    @Test
    void tokenBucketRefillsContinuously() {
        ManualClock clock = new ManualClock(0);
        RateLimiter l = make("token-bucket", 10, clock);
        for (int i = 0; i < 10; i++) assertTrue(l.tryAcquire("k").allowed());
        assertFalse(l.tryAcquire("k").allowed());
        clock.advance(WINDOW / 10); // one token
        assertTrue(l.tryAcquire("k").allowed());
        assertFalse(l.tryAcquire("k").allowed());
    }

    @Test
    void gcraSpacesPermitsExactly() {
        ManualClock clock = new ManualClock(0);
        RateLimiter l = make("gcra", 10, clock);
        for (int i = 0; i < 10; i++) assertTrue(l.tryAcquire("k").allowed());
        Decision d = l.tryAcquire("k");
        assertFalse(d.allowed());
        assertEquals(WINDOW / 10, d.retryAfterNanos());
    }

    @Test
    void remainingDecreases() {
        ManualClock clock = new ManualClock(WINDOW);
        RateLimiter l = make("sliding-log", 3, clock);
        assertEquals(2, l.tryAcquire("k").remaining());
        assertEquals(1, l.tryAcquire("k").remaining());
        assertEquals(0, l.tryAcquire("k").remaining());
    }

    @Test
    void rejectsBadInput() {
        assertThrows(IllegalArgumentException.class, () -> Config.of(0, WINDOW));
        assertThrows(IllegalArgumentException.class, () -> Config.of(1, 0));
        assertThrows(IllegalArgumentException.class, () -> Limiters.create("nope", Config.of(1, WINDOW)));
        assertThrows(IllegalArgumentException.class,
                () -> make("gcra", 1, new ManualClock(0)).tryAcquire("k", 0));
        assertThrows(IllegalArgumentException.class, () -> new ManualClock(5).set(4));
    }

    @ParameterizedTest
    @ValueSource(strings = {"fixed-window", "sliding-log", "sliding-counter", "token-bucket", "gcra"})
    void concurrentCallersNeverOverAdmit(String algo) throws Exception {
        ManualClock clock = new ManualClock(5 * WINDOW);
        RateLimiter l = make(algo, 100, clock);
        AtomicInteger ok = new AtomicInteger();
        List<Thread> ts = new java.util.ArrayList<>();
        for (int t = 0; t < 8; t++) {
            Thread th = new Thread(() -> {
                for (int i = 0; i < 100; i++) if (l.tryAcquire("shared").allowed()) ok.incrementAndGet();
            });
            ts.add(th);
            th.start();
        }
        for (Thread th : ts) th.join();
        assertEquals(100, ok.get(), algo);
    }
}
