<p align="center"><img src="docs/logo/plasma.svg" width="160" alt="Plasma logo: a core with five parallel tilted rings inside a circle"></p>

# Plasma

A constraint solver for planning problems (shift scheduling, school timetabling, vehicle
routing) written in [Blood](https://blood-lang.org/). You describe what a good plan looks
like; Plasma searches for one. It reproduces the core of
[Timefold Solver](https://github.com/TimefoldAI/timefold-solver) Community Edition: planning
entities and variables, incremental Constraint Streams, construction heuristics, local search,
exhaustive search and score explanation.

Website: [antonarhipov.github.io/plasma](https://antonarhipov.github.io/plasma/).

Status: early, pre-1.0, on a pre-alpha language (Blood 0.0.25).

## Install

Blood has no package registry; libraries are Git tags. In your package:

```sh
blood pkg add github:antonarhipov/plasma@v0.1.0 --caps .Scheduler
blood pkg lock
```

Pin the toolchain Plasma is built with, `toolchain: "0.0.25"`, in your `package.blood`.
`.Scheduler` is the only host access Plasma asks for (`SolverManager` runs jobs on the task
pool); it never touches files, network, clock or environment. Or start from
[`templates/quickstart`](templates/quickstart), a complete package with tests.

## A taste

A school timetable: lessons get a timeslot and a room, and no room, teacher or grade is double
booked. From the [quickstart](templates/quickstart/timetable.blood):

```blood
pub fn model(s: School) -> plasma.Model<School> {
    let m = plasma.Model.new<School>()
    let _ = m.entity("Lesson", s.lesson_subject.len())
    let _ = m.fact("Timeslot", s.timeslots.len())
    let _ = m.fact("Room", s.rooms.len())
    let _ = m.var("timeslot", LESSON, TIMESLOT)
    let _ = m.var("room", LESSON, ROOM)
    m
}

fn timeslot(s: plasma.Sol<School>, t: plasma.Tuple) -> i64 { s.val(V_TIMESLOT, t.a()) }
fn room(s: plasma.Sol<School>, t: plasma.Tuple) -> i64 { s.val(V_ROOM, t.a()) }
fn teacher(s: plasma.Sol<School>, t: plasma.Tuple) -> i64 { s.facts.lesson_teacher[t.a().to_u64()] }

pub fn constraints() -> plasma.Network<School> {
    let n = plasma.Network.new<School>(.HardSoft)
    let same_slot = plasma.Joiner.equal(timeslot, timeslot)
    let rc = n.for_each_unique_pair(LESSON, [same_slot, plasma.Joiner.equal(room, room)])
    let _ = n.penalize(rc, "Room conflict", plasma.Score.hard_soft(1, 0))
    let tc = n.for_each_unique_pair(LESSON, [same_slot, plasma.Joiner.equal(teacher, teacher)])
    let _ = n.penalize(tc, "Teacher conflict", plasma.Score.hard_soft(1, 0))
    n
}

pub fn main() needs { std.sys.Stdio } {
    let f = school()
    let m = model(f)
    let s = plasma.Sol.new(m, move f)
    let cfg = plasma.SolverConfig<School> { term: plasma.Termination.spent_seconds(2) }
    let r = plasma.solve(move m, move s, constraints(), cfg)
    let _ = std.sys.Stdio.write_out("${r.score.to_text()}\n${r.calc.summary(3)}") ?? ()
}
```

## Documentation

- [Guide](docs/guide.md): install, a first solver, modelling, constraints, solving, explaining
  and testing scores, live and parallel solving, coming from Timefold, troubleshooting.
- [API reference](docs/api.md): every public function and type, generated from the source
  (`python3 -I docs/gen_api.py`).
- For AI agents: [`llms.txt`](llms.txt) is the index, and [`skills/plasma`](skills/plasma/SKILL.md)
  is a skill to load (or copy into your project's skills folder) before writing code that uses
  Plasma.
- Examples: [a realistic school week](examples/timetable.blood) (curriculum for twelve classes,
  specialist rooms, double lessons, part-time staff, pinned tutor periods;
  `blood run --release plasma.examples.timetable.main -- 30 7A`),
  [school timetabling](examples/school.blood) (the Timefold quickstart's constraints),
  [employee scheduling](examples/employees.blood), [vehicle routing](examples/vrp.blood).
- [Parity with Timefold](docs/parity.md): with the same seed and a step limit, Plasma ends on
  the same solution as Timefold 2.9.0.

## Performance

Speed, on the same search as Timefold (both make the same moves and reach the same score), from
the [latest report](bench/reports/2026-12-30-speed.md): even on school timetabling, 3.1x faster
on employee scheduling, 1.38x slower on vehicle routing. Memory, from the
[memory report](bench/reports/2026-12-30-memory.md): 2.4 to 9.6 MB per solve against Timefold's
256 to 319 MB at its smallest workable heap (about 560 MB at default settings). Reports live in
[bench/reports](bench/reports); `bench/compare.sh` and `bench/memory.sh` produce new ones, and
[docs/benchmarks.md](docs/benchmarks.md) has the method and older runs.

## Working on it

The repository is a Blood workspace: the root package is the library (`src/`), and
`examples/` and `bench/` are member packages with the programs. `bench/java` holds the Timefold
side of the benchmarks.

```
blood test                                    # all tests (differential checks against easy scores)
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
