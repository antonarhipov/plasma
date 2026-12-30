# Plasma

A constraint solver for planning problems (shift scheduling, school timetabling, vehicle
routing) written in [Blood](https://blood-lang.org/). It reproduces the core of
[Timefold Solver](https://github.com/TimefoldAI/timefold-solver) Community Edition: planning
entities and variables, incremental Constraint Streams, construction heuristics, local search,
exhaustive search and score explanation.

Status: early, pre-1.0, on a pre-alpha language (Blood 0.0.25). See [docs/parity.md](docs/parity.md)
for what matches Timefold and what doesn't, and [docs/benchmarks.md](docs/benchmarks.md) for
head-to-head runs against Timefold 2.9.0.

Speed, on the same search as Timefold (both make the same moves and reach the same score), from
the [latest report](bench/reports/2026-12-30-speed.md): even on school timetabling, 3.1x faster
on employee scheduling, 1.38x slower on vehicle routing. Memory, from the
[memory report](bench/reports/2026-12-30-memory.md): 2.4 to 9.6 MB per solve against Timefold's
256 to 319 MB at its smallest workable heap (about 560 MB at default settings). Reports live in
[bench/reports](bench/reports); `bench/compare.sh` and `bench/memory.sh` produce new ones.

## A taste

```blood
pub struct School { teacher: Vec<i64>, rooms: u64, /* ... */ }

const LESSON: u32 = 0
const TIMESLOT: u32 = 1
const ROOM: u32 = 2
const V_TS: u32 = 0
const V_ROOM: u32 = 1

fn model(s: School) -> plasma.Model<School> {
    let m = plasma.Model.new<School>()
    let _ = m.entity("Lesson", s.teacher.len())
    let _ = m.fact("Timeslot", 50)
    let _ = m.fact("Room", s.rooms)
    let _ = m.var("timeslot", LESSON, TIMESLOT)
    let _ = m.var("room", LESSON, ROOM)
    m
}

fn ts(s: plasma.Sol<School>, t: plasma.Tuple) -> i64 { s.val(V_TS, t.a()) }
fn room(s: plasma.Sol<School>, t: plasma.Tuple) -> i64 { s.val(V_ROOM, t.a()) }

fn constraints() -> plasma.Network<School> {
    let n = plasma.Network.new<School>(.HardSoft)
    let rc = n.for_each_unique_pair(LESSON, [plasma.Joiner.equal(ts, ts), plasma.Joiner.equal(room, room)])
    let _ = n.penalize(rc, "Room conflict", plasma.Score.hard_soft(1, 0))
    n
}

test "solve" {
    let f = School { /* ... */ }
    let m = model(f)
    let s = plasma.Sol.new(m, move f)
    let cfg = plasma.SolverConfig<School> { term: plasma.Termination.spent_seconds(10) }
    let r = plasma.solve(move m, move s, constraints(), cfg)
    assert r.score.is_feasible()
}
```

Full examples: [school timetabling](examples/school.blood) (the Timefold quickstart's
constraints on generated data), [a realistic school week](examples/timetable.blood) (a
curriculum for twelve classes, specialist rooms, double lessons, part-time staff, pinned
tutor periods; `blood run --release plasma.examples.timetable.main -- 30 7A`),
[employee scheduling](examples/employees.blood), [vehicle routing](examples/vrp.blood).

## How it maps to Timefold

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

Constraint lambdas are plain top-level functions: Blood closures that capture can't be stored,
so parameters such as weights or thresholds come from the facts.

## Working on it

```
blood test                                   # all tests (differential checks against easy scores)
blood run --release plasma.bench.main -- 10   # school timetabling benchmark
```

The project uses spec-driven skills and [beans](https://github.com/hmans/beans) for tracking;
see [CLAUDE.md](CLAUDE.md).

## Acknowledgements and prior art

The name: plasma is the part of blood that carries everything else, and this library is the
part of a planning app that carries the constraints. It started out as "bloodfold"; the
current name drops the echo of Timefold's, while the credit below stays.

Plasma follows the design of [Timefold Solver](https://github.com/TimefoldAI/timefold-solver)
and its predecessor [OptaPlanner](https://www.optaplanner.org/) (both Apache-2.0); it is not
affiliated with or endorsed by Timefold. Timefold Community Edition 2.8.0 and 2.9.0 was the
reference for behaviour, and the parts that must draw the same random numbers as Timefold (move
selection, sublist, pillar and k-opt moves) are ports of its Apache-2.0 code; [NOTICE](NOTICE)
lists the files. The Enterprise Edition was not consulted. The algorithms come from the literature:

- Late Acceptance: E. K. Burke, Y. Bykov, "The late acceptance hill-climbing heuristic", EJOR 2017.
- Diversified Late Acceptance: M. Namazi, C. Sanderson, M. A. H. Newton, A. Sattar, "Diversified Late Acceptance Search", AI 2018.
- Tabu Search: F. Glover, "Tabu Search—Part I", ORSA Journal on Computing, 1989.
- Simulated Annealing: S. Kirkpatrick, C. D. Gelatt, M. P. Vecchi, Science, 1983.
- Great Deluge: G. Dueck, "New optimization heuristics: the great deluge algorithm and the record-to-record travel", J. Comp. Phys., 1993.
- Step Counting Hill Climbing: Y. Bykov, S. Petrovic, "A step counting hill climbing algorithm applied to university examination timetabling", J. Scheduling, 2016.
- Ruin and recreate: G. Schrimpf, J. Schneider, H. Stamm-Wilbrandt, G. Dueck, "Record breaking optimization results using the ruin and recreate principle", J. Comp. Phys., 2000.
- Incremental matching network: C. Forgy, "Rete: A fast algorithm for the many pattern/many object pattern match problem", AI 1982.

## License

Apache License 2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE). The agent skills in
`.agents/skills` come from [antonarhipov/agentskills](https://github.com/antonarhipov/agentskills);
`05-playwright` carries its own Apache-2.0 licence and NOTICE (it derives from Microsoft's
playwright-cli).
