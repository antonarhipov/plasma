# Plasma API reference

Generated from the doc comments in `src/` by `docs/gen_api.py`; don't edit by hand. For how the pieces fit together, read the [guide](guide.md) first.

Every name lives in the `plasma` namespace: `Model.new` is `plasma.Model.new`. Parameters borrow unless marked `mut` or `move`.

- [Model and solution: entity and fact classes, variables, pinning, shadow variables](#model-and-solution-entity-and-fact-classes-variables-pinning-shadow-variables-srcmodelblood)
- [`@derive(plasma.Domain)`: declare the model on a struct's fields](#deriveplasmadomain-declare-the-model-on-a-structs-fields-srcdomainblood)
- [Scores and score kinds](#scores-and-score-kinds-srcscoreblood)
- [Constraint Streams: the incremental constraint network](#constraint-streams-the-incremental-constraint-network-srcstreamblood)
- [Score explanation and constraint verification](#score-explanation-and-constraint-verification-srcexplainblood)
- [Solving: configuration, phases, construction heuristics, results](#solving-configuration-phases-construction-heuristics-results-srcsolverblood)
- [Termination conditions](#termination-conditions-srcterminationblood)
- [Local search acceptors](#local-search-acceptors-srcacceptorblood)
- [Move selectors](#move-selectors-srcselectorblood)
- [Selection order and neighbourhood walks](#selection-order-and-neighbourhood-walks-srcneighbourhoodblood)
- [Score director and moves](#score-director-and-moves-srcdirectorblood)
- [List variables and list moves](#list-variables-and-list-moves-srclistblood)
- [Problem changes during solving](#problem-changes-during-solving-srcchangeblood)
- [Solver manager: many jobs in parallel](#solver-manager-many-jobs-in-parallel-srcmanagerblood)
- [Benchmarking configurations](#benchmarking-configurations-srcbenchmarkblood)
- [The random number generator](#the-random-number-generator-srcjrandomblood)

## Model and solution: entity and fact classes, variables, pinning, shadow variables (`src/model.blood`)

### `pub const UNASSIGNED: i64 = -1`

The value of an unassigned planning variable.

### `pub enum ClassKind { Entity, Fact }`

### `pub struct ClassDef<S>`

A class of problem objects: planning entities (which carry planning variables) or problem facts. Objects of a class are addressed by index `0..count`.

- `name: str`
- `kind: ClassKind`
- `count: u64`
- `difficulty: Option<fn(Sol<S>, i64) -> i64>`: Sort key for First Fit Decreasing: bigger is more difficult.
- `weight: Option<fn(Sol<S>, i64) -> i64>`: Selection weight for probabilistic entity selection in local search (bigger is picked more often; 0 never).

### `pub struct VarDef<S>`

A basic planning variable on an entity class. Its values are indices of `range_class` (a fact class), optionally narrowed per entity by `allowed`.

- `name: str`
- `class: u32`
- `range_class: u32`
- `nullable: bool`: Timefold's `allowsUnassigned`: the solver may leave it unassigned.
- `allowed: Option<fn(Sol<S>, i64, i64) -> bool>`: Entity-scoped value range filter: `allowed(sol, entity, value)`.
- `strength: Option<fn(Sol<S>, i64) -> i64>`: Sort key for Weakest/Strongest Fit: bigger is stronger.
- `inverse: bool`: Keep the inverse relation (value -> entities) for `Sol.inverse`.

### `pub enum ShadowOn`

Where a shadow variable lives and when it is recomputed.

- `Entity`: On the entity whose source variables changed.
- `ListValue { lv: u32 }`: On the values of list variable `lv`, in list order (cascading).
- `ListOwner { lv: u32 }`: On the owner entities of list variable `lv`, after their list changed.
- `Inverse { var: u32 }`: On the values of basic variable `var`, after the entities pointing at them changed.

### `pub struct ShadowDef<S>`

A shadow variable computed from genuine variables (or earlier shadows) of the same entity. With `list` set (a list variable id), it lives on the list's value class and is recomputed for every element whose list position changed, in list order: it may read the shadow of the previous element (cascading, like an arrival time).

- `name: str`
- `class: u32`
- `sources: Vec<u32>`
- `compute: fn(Sol<S>, i64) -> i64`
- `on: ShadowOn`

### `pub struct ListVarDef`

A list planning variable (Timefold's `@PlanningListVariable`): each entity of `class` holds an ordered list of values of `value_class`; each value sits in at most one list.

- `name: str`
- `class: u32`
- `value_class: u32`
- `allows_unassigned: bool`: Values may stay out of every list (otherwise each unassigned value costs one init point).

### `pub struct Model<S>`

The static description of a planning problem over facts of type `S`.

- `classes: Vec<ClassDef<S>>`
- `vars: Vec<VarDef<S>>`
- `shadows: Vec<ShadowDef<S>>`
- `class_vars: Vec<Vec<u32>>`: Genuine variable ids per class.
- `var_shadows: Vec<Vec<u32>>`: Shadow ids per genuine variable (shadows to refresh when it changes).
- `lists: Vec<ListVarDef>`
- `list_shadows: Vec<Vec<u32>>`: Shadow ids per list variable (on its values).
- `owner_shadows: Vec<Vec<u32>>`: Shadow ids per list variable (on its owners).
- `inverse_shadows: Vec<Vec<u32>>`: Shadow ids per basic variable (on its values, via the inverse relation).

### `pub struct Sol<S>`

A working solution: the user's facts plus the solver-owned variable values.

- `facts: S`
- `vars: Vec<Vec<i64>>`: `vars[var][entity]` is a value index or `UNASSIGNED`.
- `shadows: Vec<Vec<i64>>`: `shadows[shadow][entity]`.
- `pinned: Vec<Vec<bool>>`: `pinned[class][entity]`: pinned entities are never changed by the solver.
- `counts: Vec<u64>`
- `lists: Vec<Vec<Vec<i64>>>`: `lists[list_var][entity]`: the values in the entity's list, in order.
- `owner: Vec<Vec<i64>>`: `owner[list_var][value]`: the entity whose list holds the value, or `UNASSIGNED`.
- `pos: Vec<Vec<i64>>`: `pos[list_var][value]`: the value's index in its list, or `UNASSIGNED`.
- `pinned_prefix: Vec<Vec<u64>>`: `pinned_prefix[list_var][entity]`: the first n elements of the list are pinned.
- `inverse: Vec<Vec<Vec<i64>>>`: `inverse[var][value]`: entities whose `var` is `value` (tracked variables only; built by `refresh_all_shadows`).

```blood
pub fn Model.new<S>() -> Model<S>
```

```blood
pub fn Model.set_selection_weight<S>(mut m: Model<S>, class: u32, f: fn(Sol<S>, i64) -> i64)
```

Sets the probability weight of entities of `class` for selectors with `probabilistic`.

```blood
pub fn Model.entity<S>(mut m: Model<S>, name: str, count: u64) -> u32
```

Declares a planning entity class with `count` entities; returns its class id.

```blood
pub fn Model.fact<S>(mut m: Model<S>, name: str, count: u64) -> u32
```

Declares a problem fact class with `count` facts; returns its class id.

```blood
pub fn Model.var<S>(mut m: Model<S>, name: str, class: u32, range_class: u32) -> u32
```

Declares a basic planning variable; returns its variable id.

```blood
pub fn Model.nullable_var<S>(mut m: Model<S>, name: str, class: u32, range_class: u32) -> u32
```

Declares a planning variable that may stay unassigned.

```blood
pub fn Model.set_allowed<S>(mut m: Model<S>, var: u32, f: fn(Sol<S>, i64, i64) -> bool)
```

```blood
pub fn Model.set_strength<S>(mut m: Model<S>, var: u32, f: fn(Sol<S>, i64) -> i64)
```

```blood
pub fn Model.set_difficulty<S>(mut m: Model<S>, class: u32, f: fn(Sol<S>, i64) -> i64)
```

```blood
pub fn Model.shadow<S>(mut m: Model<S>, name: str, class: u32, sources: Vec<u32>, compute: fn(Sol<S>, i64) -> i64) -> u32
```

Declares a shadow variable on `class`, recomputed whenever one of `sources` changes (genuine variable ids of the same class).

```blood
pub fn Model.list_var<S>(mut m: Model<S>, name: str, class: u32, value_class: u32) -> u32
```

Declares a list variable on entity class `class` over values of `value_class`; returns its id.

```blood
pub fn Model.allow_unassigned_values<S>(mut m: Model<S>, lv: u32)
```

Lets the solver leave values of the list variable unassigned.

```blood
pub fn Model.list_shadow<S>(mut m: Model<S>, name: str, lv: u32, compute: fn(Sol<S>, i64) -> i64) -> u32
```

Declares a shadow variable on the values of list variable `lv`, recomputed in list order for every value whose position changes (cascading shadows read `s.prev(lv, v)`'s shadow).

```blood
pub fn Model.owner_shadow<S>(mut m: Model<S>, name: str, lv: u32, compute: fn(Sol<S>, i64) -> i64) -> u32
```

Declares a shadow variable on the owner entities of list variable `lv`, recomputed after their list changes and after the list's value shadows (e.g. a vehicle's total load or its return time).

```blood
pub fn Model.track_inverse<S>(mut m: Model<S>, var: u32)
```

Keeps the inverse relation of basic variable `var`: `Sol.inverse(var, value)` lists the entities whose `var` is `value` (Timefold's `@InverseRelationShadowVariable`). When the value class is an entity class, the score calculator also hears about the value objects whose inverse changed.

```blood
pub fn Model.inverse_shadow<S>(mut m: Model<S>, name: str, var: u32, compute: fn(Sol<S>, i64) -> i64) -> u32
```

Declares a shadow variable on the values of basic variable `var`, recomputed when the set of entities pointing at a value changes; `compute` usually reads `Sol.inverse`.

```blood
pub fn Model.class_count<S>(m: Model<S>, class: u32) -> u64
```

```blood
pub fn Model.var_class<S>(m: Model<S>, var: u32) -> u32
```

```blood
pub fn Model.var_count<S>(m: Model<S>) -> u64
```

```blood
pub fn Model.value_count<S>(m: Model<S>, var: u32) -> u64
```

```blood
pub fn Model.find_class<S>(m: Model<S>, name: str) -> Option<u32>
```

```blood
pub fn Model.find_var<S>(m: Model<S>, name: str) -> Option<u32>
```

```blood
pub fn Sol.new<S>(m: Model<S>, move facts: S) -> Sol<S> from { facts }
```

A fresh, fully unassigned solution for the model.

```blood
pub fn Sol.val<S>(s: Sol<S>, var: u32, entity: i64) -> i64
```

The value of planning variable `var` on `entity`, or `UNASSIGNED`.

```blood
pub fn Sol.shadow<S>(s: Sol<S>, shadow: u32, entity: i64) -> i64
```

The value of shadow variable `shadow` on `entity`.

```blood
pub fn Sol.is_assigned<S>(s: Sol<S>, var: u32, entity: i64) -> bool
```

```blood
pub fn Sol.count<S>(s: Sol<S>, class: u32) -> u64
```

```blood
pub fn Sol.is_pinned<S>(s: Sol<S>, class: u32, entity: i64) -> bool
```

```blood
pub fn Sol.pin<S>(mut s: Sol<S>, class: u32, entity: i64, pinned: bool)
```

Pins (or unpins) an entity: the solver never changes a pinned entity's variables.

```blood
pub fn Sol.assign<S>(mut s: Sol<S>, var: u32, entity: i64, value: i64)
```

Sets a variable directly, without telling any score calculator. For building inputs and for tests; the solver uses `Director.set`.

```blood
pub fn Sol.entity_assigned<S>(s: Sol<S>, m: Model<S>, class: u32, entity: i64) -> bool
```

True when every genuine variable of the entity is assigned.

```blood
pub fn Sol.init_score<S>(s: Sol<S>, m: Model<S>) -> i64
```

Minus the number of unassigned non-nullable variables.

```blood
pub fn Sol.refresh_all_shadows<S>(mut s: Sol<S>, m: Model<S>)
```

Recomputes every shadow variable of every entity (in declaration order).

```blood
pub fn Sol.rebuild_inverse<S>(mut s: Sol<S>, m: Model<S>)
```

Rebuilds the inverse relation of every tracked variable from the variable values.

```blood
pub fn Sol.inverse<S>(s: Sol<S>, var: u32, value: i64) -> [i64] from { s }
```

The entities whose variable `var` is `value` (in no particular order). `var` must be tracked (`Model.track_inverse`).

```blood
pub fn Sol.refresh_owner_shadows<S>(mut s: Sol<S>, m: Model<S>, lv: u32, e: i64)
```

Recomputes the owner shadows of entity `e` of list variable `lv`.

```blood
pub fn Sol.list<S>(s: Sol<S>, lv: u32, e: i64) -> [i64] from { s }
```

The values in entity `e`'s list.

```blood
pub fn Sol.list_len<S>(s: Sol<S>, lv: u32, e: i64) -> u64
```

```blood
pub fn Sol.owner<S>(s: Sol<S>, lv: u32, v: i64) -> i64
```

The entity whose list holds value `v`, or `UNASSIGNED`.

```blood
pub fn Sol.index<S>(s: Sol<S>, lv: u32, v: i64) -> i64
```

Value `v`'s index in its list, or `UNASSIGNED`.

```blood
pub fn Sol.prev<S>(s: Sol<S>, lv: u32, v: i64) -> i64
```

The value before `v` in its list, or `UNASSIGNED` when `v` is first or unassigned.

```blood
pub fn Sol.next<S>(s: Sol<S>, lv: u32, v: i64) -> i64
```

The value after `v` in its list, or `UNASSIGNED` when `v` is last or unassigned.

```blood
pub fn Sol.set_list<S>(mut s: Sol<S>, lv: u32, e: i64, values: Vec<i64>)
```

Puts `values` into entity `e`'s list directly (for building inputs; the solver uses `Director.set_lists`). Values must not be in another list.

```blood
pub fn Sol.reindex_lists<S>(mut s: Sol<S>)
```

Rebuilds owner and position indexes from the list contents.

```blood
pub fn Sol.pin_prefix<S>(mut s: Sol<S>, lv: u32, e: i64, n: u64)
```

Pins the first `n` elements of entity `e`'s list.

```blood
pub fn Sol.refresh_list_shadows<S>(mut s: Sol<S>, m: Model<S>, lv: u32, e: i64, from: u64)
```

Recomputes the list shadows of entity `e`'s list from index `from` on, in order.

```blood
pub fn Sol.clear_list_shadows<S>(mut s: Sol<S>, m: Model<S>, lv: u32, v: i64)
```

Resets the list shadows of an unassigned value to 0.

```blood
pub fn Model.resize_class<S>(mut m: Model<S>, class: u32, count: u64)
```

Changes the number of objects of `class` (Timefold's ProblemChange that adds entities or facts). Follow with `Sol.resize` on every solution of the model.

```blood
pub fn Sol.resize<S>(mut s: Sol<S>, m: Model<S>)
```

Brings a solution in line with the model's class sizes: new entities start unassigned and unpinned, new list values start unassigned. Shrinking drops the last objects of a class; values dropped from a value class are taken out of their lists first.


## `@derive(plasma.Domain)`: declare the model on a struct's fields (`src/domain.blood`)

### `pub trait Domain {`

The planning domain of a facts type, declared on its fields like Timefold's annotations:  ``` @derive(plasma.Domain) pub struct School { @plasma.Domain(fact: "Timeslot") ts_day: Vec<i64>, @plasma.Domain(fact: "Room") rooms: u64, @plasma.Domain(entity: "Lesson", vars: "timeslot:Timeslot room:Room") subject: Vec<i64>, } ```  `entity` / `fact` name a class whose size is the field's length (a `Vec`) or value (a `u64`). `vars` declares the entity's planning variables as `name:RangeClass`, with `?` after the name for a nullable one. `School.domain(f)` returns the `Model`.

### `pub struct DomainAttrs { entity: str = "", fact: str = "", vars: str = "" }`

The keys a `@plasma.Domain(..)` field attribute accepts.

```blood
pub fn domain_start<S>(f: S) -> Model<S>
```

```blood
pub fn domain_entity<S>(move m: Model<S>, name: str, count: u64) -> Model<S>
```

```blood
pub fn domain_fact<S>(move m: Model<S>, name: str, count: u64) -> Model<S>
```

```blood
pub fn domain_var<S>(move m: Model<S>, name: str, class: str, range: str, nullable: bool) -> Model<S>
```

Adds variable `name` on class `class` over `range`, by class name (the deriver has checked that both exist).

```blood
pub fn domain_len<T>(v: Vec<T>) -> u64
```

```blood
pub fn domain_count(n: u64) -> u64
```

```blood
pub fn derive_domain(s: std.meta.Schema) -> std.meta.DerivePlan
```


## Scores and score kinds (`src/score.blood`)

### `pub const MAX_LEVELS: u64 = 6`

The number of score levels a `Score` can hold.

### `pub enum ScoreKind`

Which score shape a `Score` has. All kinds compare the same way (init first, then levels left to right); the kind decides how many levels are hard and how the score prints.

- `Simple`
- `HardSoft`
- `HardMediumSoft`
- `Bendable { hard: u8, soft: u8 }`
- `HardSoftDecimal { scale: u8 }`: Fixed-point HardSoft: levels hold value * 10^scale.

```blood
pub fn ScoreKind.hard_levels(k: ScoreKind) -> u64
```

```blood
pub fn ScoreKind.levels(k: ScoreKind) -> u64
```

### `pub struct Score { kind: ScoreKind, init: i64, l: [i64; 6] }`

A score. `init` is minus the number of unassigned, non-nullable planning variables (0 once the solution is initialized). Higher is better.

```blood
pub fn Score.zero(kind: ScoreKind) -> Score
```

```blood
pub fn Score.simple(n: i64) -> Score
```

```blood
pub fn Score.hard_soft(hard: i64, soft: i64) -> Score
```

```blood
pub fn Score.hard_medium_soft(hard: i64, medium: i64, soft: i64) -> Score
```

```blood
pub fn Score.hard_soft_decimal(scale: u8, hard: i64, soft: i64) -> Score
```

Decimal HardSoft with `scale` fractional digits; `hard` and `soft` are already scaled.

```blood
pub fn Score.bendable(hard: u8, soft: u8, levels: [i64]) -> Score requires hard.to_u64() + soft.to_u64() <= MAX_LEVELS && levels.len <= MAX_LEVELS
```

Bendable score; `levels` lists the hard levels first, then the soft levels.

```blood
pub fn Score.of_init(kind: ScoreKind, init: i64) -> Score
```

```blood
pub fn Score.hard(s: Score) -> i64
```

```blood
pub fn Score.soft(s: Score) -> i64
```

```blood
pub fn Score.medium(s: Score) -> i64
```

```blood
pub fn Score.level(s: Score, i: u64) -> i64
```

```blood
pub fn Score.add(a: Score, b: Score) -> Score
```

```blood
pub fn Score.sub(a: Score, b: Score) -> Score
```

```blood
pub fn Score.mul(a: Score, k: i64) -> Score
```

```blood
pub fn Score.negate(a: Score) -> Score
```

```blood
pub fn Score.without_init(a: Score) -> Score
```

The same levels, without the init part.

```blood
pub fn Score.with_init(a: Score, init: i64) -> Score
```

```blood
pub fn Score.is_initialized(s: Score) -> bool
```

```blood
pub fn Score.is_feasible(s: Score) -> bool
```

Initialized and no hard level below zero.

```blood
pub fn Score.is_zero(s: Score) -> bool
```

```blood
pub fn Score.first_diff_level(a: Score, b: Score) -> u64
```

Index of the first level (0-based) that differs, or MAX_LEVELS when only init or nothing differs.

```blood
pub fn Score.cmp_scores(a: Score, b: Score) -> Ordering
```

```blood
pub fn Score.better_than(a: Score, b: Score) -> bool
```

```blood
pub fn Score.at_least(a: Score, b: Score) -> bool
```

```blood
pub fn Score.to_text(s: Score) -> str
```

Timefold-style text: `-2init/0hard/-5soft`, `0hard/0medium/-3soft`, `-3`, `[0/0]hard/[-1/-2]soft`, `0hard/-1.50soft`.


## Constraint Streams: the incremental constraint network (`src/stream.blood`)

### `pub const NIL: u32 = 4294967295`

"No record": an empty slot in the network's index arrays.

### `pub struct Tuple { n: u8, e: [i64; 4] }`

A constraint stream tuple: up to four elements. An element is an entity or fact index (for streams that come from `for_each`) or a computed value (keys and results of `group_by`, `map`).

```blood
pub fn Tuple.of(a: i64) -> Tuple
```

```blood
pub fn Tuple.of2(a: i64, b: i64) -> Tuple
```

```blood
pub fn Tuple.a(t: Tuple) -> i64
```

```blood
pub fn Tuple.b(t: Tuple) -> i64
```

```blood
pub fn Tuple.c(t: Tuple) -> i64
```

```blood
pub fn Tuple.d(t: Tuple) -> i64
```

```blood
pub fn Tuple.at(t: Tuple, i: u64) -> i64
```

```blood
pub fn Tuple.len(t: Tuple) -> u64
```

```blood
pub fn Tuple.last(t: Tuple) -> i64
```

The last element: the one a join added on the right.

```blood
pub fn Tuple.push(t: Tuple, x: i64) -> Tuple requires t.n < 4
```

```blood
pub fn Tuple.concat(a: Tuple, b: Tuple) -> Tuple requires a.n + b.n <= 4
```

### `pub enum Joiner<S>`

How a join pairs a left tuple with a right tuple. `Equal` joiners are indexed (hash lookup); the others are checked on every candidate pair that the equal joiners let through.

- `Equal { l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64 }`
- `Less { l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64 }`
- `LessEq { l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64 }`
- `Greater { l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64 }`
- `GreaterEq { l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64 }`
- `Overlapping {`: Half-open ranges `[ls, le)` and `[rs, re)` overlap.
- `ls: fn(Sol<S>, Tuple) -> i64`
- `le: fn(Sol<S>, Tuple) -> i64`
- `rs: fn(Sol<S>, Tuple) -> i64`
- `re: fn(Sol<S>, Tuple) -> i64`
- `}`
- `Filtering { f: fn(Sol<S>, Tuple, Tuple) -> bool }`
- `UniqueIndex`: The left tuple's first element is below the right tuple's first element (unique pairs of one class).

```blood
pub fn Joiner.equal<S>(l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64) -> Joiner<S>
```

```blood
pub fn Joiner.less_than<S>(l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64) -> Joiner<S>
```

```blood
pub fn Joiner.less_or_equal<S>(l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64) -> Joiner<S>
```

```blood
pub fn Joiner.greater_than<S>(l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64) -> Joiner<S>
```

```blood
pub fn Joiner.greater_or_equal<S>(l: fn(Sol<S>, Tuple) -> i64, r: fn(Sol<S>, Tuple) -> i64) -> Joiner<S>
```

```blood
pub fn Joiner.overlapping<S>(ls: fn(Sol<S>, Tuple) -> i64, le: fn(Sol<S>, Tuple) -> i64, rs: fn(Sol<S>, Tuple) -> i64, re: fn(Sol<S>, Tuple) -> i64) -> Joiner<S>
```

```blood
pub fn Joiner.filtering<S>(f: fn(Sol<S>, Tuple, Tuple) -> bool) -> Joiner<S>
```

### `pub enum Collector<S>`

`group_by` collectors. Each produces one `i64` element of the group's output tuple.

- `Count`
- `CountDistinct { f: fn(Sol<S>, Tuple) -> i64 }`
- `Sum { f: fn(Sol<S>, Tuple) -> i64 }`
- `Min { f: fn(Sol<S>, Tuple) -> i64 }`
- `Max { f: fn(Sol<S>, Tuple) -> i64 }`
- `Average { f: fn(Sol<S>, Tuple) -> i64 }`: Integer average (rounded toward zero).
- `ConsecutiveRuns { seq: fn(Sol<S>, Tuple) -> i64, cost: fn(i64) -> i64 }`: Runs of consecutive distinct `seq` values; the result is the sum of `cost(run_length)` over all runs (Timefold's `consecutive` collector, folded to a number).
- `LongestRun { seq: fn(Sol<S>, Tuple) -> i64 }`: Length of the longest run of consecutive distinct `seq` values.
- `LoadBalance { item: fn(Sol<S>, Tuple) -> i64, load: fn(Sol<S>, Tuple) -> i64 }`: Sum of squared deviations of the per-item loads from their mean, times `n` (items), so that it stays an integer: n * sum((load_i - mean)^2) = n * sum(load_i^2) - (sum load_i)^2. Zero means perfectly balanced (Timefold's `loadBalance`, without the square root).

```blood
pub fn Collector.count<S>() -> Collector<S>
```

```blood
pub fn Collector.sum<S>(f: fn(Sol<S>, Tuple) -> i64) -> Collector<S>
```

### `pub struct Stream { node: u32, arity: u64 }`

A handle on a stream under construction: a network node and its tuple arity.

### `pub struct ConstraintInfo`

Per-constraint totals (Timefold's ConstraintMatchTotal).

- `name: str`
- `weight: Score`
- `total: Score`
- `count: i64`
- `match_sum: i64`
- `sink: u32`
- `sign: i64`: -1 for penalties, +1 for rewards.

### `pub struct Network<S>`

A Constraint Streams network (Timefold's Bavet engine): build it with `for_each`, `join`, `filter`, `group_by`, ... and `penalize`/`reward`, then hand it to the solver as the score calculator. It updates the score incrementally for every entity change.

- `kind: ScoreKind`
- `nodes: Vec<Node<S>>`
- `recs: Vec<Rec>`
- `rfree: Vec<u32>`
- `joiners: Vec<Joiner<S>>`
- `keyfns: Vec<fn(Sol<S>, Tuple) -> i64>`
- `cols: Vec<Collector<S>>`
- `cons: Vec<ConstraintInfo>`
- `score: Score`
- `sources: Vec<u32>`

```blood
pub fn Network.new<S>(kind: ScoreKind) -> Network<S>
```

```blood
pub fn Network.for_each<S>(mut n: Network<S>, class: u32) -> Stream
```

Every entity (or fact) of `class`. Entities with an unassigned planning variable are left out.

```blood
pub fn Network.for_each_including_unassigned<S>(mut n: Network<S>, class: u32) -> Stream
```

Every entity of `class`, assigned or not.

```blood
pub fn Network.filter<S>(mut n: Network<S>, st: Stream, f: fn(Sol<S>, Tuple) -> bool) -> Stream
```

```blood
pub fn Network.join<S>(mut n: Network<S>, left: Stream, right: Stream, js: Vec<Joiner<S>>) -> Stream requires left.arity + right.arity <= 4
```

Pairs every tuple of `left` with every tuple of `right` that the joiners accept.

```blood
pub fn Network.join_class<S>(mut n: Network<S>, left: Stream, class: u32, js: Vec<Joiner<S>>) -> Stream
```

`join(left, for_each(class), joiners)`.

```blood
pub fn Network.for_each_unique_pair<S>(mut n: Network<S>, class: u32, js: Vec<Joiner<S>>) -> Stream
```

Every pair (a, b) of `class` with a < b by index, accepted by the joiners.

```blood
pub fn Network.if_exists<S>(mut n: Network<S>, left: Stream, right: Stream, js: Vec<Joiner<S>>) -> Stream
```

Keeps the tuples of `left` that have at least one partner in `right`.

```blood
pub fn Network.if_not_exists<S>(mut n: Network<S>, left: Stream, right: Stream, js: Vec<Joiner<S>>) -> Stream
```

Keeps the tuples of `left` that have no partner in `right`.

```blood
pub fn Network.if_exists_class<S>(mut n: Network<S>, left: Stream, class: u32, js: Vec<Joiner<S>>) -> Stream
```

```blood
pub fn Network.if_not_exists_class<S>(mut n: Network<S>, left: Stream, class: u32, js: Vec<Joiner<S>>) -> Stream
```

```blood
pub fn Network.group_by<S>(mut n: Network<S>, st: Stream, keys: Vec<fn(Sol<S>, Tuple) -> i64>, cols: Vec<Collector<S>>) -> Stream requires keys.len() + cols.len() <= 4 && keys.len() + cols.len() >= 1
```

Groups tuples by the keys; the output tuple is the keys followed by the collector results.

```blood
pub fn Network.map<S>(mut n: Network<S>, st: Stream, fs: Vec<fn(Sol<S>, Tuple) -> i64>) -> Stream requires fs.len() >= 1 && fs.len() <= 4
```

Replaces each tuple by the values of `fs` (Timefold's `map`).

```blood
pub fn Network.concat<S>(mut n: Network<S>, a: Stream, b: Stream) -> Stream requires a.arity == b.arity
```

All tuples of `a` and of `b` (same arity).

```blood
pub fn Network.distinct<S>(mut n: Network<S>, st: Stream) -> Stream
```

Each distinct tuple once.

```blood
pub fn Network.penalize<S>(mut n: Network<S>, st: Stream, name: str, weight: Score) -> u32
```

Each tuple costs `weight` (Timefold's `penalize(...).asConstraint(name)`).

```blood
pub fn Network.penalize_by<S>(mut n: Network<S>, st: Stream, name: str, weight: Score, f: fn(Sol<S>, Tuple) -> i64) -> u32
```

Each tuple costs `weight * f(tuple)`.

```blood
pub fn Network.reward<S>(mut n: Network<S>, st: Stream, name: str, weight: Score) -> u32
```

```blood
pub fn Network.reward_by<S>(mut n: Network<S>, st: Stream, name: str, weight: Score, f: fn(Sol<S>, Tuple) -> i64) -> u32
```

```blood
pub fn Network.impact_by<S>(mut n: Network<S>, st: Stream, name: str, weight: Score, f: fn(Sol<S>, Tuple) -> i64) -> u32
```

Positive matches reward, negative ones penalize (Timefold's `impact`).

```blood
pub fn Network.set_weight<S>(mut n: Network<S>, name: str, weight: Score) -> bool
```

Changes a constraint's weight (Timefold's ConstraintWeightOverrides). Takes effect at the next `reset` (the solver resets at the start of a solve).


## Score explanation and constraint verification (`src/explain.blood`)

### `pub struct Match { constraint: u32, tuple: Tuple, impact: Score, match_weight: i64 }`

One constraint match: the tuple that matched and what it did to the score.

### `pub struct Indictment { class: u32, e: i64, score: Score, count: i64 }`

The score impact of one entity or fact across all matches it takes part in.

```blood
pub fn Network.constraint_id<S>(n: Network<S>, name: str) -> Option<u32>
```

```blood
pub fn Network.matches<S>(n: Network<S>, cid: u32) -> Vec<Match>
```

The live matches of constraint `cid` (its justifications).

```blood
pub fn Network.all_matches<S>(n: Network<S>) -> Vec<Match>
```

All matches of all constraints.

```blood
pub fn Network.indictments<S>(n: Network<S>) -> Vec<Indictment>
```

Per-object score impact (Timefold's indictments), worst first. A match counts once for every distinct object in its tuple; computed values (from `group_by`, `map`) are not objects.

```blood
pub fn Network.summary<S>(n: Network<S>, top: u64) -> str
```

A readable explanation of the score, like Timefold's `ScoreExplanation.getSummary()`: per constraint its total and up to `top` matches.

### `pub struct Verdict { matches: i64, match_weight: i64, sign: i64, found: bool }`

What one constraint did to a solution.

```blood
pub fn verify_constraint<S>(m: Model<S>, build: fn() -> Network<S>, name: str, sol: Sol<S>) -> Verdict
```

Scores `sol` with a freshly built network and reports on the named constraint.

```blood
pub fn Verdict.penalizes_by(v: Verdict, expected: i64) -> bool
```

The constraint is a penalty and its match weights add up to `expected` (Timefold's `penalizesBy`). `expected == 0` also accepts a constraint without matches.

```blood
pub fn Verdict.rewards_with(v: Verdict, expected: i64) -> bool
```

The constraint is a reward and its match weights add up to `expected`.

```blood
pub fn Verdict.matches_times(v: Verdict, times: i64) -> bool
```

The constraint matched exactly `times` tuples.


## Solving: configuration, phases, construction heuristics, results (`src/solver.blood`)

### `pub enum EnvMode`

- `Reproducible`: Seeded and deterministic (the default).
- `FullAssert`: Reproducible, plus: after every evaluated move, check the incremental score against a full recalculation, and check that undoing a move restores the score.
- `StepAssert`: Reproducible, plus the full recalculation check once per step.
- `PhaseAssert`: Reproducible, plus the full recalculation check at the end of each phase.

### `pub enum ConstructionKind`

Construction heuristic kinds (Timefold's `constructionHeuristicType`).

- `FirstFit`
- `FirstFitDecreasing`
- `WeakestFit`
- `WeakestFitDecreasing`
- `StrongestFit`
- `StrongestFitDecreasing`
- `AllocateToValueFromQueue`
- `CheapestInsertion`

### `pub enum ConstructionPickEarly`

- `Never`
- `FirstNonDeterioratingScore`
- `FirstFeasibleScore`
- `FirstFeasibleScoreOrNonDeterioratingHard`

### `pub enum LocalSearchPickEarly { Never, FirstBestScoreImproving, FirstLastStepScoreImproving }`

### `pub struct Construction`

A construction heuristic phase: gives every unassigned variable a value, one entity at a time, each to its best value at that moment.

- `kind: ConstructionKind = .WeakestFitDecreasing`: Timefold's default: entities most difficult first, values weakest first, each falling back to declaration order when the model sets no difficulty or strength.
- `pick_early: ConstructionPickEarly = .Never`: Take the first value that is good enough instead of trying them all.
- `term: Termination = Termination {}`

### `pub struct LocalSearch`

A local search phase: each step evaluates moves from the selectors and takes one the acceptor accepts.

- `acceptor: Acceptor = .LateAcceptance(400)`: Which moves a step may take (Timefold's default: late acceptance with 400 entries).
- `accepted_count_limit: u64 = 1`: A step ends after this many accepted moves and takes the best of them (Timefold's forager `acceptedCountLimit`; tabu search usually wants 1000).
- `pick_early: LocalSearchPickEarly = .Never`: End a step early on the first improving move.
- `selectors: Vec<Selector> = []`: The move selectors, picked at random by weight. Empty means the defaults: change and swap for basic variables; list change, list swap and 2-opt for list variables.
- `order: SelectionOrder = .Random`: How each step walks the neighbourhood.
- `term: Termination = Termination {}`

### `pub enum ExhaustiveKind { BruteForce, BranchAndBound }`

### `pub enum InitializingTrend { Any, OnlyDown }`

How the score moves as more variables get assigned. Branch and bound prunes on the partial score only when it can only go down; with `.Any` (the default, as in Timefold) nothing is pruned by bound.

### `pub struct Exhaustive`

- `kind: ExhaustiveKind = .BranchAndBound`
- `trend: InitializingTrend = .Any`
- `term: Termination = Termination {}`

### `pub enum Phase`

- `Construction { c: Construction }`
- `LocalSearch { ls: LocalSearch }`
- `Exhaustive { ex: Exhaustive }`

### `pub struct SolverConfig<S>`

How to solve: the phases to run, when to stop, and the random seed.

- `phases: Vec<Phase> = []`: The phases, in order. Empty means `default_phases()`.
- `term: Termination = Termination {}`: When the whole solve stops (each phase can have its own `term` too). With no limit set, local search never ends: set at least one.
- `seed: u64 = 0`: Seed of the random streams. The same seed, model and data give the same moves, as in Timefold (whose default seed is also 0).
- `env: EnvMode = .Reproducible`: Extra score-corruption checks, for testing constraints (see `EnvMode`).
- `on_best: Option<fn(Sol<S>, Score)> = .None`: Called with every new best solution (Timefold's best solution event).
- `on_fact_change: Option<fn(mut Sol<S>, move FactChange)> = .None`: Applies `ProblemChange.Fact` changes to the user's facts.

```blood
pub fn default_phases() -> Vec<Phase>
```

The default phases, as Timefold's: construction (weakest fit decreasing, which is first fit when the model sets no difficulty or strength), then late acceptance with the default moves. Without a termination, the local search runs until stopped.

### `pub struct Stats`

- `spent_ms: u64`
- `best_ms: u64`
- `steps: u64`
- `moves: u64`
- `score_calcs: u64`
- `corruptions: u64`
- `best: Score`: The best score the run saw (the returned solution's score).
- `changes: u64`: Problem changes applied during the run.

### `pub struct Solved<S, C>`

The outcome of a solve: the best solution found, with its model and calculator.

- `model: Model<S>`
- `sol: Sol<S>`
- `calc: C`
- `score: Score`
- `stats: Stats`
- `corruption_note: str`

### `pub struct Run<S>`

Mutable state shared by all phases of one solve.

- `term: Termination`
- `p: Progress`
- `best: Score`
- `best_vars: Vec<Vec<i64>>`
- `best_lists: Vec<Vec<Vec<i64>>>`
- `rs: RandomSource`: Timefold's seeded streams: moves draw from its move stream, tie breaks and simulated annealing from its acceptor stream.
- `env: EnvMode`
- `corruptions: u64`
- `note: str`
- `on_best: Option<fn(Sol<S>, Score)>`
- `stop: Option<std.tasks.CancelSource>`
- `changes: Option<ChangeQueue>`
- `changes_applied: u64`

```blood
pub fn solve<S, C: ScoreCalc<S>>(move model: Model<S>, move sol: Sol<S>, move calc: C, cfg: SolverConfig<S>) -> Solved<S, C> from { model, sol, calc }
```

Solves from the given solution (already-assigned variables are kept as a starting point).

```blood
pub fn solve_stoppable<S, C: ScoreCalc<S>>(move model: Model<S>, move sol: Sol<S>, move calc: C, cfg: SolverConfig<S>, stop: std.tasks.CancelSource) -> Solved<S, C> from { model, sol, calc }
```

Like `solve`, and stops early once `stop` is cancelled from another task (Timefold's `terminateEarly`). The best solution found so far is returned.

```blood
pub fn solve_live<S, C: ScoreCalc<S>>(move model: Model<S>, move sol: Sol<S>, move calc: C, cfg: SolverConfig<S>, stop: std.tasks.CancelSource, changes: ChangeQueue) -> Solved<S, C> from { model, sol, calc }
```

Like `solve_stoppable`, and applies problem changes pushed to `changes` while it runs: the best solution so far is changed, rescored, and the phases start again from it (Timefold's `addProblemChange`).


## Termination conditions (`src/termination.blood`)

### `pub struct Termination`

When to stop a solver or a phase. Every limit left at 0 (or `.None`, or `false`) is off; the first limit reached stops (Timefold's `OR` composition). With `all: true` every limit that is on must be reached (`AND`).

- `spent_ms: u64 = 0`
- `unimproved_ms: u64 = 0`
- `steps: u64 = 0`
- `unimproved_steps: u64 = 0`
- `moves: u64 = 0`
- `score_calcs: u64 = 0`
- `best_score: Option<Score> = .None`
- `feasible: bool = false`
- `diminished_window_ms: u64 = 0`: Diminished returns (Timefold's `diminishedReturns`): stop once the best score improved less in the last `window_ms` than `min_ratio` times its improvement in the first window. Compared on the first score level that changed. Off when `window_ms` is 0.
- `diminished_min_ratio: f64 = 0.0001`
- `all: bool = false`

```blood
pub fn Termination.none() -> Termination
```

```blood
pub fn Termination.spent_ms(ms: u64) -> Termination
```

```blood
pub fn Termination.spent_seconds(s: u64) -> Termination
```

```blood
pub fn Termination.steps(n: u64) -> Termination
```

```blood
pub fn Termination.unimproved_steps(n: u64) -> Termination
```

```blood
pub fn Termination.moves(n: u64) -> Termination
```

```blood
pub fn Termination.is_off(t: Termination) -> bool
```

### `pub struct Progress`

Counters of one scope (the whole solve, or one phase).

- `start_ns: u64`
- `best_ns: u64`
- `steps: u64`
- `best_step: u64`
- `moves: u64`
- `calcs_at_start: u64`
- `best: Score`
- `win_start_ns: u64`: Diminished returns: the best score at the start of the current window and of the first, and the first window's improvement.
- `win_best: Score`
- `first_gain: f64`
- `window: u64`

```blood
pub fn Progress.start(now: u64, calcs: u64, best: Score) -> Progress
```

```blood
pub fn Progress.diminished(mut p: Progress, t: Termination, now: u64) -> bool
```

Rolls the diminished-returns window forward; true when returns have diminished.

```blood
pub fn Termination.reached(t: Termination, p: Progress, now: u64, calcs: u64) -> bool
```

```blood
pub fn Termination.gradient(t: Termination, p: Progress, now: u64, calcs: u64) -> f64
```

How far along the scope is, 0.0 to 1.0, judged by the limits that measure progress (time, steps, moves). Simulated Annealing cools by it.


## Local search acceptors (`src/acceptor.blood`)

### `pub enum Acceptor`

Local search acceptors (Timefold's `<acceptor>`).

- `HillClimbing`
- `LateAcceptance { size: u64 }`
- `DiversifiedLateAcceptance { size: u64 }`
- `SimulatedAnnealing { start: Score }`: `start` is the starting temperature per score level, e.g. `Score.hard_soft(2, 100)`.
- `Tabu { entity: u64, value: u64, mv: u64, undo_mv: u64, aspiration: bool }`: Tabu tenures in steps; 0 turns a list off. Aspiration lets a tabu move through when it beats the best score.
- `GreatDeluge { rain: f64 }`: The water level starts at the best score and rises by `rain` times its absolute value every step (Timefold's `greatDelugeWaterLevelIncrementRatio`, default 5e-8).
- `StepCountingHillClimbing { size: u64 }`

```blood
pub fn Acceptor.tabu(entity: u64) -> Acceptor
```

### `pub struct MoveKeys { entities: Vec<i64>, values: Vec<i64>, mv: i64, undo: i64 }`

Attributes of a move that tabu lists remember.

### `pub struct AcceptorState`

Runtime state of an acceptor.

- `kind: Acceptor`
- `late: Vec<Score>`
- `epoch: Vec<u64>`: Late acceptance: the reset epoch each slot was written in; older slots read as `reset_score` (Timefold's score buffer).
- `reset_epoch: u64`
- `reset_score: Score`
- `written: bool`
- `start_best: Score`: The best score when the current step started.
- `dla_index: u64`: Diversified late acceptance: the slot the next evaluated move looks at, the worst late score and how often it occurs.
- `late_worse: Score`
- `late_worse_n: u64`
- `hist_min: Score`
- `prev_step: Score`
- `water: Score`
- `water_start: Score`
- `water_ratio: f64`
- `threshold: Score`
- `steps_since_threshold: u64`
- `tabu_ent: Map<i64, u64>`
- `tabu_val: Map<i64, u64>`
- `tabu_mv: Map<i64, u64>`
- `tabu_undo: Map<i64, u64>`
- `step: u64`

```blood
pub fn AcceptorState.new(kind: Acceptor, start: Score) -> AcceptorState
```

```blood
pub fn AcceptorState.accept<S, C>(mut a: AcceptorState, d: Director<S, C>, m: Move, undo: Move, score: Score, step_score: Score, best: Score, gradient: f64, mut rng: JRandom) -> bool
```

```blood
pub fn AcceptorState.step_keys<S, C>(a: AcceptorState, d: Director<S, C>, m: Move) -> MoveKeys
```

The tabu attributes of a step's winning move. Call it before the move runs: list moves name their values by position, which the move changes.

```blood
pub fn AcceptorState.step_ended(mut a: AcceptorState, k: MoveKeys, undo: Move, step_score: Score, best: Score)
```

Called once per step, after the winning move ran, with its keys from `step_keys`, its undo move and the new step score.


## Move selectors (`src/selector.blood`)

### `pub enum SelectorKind`

- `Change, Swap, PillarChange, PillarSwap, BasicRuinRecreate`
- `ListChange, ListSwap, SubListChange, SubListSwap, TwoOpt, KOpt, RuinRecreate`

### `pub struct Selector`

One move selector of a local search phase, picked at random in proportion to `weight`. `var` / `class` restrict it to one variable / entity class (-1: any).

- `kind: SelectorKind`
- `weight: u64 = 1`
- `var: i64 = -1`
- `class: i64 = -1`
- `max_pillar: u64 = 0`: Upper bound on sub-pillar size for pillar moves (0: no bound).
- `sub_pillars: bool = true`: Pillar moves take random sub-pillars (Timefold's `subPillarType` ALL). Without them, whole pillars only (NONE), which ordered selection enumerates like Timefold.
- `list: i64 = -1`: Restricts list moves to one list variable (-1: any).
- `max_sub: u64 = 0`: Upper bound on sublist length (0: no bound).
- `k: u64 = 3`: Cut points of a k-opt move.
- `ruin: u64 = 0`: How many entities or values a ruin-and-recreate move takes out (0: Timefold's default, 5 to 20 entities or 5 to 40 list values, at random).
- `probabilistic: bool = false`: Pick entities in proportion to their class's selection weight (`Model.set_selection_weight`) instead of uniformly.

```blood
pub fn Selector.change() -> Selector
```

```blood
pub fn Selector.swap_var(var: u32) -> Selector
```

A swap selector that swaps variable `var` only, on the variable's entity class.

```blood
pub fn Selector.swap() -> Selector
```

```blood
pub fn Selector.pillar_change() -> Selector
```

```blood
pub fn Selector.pillar_swap() -> Selector
```

```blood
pub fn Selector.list_change() -> Selector
```

```blood
pub fn Selector.list_swap() -> Selector
```

```blood
pub fn Selector.sublist_change() -> Selector
```

```blood
pub fn Selector.sublist_swap() -> Selector
```

```blood
pub fn Selector.two_opt() -> Selector
```

```blood
pub fn Selector.k_opt(k: u64) -> Selector
```

```blood
pub fn Selector.ruin_recreate() -> Selector
```

```blood
pub fn Selector.basic_ruin_recreate() -> Selector
```

```blood
pub fn default_selectors<S>(m: Model<S>) -> Vec<Selector>
```

Timefold's defaults: change and swap for basic variables; list change, list swap, sublist change, sublist swap and 2-opt for list variables.

### `pub struct Movable { ents: Vec<Vec<i64>>, owners: Vec<Vec<i64>> }`

Entities the solver may change, per class; list owners the solver may change, per list.

```blood
pub fn Movable.of<S, C>(d: Director<S, C>) -> Movable
```

```blood
pub fn unassigned_swap<S, C>(d: Director<S, C>, lv: u32, a: i64, b: i64) -> Move
```

Timefold's list swap of an assigned and an unassigned value: the assigned one leaves its list and the other takes its place.

```blood
pub fn Selector.random_move<S, C>(sel: Selector, d: Director<S, C>, mv: Movable, mut rng: JRandom) -> Option<Move>
```

Generates one random move for `sel`, or `.None` when it found no doable one.

```blood
pub fn Selector.unfold<S, C>(sel: Selector, d: Director<S, C>, mv: Movable) -> Vec<Selector>
```

Timefold's unfolding: a change selector with no variable becomes a union of one change selector per variable (entity classes in order, variables by name), a swap selector with no class one per entity class. Each leaf then draws nothing to pick its variable or class.

```blood
pub fn pick_index(sels: Vec<Selector>, mut rng: JRandom) -> u64
```

Picks a selector of a random union, as Timefold: uniform when every weight is the same, else by weight with one `nextDouble` over the cumulative weights.


## Selection order and neighbourhood walks (`src/neighbourhood.blood`)

### `pub enum SelectionOrder`

How a local search step walks its neighbourhood (Timefold's `selectionOrder`).

- `Random`: Each move drawn at random, with repetition (the default).
- `Original`: Every move once per step, in entity and value order.
- `Shuffled`: Every move once per step, in a fresh uniformly random order: Timefold's `Collections.shuffle` of the step's whole move list.
- `Sorted`: Like Original, with entities sorted by difficulty, most difficult first.

### `pub struct Neighbourhood`

The moves of one step, addressed by index; built lazily from the selectors.

- `blocks: Vec<Block>`
- `total: u64`
- `shuffled: bool`
- `perm: Vec<u64>`: Shuffled order: the move index at each walk position.
- `pillars: Vec<Vec<i64>>`: Whole pillars of the enumerated pillar blocks; a block's run starts at its `base`.

```blood
pub fn Movable.ordered<S, C>(d: Director<S, C>, order: SelectionOrder) -> Movable
```

Movable entities in the order `order` asks for.

```blood
pub fn Neighbourhood.build<S, C>(d: Director<S, C>, mv: Movable, sels: Vec<Selector>, order: SelectionOrder, mut rng: JRandom) -> Neighbourhood
```

```blood
pub fn Neighbourhood.empty() -> Neighbourhood
```

An empty neighbourhood (for random selection, which doesn't walk one).

```blood
pub fn Neighbourhood.index(mut n: Neighbourhood, k: u64, mut rng: JRandom) -> u64
```

The `k`-th move index of the walk; call it for k = 0, 1, 2, ... in order.

```blood
pub fn Neighbourhood.at<S, C>(n: Neighbourhood, d: Director<S, C>, mv: Movable, i: u64, mut rng: JRandom) -> Option<Move>
```

The move at index `i`, or `.None` when that slot holds no doable move.


## Score director and moves (`src/director.blood`)

### `pub trait ScoreCalc<S> {`

A score calculator. The director tells it about every entity change: `before_entity` with the old values still in place, then `after_entity` with the new ones. `score` excludes `init`.

### `pub struct EasyCalc<S> { f: fn(Sol<S>) -> Score }`

Timefold's EasyScoreCalculator: recomputes the whole score from scratch.

```blood
pub fn EasyCalc.new<S>(f: fn(Sol<S>) -> Score) -> EasyCalc<S>
```

### `pub struct Director<S, C>`

Owns the working solution and keeps the score calculator in step with every change.

- `model: Model<S>`
- `sol: Sol<S>`
- `calc: C`
- `init: i64`
- `score_calc_count: u64`

```blood
pub fn Director.new<S, C: ScoreCalc<S>>(move model: Model<S>, move sol: Sol<S>, move calc: C) -> Director<S, C> from { model, sol, calc }
```

```blood
pub fn Director.reset<S, C: ScoreCalc<S>>(mut d: Director<S, C>)
```

Recomputes shadows, the init score and the calculator state from scratch.

```blood
pub fn Director.score<S, C: ScoreCalc<S>>(mut d: Director<S, C>) -> Score
```

```blood
pub fn Director.val<S, C>(d: Director<S, C>, var: u32, e: i64) -> i64
```

```blood
pub fn Director.before<S, C: ScoreCalc<S>>(mut d: Director<S, C>, class: u32, e: i64)
```

```blood
pub fn Director.after<S, C: ScoreCalc<S>>(mut d: Director<S, C>, class: u32, e: i64)
```

```blood
pub fn Director.set<S, C: ScoreCalc<S>>(mut d: Director<S, C>, var: u32, e: i64, value: i64)
```

Changes one planning variable and updates the score calculator.

```blood
pub fn Director.allowed<S, C>(d: Director<S, C>, var: u32, e: i64, value: i64) -> bool
```

Is `value` in the value range of `var` for entity `e`?

### `pub enum Move`

A change to the working solution. Every move has an undo move (see `Director.do_move`).

- `Change { var: u32, e: i64, to: i64 }`: Assign `to` to `var` of entity `e`.
- `Swap { class: u32, a: i64, b: i64, vars: u64 }`: Swap the genuine variable values of entities `a` and `b` (same class): the variables whose bit is set in `vars` (`ALL_VARS`: all of them, Timefold's default).
- `PillarChange { var: u32, ents: Vec<i64>, to: i64 }`: Assign `to` to `var` of every entity in `ents`.
- `PillarSwap { class: u32, a: Vec<i64>, b: Vec<i64> }`: Give pillar `a` the values of pillar `b` and vice versa (all genuine variables of the class).
- `Multi { moves: Vec<Move> }`: Several moves in order (cartesian products, composite moves).
- `List { lm: ListMove }`: A move on a list variable.
- `RuinRecreate { class: u32, ents: Vec<i64> }`: Unassign every genuine variable of `ents` (one class), then give each entity, in order, its best values (Timefold's ruin-and-recreate move for basic variables).

```blood
pub fn Move.change(var: u32, e: i64, to: i64) -> Move
```

### `pub const ALL_VARS: u64 = 18446744073709551615`

Every variable of a swap move (`Move.Swap.vars`).

```blood
pub fn Move.swap(class: u32, a: i64, b: i64) -> Move
```

```blood
pub fn Move.swap_var(class: u32, a: i64, b: i64, var: u32) -> Move
```

Swaps only variable `var` of `a` and `b` (Timefold's swap selector with `variableNameIncludes`).

```blood
pub fn swaps_var(vars: u64, v: u32) -> bool
```

Whether swap mask `vars` includes variable `v`.

```blood
pub fn Move.to_text(m: Move) -> str
```

```blood
pub fn Director.is_doable<S, C>(d: Director<S, C>, m: Move) -> bool
```

Can the move run and change something, respecting pinning and value ranges?

```blood
pub fn Director.do_move<S, C: ScoreCalc<S>>(mut d: Director<S, C>, m: Move) -> Move
```

Runs a move and returns the move that undoes it.

```blood
pub fn Director.evaluate<S, C: ScoreCalc<S>>(mut d: Director<S, C>, m: Move) -> Score
```

Runs the move, reads the score and undoes it.


## List variables and list moves (`src/list.blood`)

### `pub enum ListMove`

Moves on list variables. Each one is realized as new contents for the lists it touches (`Set`), which is also its undo.

- `Set { lv: u32, ents: Vec<i64>, lists: Vec<Vec<i64>> }`: Replace the lists of `ents` with `lists`.
- `Change { lv: u32, fe: i64, fi: u64, te: i64, ti: u64 }`: Move the element at (`fe`, `fi`) to (`te`, `ti`); `ti` indexes the target list after the element left.
- `Swap { lv: u32, e1: i64, i1: u64, e2: i64, i2: u64 }`
- `SubChange { lv: u32, fe: i64, fi: u64, len: u64, te: i64, ti: u64, rev: bool }`: Move `len` elements starting at (`fe`, `fi`) to (`te`, `ti`), reversed if `rev`.
- `SubSwap { lv: u32, e1: i64, i1: u64, l1: u64, e2: i64, i2: u64, l2: u64, rev: bool }`: Swap two sublists of different entities (or non-overlapping ones of the same entity).
- `TwoOpt { lv: u32, e: i64, i: u64, j: u64 }`: Reverse the elements `[i, j)` of entity `e`'s list (2-opt).
- `KOpt { lv: u32, e: i64, cuts: Vec<u64>, order: Vec<u64>, rev: u64 }`: k-opt within entity `e`'s list: cut it at the sorted indexes `cuts` (k of them), keep the first and last pieces, and put the inner pieces in `order`; piece `order[i]` is reversed when bit `i` of `rev` is set.
- `TwoOptEnds { lv: u32, e1: i64, i1: u64, e2: i64, i2: u64 }`: Timefold's 2-opt between the edges ending at (`e1`, `i1`) and (`e2`, `i2`): on one list, reverse the stretch between them (wrapping, with Timefold's rotation); on two lists, swap their tails.
- `Assign { lv: u32, v: i64, te: i64, ti: u64 }`: Insert unassigned value `v` at (`te`, `ti`).
- `Unassign { lv: u32, e: i64, i: u64 }`: Take the element at (`e`, `i`) out of every list.
- `RuinRecreate { lv: u32, values: Vec<i64> }`: Take `values` out, then insert each one, in order, at its best position.

```blood
pub fn ListMove.to_text(m: ListMove) -> str
```

```blood
pub fn Director.list_doable<S, C>(d: Director<S, C>, m: ListMove) -> bool
```

```blood
pub fn Director.set_lists<S, C: ScoreCalc<S>>(mut d: Director<S, C>, lv: u32, ents: Vec<i64>, news: Vec<Vec<i64>>)
```

Replaces the lists of `ents` with `news` and keeps the calculator in step: it hears about the owner entities and every value from the first changed position on.

```blood
pub fn Director.do_list<S, C: ScoreCalc<S>>(mut d: Director<S, C>, m: ListMove) -> Move
```

```blood
pub fn Director.list_snapshot<S, C>(d: Director<S, C>, lv: u32) -> Move
```

A move that restores every list of list variable `lv` to its current contents.


## Problem changes during solving (`src/change.blood`)

### `pub enum ProblemChange`

A change to the problem while it is being solved (Timefold's `ProblemChange`), as plain data so another task can send it. The solver applies queued changes between steps to its best solution and starts its phases again.

- `Pin { class: u32, e: i64, pinned: bool }`: Pin or unpin an entity.
- `Assign { var: u32, e: i64, value: i64 }`: Set a variable (`UNASSIGNED` to clear it).
- `Resize { class: u32, count: u64 }`: Change the number of objects of a class (new entities start unassigned).
- `Fact { fc: FactChange }`: A change to the user's facts, applied by `SolverConfig.on_fact_change`.

### `pub struct FactChange { code: u64, a: i64 = 0, b: i64 = 0, c: i64 = 0, d: i64 = 0 }`

A user-defined fact change: what `code` means, and its arguments, are up to the problem.

### `pub struct ChangeQueue { q: std.sync.Shared<std.sync.Mutex<Vec<ProblemChange>>> }`

A queue of problem changes shared between the solver and other tasks. Linear: every handle (from `new` and `share`) must be `close`d.

```blood
pub fn ChangeQueue.new() -> ChangeQueue
```

```blood
pub fn ChangeQueue.share(c: ChangeQueue) -> ChangeQueue
```

```blood
pub fn ChangeQueue.push(c: ChangeQueue, ch: ProblemChange)
```

Queues a change; the solver picks it up at its next step.

```blood
pub fn ChangeQueue.is_empty(c: ChangeQueue) -> bool
```

```blood
pub fn ChangeQueue.drain(c: ChangeQueue) -> Vec<ProblemChange>
```

Takes every queued change, oldest first.

```blood
pub fn ChangeQueue.close(move c: ChangeQueue)
```

```blood
pub fn apply_changes<S>(mut m: Model<S>, mut s: Sol<S>, changes: Vec<ProblemChange>, on_fact: Option<fn(mut Sol<S>, move FactChange)>)
```

Applies changes to a solution and its model (the director is reset afterwards).


## Solver manager: many jobs in parallel (`src/manager.blood`)

### `pub trait SolverJob<S, C> {`

A solving job for `SolverManager`: plain data (ids, seeds, file names) that crosses to a worker task, where `build` makes the problem. Solver state never crosses tasks.

### `pub struct JobResult`

The outcome of one job, as plain data.

- `id: u64`
- `score: Score`
- `stats: Stats`
- `vars: Vec<Vec<i64>>`: The best solution's variable values (`Sol.vars`) and list contents (`Sol.lists`).
- `lists: Vec<Vec<Vec<i64>>>`

### `pub enum SolverStatus { NotSolving, Queued, Solving, Done }`

### `pub struct SolverManager`

Runs solving jobs on the task pool and lets other tasks stop them (Timefold's `SolverManager`). Linear: `SolverManager.close` it when done.

- `ids: Vec<u64>`
- `stops: Vec<std.tasks.CancelSource>`
- `changes: Vec<ChangeQueue>`
- `status: Vec<std.sync.Atomic<u64>>`

```blood
pub fn SolverManager.new(ids: Vec<u64>) -> SolverManager
```

A manager for the given problem ids, all queued.

```blood
pub fn SolverManager.terminate_early(m: SolverManager, id: u64)
```

Stops job `id` early; it returns its best solution so far (Timefold's `terminateEarly`).

```blood
pub fn SolverManager.add_problem_change(m: SolverManager, id: u64, ch: ProblemChange)
```

Queues a problem change for job `id` (Timefold's `addProblemChange`); a job that hasn't started yet applies it when it starts.

```blood
pub fn SolverManager.terminate_all(m: SolverManager)
```

Stops every job early.

```blood
pub fn SolverManager.status(m: SolverManager, id: u64) -> SolverStatus
```

```blood
pub fn SolverManager.solve_all<S, C: ScoreCalc<S>, J: SolverJob<S, C> + std.Portable>(m: SolverManager, jobs: Vec<J>) -> Vec<JobResult> needs { std.tasks.Tasks }
```

Solves every job in parallel and waits for all of them; results come in job order. Jobs whose id the manager doesn't know run without early termination.

```blood
pub fn SolverManager.close(move m: SolverManager)
```

```blood
pub fn Sol.load<S>(mut s: Sol<S>, r: JobResult)
```

Loads a job's best solution into `s`, a solution of the same problem (built by the job's `build`): variable values and list contents. Call `Director.reset` (or start a new solve) afterwards to bring shadows and scores in line.


## Benchmarking configurations (`src/benchmark.blood`)

### `pub struct BenchRun { config: str, problem: u64, score: Score, stats: Stats }`

One solver run of a benchmark.

```blood
pub fn benchmark<S, C: ScoreCalc<S>>(names: Vec<str>, cfgs: Vec<SolverConfig<S>>, problems: u64, build: fn(u64) -> (Model<S>, Sol<S>), calc: fn() -> C) -> Vec<BenchRun> requires names.len() == cfgs.len()
```

Runs every configuration on every problem (`build(i)` makes problem `i`), one after the other, like Timefold's benchmarker. Use time or step terminations in the configs.

```blood
pub fn bench_report(runs: Vec<BenchRun>) -> str
```

A text report: one row per run, then each configuration's rank count (how often it had the best score on a problem) and its average moves per second.


## The random number generator (`src/jrandom.blood`)

### `pub struct JRandom`

- `seed: u64`
- `gamma: u64`

```blood
pub fn JRandom.new(seed: i64) -> JRandom
```

```blood
pub fn JRandom.split(mut r: JRandom) -> JRandom
```

`split()`: a new generator seeded from this one.

```blood
pub fn JRandom.next_bits(mut r: JRandom) -> u64
```

`nextLong()`, as raw bits.

```blood
pub fn JRandom.next_long(mut r: JRandom) -> i64
```

`nextLong()`.

```blood
pub fn JRandom.next_int(mut r: JRandom) -> i64
```

`nextInt()`.

```blood
pub fn JRandom.next_int_below(mut r: JRandom, bound: u64) -> u64
```

`nextInt(bound)`, for 0 < bound < 2^31.

```blood
pub fn JRandom.next_int_between(mut r: JRandom, origin: i64, bound: i64) -> i64
```

`nextInt(origin, bound)`, for origin < bound and bound - origin < 2^31.

```blood
pub fn JRandom.next_long_below(mut r: JRandom, bound: u64) -> u64
```

`nextLong(bound)`, for 0 < bound < 2^63.

```blood
pub fn JRandom.next_double(mut r: JRandom) -> f64
```

`nextDouble()`.

```blood
pub fn JRandom.below(mut r: JRandom, n: u64) -> u64
```

A uniform draw in 0..n, as Java's `nextInt(n)` (or `nextLong(n)` past the int range).

```blood
pub fn JRandom.unit(mut r: JRandom) -> f64
```

`nextDouble()`.

```blood
pub fn JRandom.shuffle<T>(mut r: JRandom, mut xs: Vec<T>)
```

`Collections.shuffle(list, random)`.

### `pub struct RandomSource`

Timefold's random source: a move stream and two streams split off it, re-split at every step, so a step's draws never shift the next step's.

- `base: JRandom`
- `pub moves: JRandom`
- `pub factory: JRandom`
- `pub acceptor: JRandom`

```blood
pub fn RandomSource.seeded(seed: i64) -> RandomSource
```

```blood
pub fn RandomSource.step_started(mut r: RandomSource)
```

Timefold's `stepStarted`: draws for this step come from a fresh split.

```blood
pub fn RandomSource.step_ended(mut r: RandomSource)
```

Timefold's `stepEnded`: back to the persistent stream.
