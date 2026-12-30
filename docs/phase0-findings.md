# Phase 0: Blood feasibility findings

Toolchain: Blood v0.0.25 (`~/.blood`, store vintage #e480e909), macOS arm64.

## Q1. Dynamic dispatch / type erasure
**No.** `blood guide traps`: "No `dyn`, associated types or generic trait methods. Use an `enum`,
`<T: Trait>`, or a `service` with a `layer` per case."

## Q2. Compile-time derives
**Yes, in principle.** A trait names its deriver with `@deriver(fn)` (e.g. `std.Ord` uses
`@deriver(std.meta.derive_ord)`), where the deriver maps `std.meta.Schema -> std.meta.DerivePlan`.
Not used yet; the API stays plain Blood so derives are sugar, not a requirement.

## Q3. Stored functions
**Non-capturing functions can be stored.** Verified with probes:
- generic enums/structs holding `fn(Ctx<S>, u32) -> bool` fields, called after binding to a local
  (`let f = c.f; f(x)`; calling `(c.f)(x)` directly is refused);
- `Option<fn(...)>` fields;
- generic traits (`trait Calc<S>`) with `impl<S> Calc<S> for Easy<S>` and `fn solve<S, C: Calc<S>>`;
- `@derive(Copy, std.Eq, std.Hash)` on a struct holding `[i64; 3]`, used as a `Map` key;
- `std.rand.seeded(seed)` (SplitMix `Rng`) and `std.perf.now_ns()`.

Capturing closures can only be passed straight into calls, so constraint lambdas are plain
top-level functions. Parameters (constraint weights, thresholds) come from the problem facts.

## Decision gate: interpreted network over index tuples
- Planning values and entities are indices (`i64`, `-1` = unassigned); a solution is the user's
  typed facts `S` plus solver-owned variable vectors (`Sol<S>`).
- Tuples are `Copy` arrays of up to 4 `i64` elements (entity/fact indices or computed values).
- Constraint-stream nodes are one generic enum holding `fn(Sol<S>, Tuple) -> ...` pointers, so a
  heterogeneous network needs no `dyn`. A compile-time network stays a later option.
- Score calculators (easy, streams, user incremental) implement a generic trait
  `ScoreCalc<S>`; the solver is generic over it.
- Scores use one `Copy` type with up to 6 levels covering Simple, HardSoft, HardMediumSoft and
  Bendable, so no score generics leak into user code.

## API naming
Timefold concepts and names (planning entity, planning variable, forEach/join/groupBy, penalize),
in Blood's snake_case style. Not a source-compatible clone.
