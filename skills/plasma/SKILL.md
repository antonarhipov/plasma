---
name: plasma
description: Write, debug and tune planning solvers with Plasma, a constraint solver library for the Blood language (shift scheduling, school timetabling, vehicle routing; modelled on Timefold Solver). Use when a Blood project depends on plasma or should, or when the user wants to solve an assignment, scheduling, rostering or routing problem in Blood.
---

# Plasma: planning solvers in Blood

Plasma assigns values to planning variables so that a score (from constraints) is as good as
possible. Full guide: `docs/guide.md`; every public item: `docs/api.md`. Both are in the
repository https://github.com/antonarhipov/plasma (raw files under
`https://raw.githubusercontent.com/antonarhipov/plasma/main/`).

## Setup

- Toolchain: Blood 0.0.25. Pin it: `toolchain: "0.0.25"` in `package.blood`.
- Dependency: `blood pkg add github:antonarhipov/plasma@v0.1.0 --caps .Scheduler`, then
  `blood pkg lock`. The `Dep` must grant `caps: [.Scheduler]`, or `blood check` refuses
  `plasma.SolverManager.solve_all`.
- Start from `templates/quickstart` in the repository: a complete package with tests.
- Everything is in the `plasma` namespace: write `plasma.Model.new<S>()`, `plasma.solve(...)`.

## The shape of every Plasma program

1. **Facts struct `S`**: plain data, objects as indices into `Vec`s (no object graphs).
2. **Model**: `let m = plasma.Model.new<S>()`, then `m.entity(name, count)`,
   `m.fact(name, count)`, `m.var(name, entity_class, range_class)`. Class ids and variable ids
   are `u32`s in declaration order: define constants for them.
3. **Accessors**: `fn x(s: plasma.Sol<S>, t: plasma.Tuple) -> i64`. Read variables with
   `s.val(var, t.a())`, facts with `s.facts.field[t.a().to_u64()]`.
4. **Constraints**: `fn constraints() -> plasma.Network<S>`, built with
   `plasma.Network.new<S>(.HardSoft)` and stream steps ending in `n.penalize` / `n.reward`.
5. **Solve**: `let s = plasma.Sol.new(m, move facts)`, a `plasma.SolverConfig<S> { term: ... }`,
   then `let r = plasma.solve(move m, move s, constraints(), cfg)`. Use `r.sol`, `r.score`,
   `r.calc.summary(5)`, `r.stats`.

## Rules that are easy to get wrong

- **Accessors are named functions, never closures.** Blood's stored functions can't capture.
  Anything an accessor, filter (`m.set_allowed`) or shadow needs must be in the facts struct.
- **Tuples hold at most 4 elements.** A join's two sides, or a group's keys plus collectors, add
  up to 4 at most. A `group_by` output tuple is the keys, then the collector results:
  with one key and three collectors, `t.a()` is the key and `t.b()`, `t.c()`, `t.d()` the
  results.
- **Indices are `i64`, `Vec` positions are `u64`.** `UNASSIGNED` is -1. Convert with
  `.to_u64()` / `.to_i64()`. Class and variable ids are `u32`.
- **Always set a termination.** Local search never ends on its own. For reproducible runs and
  tests use `plasma.Termination { steps: N }` with a fixed `seed`; time limits depend on the
  machine.
- **`move` hands values over.** `plasma.solve` takes the model, the solution and the network,
  and returns them in its result. Read-only parameters borrow: clone a borrowed value to keep it.
- **`for_each` skips entities with unassigned variables;** use
  `for_each_including_unassigned` to penalize unassigned ones (with `m.nullable_var`).
- **Hard rules about which values an entity may take** are cheapest as `m.set_allowed(var, f)`
  with `f(sol, entity, value) -> bool`: the solver never generates moves that break them.
- **A constraint must only read what its stream depends on.** If a filter reads a variable of
  an entity that isn't in its tuple, incremental scores go stale. Check with
  `env: .StepAssert` and `r.stats.corruptions == 0`.
