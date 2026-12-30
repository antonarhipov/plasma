# Benchmarks

## Same work, both sides: speed

Both solvers draw the same random numbers in the same places (`docs/parity.md`), so with a
step limit instead of a time limit they do the same search, move for move. The final scores
below are identical on both sides, and so are the move counts. Only the time differs, which
makes this a controlled speed comparison of the solver engines and score calculation.

Default phases (construction, then late acceptance), local search stopped after a step count.
Apple M3 Max, one solver thread. Timefold 2.9.0 on Corretto 25.0.1 (default `PHASE_ASSERT`),
Plasma on Blood 0.0.25 `--release`. The machine had other work running (load 5 to 11), so
the two sides ran interleaved, round by round, and the table shows the best of five rounds.
"Warm" is the second solve in one JVM (`-Dreps=2`), after the JIT has compiled the hot code.
"Cold" is a single solve in a fresh JVM, as a one-shot run would do it; add about 1.5 s for JVM
start. Timefold's phase times and speeds come from its INFO log; Plasma's construction time
comes from a construction-only run (it is deterministic too).

| problem | steps | final score (both) | Timefold LS, warm | Plasma LS | LS ratio | Timefold solve, cold / warm | Plasma solve |
|---|---|---|---|---|---|---|---|
| School, 400 lessons | 100,000 | 0hard/-892soft | 7.16 s (132k moves/s) | 7.10 s (133k moves/s) | 1.0x | 9.4 s / 7.8 s | 7.4 s |
| Employees, 84 shifts | 50,000 | 0hard/0medium/-67soft | 6.36 s (90k moves/s) | 2.06 s (278k moves/s) | Plasma 3.1x | 8.4 s / 6.4 s | 2.1 s |
| Routing, 8 x 120 | 30,000 | 0hard/-1934soft | 9.93 s (179k moves/s) | 13.56 s (131k moves/s) | Timefold 1.37x | 11.1 s / 10.0 s | 13.6 s |

What it says:

- **Basic variables, joins:** school timetabling is a tie in local search. Plasma's
  construction is about twice as fast (300 ms vs 670 ms warm), so it wins the solve by a little.
- **Group-by heavy scoring:** employees is where Plasma pulls ahead. Its consecutive-runs
  and load-balance collectors are native; the Java side builds load balance from two `groupBy`
  stages (Timefold's own `loadBalance` reports a square root, so it can't be used for the same
  score). Part of the 3x is that modelling difference, not the engine.
- **List variables:** routing is Timefold's. Its list moves and list shadow updates are about
  37% faster. That is the place to profile next (the release binary has no symbols yet).
- **Load hurts the JVM more:** at load 13 to 20, Timefold took 14.4 s on the employees run and
  Plasma 2.3 to 2.9 s; Timefold's JIT and GC threads compete with the other work.

