# ratelimit-lab

Five classic rate limiting algorithms in plain Java 17 (no frameworks), plus a deterministic simulator that replays synthetic traffic against each and reports how much load actually gets through.

Most rate limiter write-ups say "fixed window allows 2x bursts at the boundary". This project lets you *measure* that, and see how the sliding window log, sliding window counter, token bucket and GCRA behave on the same traffic.

## Algorithms

| name | state per key | behaviour |
|---|---|---|
| `fixed-window` | 2 longs | cheapest; up to 2x limit across a window boundary |
| `sliding-log` | one timestamp per permit | exact; never exceeds the limit in any window |
| `sliding-counter` | 2 counters | approximate sliding window (previous window weighted by overlap) |
| `token-bucket` | double + timestamp | allows bursts up to capacity, then smooths to the refill rate |
| `gcra` | 1 timestamp | token bucket semantics with exact integer arithmetic |

All implement `RateLimiter.tryAcquire(key, permits)`, return a `Decision` (allowed, remaining, retry-after) and are thread-safe. Time comes from an injectable `Clock`, so everything is testable without sleeping.

## Build and run

Requires JDK 17+ and Maven.

```
mvn package
java -jar target/ratelimit-lab-1.0.0.jar --workload boundary,poisson --windows 20
```

Options: `--limit N` `--window-ms MS` `--windows N` `--seed N` `--workload a,b` `--algo a,b`.
Workloads: `steady`, `poisson`, `burst`, `boundary`. "peak" is the most requests admitted inside any one-window interval; "overshoot" is peak / limit.

Output:

```
workload: boundary (4000 requests, limit 100 per 1000 ms)
  algorithm         allowed   denied     peak  overshoot
  fixed-window         2100     1900      200      2.00x
  sliding-log          2000     2000      100      1.00x
  sliding-counter      1982     2018      100      1.00x
  token-bucket         2000     2000      100      1.00x
  gcra                 2000     2000      100      1.00x

workload: poisson (2391 requests, limit 100 per 1000 ms)
  algorithm         allowed   denied     peak  overshoot
  fixed-window         2000      391      124      1.24x
  sliding-log          1938      453      100      1.00x
  sliding-counter      1946      445      106      1.06x
  token-bucket         2093      298      133      1.33x
  gcra                 2093      298      133      1.33x
```

The fixed window admits 200 requests in one window under the boundary attack; the exact log never exceeds 100; the token bucket and GCRA stay within the limit there but admit up to 1.5x on steady overload (initial burst plus refill).

Library use:

```java
RateLimiter l = Limiters.create("gcra", Config.of(100, 1_000_000_000L)); // 100 per second
Decision d = l.tryAcquire("user-42");
if (!d.allowed()) System.out.println("retry in " + d.retryAfterNanos() / 1_000_000 + " ms");
```

## Tests

```
mvn test
```

43 tests cover every algorithm (limit enforcement, honest retry-after, key isolation, multi-permit requests, recovery, 8-thread contention) plus the boundary-attack behaviour, simulator maths, determinism and CLI errors.

## Design notes

- `Config` + `Clock` are shared; each limiter holds a `ConcurrentHashMap` of per-key state and locks only that key's state object.
- The simulator drives a `ManualClock`, so results are exactly reproducible (Poisson traffic is seeded).
- Peak load is computed with a two-pointer scan over admitted timestamps, independent of the limiter's own bookkeeping.
- Idle keys are never evicted; a production deployment would add TTL cleanup.

## License

MIT


---
<sub>Part of my daily project series, built autonomously with Ponos and Claude Code.</sub>
