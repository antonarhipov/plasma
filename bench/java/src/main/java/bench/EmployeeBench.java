package bench;

import ai.timefold.solver.core.api.domain.common.PlanningId;
import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.solution.ProblemFactCollectionProperty;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.domain.variable.PlanningVariable;
import ai.timefold.solver.core.api.score.HardMediumSoftScore;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintCollectors;
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;
import ai.timefold.solver.core.api.score.stream.Joiners;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;

import java.util.ArrayList;
import java.util.List;

/** Same generator (SplitMix64) and constraints as bloodfold's examples/employees.blood. */
public class EmployeeBench {

    public record Employee(@PlanningId int id, int skills) {}
    public record Unavailable(int employee, int day) {}
    public record Preference(int employee, int day, int kind) {}

    /** Difficulty: the required skill (higher is more difficult). */
    public static class ShiftDifficulty implements java.util.Comparator<Shift> {
        public int compare(Shift a, Shift b) { return Integer.compare(a.skill, b.skill); }
    }
    /** Strength: the number of skills (more is stronger). */
    public static class EmployeeStrength implements java.util.Comparator<Employee> {
        public int compare(Employee a, Employee b) { return Integer.compare(Integer.bitCount(a.skills()), Integer.bitCount(b.skills())); }
    }

    public static class ShiftWeight implements ai.timefold.solver.core.impl.heuristic.selector.common.decorator.SelectionProbabilityWeightFactory<Roster, Shift> {
        public double createProbabilityWeight(ai.timefold.solver.core.impl.score.director.ScoreDirector<Roster> sd, Shift s) { return s.id % 3; }
    }

    @PlanningEntity(comparatorClass = ShiftDifficulty.class)
    public static class Shift {
        @PlanningId public int id;
        @ai.timefold.solver.core.api.domain.entity.PlanningPin public boolean pinned;
        public int day, start, end, skill;
        @PlanningVariable(allowsUnassigned = true, comparatorClass = EmployeeStrength.class) public Employee employee;
        public Shift() {}
        Shift(int id, int day, int start, int end, int skill) { this.id = id; this.day = day; this.start = start; this.end = end; this.skill = skill; }
        public Employee getEmployee() { return employee; }
        public void setEmployee(Employee e) { employee = e; }
        int emp() { return employee.id(); }
        @Override public String toString() { return "S" + id; }
    }

    @PlanningSolution
    public static class Roster {
        @ProblemFactCollectionProperty @ValueRangeProvider public List<Employee> employees;
        @ProblemFactCollectionProperty public List<Unavailable> unavailable;
        @ProblemFactCollectionProperty public List<Preference> preferences;
        @PlanningEntityCollectionProperty public List<Shift> shifts;
        @PlanningScore public HardMediumSoftScore score;
        public Roster() {}
    }

    record EmpDay(int emp, int day) {}

    static final String[] NAMES = {
        "Missing required skill", "Overlapping shifts", "At least 10 hours between shifts",
        "One shift per day", "Unavailable employee", "Unassigned shift", "Desired day",
        "Undesired day", "Long consecutive runs", "More than three working days", "Balance shifts",
    };

    /** The constraints, keeping only the one named {@code name}. */
    public static class Only implements ConstraintProvider {
        static String name;
        @Override
        public Constraint[] defineConstraints(ConstraintFactory f) {
            return java.util.Arrays.stream(new Constraints().defineConstraints(f))
                    .filter(c -> c.getConstraintRef().id().equals(name)).toArray(Constraint[]::new);
        }
    }

