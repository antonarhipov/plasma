---
# bloodfold-9zmy
title: 'Phase 1: Solver core'
status: completed
type: epic
priority: normal
created_at: 2026-12-30T00:31:07Z
updated_at: 2026-12-30T01:02:36Z
parent: bloodfold-dsmh
blocked_by:
    - bloodfold-debj
---

- [x] Solution as index vectors (entities, facts, value ranges), basic planning variable, pinning
- [x] Score types: one Copy Score with Simple/HardSoft/HardMediumSoft/Bendable/HardSoftDecimal kinds, std.Ord impl
- [x] Easy score calculator, then an incremental calculator interface
- [x] Moves: change, swap, pillar change, pillar swap, multi, as an enum with do/undo
- [x] Construction heuristics: First Fit (Decreasing), Weakest/Strongest Fit (Decreasing), Allocate To Value From Queue, Cheapest Insertion
- [x] Local search: HC, LA, DLA, SA, Tabu, Great Deluge, Step Counting HC; exhaustive search (BF, B&B)
- [x] Termination: time spent, unimproved time, best score reached, step count
- [x] Seedable PRNG (std.rand); deterministic runs use step/move limits (time uses std.perf.now_ns, not the Clock service)
- [x] School timetabling and employee scheduling examples with own seeded generators (no Timefold data copied)
- [x] Seeded differential tests (8 seeds each) against from-scratch easy scores (instead of std.Tape)

## Summary of Changes

src/score, model, director, termination, acceptor, selector, solver. N-Queens tests for every acceptor and CH kind, exhaustive search, pinning, determinism and FULL_ASSERT.
