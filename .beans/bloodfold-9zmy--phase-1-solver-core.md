---
# bloodfold-9zmy
title: 'Phase 1: Solver core'
status: in-progress
type: epic
priority: normal
created_at: 2026-12-30T00:31:07Z
updated_at: 2026-12-30T00:46:08Z
parent: bloodfold-dsmh
blocked_by:
    - bloodfold-debj
---

- [ ] Solution as index vectors (entities, facts, value ranges), basic planning variable, pinning
- [ ] Score types HardSoft and HardMediumSoft, behind an Ord-style score trait
- [ ] Easy score calculator, then an incremental calculator interface
- [ ] Moves: change and swap, as an enum with do/undo
- [ ] Construction heuristics: First Fit, First Fit Decreasing
- [ ] Local search: Late Acceptance, Tabu, Simulated Annealing, Hill Climbing
- [ ] Termination: time spent, unimproved time, best score reached, step count
- [ ] Seedable PRNG, with Clock as a service, so runs are reproducible
- [ ] Regenerate the quickstart datasets (school timetabling, employee scheduling) from the Apache-2.0 generators, with attribution
- [ ] Property tests with std.Tape
