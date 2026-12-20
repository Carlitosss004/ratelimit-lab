package dev.ponos.ratelimit;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class SimulationTest {
    private static final Config CFG = Config.of(100, 1_000_000_000L);

    private static Simulation.Result run(String algo, String workload) {
        return Simulation.run(algo, CFG, Workload.generate(workload, 100, CFG.windowNanos(), 10, 7));
    }

    @Test
    void peakFindsDensestWindow() {
        long[] t = {0, 1, 2, 100, 101};
        assertEquals(3, Simulation.peak(t, 5, 10));
        assertEquals(5, Simulation.peak(t, 5, 1000));
        assertEquals(0, Simulation.peak(new long[0], 0, 10));
    }

    @Test
    void boundaryAttackBreaksFixedWindowOnly() {
        assertTrue(run("fixed-window", "boundary").overshoot() >= 1.9);
        assertEquals(1.0, run("sliding-log", "boundary").overshoot(), 1e-9);
        assertTrue(run("sliding-counter", "boundary").overshoot() <= 1.1);
    }

    @Test
    void slidingLogIsExactOnEveryWorkload() {
        for (String w : Workload.NAMES) {
            assertTrue(run("sliding-log", w).peakInWindow() <= 100, w);
        }
    }

    @Test
    void steadyOverloadAdmitsRoughlyTheLimitPerWindow() {
        Simulation.Result r = run("gcra", "steady");
        assertEquals(1000, r.allowed(), 110); // 10 windows * 100, plus the initial burst allowance
        assertEquals(r.total(), r.allowed() + r.denied());
    }

    @Test
    void workloadsAreDeterministicAndSorted() {
        List<Workload.Request> a = Workload.generate("poisson", 100, CFG.windowNanos(), 5, 3);
        List<Workload.Request> b = Workload.generate("poisson", 100, CFG.windowNanos(), 5, 3);
        assertEquals(a, b);
        for (String w : Workload.NAMES) {
            List<Workload.Request> r = Workload.generate(w, 100, CFG.windowNanos(), 5, 3);
            for (int i = 1; i < r.size(); i++) {
                assertTrue(r.get(i - 1).timeNanos() <= r.get(i).timeNanos(), w);
            }
        }
    }

    @Test
    void cliPrintsTableAndRejectsBadArgs() {
        String out = Main.run(new String[] {"--workload", "burst", "--algo", "gcra,fixed-window", "--windows", "3"});
        assertTrue(out.contains("workload: burst"));
        assertTrue(out.contains("gcra"));
        assertThrows(IllegalArgumentException.class, () -> Main.run(new String[] {"--limit", "abc"}));
        assertThrows(IllegalArgumentException.class, () -> Main.run(new String[] {"--bogus", "1"}));
        assertThrows(IllegalArgumentException.class, () -> Main.run(new String[] {"--limit"}));
        assertThrows(IllegalArgumentException.class, () -> Main.run(new String[] {"--algo", "x"}));
    }
}