    public static class Constraints implements ConstraintProvider {
        @Override
        public Constraint[] defineConstraints(ConstraintFactory f) {
            var hard = HardMediumSoftScore.ONE_HARD;
            var soft = HardMediumSoftScore.ONE_SOFT;
            return new Constraint[] {
                f.forEach(Shift.class).filter(s -> (s.employee.skills() & (1 << s.skill)) == 0)
                    .penalize(hard).asConstraint("Missing required skill"),
                f.forEachUniquePair(Shift.class, Joiners.equal(Shift::emp),
                        Joiners.overlapping(s -> s.start, s -> s.end))
                    .penalize(hard, (a, b) -> Math.min(a.end, b.end) - Math.max(a.start, b.start))
                    .asConstraint("Overlapping shifts"),
                f.forEach(Shift.class).join(Shift.class, Joiners.equal(Shift::emp),
                        Joiners.filtering((a, b) -> b.start - a.end >= 0 && b.start - a.end < 600))
                    .penalize(hard, (a, b) -> 600 - (b.start - a.end))
                    .asConstraint("At least 10 hours between shifts"),
                f.forEach(Shift.class).groupBy(Shift::emp, s -> s.day, ConstraintCollectors.count())
                    .filter((e, d, c) -> c > 1)
                    .penalize(hard, (e, d, c) -> c - 1).asConstraint("One shift per day"),
                f.forEach(Shift.class).ifExists(Unavailable.class,
                        Joiners.equal(Shift::emp, Unavailable::employee), Joiners.equal(s -> s.day, Unavailable::day))
                    .penalize(hard).asConstraint("Unavailable employee"),
                f.forEachIncludingUnassigned(Shift.class).filter(s -> s.employee == null)
                    .penalize(HardMediumSoftScore.ONE_MEDIUM).asConstraint("Unassigned shift"),
                f.forEach(Shift.class).join(Preference.class,
                        Joiners.equal(Shift::emp, Preference::employee), Joiners.equal(s -> s.day, Preference::day))
                    .filter((s, p) -> p.kind() > 0)
                    .reward(soft).asConstraint("Desired day"),
                f.forEach(Shift.class).join(Preference.class,
                        Joiners.equal(Shift::emp, Preference::employee), Joiners.equal(s -> s.day, Preference::day))
                    .filter((s, p) -> p.kind() < 0)
                    .penalize(soft).asConstraint("Undesired day"),
                // Runs over distinct working days per employee.
                f.forEach(Shift.class).map(s -> new EmpDay(s.emp(), s.day)).distinct()
                    .groupBy(EmpDay::emp, ConstraintCollectors.toConsecutiveSequences(EmpDay::day))
                    .flattenLast(c -> c.getConsecutiveSequences())
                    .filter((e, seq) -> seq.getCount() > 3)
                    .penalize(soft, (e, seq) -> seq.getCount() - 3).asConstraint("Long consecutive runs"),
                f.forEach(Shift.class).map(s -> new EmpDay(s.emp(), s.day)).distinct()
                    .groupBy(EmpDay::emp, ConstraintCollectors.count())
                    .filter((e, c) -> c > 3)
                    .penalize(soft, (e, c) -> c - 3).asConstraint("More than three working days"),
                // n * sum(x^2) - (sum x)^2 over per-employee shift counts (bloodfold's load balance).
                f.forEach(Shift.class).groupBy(Shift::emp, ConstraintCollectors.count())
                    .groupBy(ConstraintCollectors.sum((Integer e, Long c) -> c * c),
                             ConstraintCollectors.sum((Integer e, Long c) -> c),
                             ConstraintCollectors.countBi())
                    .penalize(soft, (sq, sum, n) -> n * sq - sum * sum).asConstraint("Balance shifts"),
                f.forEach(Shift.class).filter(s -> TIE_BREAK)
                    .penalize(soft, s -> (int) (((long) (s.id * 100 + s.employee.id()) * 2654435761L) % 4294967296L % 1000003)).asConstraint("Tie break"),
            };
        }
    }

    /** Adds the tie-break constraint (bench arg 7 {@code tb}), as bench/employee_bench.blood. */
    static boolean TIE_BREAK = false;

