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
