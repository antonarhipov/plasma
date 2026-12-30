---
# bloodfold-b00h
title: Cross-check every core feature area against Timefold 2.9.0
status: completed
type: task
created_at: 2026-12-30T03:32:09Z
updated_at: 2026-12-30T03:32:09Z
---

Close the parity gaps listed in docs/parity.md: every core feature area gets a Timefold CE cross-check.

- [x] Construction heuristics, all eight types: identical solutions (school, routing, employees seeds 1-4)
- [x] Exhaustive search: same optima (brute force, branch and bound)
- [x] Per-constraint score totals (score analysis is Enterprise-only in 2.x)
- [x] Tabu search traces, basic and list variables
- [x] Pillar moves under ORIGINAL (subPillarType NONE)
- [x] Score types: 1000 pairs identical
- [x] Ruin and recreate: counts, draw rules, recreate order
- [x] Real-time planning: warm start with pinning
- [x] Acceptors: HC, LA, DLA, GD, SCHC end in Timefold's solution
- [x] Unimproved step termination

## Summary of Changes

Bugs fixed along the way:
- branch and bound pruned without a valid bound
- list-move tabu read values after the move
- tabu expired one step early
- an unbounded accepted count limit overflowed

Parity changes, to match Timefold:
- default construction: decreasing difficulty, increasing strength
- variables in name order; unassigned first
- list destination order; ordered pairs in both directions for swaps
- late acceptance buffer reset; diversified late acceptance per-move state; great deluge water formula
- ruin counts

Evidence is in docs/parity.md and docs/benchmarks.md.
