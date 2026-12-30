---
# bloodfold-tu3h
title: 'Phase 2: Constraint Streams'
status: completed
type: epic
priority: normal
created_at: 2026-12-30T00:31:07Z
updated_at: 2026-12-30T01:17:01Z
parent: bloodfold-dsmh
blocked_by:
    - bloodfold-9zmy
---

Network style follows the Phase 0 decision gate.

- [x] forEach, filter, join with indexed equal joiners
- [x] ifExists and ifNotExists
- [x] groupBy with count, sum and consecutive-runs collectors (consecutive runs is key for work planning)
- [x] penalize and reward with weights and constraint names, plus match justifications
- [x] FULL_ASSERT mode: check the incremental score against a full recalculation after each move
- [x] Score parity with Timefold Java on fixed datasets

## Summary of Changes

Interpreted Bavet-style network in `src/stream.blood` (sources, filter, join, exists, group,
map, concat, distinct, sinks; nine collectors; indexed equal joiners). Differential tests
against easy scores for school, employees and VRP. Timefold 2.9.0 scores bloodfold's school
solution identically (`docs/benchmarks.md`), and bloodfold runs ~35% more moves/s.
