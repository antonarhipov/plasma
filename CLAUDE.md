# Plasma

A constraint solver written in [Blood](https://blood-lang.org/) that reproduces the core of
[Timefold Solver](https://github.com/TimefoldAI/timefold-solver) (Community Edition). It targets planning
problems such as employee shift scheduling and school timetabling.

## Scope

- **Reference:** Timefold CE (Apache-2.0) for behavior and architecture. OptaPlanner and the published papers
  (Late Acceptance, Tabu Search, Simulated Annealing, Rete) are the sources for the algorithms.
  [SolverForge](https://github.com/SolverForge/solverforge) (Rust) is a secondary reference for a native,
  no-GC design.
- **In scope:** domain model (solution, entities, planning variables, pinning), score types, easy and incremental
  scoring, Constraint Streams, construction heuristics, local search, change, swap and pillar moves,
  termination, score explanation, and a test DSL in the style of ConstraintVerifier.
- **Out of scope:** Enterprise Edition features (nearby selection, multithreaded solving, partitioned search,
  and so on); don't read or reproduce EE code. Also out: Spring/Quarkus/JPA integrations and XML config.
  List variables and routing are low priority.
- **Naming:** don't use "Timefold" or "OptaPlanner" in package or type names. Credit both in the README.

## Blood caveats

- Blood is pre-alpha (v0.0.x), and releases break compatibility. Pin the toolchain version and use
  `blood rewrite --to X.Y.Z` when upgrading.
- There is no GC and no Rc/RefCell. Model the solution as index-based vectors, not as an object graph.
- Stored closures (`fn(T) -> R`) can't capture. Pass state as explicit data.
- Blood's effects are capabilities (`needs`, `provide`), not resumable handlers. Provide `Clock` and the
  random source as services, so solver runs are deterministic in tests.
- The repository is a workspace (`workspace.blood`): the root package is the library, and `examples/` and
  `bench/` are members. Members depend on `plasma` with `caps: [.Scheduler]`. A member that others depend on
  needs `entry` in its `package.blood`, or its `main`s fail with a misleading "unsupported generics" error.
- Keep the library consumable over Git: no symbolic links in the tree, `caps` limited to `.Scheduler`. After
  changing public items, run `python3 -I docs/gen_api.py` to regenerate `docs/api.md`, and keep
  `templates/quickstart` (the guide's code) compiling against the current commit.
- `docs/` is also the website (GitHub Pages, `main:/docs`, https://antonarhipov.github.io/plasma/): `index.html`
  is the hand-written landing page, and Jekyll renders the Markdown files with `_layouts/default.html`. Links
  from `docs/*.md` to files outside `docs/` must be absolute GitHub URLs. `docs/llms.txt` is a copy of the
  root `llms.txt`: change both. The landing page states performance in absolute terms, with no comparisons.
- Check language features against the Blood docs or the compiler before relying on them. Don't assume they
  work the way Rust or Java does.

## Way of working: spec-driven skills

The skills live in `.agents/skills/` (`.claude/skills` links there; the link isn't committed, because
`blood pkg` refuses to fetch a Git tree with a symbolic link: after cloning, run
`mkdir -p .claude && ln -s ../.agents/skills .claude/skills`), and the skill names are `spec`, `rules`,
`execute`, `converge` and `playwright`. Run the matching skill for each stage.

1. **spec** (`01-spec`): turns `spec/<feature>/proposal.md` into use cases in `spec/<feature>/spec.md`.
   Behavior only, with no implementation details.
2. **rules** (`02-rules`, optional): records material technical constraints in `spec/<feature>/rules.md`.
3. **execute** (`03-execute`): implements one use case at a time and records evidence in `status.md` and
   `checkpoints/UC-n.md`.
4. **converge** (`04-converge`): verifies a use case independently and writes `convergence/UC-n.md`.
5. **playwright** (`05-playwright`): only for use cases with a UI, such as demo apps. The solver library has
   no UI, so its technical checks (tests, score-correctness asserts, benchmarks) are the approval gate.

Use one feature directory per feature under `spec/`, and never mix artifacts across features.

## Task tracking: beans

Track all work with [beans](https://github.com/hmans/beans) (config in `.beans.yml`, issues in `.beans/`,
prefix `plasma-`). Run `beans prime` for the full agent guide.

- Before starting work, look for an existing bean (`beans list --json --ready`). If there is none, create one
  with `-t <type>` and set it to `in-progress`.
- Keep the bean's checklist current while you work. Mark it `completed` only when no items are left, and add a
  `## Summary of Changes` section.
- Beans track the work and specs define the behavior. A bean links to its feature directory or UC id. It
  doesn't restate the spec.
- Use beans, not TodoWrite or ad-hoc todo lists. Commit bean files together with the code they relate to.
