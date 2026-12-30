---
# bloodfold-atrl
title: Rename the project to plasma
status: completed
type: task
priority: normal
created_at: 2026-12-30T10:34:26Z
updated_at: 2026-12-30T10:36:12Z
---

Drop the Timefold-echoing name: namespace, package, docs and bean prefix become plasma. Attribution to Timefold and OptaPlanner stays in the README.

- [x] Namespace, package and derive attributes
- [x] Docs (Plasma in prose, `plasma` in code), name note next to the attribution
- [x] Bean prefix for new beans

## Summary of Changes

`bloodfold` is now `plasma` in every source file, bench, example and doc (46 files). Prose uses
"Plasma", code `plasma`. README explains the name and keeps the Timefold and OptaPlanner credit.
New beans get `plasma-`; existing bean ids stay, since commits refer to them. All 52 tests pass.
