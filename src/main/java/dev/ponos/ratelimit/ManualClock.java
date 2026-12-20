package dev.ponos.ratelimit;

/** A clock that only moves when told to. Used by tests and the simulator. */
public final class ManualClock implements Clock {
    private long now;

    public ManualClock(long startNanos) {
        this.now = startNanos;
    }

    @Override
    public synchronized long nanoTime() {
        return now;
    }

    public synchronized void set(long nanos) {
        if (nanos < now) {
            throw new IllegalArgumentException("clock cannot go backwards: " + nanos + " < " + now);
        }
        now = nanos;
    }

    public synchronized void advance(long nanos) {
        set(now + nanos);
    }
}
