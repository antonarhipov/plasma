# Benchmarks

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
| bloodfold (Blood 0.0.25, `--release`) | 151,779 | 0hard/-760soft |

Timefold's own `SolutionManager.update` scores bloodfold's final timetable (from an earlier
run, `0hard/-783soft`) the same,
matching bloodfold's incremental score. (Before late acceptance took over Timefold 2.x's buffer
reset on a new hard score, bloodfold reached `0hard/37soft` here. The reset is Timefold's
behavior, so parity wins.)

Run them:

```
blood run --release bloodfold.bench.main -- 10          # bloodfold
blood run --release bloodfold.bench.main -- 10 dump > sol.txt
cd bench/java && mvn -q package && mvn -q dependency:build-classpath -Dmdep.outputFile=cp.txt
java -cp target/classes:$(cat cp.txt) bench.SchoolBench 10            # Timefold
java -cp target/classes:$(cat cp.txt) bench.SchoolBench 0 score < sol.txt   # Timefold scores bloodfold's result
```

One run each; the search paths differ (different random streams), so the score gap is
indicative, not a controlled quality comparison.

## Vehicle routing (list variable, cascading shadow)

Capacitated VRP with time windows: 8 vehicles, 120 visits, SplitMix64 data seed 1 (identical
data on both sides, checked by a demand checksum of 555 and a due-time checksum of 47394), the
same four constraints (`examples/vrp.blood`, `bench/java/src/main/java/bench/VrpBench.java`).
Timefold models arrival time with `@ShadowVariable` + `@ShadowSources` on
`@PreviousElementShadowVariable` / `@InverseRelationShadowVariable`; bloodfold with a list shadow
(`Model.list_shadow`). Default phases on both sides, 10 seconds, one thread.

**Score parity, both directions:**

- Timefold's `SolutionManager.update` scores bloodfold's best routes (seed 1) as
  `0hard/-1794soft`, the score bloodfold reports.
- bloodfold's network and its from-scratch easy score both score Timefold's best routes as
  `0hard/-1978soft`, the score Timefold reports.

**Search, data seeds 2 to 4** (one run each):

| seed | bloodfold best | bloodfold moves/s | Timefold 2.9.0 best | Timefold moves/s |
|---|---|---|---|---|
| 2 | 0hard/-2050soft | 131,966 | 0hard/-1979soft | 159,082 |
| 3 | 0hard/-2045soft | 131,218 | 0hard/-1945soft | 165,403 |
| 4 | 0hard/-2161soft | 131,714 | 0hard/-2073soft | 164,258 |

Timefold evaluates list moves about 15% faster here; bloodfold's runs ended with shorter routes
on every seed. The search paths and default neighbourhoods differ, so this is indicative only.

```
blood run --release bloodfold.bench.vrp.main -- 10 dump 1 > routes.txt        # bloodfold
java -cp target/classes:$(cat cp.txt) bench.VrpBench 0 score < routes.txt      # Timefold scores them
java -cp target/classes:$(cat cp.txt) bench.VrpBench 10 dump 1 > tf.txt        # Timefold
blood run --release bloodfold.bench.vrp.main -- score < tf.txt                # bloodfold scores them
```

## Employee scheduling (nullable variable, group-by, consecutive runs, exists)

30 employees, 14 days, 84 shifts, SplitMix64 data seed 1 (identical data, checked by a skills
checksum of 193 and a shift-skill checksum of 139), the same eleven constraints
(`examples/employees.blood`, `bench/java/src/main/java/bench/EmployeeBench.java`). The Java side
uses `forEachIncludingUnassigned`, `Joiners.overlapping`, `ifExists`,
`ConstraintCollectors.toConsecutiveSequences` and a two-stage `groupBy` for the load-balance
term (bloodfold's `n * sum(x^2) - (sum x)^2`; Timefold's own `loadBalance` reports a square root).

**Score parity:** Timefold scores bloodfold's best roster (seed 1) as `0hard/0medium/-134soft`,
the score bloodfold reports.

**Every constraint, random assignments:** `bench.employees.main random K` and
`bench.vrp.main random K` print a random assignment (a quarter of the shifts unassigned; all
visits on three vehicles) and bloodfold's score; every one of the 15 constraints is non-zero.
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

| seed | bloodfold best | bloodfold moves/s | Timefold best | Timefold moves/s |
|---|---|---|---|---|
| 1 | 0hard/0medium/-66soft | 281,877 | 0hard/0medium/-67soft | 75,983 |
| 2 | 0hard/0medium/-144soft | 272,851 | 0hard/0medium/-144soft | 74,746 |
| 3 | 0hard/0medium/-119soft | 277,129 | 0hard/0medium/-119soft | 75,814 |
| 4 | 0hard/0medium/-41soft | 238,089 | 0hard/0medium/-44soft | 65,513 |

Both solvers now draw the same random numbers in the same places (`docs/parity.md`), so a
time-limited run follows the same search path and differs only in how far it gets in 10
seconds. That is why the employee scores nearly coincide. For routing, bloodfold's default
union used to add sublist moves and 3-opt and reached about -1700; it is now Timefold's
(list change, list swap, 2-opt), and so are the results.

**Same deterministic search on both sides:** Timefold's documented tabu search (entity tabu 7,
accepted count limit 1000, change and swap moves in `ORIGINAL` selection order), stopped after
300 local search steps (`... 120 - K tabu 30 14 300`). Moves come in the same order on both
sides, and the pick among tied best moves uses the same random stream:

| seed | bloodfold best | Timefold best |
|---|---|---|
| 1 | 0hard/0medium/-128soft | 0hard/0medium/-128soft |
| 2 | 0hard/0medium/-319soft | 0hard/0medium/-319soft |
| 3 | 0hard/0medium/-151soft | 0hard/0medium/-151soft |

```
blood run --release bloodfold.bench.employees.main -- 10 dump 1 > roster.txt
java -cp target/classes:$(cat cp.txt) bench.EmployeeBench 0 score < roster.txt
blood run --release bloodfold.bench.employees.main -- random 3 > r.txt
java -cp target/classes:$(cat cp.txt) bench.EmployeeBench 0 score < r.txt
blood run --release bloodfold.bench.employees.main -- 120 - 1 tabu 30 14 300
java -cp target/classes:$(cat cp.txt) bench.EmployeeBench 120 - 1 tabu 30 14 300
```