    // SplitMix64, as std.rand in Blood.
    static long state;
    static long next() {
        state += 0x9E3779B97F4A7C15L;
        long z = state;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
    static int below(long n) {
        long skip = Long.remainderUnsigned(-n, n);
        long x = next();
        while (Long.compareUnsigned(x, skip) < 0) x = next();
        return (int) Long.remainderUnsigned(x, n);
    }

    static Roster generate(int employees, int days, long seed) {
        state = seed;
        Roster r = new Roster();
        r.employees = new ArrayList<>();
        for (int e = 0; e < employees; e++) {
            int a = below(4), b = below(4);
            r.employees.add(new Employee(e, Math.max(1, (1 << a) | (1 << b))));
        }
        r.shifts = new ArrayList<>();
        for (int d = 0; d < days; d++) {
            int base = d * 1440;
            for (int k = 0; k < 6; k++) {
                int slot = k / 2;
                r.shifts.add(new Shift(r.shifts.size(), d, base + 6 * 60 + slot * 8 * 60, base + 14 * 60 + slot * 8 * 60, below(4)));
            }
        }
        r.unavailable = new ArrayList<>();
        r.preferences = new ArrayList<>();
        for (int e = 0; e < employees; e++) {
            if (below(3) == 0) r.unavailable.add(new Unavailable(e, below(days)));
            int day = below(days);
            r.preferences.add(new Preference(e, day, below(2) == 0 ? 1 : -1));
        }
        return r;
    }

    static SolverConfig config() {
        return new SolverConfig().withSolutionClass(Roster.class).withEntityClasses(Shift.class)
                .withConstraintProviderClass(Constraints.class);
    }

    public static void main(String[] args) {
        long secs = args.length > 0 ? Long.parseLong(args[0]) : 10;
        long seed = args.length > 2 ? Long.parseLong(args[2]) : 1;
        int ne = args.length > 4 ? Integer.parseInt(args[4]) : 30;
        int nd = args.length > 5 ? Integer.parseInt(args[5]) : 14;
        TIE_BREAK = args.length > 7 && args[7].equals("tb");
        Roster problem = generate(ne, nd, seed);
        System.out.println("skills checksum " + problem.employees.stream().mapToInt(Employee::skills).sum()
                + ", shift skill checksum " + problem.shifts.stream().mapToInt(s -> s.skill).sum());
        if (args.length > 1 && (args[1].equals("score") || args[1].equals("explain"))) {
            // Score an assignment read from stdin ("S shift employee" lines, -1 unassigned).
            var in = new java.util.Scanner(System.in);
            while (in.hasNextLine()) {
                String[] p = in.nextLine().trim().split(" ");
                if (p.length == 3 && p[0].equals("S")) {
                    int e = Integer.parseInt(p[2]);
                    problem.shifts.get(Integer.parseInt(p[1])).employee = e < 0 ? null : problem.employees.get(e);
                }
            }
            var sm = SolutionManager.create(SolverFactory.<Roster>create(config()));
            if (args[1].equals("explain")) {
                // Score analysis is an Enterprise feature in Timefold 2.x, so each constraint's
                // total comes from scoring with a provider that keeps only that constraint.
                System.out.println("score " + sm.update(problem));
                for (String name : NAMES) {
                    Only.name = name;
                    var one = SolutionManager.create(SolverFactory.<Roster>create(new SolverConfig()
                            .withSolutionClass(Roster.class).withEntityClasses(Shift.class)
                            .withConstraintProviderClass(Only.class)));
                    var total = one.update(problem);
                    if (!total.equals(HardMediumSoftScore.ZERO)) System.out.println("T " + name + "|" + total);
                }
                return;
            }
            System.out.println("timefold score " + sm.update(problem));
            return;
        }
        if (args.length > 1 && args[1].equals("partial")) {
            // A starting roster from stdin: "S shift employee" (-1 unassigned), "P shift" pins it.
            var in = new java.util.Scanner(System.in);
            while (in.hasNextLine()) {
                String[] p = in.nextLine().trim().split(" ");
                if (p.length == 3 && p[0].equals("S")) {
                    int e = Integer.parseInt(p[2]);
                    problem.shifts.get(Integer.parseInt(p[1])).employee = e < 0 ? null : problem.employees.get(e);
                } else if (p.length == 2 && p[0].equals("P")) {
                    problem.shifts.get(Integer.parseInt(p[1])).pinned = true;
                }
            }
        }
        SolverConfig cfg = config().withTerminationConfig(new TerminationConfig().withSecondsSpentLimit(secs));
        if (args.length > 3 && (args[3].equals("tabu") || args[3].equals("tabu-pillar") || args[3].equals("tabu-shuffled"))) {
            // Timefold's documented tabu search: entity tabu 7, 1000 accepted moves per step,
            // change and swap moves in ORIGINAL order.
            var change = new ai.timefold.solver.core.config.heuristic.selector.move.generic.ChangeMoveSelectorConfig();
            change.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
            var swap = new ai.timefold.solver.core.config.heuristic.selector.move.generic.SwapMoveSelectorConfig();
            swap.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
            var union = new ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig().withMoveSelectors(change, swap);
            if (args[3].equals("tabu-pillar")) {
                // Whole pillars only (subPillarType NONE), the one case Timefold enumerates in order.
                var pc = new ai.timefold.solver.core.config.heuristic.selector.move.generic.PillarChangeMoveSelectorConfig();
                pc.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
                pc.setSubPillarType(ai.timefold.solver.core.config.heuristic.selector.move.generic.SubPillarType.NONE);
                var ps = new ai.timefold.solver.core.config.heuristic.selector.move.generic.PillarSwapMoveSelectorConfig();
                ps.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
                ps.setSubPillarType(ai.timefold.solver.core.config.heuristic.selector.move.generic.SubPillarType.NONE);
                union = new ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig().withMoveSelectors(change, swap, pc, ps);
            }
            union.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
            if (args[3].equals("tabu-shuffled")) {
                // One move list per step, shuffled as a whole.
                union.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.SHUFFLED);
                union.setCacheType(ai.timefold.solver.core.config.heuristic.selector.common.SelectionCacheType.STEP);
            }
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig();
            ls.setMoveSelectorConfig(union);
            ls.setAcceptorConfig(new ai.timefold.solver.core.config.localsearch.decider.acceptor.LocalSearchAcceptorConfig().withEntityTabuSize(7));
            var forager = new ai.timefold.solver.core.config.localsearch.decider.forager.LocalSearchForagerConfig();
            forager.setAcceptedCountLimit(args[3].equals("tabu-pillar") ? Integer.MAX_VALUE : 1000);
            ls.setForagerConfig(forager);
            if (args.length > 6) ls.setTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            cfg.setPhaseConfigList(List.of(new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig(), ls));
        }
        if (args.length > 3 && args[3].startsWith("ch")) {
            String type = args[3].equals("ch") ? "FIRST_FIT" : args[3].substring(3);
            var ch = new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig();
            if (!type.equals("DEFAULT")) ch.setConstructionHeuristicType(ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicType.valueOf(type));
            cfg.setPhaseConfigList(List.of(ch));
        }
        if (args.length > 3 && args[3].startsWith("acc:")) {
            // One acceptor with its defaults; first accepted move wins; change and swap, ORIGINAL.
            var type = ai.timefold.solver.core.config.localsearch.decider.acceptor.AcceptorType.valueOf(args[3].substring(4));
            var change = new ai.timefold.solver.core.config.heuristic.selector.move.generic.ChangeMoveSelectorConfig();
            change.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
            var swap = new ai.timefold.solver.core.config.heuristic.selector.move.generic.SwapMoveSelectorConfig();
            swap.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
            var union = new ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig().withMoveSelectors(change, swap);
            union.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig().withMoveSelectorConfig(union)
                    .withAcceptorConfig(new ai.timefold.solver.core.config.localsearch.decider.acceptor.LocalSearchAcceptorConfig()
                            .withAcceptorTypeList(List.of(type))
                            .withSimulatedAnnealingStartingTemperature(type.name().equals("SIMULATED_ANNEALING") ? "0hard/0medium/20soft" : null))
                    .withForagerConfig(new ai.timefold.solver.core.config.localsearch.decider.forager.LocalSearchForagerConfig()
                            .withAcceptedCountLimit(Integer.MAX_VALUE));
            if (args.length > 8) ls.setTerminationConfig(new TerminationConfig().withUnimprovedStepCountLimit(Integer.parseInt(args[8])));
            else if (args.length > 6) ls.setTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            cfg.setPhaseConfigList(List.of(new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig(), ls));
            cfg.setEnablePreviewFeatureSet(java.util.Set.of(ai.timefold.solver.core.config.solver.PreviewFeature.DIVERSIFIED_LATE_ACCEPTANCE));
        }
        if (args.length > 3 && args[3].equals("wp")) {
            var es = new ai.timefold.solver.core.config.heuristic.selector.entity.EntitySelectorConfig(Shift.class);
            es.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.PROBABILISTIC);
            es.setCacheType(ai.timefold.solver.core.config.heuristic.selector.common.SelectionCacheType.PHASE);
            es.setProbabilityWeightFactoryClass(ShiftWeight.class);
            var change = new ai.timefold.solver.core.config.heuristic.selector.move.generic.ChangeMoveSelectorConfig();
            change.setEntitySelectorConfig(es);
            var union = new ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig().withMoveSelectors(
                    change, new ai.timefold.solver.core.config.heuristic.selector.move.generic.SwapMoveSelectorConfig());
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig().withMoveSelectorConfig(union)
                    .withTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            cfg.setPhaseConfigList(List.of(new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig(), ls));
        }
        if (args.length > 3 && args[3].equals("rp")) {
            var union = new ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig().withMoveSelectors(
                    new ai.timefold.solver.core.config.heuristic.selector.move.generic.ChangeMoveSelectorConfig(),
                    new ai.timefold.solver.core.config.heuristic.selector.move.generic.SwapMoveSelectorConfig(),
                    new ai.timefold.solver.core.config.heuristic.selector.move.generic.PillarChangeMoveSelectorConfig(),
                    new ai.timefold.solver.core.config.heuristic.selector.move.generic.PillarSwapMoveSelectorConfig());
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig().withMoveSelectorConfig(union)
                    .withTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            cfg.setPhaseConfigList(List.of(new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig(), ls));
        }
        if (args.length > 3 && args[3].equals("ls")) {
            // Default local search, step limited.
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig()
                    .withTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            cfg.setPhaseConfigList(List.of(new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig(), ls));
        }
        if (args.length > 3 && args[3].equals("rr")) {
            // Ruin and recreate only (default 5 to 20 entities), default late acceptance.
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig()
                    .withMoveSelectorConfig(new ai.timefold.solver.core.config.heuristic.selector.move.generic.RuinRecreateMoveSelectorConfig());
            if (args.length > 6) ls.setTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            cfg.setPhaseConfigList(List.of(new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig(), ls));
        }
        if (args.length > 3 && args[3].startsWith("ex:")) {
            var ex = new ai.timefold.solver.core.config.exhaustivesearch.ExhaustiveSearchPhaseConfig()
                    .withExhaustiveSearchType(ai.timefold.solver.core.config.exhaustivesearch.ExhaustiveSearchType.valueOf(args[3].substring(3)));
            cfg.setPhaseConfigList(List.of(ex));
        }
        // -Dreps=N: solve N fresh copies in one JVM (later runs show warm, JIT-compiled speed).
        int reps = Integer.getInteger("reps", 1);
        for (int rep = 1; rep < reps; rep++) {
            long w0 = System.nanoTime();
            Roster warm = SolverFactory.<Roster>create(cfg).buildSolver().solve(generate(ne, nd, seed));
            System.out.println("run " + rep + ": " + warm.score + " in " + (System.nanoTime() - w0) / 1_000_000 + " ms");
        }
        var solver = SolverFactory.<Roster>create(cfg).buildSolver();
        long t0 = System.nanoTime();
        Roster best = solver.solve(problem);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println("score " + best.score);
        System.out.println("spent " + ms + " ms");
        if (args.length > 1 && (args[1].equals("dump") || args[1].equals("partial"))) {
            for (Shift s : best.shifts) System.out.println("S " + s.id + " " + (s.employee == null ? -1 : s.employee.id()));
        }
    }
}
