---
# bloodfold-debj
title: 'Phase 0: Blood feasibility spike'
status: in-progress
type: epic
priority: high
created_at: 2026-12-30T00:31:07Z
updated_at: 2026-12-30T00:33:41Z
parent: bloodfold-dsmh
---

Time-box: about 2 weeks. Settles the open questions about Blood before any solver design is fixed.

- [ ] Install Blood (v0.0.26) and pin the toolchain version in the repo
- [ ] Q1: does Blood have any dynamic dispatch or type erasure (heterogeneous Vec, boxed closures)?
- [ ] Q2: can `@derive` read a struct's fields and types and generate impls?
- [ ] Q3: what can a stored `fn(T) -> R` do without capturing? Is passing state as explicit data acceptable?
- [ ] Hand-write school timetabling: index-based model, easy score, change move
- [ ] Measure moves/sec against the Timefold Java school-timetabling quickstart
- [ ] Decision gate: interpreted vs compile-time constraint network (record the outcome in this bean)
- [ ] Decide: should the API mirror Timefold names, or be idiomatic Blood?