- **Printing needs a capability:** `fn main() needs { std.sys.Stdio }`. Parallel solving needs
  `provide { std.tasks.PoolTasks } { ... }` in the program.

## Stream steps (on `n: plasma.Network<S>`)

`for_each(class)`, `for_each_including_unassigned(class)`, `for_each_unique_pair(class, joiners)`,
`filter(st, f)`, `join(left, right, joiners)`, `join_class(left, class, joiners)`,
`if_exists` / `if_not_exists` (and `_class`), `group_by(st, keys, collectors)`, `map(st, fs)`,
`distinct(st)`, `concat(a, b)`; terminals `penalize`, `reward`, `penalize_by`, `reward_by`,
`impact_by` (name, weight, optional `fn(sol, t) -> i64` match weight).

Joiners: `plasma.Joiner.equal(l, r)`, `less_than`, `less_or_equal`, `greater_than`,
`greater_or_equal`, `overlapping(ls, le, rs, re)`, `filtering(fn(sol, a, b) -> bool)`.

Collectors: `plasma.Collector.count()`, `.CountDistinct { f }`, `plasma.Collector.sum(f)`,
`.Min { f }`, `.Max { f }`, `.Average { f }`, `.ConsecutiveRuns { seq, cost }`,
`.LongestRun { seq }`, `.LoadBalance { item, load }`.

Scores: `plasma.Score.simple(n)`, `hard_soft(h, s)`, `hard_medium_soft(h, m, s)`,
`bendable(hard_levels, soft_levels, levels)`, `hard_soft_decimal(scale, h, s)`.

## Solver configuration

```blood
let cfg = plasma.SolverConfig<S> {
    phases: [
        .Construction(plasma.Construction {}),
        .LocalSearch(plasma.LocalSearch { acceptor: .SimulatedAnnealing(plasma.Score.hard_soft(0, 1)) }),
    ],
    term: plasma.Termination.spent_seconds(30),
}
```

- Empty `phases` means construction then late acceptance (Timefold's default).
- Acceptors: `.LateAcceptance(400)` (default), `.SimulatedAnnealing(start)`,
  `plasma.Acceptor.tabu(7)` with `accepted_count_limit: 1000`, `.DiversifiedLateAcceptance(5)`,
  `.GreatDeluge(rain)`, `.StepCountingHillClimbing(n)`, `.HillClimbing`.
- If late acceptance stalls (many moves with equal scores), try simulated annealing from a
  temperature of about one soft point.
- Selectors: `plasma.Selector.change()`, `swap()`, `swap_var(v)`, `pillar_change()`,
  `pillar_swap()`, `ruin_recreate()`; for list variables `list_change()`, `list_swap()`,
  `two_opt()`, `k_opt(k)`, `sublist_change()`, `sublist_swap()`.

## Verify before you claim it works

1. `blood check`, then `blood test`.
2. Test each constraint on a hand-made solution:
   `assert plasma.verify_constraint(m, build, "Name", sol).penalizes_by(n)`, where
   `let build: fn() -> plasma.Network<S> = constraints`.
3. Run a step-limited solve with `env: .StepAssert` and assert `r.stats.corruptions == 0`.
4. For a new or complex network, keep an `EasyCalc` (`plasma.EasyCalc.new(fn(sol) -> Score)`)
   with the same rules and assert both agree after random moves.
5. Read `r.calc.summary(5)` to see which constraints the result still breaks.

## Errors you may see

| Message | Fix |
|---|---|
| `needs std.tasks.Tasks (.Scheduler), which its external package was not granted` | Add `caps: [.Scheduler]` to the plasma `Dep`. |
| `refusing to export symbolic link from Git tree` | The fetched tree has a symlink; Plasma's tags don't, so check the tag or rev. |
| `unsupported generics` on a `main` | In a workspace member others depend on: set `entry` in its `package.blood`. |
| `expected exactly one build entry` | The program's package isn't part of this package or workspace: add its folder to `members` in `workspace.blood`, or run from that package. |
| A solve that never returns | No termination: set `term`. |