The latest full run, with its raw log, is in
[bench/reports/2026-12-30-speed.md](https://github.com/antonarhipov/plasma/blob/main/bench/reports/2026-12-30-speed.md); `bench/compare.sh`
repeats all of it. Single runs by hand (`bench/java` built as below):

```
java -Dreps=2 -Dorg.slf4j.simpleLogger.defaultLogLevel=info -cp target/classes:$(cat cp.txt) bench.SchoolBench 600 - - ls 100000
blood run --release plasma.bench.main -- 600 - - ls 100000
java -Dreps=2 -Dorg.slf4j.simpleLogger.defaultLogLevel=info -cp target/classes:$(cat cp.txt) bench.EmployeeBench 600 - 1 ls 30 14 50000
blood run --release plasma.bench.employees.main -- 600 - 1 ls 30 14 50000
java -Dreps=2 -Dorg.slf4j.simpleLogger.defaultLogLevel=info -cp target/classes:$(cat cp.txt) bench.VrpBench 600 - 1 ls 8 120 30000
blood run --release plasma.bench.vrp.main -- 600 - 1 ls 8 120 30000
```

## School timetabling vs Timefold Solver 2.9.0

Same generated problem in both (5 days x 10 timeslots, 10 rooms, 400 lessons, 40 teachers,
20 student groups, SplitMix64 seed 1; the generators produce identical data, checked by a
teacher checksum of 7630), same six constraints (`examples/school.blood`,
`bench/java/src/main/java/bench/SchoolBench.java`), default phases (Timefold's default
construction, which is first fit here since lessons declare no difficulty, then late
acceptance with change and swap moves), 10 seconds, Apple Silicon, one thread.

| | moves evaluated / s | best score after 10 s |
|---|---|---|
| Timefold 2.9.0 (JDK 25, default PHASE_ASSERT mode) | 121,457 | 0hard/-865soft |
| Plasma (Blood 0.0.25, `--release`) | 151,779 | 0hard/-760soft |

Timefold's own `SolutionManager.update` scores Plasma's final timetable (from an earlier
run, `0hard/-783soft`) the same,
matching Plasma's incremental score. (Before late acceptance took over Timefold 2.x's buffer
reset on a new hard score, Plasma reached `0hard/37soft` here. The reset is Timefold's
behavior, so parity wins.)

Run them:

```
blood run --release plasma.bench.main -- 10          # plasma
blood run --release plasma.bench.main -- 10 dump > sol.txt
cd bench/java && mvn -q package && mvn -q dependency:build-classpath -Dmdep.outputFile=cp.txt
java -cp target/classes:$(cat cp.txt) bench.SchoolBench 10            # Timefold
java -cp target/classes:$(cat cp.txt) bench.SchoolBench 0 score < sol.txt   # Timefold scores plasma's result
```

One run each; the search paths differ (different random streams), so the score gap is
indicative, not a controlled quality comparison.

## Vehicle routing (list variable, cascading shadow)

Capacitated VRP with time windows: 8 vehicles, 120 visits, SplitMix64 data seed 1 (identical
data on both sides, checked by a demand checksum of 555 and a due-time checksum of 47394), the
same four constraints (`examples/vrp.blood`, `bench/java/src/main/java/bench/VrpBench.java`).
Timefold models arrival time with `@ShadowVariable` + `@ShadowSources` on
`@PreviousElementShadowVariable` / `@InverseRelationShadowVariable`; Plasma with a list shadow
(`Model.list_shadow`). Default phases on both sides, 10 seconds, one thread.

**Score parity, both directions:**

- Timefold's `SolutionManager.update` scores Plasma's best routes (seed 1) as
  `0hard/-1794soft`, the score Plasma reports.
- Plasma's network and its from-scratch easy score both score Timefold's best routes as
  `0hard/-1978soft`, the score Timefold reports.

**Search, data seeds 2 to 4** (one run each):

| seed | Plasma best | Plasma moves/s | Timefold 2.9.0 best | Timefold moves/s |
|---|---|---|---|---|
| 2 | 0hard/-2050soft | 131,966 | 0hard/-1979soft | 159,082 |
| 3 | 0hard/-2045soft | 131,218 | 0hard/-1945soft | 165,403 |
| 4 | 0hard/-2161soft | 131,714 | 0hard/-2073soft | 164,258 |

Timefold evaluates list moves about 15% faster here; Plasma's runs ended with shorter routes
on every seed. The search paths and default neighbourhoods differ, so this is indicative only.

```
blood run --release plasma.bench.vrp.main -- 10 dump 1 > routes.txt        # plasma
java -cp target/classes:$(cat cp.txt) bench.VrpBench 0 score < routes.txt      # Timefold scores them
java -cp target/classes:$(cat cp.txt) bench.VrpBench 10 dump 1 > tf.txt        # Timefold
blood run --release plasma.bench.vrp.main -- score < tf.txt                # plasma scores them
```

## Employee scheduling (nullable variable, group-by, consecutive runs, exists)

