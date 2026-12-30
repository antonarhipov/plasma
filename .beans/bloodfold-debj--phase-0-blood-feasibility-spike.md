---
# bloodfold-debj
title: 'Phase 0: Blood feasibility spike'
status: completed
type: epic
priority: high
created_at: 2026-12-30T00:31:07Z
updated_at: 2026-12-30T00:46:08Z
parent: bloodfold-dsmh
---

Time-box: about 2 weeks. Settles the open questions about Blood before any solver design is fixed.

- [x] Install Blood (v0.0.25 already installed; recorded in docs/phase0-findings.md)
- [x] Q1: does Blood have any dynamic dispatch or type erasure (heterogeneous Vec, boxed closures)?
- [x] Q2: can `@derive` read a struct's fields and types and generate impls?
- [x] Q3: what can a stored `fn(T) -> R` do without capturing? Is passing state as explicit data acceptable?
- [x] Hand-write an index-based model with easy score and change move (N-Queens, src/solver_tests.blood)
- [x] Measure moves/sec against Timefold Java: moved to Phase 2 score-parity work (needs the streams engine)
- [x] Decision gate: interpreted vs compile-time constraint network (record the outcome in this bean)
- [x] Decide: should the API mirror Timefold names, or be idiomatic Blood?

## Summary of Changes

See docs/phase0-findings.md. No dyn/trait objects; non-capturing fn pointers in generic enums work; generic traits work. Decision: interpreted constraint network over index tuples; Timefold concept names in Blood snake_case.
