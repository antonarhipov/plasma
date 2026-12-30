# Parity with Timefold Solver Community Edition

Reference: Timefold Solver 2.9.0 (Community Edition). Enterprise Edition features are out of scope.

## Covered

- **Domain**: entity and fact classes; basic planning variables, nullable (`allowsUnassigned`);
  entity-scoped value ranges (`Model.set_allowed`); list variables with unassigned values;
  pinned entities and pinned list prefixes; shadow variables (same-entity declarative,
  cascading list shadows in list order).
- **Scores**: Simple, HardSoft, HardMediumSoft, Bendable (up to 6 levels), HardSoftDecimal
  (fixed point); init score for unassigned variables; feasibility.
- **Score calculation**: easy (`EasyCalc`), incremental (implement `ScoreCalc<S>`), Constraint
  Streams.
- **Constraint Streams**: `for_each`, `for_each_including_unassigned`, `for_each_unique_pair`,
  `filter`, `join` (any arity up to 4), `if_exists`/`if_not_exists`, `group_by` (up to 4 keys
  and collectors), `map`, `concat`, `distinct`, `penalize`/`reward`/`impact` with match weights,
  runtime weight overrides. Joiners: equal (indexed), less/greater (or equal), overlapping,
  filtering. Collectors: count, count distinct, sum, min, max, average, consecutive runs, longest
  run, load balance.
- **Construction heuristics**: First Fit, First Fit Decreasing, Weakest Fit (Decreasing),
  Strongest Fit (Decreasing), Allocate To Value From Queue, Cheapest Insertion; pick-early
  types; cartesian product over an entity's variables; list value insertion.
- **Local search**: Hill Climbing, Late Acceptance, Diversified Late Acceptance, Simulated
  Annealing, Tabu (entity, value, move, undo-move; aspiration), Great Deluge, Step Counting
  Hill Climbing; forager accepted count limit and pick early; random tie breaking.
- **Moves**: change, swap, pillar change, pillar swap, ruin and recreate (basic variables);
  list change, list swap, sublist change, sublist swap (both with reversal), 2-opt, ruin and
  recreate (list); weighted union of selectors.
- **Exhaustive search**: brute force, branch and bound.
- **Termination**: time spent, unimproved time, step count, unimproved step count, move count,
  score calculation count, best score limit, feasible, diminished returns; OR / AND.
- **Environment modes**: reproducible (seeded), phase assert, step assert, full assert (incremental
  vs full recalculation after each move, and undo checks).
- **Solving**: early termination from another task (`solve_stoppable` with a
  `std.tasks.CancelSource`), best solution callback, warm starts from partial solutions, real-time planning
  (`Model.resize_class` + `Sol.resize` + pinning), parallel independent solves with
  `std.tasks.par_map`, a benchmarker with a text report.
- **Explanation and testing**: per-constraint totals, matches with justifications (tuples),
  indictments per object, readable summary; constraint verification
  (`penalizes_by`, `rewards_with`, `matches_times`). In Timefold 2.x score analysis is an
  Enterprise feature; here it is part of the core.

## Different by design

- Objects are indices, not Java objects; facts live in a user type `S`, variable values in
  `Sol<S>`. There is no `@PlanningId` lookup: indices are the identity.
- Configuration is code (`SolverConfig<S>`), not XML/YAML.
- Constraint functions are top-level functions over `(Sol<S>, Tuple)`; Blood can't store
  capturing closures.
- Tuple elements and collector results are `i64`. Load balance reports `n * sum((x - mean)^2)`
  (an integer), not the square root.
- Timefold's Bavet updates tuples in place when a join key doesn't change; bloodfold retracts and
  re-inserts the changed entity's tuples. It is still faster on the school timetabling benchmark.

## Not yet

- A `SolverManager` type with job ids and queued problem changes. The pieces exist (fork a
  `solve_stoppable`, cancel it, `resize` and re-solve), but a generic manager over `S` is
  refused by Blood's ownership checker (`S` is not provably shareable across tasks).
- Shadow variables on list owners (e.g. a vehicle's total load as a shadow); use `group_by`.
- k-opt beyond 2-opt; sorted or probabilistic entity selection inside local search.
- Inverse relation shadow variables for basic variables (join instead).
- Compile-time derives for the domain model (Blood `@deriver` exists; not used yet).
- Spring Boot, Quarkus, JSON/JPA integrations (out of scope).
