package dev.ponos.ratelimit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Command line entry point: compare rate limiting algorithms on synthetic traffic. */
public final class Main {
    private Main() {}

    public static void main(String[] args) {
        try {
            System.out.print(run(args));
        } catch (IllegalArgumentException e) {
            System.err.println("error: " + e.getMessage());
            System.err.println();
            System.err.print(usage());
            System.exit(2);
        }
    }

    static String usage() {
        return """
                usage: ratelimit-lab [--limit N] [--window-ms MS] [--windows N] [--seed N]
                                     [--workload NAME[,NAME...]] [--algo NAME[,NAME...]]

                  workloads:  %s
                  algorithms: %s
                defaults: --limit 100 --window-ms 1000 --windows 20 --seed 42, all workloads and algorithms
                """.formatted(String.join(", ", Workload.NAMES), String.join(", ", Limiters.NAMES));
    }

    static String run(String[] args) {
        int limit = 100;
        long windowMs = 1000;
        int windows = 20;
        long seed = 42;
        List<String> workloads = Workload.NAMES;
        List<String> algos = Limiters.NAMES;
        for (int i = 0; i < args.length; i++) {
            String flag = args[i];
            if (i + 1 >= args.length) throw new IllegalArgumentException("missing value for " + flag);
            String v = args[++i];
            try {
                switch (flag) {
                    case "--limit" -> limit = Integer.parseInt(v);
                    case "--window-ms" -> windowMs = Long.parseLong(v);
                    case "--windows" -> windows = Integer.parseInt(v);
                    case "--seed" -> seed = Long.parseLong(v);
                    case "--workload" -> workloads = List.of(v.split(","));
                    case "--algo" -> algos = List.of(v.split(","));
                    default -> throw new IllegalArgumentException("unknown option " + flag);
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("invalid number for " + flag + ": " + v);
            }
        }
        if (windows <= 0) throw new IllegalArgumentException("--windows must be positive");
        Config cfg = Config.of(limit, windowMs * 1_000_000L);

        StringBuilder sb = new StringBuilder();
        for (String w : workloads) {
            List<Workload.Request> reqs = Workload.generate(w, limit, cfg.windowNanos(), windows, seed);
            sb.append(String.format(Locale.ROOT, "workload: %s (%d requests, limit %d per %d ms)%n",
                    w, reqs.size(), limit, windowMs));
            sb.append(String.format(Locale.ROOT, "  %-16s %8s %8s %8s %10s%n",
                    "algorithm", "allowed", "denied", "peak", "overshoot"));
            for (String a : algos) {
                Simulation.Result r = Simulation.run(a, cfg, reqs);
                sb.append(String.format(Locale.ROOT, "  %-16s %8d %8d %8d %9.2fx%n",
                        a, r.allowed(), r.denied(), r.peakInWindow(), r.overshoot()));
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
