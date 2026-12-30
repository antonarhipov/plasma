---
# bloodfold-h8q6
title: Same random numbers as Timefold in every random selector
status: completed
type: task
created_at: 2026-12-30T05:06:56Z
updated_at: 2026-12-30T05:06:56Z
---

Cross-check work tracked in docs/parity.md (Same random numbers section).

- [x] Timefold's random streams (JRandom, per-step splits)
- [x] Unions, doable filter placement, unfolding
- [x] Change, swap, list change, list swap, ruin and recreate
- [x] 2-opt and default list union
- [x] Sublist change and swap
- [x] Pillar moves with sub-pillars
- [x] Probabilistic entity selection
- [x] SHUFFLED order
- [x] k-opt with k >= 3, cycle patching

## Summary of Changes

Bloodfold's random selectors draw Timefold 2.9's random numbers in Timefold's order. Step-limited runs end in identical solutions on employees, school and routing (table in docs/parity.md). Commits d7c7d4e through 2a136fd.
