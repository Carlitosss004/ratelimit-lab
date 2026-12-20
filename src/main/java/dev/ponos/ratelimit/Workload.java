package dev.ponos.ratelimit;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Synthetic request streams, sorted by time. All generators are deterministic for a given seed. */
public final class Workload {
    public record Request(long timeNanos, String key) {}

    private Workload() {}

    public static final List<String> NAMES = List.of("steady", "poisson", "burst", "boundary");

    /**
     * @param name       one of {@link #NAMES}
     * @param limit      the configured limit, used to scale the load
     * @param windowNanos the configured window
     * @param windows    how many windows of traffic to generate
     */
    public static List<Request> generate(String name, int limit, long windowNanos, int windows, long seed) {
        return switch (name) {
            case "steady" -> steady(limit, windowNanos, windows);
            case "poisson" -> poisson(limit, windowNanos, windows, seed);
            case "burst" -> burst(limit, windowNanos, windows);
            case "boundary" -> boundary(limit, windowNanos, windows);
            default -> throw new IllegalArgumentException(
                    "unknown workload '" + name + "', expected one of " + NAMES);
        };
    }

    /** Evenly spaced requests at 1.5x the allowed rate. */
    static List<Request> steady(int limit, long window, int windows) {
        List<Request> out = new ArrayList<>();
        long total = (long) (limit * 1.5 * windows);
        for (long i = 0; i < total; i++) {
            out.add(new Request(i * window * windows / total, "client"));
        }
        return out;
    }

    /** Exponential inter-arrival times at 1.2x the allowed rate. */
    static List<Request> poisson(int limit, long window, int windows, long seed) {
        Random rnd = new Random(seed);
        List<Request> out = new ArrayList<>();
        double meanGap = window / (limit * 1.2);
        double t = 0;
        long end = window * windows;
        while (true) {
            t += -Math.log(1 - rnd.nextDouble()) * meanGap;
            if (t >= end) break;
            out.add(new Request((long) t, "client"));
        }
        return out;
    }

    /** Every window, a tight burst of 2x limit requests in the first 5% of the window. */
    static List<Request> burst(int limit, long window, int windows) {
        List<Request> out = new ArrayList<>();
        int n = limit * 2;
        for (int w = 0; w < windows; w++) {
            for (int i = 0; i < n; i++) {
                out.add(new Request(w * window + (long) (0.05 * window * i / n), "client"));
            }
        }
        return out;
    }

    /**
     * The classic fixed-window attack: limit requests just before each window boundary and
     * limit requests just after it, every window.
     */
    static List<Request> boundary(int limit, long window, int windows) {
        List<Request> out = new ArrayList<>();
        long eps = Math.max(1, window / 1000);
        for (int w = 1; w <= windows; w++) {
            long boundary = w * window;
            for (int i = 0; i < limit; i++) out.add(new Request(boundary - eps + i * eps / (limit + 1) / 2, "client"));
            for (int i = 0; i < limit; i++) out.add(new Request(boundary + i * eps / (limit + 1) / 2, "client"));
        }
        out.sort((a, b) -> Long.compare(a.timeNanos(), b.timeNanos()));
        return out;
    }
}
