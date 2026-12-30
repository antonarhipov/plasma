# Parity with Timefold Solver Community Edition

Reference: Timefold Solver 2.9.0 (Community Edition). Enterprise Edition features are out of scope.

## Covered

- **Domain**: entity and fact classes; basic planning variables, nullable (`allowsUnassigned`);
  entity-scoped value ranges (`Model.set_allowed`); list variables with unassigned values;
  pinned entities and pinned list prefixes; shadow variables: same-entity declarative,
  cascading list shadows in list order, list owner shadows, inverse relation shadows for basic
  variables (`Sol.inverse`, value entities are notified).
- **Scores**: Simple, HardSoft, HardMediumSoft, Bendable (up to 6 levels), HardSoftDecimal
  (fixed point); feasibility. The score also carries an init count for unassigned variables,
  used internally. Timefold 2.x dropped it from its public scores, and bloodfold's text form
  shows it only while a solution is incomplete.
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
  Hill Climbing; forager accepted count limit and pick early; random tie breaking. Selection
  order: random, original, shuffled, sorted (by difficulty); probabilistic entity selection by
  weight. Under non-random orders change, swap, list change, list swap, sublist change, sublist
  swap, 2-opt and k-opt moves are enumerated. So are pillar moves without sub-pillars
  (`Selector.sub_pillars: false`, Timefold's `subPillarType` NONE), the only pillar case Timefold
  enumerates. With sub-pillars, pillar moves stay random, as in Timefold.
- **Moves**: change, swap, pillar change, pillar swap, ruin and recreate (basic variables);
  list change, list swap, sublist change, sublist swap (both with reversal), 2-opt, k-opt
  (random: Timefold's k from 2 to the maximum, across lists, with cycle patching; under
  non-random orders bloodfold also enumerates single-list k-opt, which Timefold doesn't
  offer), ruin and recreate (list); weighted union of selectors.
- **Exhaustive search**: brute force, branch and bound, pruning by bound only under an
  only-down initializing score trend (Timefold's `initializingScoreTrend`).
- **Termination**: time spent, unimproved time, step count, unimproved step count, move count,
  score calculation count, best score limit, feasible, diminished returns; OR / AND.
- **Environment modes**: reproducible (seeded), phase assert, step assert, full assert (incremental
  vs full recalculation after each move, and undo checks).
- **SolverManager**: jobs by problem id solved in parallel on the task pool, per-job status,
  `terminate_early(id)`, `terminate_all` and `add_problem_change(id, change)` from another task.
- **Problem changes while solving** (`solve_live`, `ChangeQueue`): pin, assign, resize and
  user-defined fact changes, applied between steps to the best solution; the phases restart.
- **Solving**: early termination from another task (`solve_stoppable` with a
  `std.tasks.CancelSource`), best solution callback, warm starts from partial solutions, real-time planning
  (`Model.resize_class` + `Sol.resize` + pinning), parallel independent solves with
  `std.tasks.par_map`, a benchmarker with a text report.
- **Explanation and testing**: per-constraint totals, matches with justifications (tuples),
  indictments per object, readable summary; constraint verification
  (`penalizes_by`, `rewards_with`, `matches_times`). In Timefold 2.x score analysis is an
  Enterprise feature; here it is part of the core.

## Cross-checked against Timefold 2.9.0

Three problems with identical generated data on both sides (`docs/benchmarks.md`): school
timetabling (basic variables, joins), vehicle routing (list variable, cascading shadow) and
employee scheduling (nullable variable, group-by, consecutive runs, exists, load balance).
Each solver scores the other's solutions identically, and Timefold scores ten random
assignments that violate every constraint exactly as bloodfold does.

**Same random numbers.** Bloodfold draws from a port of `java.util.SplittableRandom`
(`src/jrandom.blood`, checked against JDK 25 output) split the way Timefold splits its seed:
a move stream, a factory stream and an acceptor stream, re-split at the start and end of every
step. Random selectors draw from the move stream in Timefold's order, and the forager's tie
break and simulated annealing draw from the acceptor stream. Matching the draw order took
these Timefold rules:

- each leaf iterator of a random union prefetches its next raw candidate when the step's
  iterator is made and again as soon as it is taken; the filter that skips moves that can't
  be done sits above the union, so a skipped candidate still costs its draws;
- a change selector with no variable is a union of one change selector per variable
  (variables by name), and a swap selector with no class is a union of one per class;
  `Selector.swap_var(v)` (Timefold's `variableNameIncludes` on a swap selector) draws the
  same entities as a plain swap on the variable's class and swaps only that variable;
- nothing is drawn to pick the only eligible class, variable, list or selector;
- null sits at index 0 of a nullable value range;
- entities and list values are drawn over the whole class and drawn again while pinned;
- a ruin draws its count, then up to that many attempts per slot, then the recreate seed,
  and recreating follows Timefold's default queued placer (most difficult first, then entity
  order; values weakest first); list ruins only count duplicates as failed attempts and
  recreate in value order;
- a list change draws its value, then one number over entity starts, slots after values and
  unassigned, then the entity or value it names;
- k-opt draws k from Timefold's distribution (each k eight times as likely as the next). At
  k = 2 it draws an origin value and a second value and is Timefold's 2-opt: on one list a
  reversal with Timefold's rotation, across two lists a tail swap. At k >= 3 it is Timefold's
  k-opt iterator (`src/kopt.blood`): removed edges picked endpoint by endpoint with the same
  attempt counts, the descriptor's tour order (Java's TimSort, step for step), the one-cycle
  check, cycle patching when k leaves room, and the move as Timefold's sequence of sublist
  flips over the touched lists joined end to end, re-split and rotated. As in Timefold 2.9
  (the version the benches run), patching starts from a random cycle and a k-opt that leaves
  every list as it was is a no-change move;
- a sublist is a value draw (its list) and one draw over the list's sublists in Timefold's
  triangle numbering; sublist moves then draw the destination like list change, and the
  reversal with one `nextBoolean`; Timefold's doability (back to the same index is never
  doable, reversing a single element is);