30 employees, 14 days, 84 shifts, SplitMix64 data seed 1 (identical data, checked by a skills
checksum of 193 and a shift-skill checksum of 139), the same eleven constraints
(`examples/employees.blood`, `bench/java/src/main/java/bench/EmployeeBench.java`). The Java side
uses `forEachIncludingUnassigned`, `Joiners.overlapping`, `ifExists`,
`ConstraintCollectors.toConsecutiveSequences` and a two-stage `groupBy` for the load-balance
term (Plasma's `n * sum(x^2) - (sum x)^2`; Timefold's own `loadBalance` reports a square root).

**Score parity:** Timefold scores Plasma's best roster (seed 1) as `0hard/0medium/-134soft`,
the score Plasma reports.

**Every constraint, random assignments:** `bench.employees.main random K` and
`bench.vrp.main random K` print a random assignment (a quarter of the shifts unassigned; all
visits on three vehicles) and Plasma's score; every one of the 15 constraints is non-zero.
Timefold scores all ten (K = 1 to 5 for each problem) identically:

| K | employees (both) | VRP (both) |
|---|---|---|
| 1 | -15408hard/-22medium/-205soft | -135341hard/-6645soft |
| 2 | -13131hard/-23medium/-217soft | -132018hard/-6035soft |
| 3 | -16268hard/-17medium/-407soft | -141118hard/-6584soft |
| 4 | -13252hard/-17medium/-129soft | -124332hard/-6282soft |
| 5 | -17101hard/-16medium/-337soft | -123994hard/-6093soft |

**Search, default phases, data seeds 1 to 4, 10 s.** Both models declare shift difficulty
(required skill) and employee strength (skill count), so both default construction heuristics
are weakest fit decreasing, and local search is late acceptance with random moves on both
sides. The two runs are different random samples of the same algorithm:

| seed | Plasma best | Plasma moves/s | Timefold best | Timefold moves/s |
|---|---|---|---|---|
| 1 | 0hard/0medium/-66soft | 281,877 | 0hard/0medium/-67soft | 75,983 |
| 2 | 0hard/0medium/-144soft | 272,851 | 0hard/0medium/-144soft | 74,746 |
| 3 | 0hard/0medium/-119soft | 277,129 | 0hard/0medium/-119soft | 75,814 |
| 4 | 0hard/0medium/-41soft | 238,089 | 0hard/0medium/-44soft | 65,513 |

Both solvers now draw the same random numbers in the same places (`docs/parity.md`), so a
time-limited run follows the same search path and differs only in how far it gets in 10
seconds. That is why the employee scores nearly coincide. For routing, Plasma's default
union used to add sublist moves and 3-opt and reached about -1700; it is now Timefold's
(list change, list swap, 2-opt), and so are the results.

**Same deterministic search on both sides:** Timefold's documented tabu search (entity tabu 7,
accepted count limit 1000, change and swap moves in `ORIGINAL` selection order), stopped after
300 local search steps (`... 120 - K tabu 30 14 300`). Moves come in the same order on both
sides, and the pick among tied best moves uses the same random stream:

| seed | Plasma best | Timefold best |
|---|---|---|
| 1 | 0hard/0medium/-128soft | 0hard/0medium/-128soft |
| 2 | 0hard/0medium/-319soft | 0hard/0medium/-319soft |
| 3 | 0hard/0medium/-151soft | 0hard/0medium/-151soft |

```
blood run --release plasma.bench.employees.main -- 10 dump 1 > roster.txt
java -cp target/classes:$(cat cp.txt) bench.EmployeeBench 0 score < roster.txt
blood run --release plasma.bench.employees.main -- random 3 > r.txt
java -cp target/classes:$(cat cp.txt) bench.EmployeeBench 0 score < r.txt
blood run --release plasma.bench.employees.main -- 120 - 1 tabu 30 14 300
java -cp target/classes:$(cat cp.txt) bench.EmployeeBench 120 - 1 tabu 30 14 300
```
