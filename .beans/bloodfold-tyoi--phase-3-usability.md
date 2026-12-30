---
# bloodfold-tyoi
title: 'Phase 3: Usability'
status: completed
type: epic
created_at: 2026-12-30T00:31:07Z
updated_at: 2026-12-30T00:31:07Z
parent: bloodfold-dsmh
blocked_by:
    - bloodfold-tu3h
---

- [x] ~~`@derive` for the planning solution and entity~~: moved to the Later bean (sugar over the builder; see docs/parity.md)
- [x] A ConstraintVerifier-style test DSL
- [x] Score explanation per constraint
- [x] Lightweight SolverManager: solve in the background, best-solution events, stop early (`solve_stoppable`; no generic manager type, see docs/parity.md)
- [x] Pillar change and pillar swap moves (useful for timetabling)

## Summary of Changes

- ConstraintVerifier-style checks (`verify_constraint`, `penalizes_by`, `rewards_with`, `matches_times`)
- Score explanation: per-constraint totals, matches, indictments, summary
- Pillar change and swap; ruin and recreate; selection orders and probabilistic selection
- `SolverManager` (jobs by id, status, terminate early, problem changes), `solve_stoppable`, `solve_live`
- Benchmarker (`benchmark`, `bench_report`)
