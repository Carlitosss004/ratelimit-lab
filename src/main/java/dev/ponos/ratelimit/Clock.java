package dev.ponos.ratelimit;

/** Monotonic time source in nanoseconds, injectable so limiters are deterministic under test. */
public interface Clock {
    long nanoTime();

    Clock SYSTEM = System::nanoTime;
}