- a random pillar is a uniform draw over the pillar list, then (with sub-pillars) a size and
  a partial Fisher-Yates over the base pillar, as Timefold's random sub-pillar iterator;
- SHUFFLED is Timefold's step-cached move list: the doable moves in original order (the
  doable filter sits under the shuffle), then one `Collections.shuffle` before the walk;
- probabilistic entity selection is one `nextDouble() * total` and a floor entry over the
  weight offsets in entity order, so a zero-weight entity is never picked;
- the default list union is Timefold's: list change, list swap, k-opt with k = 2;
- a tie between finalists is one draw over all of them, in evaluation order.

With seed 0 on both sides (Timefold's default), the final solutions are identical, entity
for entity:

| Search | Problem | Steps | Seeds |
|---|---|---|---|
| Default local search: late acceptance, random change and swap | employees | 5000 | 1-5 |
| Default local search, two variables per entity | school, 400 lessons | 20000 | 1 |
| Late acceptance, random list change and list swap | routing, 3 x 20 | 2000 | 1-5 |
| Default local search: list change, list swap, 2-opt | routing, 3 x 20 and 8 x 120 | 3000 | 1-5 |
| Late acceptance, random sublist change and sublist swap | routing, 3 x 20 | 2000 | 1-5 |
| Late acceptance, random change, swap, pillar change, pillar swap (sub-pillars) | employees | 3000 | 1-5 |
| Late acceptance, probabilistic change (shift weight id % 3) and swap | employees | 3000 | 1-5 |
| Tabu search, SHUFFLED change and swap | employees | 100 / 200 | 1 / 2-4 |
| Late acceptance, list change and k-opt (k from 2 to 3, and 2 to 5) | routing, 3 x 20 and 8 x 120 | 2000-3000 | 1-5 |
| Ruin and recreate only (late acceptance) | employees | 2000 | 1-5 |
| List ruin and recreate only (late acceptance) | routing, 3 x 40 | 500 | 1-3 |
| Default search, ruin and recreate and tabu from a warm start with 16 pinned shifts | employees | 300-1000 | 1 |
| Hill climbing, late acceptance, diversified late acceptance, simulated annealing, great deluge, step counting (ORIGINAL, whole neighbourhood) | employees | 500 | 1-3 |
| Entity tabu (ORIGINAL, 1000 accepted) | employees | 500 | 1-3 |
| Value tabu, list change and swap (ORIGINAL, 1000 accepted) | routing | 400 | 1-6 |

Ties used to be the limit of these comparisons: the traces agreed until two moves scored the
same and each solver picked one at random. Now both pick the same one.

The fixes that came before the random port, found with deterministic configurations:

- Tabu tenure matches Timefold's rule: a tabu set at step i holds through step i + size. It used
  to expire one step early.
- List-move tabu values are read before the move runs. Afterwards the source position holds a
  different value, so routing tabu used to protect the wrong visits and the search cycled.
- ORIGINAL list change runs in Timefold's order: each value, then each entity's first unpinned
  index, then right after each value, then unassigned. ORIGINAL list swap visits ordered pairs
  in both directions, and so does ORIGINAL swap (Timefold builds two entity selectors).
- The default construction heuristic is Timefold's default: entities most difficult first,
  values weakest first.
- ORIGINAL change on a nullable variable tries unassigned first, as Timefold's null-allowing
  value range.

With pillar moves added (change, swap, whole-pillar change and pillar swap, ORIGINAL, no
accepted limit, so every step evaluates the whole neighbourhood of about 10,000 moves), step 0
accepts exactly as many moves as Timefold on employee seeds 1-3, and the traces agree until
the first tie. Pillar moves win most of the early steps on both sides.

Construction heuristics are deterministic, so they are compared assignment by assignment
(bench `ch` mode, `ch:<TYPE>` on employees). The solutions are identical for:

| Heuristic | School | Routing (list) | Employees (seeds 1-4) |
|---|---|---|---|
| FIRST_FIT | same | same (seeds 1-5) | same |
| FIRST_FIT_DECREASING | | | same |
| WEAKEST_FIT, WEAKEST_FIT_DECREASING | | | same |
| STRONGEST_FIT, STRONGEST_FIT_DECREASING | | | same |
| ALLOCATE_TO_VALUE_FROM_QUEUE | | | same |
| CHEAPEST_INSERTION | | | same |

Matching them took four fixes, each one a tie-break or ordering rule Timefold follows: the
cartesian product runs over an entity's variables in name order; list insertion tries each
entity's start, then right after each assigned value, in value order; every construction step
becomes the best solution, even when it scores worse than the partial one; and the pooled
placers (value queue, cheapest insertion) take entities most difficult first and values weakest
first.

Exhaustive search (bench `ex:BRUTE_FORCE`, `ex:BRANCH_AND_BOUND`, 4 employees, 1 day, seeds
1-3) reaches the same optimal score on both sides. The solutions themselves can differ, because a
small roster has several optima. Like Timefold, branch and bound prunes on the partial score
only when the model declares that scores only drop as variables get assigned
(`Exhaustive.trend: .OnlyDown`, Timefold's `initializingScoreTrend`). Before this check
bloodfold always pruned, which is unsound for employee scheduling: assigning a shift lifts the
unassigned penalty.

Score types (bench `bloodfold.bench.scores.main`, Java `bench.ScoreBench`): 200 pseudo-random
pairs each of simple, hard/soft, hard/medium/soft, bendable (2 hard, 3 soft) and hard/soft
decimal (scale 2) scores. Text, add, subtract, multiply, negate, comparison and feasibility
give the same output on all 1000 lines. One fix came out of it: an all-zero decimal score
prints `0hard/0soft`, because Timefold returns its scale-0 ZERO constant.

Ruin and recreate follows Timefold's selector. The ruined entities (or list values) are always
drawn at random, under every selection order, because Timefold builds their selector with
random order regardless of config. The count is uniform in min(5, n) to min(20, n) for basic
variables and min(5, n) to min(40, n) for list variables. With the shared random stream the
ruined entities and the recreated roster are the same as Timefold's at every step (table
above).

Real-time planning is a warm start in both solvers: after a problem change the solver restarts
from the best solution, with pinned entities fixed and only unassigned ones constructed. Bench
`partial` reads a starting roster from stdin. It used random rosters 1-3 (a quarter of shifts
unassigned), pinning every fifth shift, some of them unassigned. First fit, the default and
cheapest insertion construct the same solution as Timefold on all three. Tabu search from the
warm start (whole neighbourhood, pinned shifts excluded) accepts the same number of moves at
every step until the first tie.

Acceptors (bench `acc:<TYPE>` with Timefold's defaults: whole neighbourhood, ORIGINAL change
and swap): hill climbing, late acceptance (400), diversified late acceptance (5, a preview
feature in Timefold), simulated annealing (starting temperature 20 soft), great deluge (5e-8)
and step counting hill climbing (400). Before the random port, a tie-break constraint (bench
arg `tb`) kept ties out of the comparison; now the tied moves stay in and the solutions are
still identical. Porting Timefold 2.x semantics took these changes:

- Late acceptance resets its buffer to the new best when a new best changes a non-dominated
  level (every level but the softest; bendable: the hard levels), as Timefold's score buffer.
- Diversified late acceptance updates its late scores on every evaluated move.
- Great deluge accepts at or above the water level or strictly above the last step, and the
  water is the starting best plus |best| times the summed ratio, with no cap at zero.
- Every acceptor starts from the best score, as Timefold's `phaseStarted`.
- Simulated annealing cools to a floor of 1e-100 and draws once per worse move.

Termination: a step count limit (all of the traces above) and an unimproved step count
limit (1, 3 and 10, with hill climbing and late acceptance) stop local search after the same
number of steps as Timefold.

Score explanation: Timefold 2.x CE refuses `SolutionManager.analyze()` ("A commercial feature
'Score analysis' was requested"), so constraint analysis and indictments are now Enterprise
features there, and bloodfold's `matches`, `indictments` and `summary` go beyond CE 2.x. What
CE can still show is each constraint's total: the Java bench scores with a provider that keeps
one constraint at a time (bench `explain` reads an assignment from stdin). On five random
employee assignments, every constraint's total equals bloodfold's.

## Remaining differences

**1. Wall-clock limits.** Every random selector now draws Timefold's numbers in Timefold's
order, so step-limited runs repeat Timefold's search exactly. Anything limited by wall-clock
time can't repeat run to run on either side.

**2. Enterprise-only in Timefold 2.x.** Score analysis and indictments refuse to run in CE
2.9.0. Bloodfold offers them anyway. Only per-constraint totals can be compared, and those
match.

**3. API shape forced by Blood, same behaviour.**
- *SolverManager jobs.* They are plain data that build their problem inside the worker, and
  results come back as data. Blood can't move a `Model` or a function pointer across tasks.
  What a job does matches Timefold: solve in parallel, stop one or all jobs, report status,
  and add problem changes while solving (`src/manager_tests.blood`).
- *Problem changes.* They are data (`FactChange`) handled by a function in the config, not
  capturing closures, because Blood's stored functions can't capture. What happens is the
  same: changes apply between steps to the best solution, and the phases restart from a warm
  start with pinning. That warm start is cross-checked above, solution for solution.


## Different by design

- Objects are indices, not Java objects; facts live in a user type `S`, variable values in
  `Sol<S>`. There is no `@PlanningId` lookup: indices are the identity.
- Configuration is code (`SolverConfig<S>`), not XML/YAML.
- The domain is declared on the facts type's fields with `@derive(bloodfold.Domain)` and
  `@bloodfold.Domain(entity: .., fact: .., vars: ..)` attributes (the annotation equivalent,
  checked at compile time), or with builder calls (`Model.entity`, `Model.var`, ...) for
  anything the attributes don't cover: value ranges, shadows, list variables.
- Constraint functions are top-level functions over `(Sol<S>, Tuple)`; Blood can't store
  capturing closures.
- Tuple elements and collector results are `i64`. Load balance reports `n * sum((x - mean)^2)`
  (an integer), not the square root.
- Timefold's Bavet updates tuples in place when a join key doesn't change; bloodfold retracts and
  re-inserts the changed entity's tuples. It is still faster on the school timetabling benchmark.

## Adapted to Blood

- `SolverManager` jobs are plain data that build their problem inside the worker (a
  `SolverJob` trait): Blood won't move a `Model` or a function pointer across tasks. Results
  come back as plain data; `Sol.load(result)` puts one into a solution of the same problem.
- Fact changes are data (`FactChange`) applied by a function in the config, not closures as in
  Timefold: Blood's stored functions can't capture.

## Out of scope

- Enterprise Edition features (nearby selection, multithreaded incremental solving, partitioned
  search, multistage moves, score analysis diffs).
- Spring Boot, Quarkus, JSON/JPA integrations and XML/YAML solver configuration.
