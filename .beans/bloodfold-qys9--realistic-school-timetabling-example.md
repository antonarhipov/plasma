---
# bloodfold-qys9
title: Realistic school timetabling example
status: completed
type: task
priority: normal
created_at: 2026-12-30T09:28:53Z
updated_at: 2026-12-30T09:45:08Z
---

A secondary-school week (12 classes, curriculum hours, specialist rooms, double lessons, part-time teachers, pinned tutor periods) as a new example with tests and a printable timetable. Part of building out examples before more parity work.

- [x] Curriculum data: 12 classes, 20 teachers, 22 rooms, 356 lessons
- [x] Hard and soft constraints, easy score for differential testing
- [x] Pinned tutor periods, room kinds and capacities as allowed values
- [x] Printable timetable entry point
- [x] Tests (curriculum, differential, verifier, solve)

## Summary of Changes

`examples/timetable.blood` and `examples/timetable_tests.blood`: a week at a fictional secondary
school. Five hard and eight soft constraints. Simulated Annealing (start 0hard/1soft) instead of
the default Late Acceptance, which stalls around -140soft here. Typical result: 0hard/-20soft in
20 s, -14soft in 60 s. Found along the way: swap selectors couldn't be restricted to one variable;
added `Selector.swap_var` (commit 52f8fde).
