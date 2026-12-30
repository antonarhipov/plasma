# Benchmarks

## School timetabling vs Timefold Solver 2.9.0

Same generated problem in both (5 days x 10 timeslots, 10 rooms, 400 lessons, 40 teachers,
20 student groups, SplitMix64 seed 1; the generators produce identical data, checked by a
teacher checksum of 7630), same six constraints (`examples/school.blood`,
`bench/java/src/main/java/bench/SchoolBench.java`), default phases (First Fit, then Late
Acceptance with change and swap moves), 10 seconds, Apple Silicon, one thread.

| | moves evaluated / s | best score after 10 s |
|---|---|---|
| Timefold 2.9.0 (JDK 25, default PHASE_ASSERT mode) | 122,562 | 0hard/-862soft |
| bloodfold (Blood 0.0.25, `--release`) | ~165,000 | 0hard/37soft |

Timefold's own `SolutionManager.update` scores bloodfold's final timetable as `0hard/37soft`,
matching bloodfold's incremental score.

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
| 2 | 0hard/-1788soft | 140,274 | 0hard/-1979soft | 159,082 |
| 3 | 0hard/-1789soft | 137,188 | 0hard/-1945soft | 165,403 |
| 4 | 0hard/-1871soft | 142,612 | 0hard/-2073soft | 164,258 |

Timefold evaluates list moves about 15% faster here; bloodfold's runs ended with shorter routes
on every seed. The search paths and default neighbourhoods differ, so this is indicative only.

```
blood run --release bloodfold.bench.vrp.main -- 10 dump 1 > routes.txt        # bloodfold
java -cp target/classes:$(cat cp.txt) bench.VrpBench 0 score < routes.txt      # Timefold scores them
java -cp target/classes:$(cat cp.txt) bench.VrpBench 10 dump 1 > tf.txt        # Timefold
blood run --release bloodfold.bench.vrp.main -- score < tf.txt                # bloodfold scores them
```
