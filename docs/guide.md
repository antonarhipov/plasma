# Plasma guide

Plasma is a constraint solver for planning problems, written in [Blood](https://blood-lang.org/):
you describe what a good plan looks like, and it searches for one. It follows the design of
[Timefold Solver](https://timefold.ai/) Community Edition, so if you know Timefold, most ideas
carry over (see [Coming from Timefold](#coming-from-timefold)).

This guide goes from installing Plasma to a working solver, then through each part in more
depth. The [API reference](api.md) lists every public function and type. If you are an AI
agent, [`llms.txt`](https://github.com/antonarhipov/plasma/blob/main/llms.txt) is the index, and [`skills/plasma`](https://github.com/antonarhipov/plasma/blob/main/skills/plasma/SKILL.md)
is a skill to load before writing code that uses Plasma.

Contents:

1. [Install](#install)
2. [Your first solver](#your-first-solver)
3. [Modelling a problem](#modelling-a-problem)
4. [Constraints](#constraints)
5. [Solving](#solving)
6. [Explaining a score](#explaining-a-score)
7. [Testing constraints](#testing-constraints)
8. [Long-running and parallel solving](#long-running-and-parallel-solving)
9. [Blood things worth knowing](#blood-things-worth-knowing)
10. [Coming from Timefold](#coming-from-timefold)
11. [Troubleshooting](#troubleshooting)

## Install

Plasma needs the Blood toolchain, version 0.0.25. Blood is pre-alpha, and releases break
compatibility, so pin the version in your package:

```blood
Package {
    name: "timetable"
    toolchain: "0.0.25"
}
```

Blood has no central package registry: a library is a Git repository with version tags. Add
Plasma to your package:

```sh
blood pkg add github:antonarhipov/plasma@v0.1.0 --caps .Scheduler
blood pkg lock
```

That writes this dependency into `package.blood` and pins its contents in `package.lock`:

```blood
deps: [Dep { name: "plasma", source: .Git { url: "https://github.com/antonarhipov/plasma.git", tag: "v0.1.0" }, caps: [.Scheduler] }]
```

`caps` is what your package lets Plasma do on the host. Plasma asks for one capability,
`.Scheduler`, because `SolverManager` runs solver jobs on the task pool. It never touches the
file system, network, clock, environment or other processes, and Blood's checker holds it to
that.

To start from a working project instead, copy [`templates/quickstart`](https://github.com/antonarhipov/plasma/tree/main/templates/quickstart):
it is the timetable from the next section, with its tests.

## Your first solver

The problem: ten lessons to schedule for two school grades. Each lesson needs a timeslot and a
room, and no room, teacher or grade can be in two places at once. A teacher should also keep to
one room if possible.

### The facts

Plasma models a problem as plain data, and objects as **indices**. There are no object graphs
and no pointers: lesson 3 is index 3 in every vector that describes lessons.

```blood
namespace timetable

pub struct School {
    timeslots: Vec<str>,
    rooms: Vec<str>,
    teachers: Vec<str>,
    groups: Vec<str>,
    lesson_subject: Vec<str>,
    lesson_teacher: Vec<i64>,
    lesson_group: Vec<i64>,
}

pub fn school() -> School {
    School {
        timeslots: ["Mon 08:30", "Mon 09:30", "Mon 10:30", "Tue 08:30", "Tue 09:30", "Tue 10:30"],
        rooms: ["Room A", "Room B"],
        teachers: ["Turing", "Curie", "Darwin"],
        groups: ["9th grade", "10th grade"],
        lesson_subject: ["Math", "Math", "Physics", "Biology", "Math", "Math", "Physics", "Biology", "History", "History"],
        lesson_teacher: [0, 0, 1, 2, 0, 0, 1, 2, 2, 2],
        lesson_group: [0, 0, 0, 0, 1, 1, 1, 1, 0, 1],
    }
}
```

### The model

The model tells the solver what it may change. Lessons are **planning entities**: they carry
**planning variables** (a timeslot and a room) that the solver assigns. Timeslots and rooms are
**problem facts**: the values those variables range over.

```blood
// Class and variable ids, in the order the model declares them.
pub const LESSON: u32 = 0
pub const TIMESLOT: u32 = 1
pub const ROOM: u32 = 2
pub const V_TIMESLOT: u32 = 0
pub const V_ROOM: u32 = 1

pub fn model(s: School) -> plasma.Model<School> {
    let m = plasma.Model.new<School>()
    let _ = m.entity("Lesson", s.lesson_subject.len())
    let _ = m.fact("Timeslot", s.timeslots.len())
    let _ = m.fact("Room", s.rooms.len())
    let _ = m.var("timeslot", LESSON, TIMESLOT)
    let _ = m.var("room", LESSON, ROOM)
    m
}
```

`m.entity` and `m.fact` return class ids (0, 1, 2, ...), and `m.var` returns variable ids, both
in declaration order. Naming them as constants keeps the constraints readable.

### The constraints

Constraints say what makes a plan bad (or good). Plasma evaluates them **incrementally**: after
each move it only recomputes what the move touched, which is what makes search fast.

A constraint reads the solution through small functions that take the solution and a **tuple**,
a match of up to four objects (`t.a()` is the first). Blood's stored functions can't capture
variables, so these are plain named functions, not closures.

```blood
fn timeslot(s: plasma.Sol<School>, t: plasma.Tuple) -> i64 { s.val(V_TIMESLOT, t.a()) }
fn room(s: plasma.Sol<School>, t: plasma.Tuple) -> i64 { s.val(V_ROOM, t.a()) }
fn teacher(s: plasma.Sol<School>, t: plasma.Tuple) -> i64 { s.facts.lesson_teacher[t.a().to_u64()] }
fn group(s: plasma.Sol<School>, t: plasma.Tuple) -> i64 { s.facts.lesson_group[t.a().to_u64()] }
fn different_rooms(s: plasma.Sol<School>, t: plasma.Tuple) -> bool { s.val(V_ROOM, t.a()) != s.val(V_ROOM, t.b()) }

pub fn constraints() -> plasma.Network<School> {
    let n = plasma.Network.new<School>(.HardSoft)
    let hard = plasma.Score.hard_soft(1, 0)
    let soft = plasma.Score.hard_soft(0, 1)
    let same_slot = plasma.Joiner.equal(timeslot, timeslot)

    let rc = n.for_each_unique_pair(LESSON, [same_slot, plasma.Joiner.equal(room, room)])
    let _ = n.penalize(rc, "Room conflict", hard)
    let tc = n.for_each_unique_pair(LESSON, [same_slot, plasma.Joiner.equal(teacher, teacher)])
    let _ = n.penalize(tc, "Teacher conflict", hard)
    let gc = n.for_each_unique_pair(LESSON, [same_slot, plasma.Joiner.equal(group, group)])
    let _ = n.penalize(gc, "Group conflict", hard)

    let same_teacher = n.for_each_unique_pair(LESSON, [plasma.Joiner.equal(teacher, teacher)])
    let _ = n.penalize(n.filter(same_teacher, different_rooms), "Teacher room stability", soft)
    n
}
```

Read the first constraint as: for every pair of lessons in the same timeslot and the same room,
take one hard point off. The score is `HardSoft`: a plan with any hard penalty is infeasible,
whatever its soft score.

### Solve it

```blood
fn print_line(s: str) needs { std.sys.Stdio } {
    let line = s.clone()
    line.push("\n")
    let _ = std.sys.Stdio.write_out(line) ?? ()
}

pub fn main() needs { std.sys.Stdio } {
    let f = school()
    let m = model(f)
    let s = plasma.Sol.new(m, move f)
    let cfg = plasma.SolverConfig<School> { term: plasma.Termination.spent_seconds(2) }
    let r = plasma.solve(move m, move s, constraints(), cfg)

    print_line("Score: ${r.score.to_text()}")
    let f = r.sol.facts
    for e in 0..f.lesson_subject.len() {
        let l = e.to_i64()
        let ts = f.timeslots[r.sol.val(V_TIMESLOT, l).to_u64()]
        let rm = f.rooms[r.sol.val(V_ROOM, l).to_u64()]
        print_line("${ts}  ${rm}  ${f.lesson_subject[e]} (${f.teachers[f.lesson_teacher[e].to_u64()]}, ${f.groups[f.lesson_group[e].to_u64()]})")
    }
    print_line(r.calc.summary(3))
}
```

`plasma.Sol.new` wraps your facts in a working solution, with every variable unassigned.
`plasma.solve` takes ownership of the model, the solution and the constraints (`move`), and
returns them in its result: `r.sol` is the best solution found, `r.score` its score, `r.calc` the
constraint network (for explanations) and `r.stats` the counters. Run it:

```sh
blood run --release timetable.main
```

```
Score: 0hard/0soft
Tue 10:30  Room A  Math (Turing, 9th grade)
Tue 08:30  Room A  Math (Turing, 9th grade)
Mon 08:30  Room A  Physics (Curie, 9th grade)
...
```

Always give the solver a termination. Local search has no natural end; without a limit it runs
until stopped.

## Modelling a problem

### The solution type

`Sol<S>` holds your facts (`s.facts`, of your type `S`) and the solver's variable values. Read
values with `s.val(var, entity)`; an unassigned variable reads as `plasma.UNASSIGNED` (-1).
`s.count(class)` is the number of objects in a class. Before solving, `s.assign(var, e, value)`
sets a starting value and `s.pin(class, e, true)` stops the solver from changing an entity.

The [timetable example](https://github.com/antonarhipov/plasma/blob/main/examples/timetable.blood) pins every class's Monday tutor period this
way.

### Variables

| Declare | What it is | Timefold |
|---|---|---|
| `m.var(name, class, range_class)` | A basic variable: an index into a fact class. | `@PlanningVariable` |
| `m.nullable_var(name, class, range_class)` | The solver may leave it unassigned. | `allowsUnassigned = true` |
| `m.set_allowed(var, f)` | Narrows the values per entity: `f(sol, entity, value) -> bool`. | entity-scoped value range |
| `m.set_difficulty(class, f)` | Sort key for construction: bigger is placed first. | `difficultyComparator` |
| `m.set_strength(var, f)` | Sort key for values: weakest fit tries small first. | `strengthComparator` |
| `m.list_var(name, class, value_class)` | A list variable: each entity owns an ordered list of values (routes). | `@PlanningListVariable` |

`set_allowed` is the cheapest way to express a hard rule about which values an entity may take:
the solver never generates a move that breaks it. The timetable example uses it to send lab
lessons only to labs that seat the class.

### Shadow variables

Shadow variables are derived values that the solver keeps up to date as variables change:

| Declare | Recomputed |
|---|---|
| `m.shadow(name, class, sources, compute)` | when one of the entity's `sources` variables changes |
| `m.list_shadow(name, lv, compute)` | along a list, in order (cascading), for each value after the change |
| `m.owner_shadow(name, lv, compute)` | on the list's owner, after its list changed |
| `m.inverse_shadow(name, var, compute)` | on a value, from the entities that point at it |

`compute(sol, index)` returns the new value; read it with `s.shadow(id, index)`. In the
[routing example](https://github.com/antonarhipov/plasma/blob/main/examples/vrp.blood), `arrival` is a list shadow: a visit's arrival time
depends on the previous visit's (`s.prev(lv, v)`), so a change early in a route updates every
visit after it.

### The domain derive

Instead of calling `Model` functions, you can declare the model on your facts struct, much like
Timefold's annotations:

```blood
@derive(plasma.Domain)
pub struct School {
    @plasma.Domain(entity: "Lesson", vars: "timeslot:Timeslot room:Room") subject: Vec<i64>,
    @plasma.Domain(fact: "Timeslot") ts_day: Vec<i64>,
    ts_start: Vec<i64>,
    @plasma.Domain(fact: "Room") rooms: u64,
}

pub fn model(s: School) -> plasma.Model<School> { s.domain() }
```

A class's size is its field's length (a `Vec`) or value (a `u64`). Classes are numbered in field
order. `vars` lists `name:RangeClass` pairs, with a `?` after the name for a nullable variable.

## Constraints

### Score kinds

| `ScoreKind` | Make a weight with | Levels |
|---|---|---|
| `.Simple` | `Score.simple(n)` | one |
| `.HardSoft` | `Score.hard_soft(h, s)` | hard, soft |
| `.HardMediumSoft` | `Score.hard_medium_soft(h, m, s)` | hard, medium, soft |
| `.Bendable { hard, soft }` | `Score.bendable(hard, soft, levels)` | any split, up to 6 |
| `.HardSoftDecimal { scale }` | `Score.hard_soft_decimal(scale, h, s)` | fixed point |

Scores compare level by level, left to right. A score is feasible when every variable is assigned
and every hard level is zero or more.

### Building streams

A `Network` is built once, then evaluated incrementally. Every step returns a `Stream` handle to
build on:

| Step | Gives |
|---|---|
| `n.for_each(class)` | each assigned entity (or fact) of a class |
| `n.for_each_including_unassigned(class)` | each entity, assigned or not |
| `n.for_each_unique_pair(class, joiners)` | pairs `(a, b)` with `a < b` that the joiners accept |
| `n.filter(st, f)` | tuples where `f(sol, t)` is true |
| `n.join(left, right, joiners)` / `n.join_class(left, class, joiners)` | combined tuples |
| `n.if_exists(...)` / `n.if_not_exists(...)` (and `_class` forms) | tuples of `left` with (or without) a partner |
| `n.group_by(st, keys, collectors)` | one tuple per key: the keys, then the collector results |
| `n.map(st, fs)` | tuples of computed values |
| `n.distinct(st)` / `n.concat(a, b)` | set and union |

Tuples hold at most four elements, so a join's sides, or a group's keys plus collectors, add up
to four at most.

Joiners match tuples by key functions, `fn(Sol<S>, Tuple) -> i64`:
`Joiner.equal`, `less_than`, `less_or_equal`, `greater_than`, `greater_or_equal`,
`overlapping(start_a, end_a, start_b, end_b)` and `filtering(f)`, where `f` takes both tuples.
Equality joiners are indexed (a hash lookup), wherever they appear in the list.

Collectors for `group_by`: `.Count` (or `Collector.count()`), `.CountDistinct { f }`,
`.Sum { f }`, `.Min { f }`, `.Max { f }`, `.Average { f }`,
`.ConsecutiveRuns { seq, cost }` (runs of consecutive values, each costed by `cost(length)`),
`.LongestRun { seq }` and `.LoadBalance { item, load }` (zero when the load is even).

### Scoring

| Terminal | Effect per match |
|---|---|
| `n.penalize(st, name, weight)` | subtract `weight` |
| `n.reward(st, name, weight)` | add `weight` |
| `n.penalize_by(st, name, weight, f)` / `reward_by` | `weight` times `f(sol, t)` |
| `n.impact_by(st, name, weight, f)` | `f` decides the sign |

Constraint names identify constraints in explanations and tests, so keep them unique.
`n.set_weight(name, weight)` changes a weight after the network is built (Timefold's constraint
weight overrides).

Example: a free period between a class's first and last lesson of the day costs 3 soft points per
empty period. Group lessons by class-day, take the first period, the last and the count, then
penalize the gap:

```blood
fn group_day(s: plasma.Sol<Week>, t: plasma.Tuple) -> i64 { group(s, t) * DAYS + day(s, t) }
// The group's output tuple is (key, first, last, count).
fn gaps(s: plasma.Sol<Week>, t: plasma.Tuple) -> i64 { t.c() - t.b() + 1 - t.d() }
fn has_gaps(s: plasma.Sol<Week>, t: plasma.Tuple) -> bool { gaps(s, t) > 0 }

let gd = n.group_by(lessons, [group_day], [.Min { f: period }, .Max { f: period }, plasma.Collector.count()])
let _ = n.penalize_by(n.filter(gd, has_gaps), "Free period for a class", plasma.Score.hard_soft(0, 3), gaps)
```

### Easy scoring

For prototypes, or to cross-check a network, `plasma.EasyCalc.new(f)` scores a whole solution
with one function `f(sol) -> Score`. It recomputes everything after every move, so it is much
slower, but it's easy to get right. The examples keep an easy score next to every network and
test that both agree on random moves.

## Solving

### Configuration

```blood
let cfg = plasma.SolverConfig<School> {
    phases: [
        .Construction(plasma.Construction {}),
        .LocalSearch(plasma.LocalSearch { acceptor: .SimulatedAnnealing(plasma.Score.hard_soft(0, 1)) }),
    ],
    term: plasma.Termination.spent_seconds(30),
    seed: 0,
}
```

| Field | Default | Meaning |
|---|---|---|
| `phases` | `[]`: construction, then late acceptance | the phases, run in order |
| `term` | no limit | when the whole solve stops |
| `seed` | 0 | the random seed; the same seed and data give the same run when stopped by steps |
| `env` | `.Reproducible` | `.PhaseAssert`, `.StepAssert` or `.FullAssert` add score-corruption checks |
| `on_best` | none | `fn(sol, score)`, called with every new best solution |
| `on_fact_change` | none | applies your own fact changes during live solving |

### Termination

`plasma.Termination { ... }` combines limits; the first one reached stops (or every one, with
`all: true`). Each phase can have its own `term` too.

| Field | Stops after |
|---|---|
| `spent_ms` | wall-clock time (`Termination.spent_seconds(s)` is a shortcut) |
| `unimproved_ms` | time without a better best score |
| `steps` / `unimproved_steps` | a number of steps, or steps without improvement |
| `moves` / `score_calcs` | moves evaluated, score calculations |
| `best_score` | reaching a score, `.Some(score)` |
| `feasible` | the first feasible solution |
| `diminished_window_ms`, `diminished_min_ratio` | improvement slowing down (Timefold's `diminishedReturns`) |

A step limit makes a run reproducible: the same seed and data give exactly the same solution on
any machine. A time limit doesn't, because a faster machine gets further.

### Phases

**Construction** (`plasma.Construction { kind, pick_early, term }`) assigns every unassigned
variable once. `kind` is one of `.FirstFit`, `.FirstFitDecreasing`, `.WeakestFit`,
`.WeakestFitDecreasing` (the default), `.StrongestFit`, `.StrongestFitDecreasing`,
`.AllocateToValueFromQueue` or `.CheapestInsertion`. The "decreasing" kinds need
`set_difficulty`, the "weakest" and "strongest" ones `set_strength`; without them they fall back
to declaration order.

**Local search** (`plasma.LocalSearch { acceptor, accepted_count_limit, selectors, order, ... }`)
improves a complete solution move by move. Each step evaluates moves until `accepted_count_limit`
of them are accepted, then takes the best.

| Acceptor | Notes |
|---|---|
| `.LateAcceptance(400)` | the default; accepts a move that beats the score of 400 steps ago |
| `.DiversifiedLateAcceptance(5)` | a late acceptance variant |
| `.SimulatedAnnealing(start)` | `start` is the starting temperature per level, e.g. `Score.hard_soft(0, 1)` |
| `Acceptor.tabu(7)` | entity tabu; set `accepted_count_limit: 1000` |
| `.Tabu { entity, value, mv, undo_mv, aspiration }` | full tabu configuration |
| `.GreatDeluge(rain)`, `.StepCountingHillClimbing(size)`, `.HillClimbing` | |

| Selector | Moves |
|---|---|
| `Selector.change()`, `Selector.swap()` | the defaults for basic variables |
| `Selector.swap_var(v)` | swap one variable only |
| `Selector.pillar_change()`, `Selector.pillar_swap()` | groups of entities sharing a value |
| `Selector.list_change()`, `list_swap()`, `two_opt()` | the defaults for list variables |
| `Selector.sublist_change()`, `sublist_swap()`, `k_opt(k)` | more list moves |
| `Selector.ruin_recreate()`, `basic_ruin_recreate()` | unassign a few entities, then rebuild |

Selectors are records, so set their fields directly: `plasma.Selector { kind: .Change, var: 1 }`
changes only variable 1, and `weight` makes one selector come up more often. `order` is
`.Random` (the default), `.Original`, `.Shuffled` or `.Sorted`.

**Exhaustive search** (`plasma.Exhaustive { kind: .BranchAndBound }`) tries every assignment.
It only works for tiny problems.

### Choosing a search

Start with the defaults, measure, then change one thing at a time. The default late acceptance
works well when most moves change the score. It can stall when many moves tie: in the
[timetable example](https://github.com/antonarhipov/plasma/blob/main/examples/timetable.blood) it ended around -140soft, while simulated
annealing starting at one soft point got to about -20soft in the same 20 seconds. Tabu search
with `accepted_count_limit: 1000` evaluates many moves per step and suits small, tight problems.
`plasma.benchmark` runs several configurations on the same problems and reports them side by
side (see the [reference](api.md#benchmarking-configurations-srcbenchmarkblood)).

### The result

`plasma.solve` returns a `Solved`: `sol` (the best solution), `score`, `calc` (the network),
`model` and `stats` (`spent_ms`, `steps`, `moves`, `score_calcs`, `corruptions`, ...).

## Explaining a score

The network knows why a solution scores what it does:

| Call | Gives |
|---|---|
| `r.calc.summary(top)` | text: each constraint's total and its first `top` matches |
| `r.calc.constraint_id(name)` | a constraint's id |
| `r.calc.matches(cid)` | its matches: tuple, score impact and match weight |
| `r.calc.all_matches()` | every match of every constraint |
| `r.calc.indictments()` | the objects that cost the most, worst first |

```
Explanation of score (-1hard/0soft):
    Constraint matches:
        -1hard/0soft: constraint (Room conflict) has 1 matches:
            -1hard/0soft: justified with [0, 1]
```

## Testing constraints

`plasma.verify_constraint` scores a hand-made solution and reports on one constraint, like
Timefold's `ConstraintVerifier`:

```blood
test "two lessons in one room at once" {
    let m = timetable.model(timetable.school())
    let build: fn() -> plasma.Network<timetable.School> = timetable.constraints
    let s = scheduled() // lessons 0 and 1 in timeslot 0, room 0
    assert plasma.verify_constraint(m, build, "Room conflict", s).penalizes_by(1)
    assert plasma.verify_constraint(m, build, "Teacher room stability", s).penalizes_by(0)
}
```

The verdict has `penalizes_by(n)`, `rewards_with(n)` and `matches_times(n)`; `n` is the sum of
match weights. To test a whole solve, run it with a step limit and `env: .StepAssert` (or
`.FullAssert`, slower): the solver then checks its incremental score against a full recount, and
`r.stats.corruptions` counts any mismatch.

```blood
test "the solver finds a timetable without conflicts" {
    let f = timetable.school()
    let m = timetable.model(f)
    let s = plasma.Sol.new(m, move f)
    let cfg = plasma.SolverConfig<timetable.School> {
        term: plasma.Termination { steps: 2000 },
        env: .StepAssert,
    }
    let r = plasma.solve(move m, move s, timetable.constraints(), cfg)
    assert r.score.is_feasible()
    assert r.stats.corruptions == 0
}
```

Run tests with `blood test`.

## Long-running and parallel solving

These need tasks, so the program provides a task pool: `provide { std.tasks.PoolTasks } { ... }`
around the code that solves.

**Stopping a solve from another task:** `plasma.solve_stoppable(model, sol, calc, cfg, stop)`
takes a `std.tasks.CancelSource`; cancelling it ends the solve, which returns its best solution
so far.

**Changing the problem while it solves:** `plasma.solve_live(model, sol, calc, cfg, stop, changes)`
also takes a `plasma.ChangeQueue`. Another task pushes `plasma.ProblemChange` values:
`.Pin { class, e, pinned }`, `.Assign { var, e, value }`, `.Resize { class, count }` or
`.Fact { fc }` for your own changes, applied by `cfg.on_fact_change`. The solver applies them
between steps and carries on from the changed best solution.

```blood
// Fact change 1: lesson `a` gets teacher `b`. Set `on_fact_change: .Some(change_teacher)`.
fn change_teacher(mut s: plasma.Sol<School>, move fc: plasma.FactChange) {
    if fc.code == 1 { s.facts.lesson_teacher[fc.a.to_u64()] = fc.b }
}

// In another task, while the solve runs:
q.push(.Fact(plasma.FactChange { code: 1, a: 0, b: 2 }))
q.push(.Assign { var: V_TIMESLOT, e: 3, value: 5 })
```

**Many problems at once:** `plasma.SolverManager` runs jobs on the pool. A job is plain data
implementing `plasma.SolverJob`: `id`, `build` (makes the model, solution and calculator on the
worker) and `config`. `mgr.solve_all(jobs)` returns one `JobResult` per job, in order;
`terminate_early(id)`, `add_problem_change(id, change)` and `status(id)` work while it runs, and
`sol.load(result)` puts a result back into a solution. See `src/manager_tests.blood` for a
complete example.

## Blood things worth knowing

- **Functions, not closures.** Constraint accessors, `set_allowed` filters and shadow computations
  are stored functions, which can't capture variables. Put what they need in your facts struct.
- **Ownership.** `move x` hands a value over. `plasma.solve` takes the model, solution and
  network and gives them back in its result. Parameters borrow unless marked `mut` or `move`.
- **Indices everywhere.** Class ids and variable ids are `u32`; entity indices and values are
  `i64`, so that `UNASSIGNED` (-1) fits. Convert with `.to_u64()` to index a `Vec`.
- **Capabilities.** A function that prints needs `std.sys.Stdio` (`needs { std.sys.Stdio }`);
  `main` gets what it declares.
- **Pre-alpha.** Pin `toolchain: "0.0.25"`, the version Plasma v0.1.0 is built and tested with.
  Blood releases break compatibility, so a newer toolchain needs a Plasma release made for it.

## Coming from Timefold

| Timefold | Plasma |
|---|---|
| `@PlanningSolution` class | your facts type `S` plus `Sol<S>` (solver-owned variable values) |
| `@PlanningEntity`, problem facts | `@derive(plasma.Domain)` field attributes, or `Model.entity`, `Model.fact` (objects are indices `0..count`) |
| `@PlanningVariable` (`allowsUnassigned`) | `Model.var`, `Model.nullable_var`, `Model.set_allowed` (entity value ranges) |
| `@PlanningListVariable` | `Model.list_var`, `Model.allow_unassigned_values` |
| `@ShadowVariable` | `Model.shadow` (same entity), `Model.list_shadow` (cascading, list order), `Model.owner_shadow` |
| `@InverseRelationShadowVariable` | `Model.track_inverse`, `Model.inverse_shadow`, `Sol.inverse` |
| `@PlanningPin`, `@PlanningPinToIndex` | `Sol.pin`, `Sol.pin_prefix` |
| `ConstraintProvider` | a function returning `Network<S>` |
| `forEach`, `join`, `filter`, `ifExists`, `groupBy`, `map`, `concat`, `distinct` | `Network.for_each`, `.join`, `.filter`, `.if_exists`, `.group_by`, `.map`, `.concat`, `.distinct` |
| `Joiners.equal/lessThan/overlapping/filtering` | `Joiner.equal/less_than/overlapping/filtering` (equal joiners are hash-indexed) |
| `ConstraintCollectors.count/sum/min/max/average/consecutive/loadBalance` | `Collector.Count/Sum/Min/Max/Average/ConsecutiveRuns/LongestRun/LoadBalance` |
| `penalize/reward/impact(...).asConstraint(name)` | `Network.penalize(_by)/reward(_by)/impact_by(stream, name, weight)` |
| `EasyScoreCalculator`, `IncrementalScoreCalculator` | `EasyCalc`, or implement `ScoreCalc<S>` |
| `SolverConfig` (XML) | `SolverConfig<S>` in code: phases, termination, seed, environment mode |
| `SolverManager` | `SolverManager` + a `SolverJob` per problem id; `solve_stoppable` for one solve |
| `ProblemChange`, `addProblemChange` | `ProblemChange` + `ChangeQueue` with `solve_live`, or `SolverManager.add_problem_change` |
| `selectionOrder`, `probabilityWeightFactory` | `LocalSearch.order`, `Model.set_selection_weight` + `Selector.probabilistic` |
| `ConstraintVerifier` | `verify_constraint(...).penalizes_by(n)` |
| `ScoreExplanation`, indictments | `Network.summary`, `.matches`, `.indictments` |

With the same seed and a step limit, Plasma's random selectors draw the same numbers as Timefold
2.9's and end on the same solution; [parity.md](parity.md) lists what matches and what doesn't.
Enterprise features (nearby selection, multithreaded solving, partitioned search) are not
included.

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| The solve never ends | No termination is set: local search runs until stopped. Set `term`. |
| `blood check` refuses `plasma.SolverManager.solve_all` (needs `.Scheduler`) | Grant it: `caps: [.Scheduler]` in the `Dep`. |
| `refusing to export symbolic link from Git tree` when fetching | The tagged tree has a symlink. Plasma's releases don't; for your own libraries, keep symlinks out of Git. |
| `unsupported generics` on a `main` in a workspace member that others depend on | Set `entry` in that member's `package.blood`. |
| `r.stats.corruptions > 0` with `.StepAssert` | The network and a full recount disagree: a constraint reads something its stream doesn't track (for example a fact through a variable). Compare with an `EasyCalc` on random moves. |
| The score stops improving early | Try another acceptor (simulated annealing, tabu), add selectors, or give construction a difficulty order. Measure with a step limit and a fixed seed. |
| A run is not reproducible | Time limits depend on machine speed. Use `steps` and a fixed `seed`. |
