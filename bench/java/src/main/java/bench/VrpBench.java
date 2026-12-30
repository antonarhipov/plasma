package bench;

import ai.timefold.solver.core.api.domain.common.PlanningId;
import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.domain.variable.InverseRelationShadowVariable;
import ai.timefold.solver.core.api.domain.variable.PlanningListVariable;
import ai.timefold.solver.core.api.domain.variable.PreviousElementShadowVariable;
import ai.timefold.solver.core.api.domain.variable.ShadowSources;
import ai.timefold.solver.core.api.domain.variable.ShadowVariable;
import ai.timefold.solver.core.api.score.HardSoftScore;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;
import ai.timefold.solver.core.api.solver.SolutionManager;
import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;

import java.util.ArrayList;
import java.util.List;

/** Same generator (SplitMix64) and constraints as bloodfold's examples/vrp.blood. */
public class VrpBench {

    static final int DEPOT_X = 50, DEPOT_Y = 50;

    static long dist(long ax, long ay, long bx, long by) {
        double dx = ax - bx, dy = ay - by;
        return Math.round(Math.sqrt(dx * dx + dy * dy));
    }

    @PlanningEntity
    public static class Visit {
        @PlanningId public int id;
        @Override public String toString() { return "V" + id; }
        public int x, y, demand, ready, due, service;
        @InverseRelationShadowVariable(sourceVariableName = "visits") public Vehicle vehicle;
        @PreviousElementShadowVariable(sourceVariableName = "visits") public Visit previous;
        @ShadowVariable(supplierName = "arrivalSupplier") public Long arrival;

        public Visit() {}
        Visit(int id) { this.id = id; }

        @ShadowSources({"previous.arrival", "previous", "vehicle"})
        public Long arrivalSupplier() {
            if (vehicle == null) return null;
            long depart = previous == null ? 0 : previous.arrival + previous.service;
            return Math.max(depart + legIn(), ready);
        }

        public long legIn() {
            return previous == null ? dist(DEPOT_X, DEPOT_Y, x, y) : dist(previous.x, previous.y, x, y);
        }
        public boolean late() { return arrival != null && arrival > due; }
        public long lateness() { return arrival - due; }
    }

    @PlanningEntity
    public static class Vehicle {
        @PlanningId public int id;
        public int capacity;
        @PlanningListVariable public List<Visit> visits = new ArrayList<>();
        public Vehicle() {}
        Vehicle(int id, int capacity) { this.id = id; this.capacity = capacity; }
        public long load() { long t = 0; for (Visit v : visits) t += v.demand; return t; }
        public long legHome() {
            if (visits.isEmpty()) return 0;
            Visit l = visits.get(visits.size() - 1);
            return dist(l.x, l.y, DEPOT_X, DEPOT_Y);
        }
    }

    @PlanningSolution
    public static class Plan {
        @PlanningEntityCollectionProperty public List<Vehicle> vehicles;
        @PlanningEntityCollectionProperty @ValueRangeProvider public List<Visit> visits;
        @PlanningScore public HardSoftScore score;
        public Plan() {}
    }

    public static class Constraints implements ConstraintProvider {
        @Override
        public Constraint[] defineConstraints(ConstraintFactory f) {
            return new Constraint[] {
                f.forEach(Vehicle.class).filter(v -> v.load() > v.capacity)
                    .penalize(HardSoftScore.ONE_HARD, v -> v.load() - v.capacity).asConstraint("Vehicle capacity"),
                f.forEach(Visit.class).filter(Visit::late)
                    .penalize(HardSoftScore.ONE_HARD, Visit::lateness).asConstraint("Service finished after due time"),
                f.forEach(Visit.class)
                    .penalize(HardSoftScore.ONE_SOFT, Visit::legIn).asConstraint("Distance into visit"),
                f.forEach(Vehicle.class)
                    .penalize(HardSoftScore.ONE_SOFT, Vehicle::legHome).asConstraint("Distance back to depot"),
            };
        }
    }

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

    static Plan generate(int vehicles, int visits, long seed) {
        state = seed;
        Plan p = new Plan();
        p.visits = new ArrayList<>();
        long total = 0;
        for (int i = 0; i < visits; i++) {
            Visit v = new Visit(i);
            v.x = below(101);
            v.y = below(101);
            v.demand = 1 + below(9);
            total += v.demand;
            v.ready = below(400);
            v.due = v.ready + 100 + below(200);
            v.service = 10;
            p.visits.add(v);
        }
        p.vehicles = new ArrayList<>();
        for (int i = 0; i < vehicles; i++) p.vehicles.add(new Vehicle(i, (int) (total / vehicles + 10)));
        return p;
    }

    static SolverConfig config() {
        return new SolverConfig().withSolutionClass(Plan.class).withEntityClasses(Vehicle.class, Visit.class)
                .withConstraintProviderClass(Constraints.class);
    }

    public static void main(String[] args) {
        long secs = args.length > 0 ? Long.parseLong(args[0]) : 10;
        long seed = args.length > 2 ? Long.parseLong(args[2]) : 1;
        int nv = args.length > 4 ? Integer.parseInt(args[4]) : 8;
        int nc = args.length > 5 ? Integer.parseInt(args[5]) : 120;
        Plan problem = generate(nv, nc, seed);
        System.out.println("demand checksum " + problem.visits.stream().mapToInt(v -> v.demand).sum()
                + ", due checksum " + problem.visits.stream().mapToInt(v -> v.due).sum());
        if (args.length > 1 && args[1].equals("score")) {
            // Score routes read from stdin ("R vehicle visit..." lines).
            var in = new java.util.Scanner(System.in);
            while (in.hasNextLine()) {
                String[] p = in.nextLine().trim().split(" ");
                if (p.length >= 2 && p[0].equals("R")) {
                    Vehicle veh = problem.vehicles.get(Integer.parseInt(p[1]));
                    for (int i = 2; i < p.length; i++) veh.visits.add(problem.visits.get(Integer.parseInt(p[i])));
                }
            }
            var sm = SolutionManager.create(SolverFactory.<Plan>create(config()));
            System.out.println("timefold score " + sm.update(problem));
            return;
        }
        SolverConfig cfg = config().withTerminationConfig(new TerminationConfig().withSecondsSpentLimit(secs));
        if (args.length > 3 && args[3].equals("ch")) {
            var ch = new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig()
                    .withConstructionHeuristicType(ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicType.FIRST_FIT);
            cfg.setPhaseConfigList(List.of(ch));
        }
        if (args.length > 3 && args[3].startsWith("kopt")) {
            var kopt = new ai.timefold.solver.core.config.heuristic.selector.move.generic.list.kopt.KOptListMoveSelectorConfig();
            kopt.setMinimumK(2);
            kopt.setMaximumK(Integer.parseInt(args[3].substring(4)));
            var union = new ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig().withMoveSelectors(
                    new ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListChangeMoveSelectorConfig(), kopt);
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig().withMoveSelectorConfig(union)
                    .withTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            var ch = new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig()
                    .withConstructionHeuristicType(ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicType.FIRST_FIT);
            cfg.setPhaseConfigList(List.of(ch, ls));
        }
        if (args.length > 3 && args[3].equals("sub")) {
            var union = new ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig().withMoveSelectors(
                    new ai.timefold.solver.core.config.heuristic.selector.move.generic.list.SubListChangeMoveSelectorConfig(),
                    new ai.timefold.solver.core.config.heuristic.selector.move.generic.list.SubListSwapMoveSelectorConfig());
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig().withMoveSelectorConfig(union)
                    .withTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            var ch = new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig()
                    .withConstructionHeuristicType(ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicType.FIRST_FIT);
            cfg.setPhaseConfigList(List.of(ch, ls));
        }
        if (args.length > 3 && args[3].equals("ls")) {
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig()
                    .withTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            cfg.setPhaseConfigList(List.of(new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig(), ls));
        }
        if (args.length > 3 && args[3].equals("rr")) {
            // First fit, then default late acceptance over list ruin and recreate only.
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig()
                    .withMoveSelectorConfig(new ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListRuinRecreateMoveSelectorConfig())
                    .withTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            var ch = new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig()
                    .withConstructionHeuristicType(ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicType.FIRST_FIT);
            cfg.setPhaseConfigList(List.of(ch, ls));
        }
        if (args.length > 3 && args[3].equals("lsr")) {
            // First fit, then default late acceptance over random list change and list swap.
            var union = new ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig().withMoveSelectors(
                    new ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListChangeMoveSelectorConfig(),
                    new ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListSwapMoveSelectorConfig());
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig().withMoveSelectorConfig(union)
                    .withTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            var ch = new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig()
                    .withConstructionHeuristicType(ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicType.FIRST_FIT);
            cfg.setPhaseConfigList(List.of(ch, ls));
        }
        if (args.length > 3 && args[3].equals("tabu")) {
            // Value tabu 7, 1000 accepted moves per step, list change and list swap in ORIGINAL order.
            var change = new ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListChangeMoveSelectorConfig();
            change.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
            var swap = new ai.timefold.solver.core.config.heuristic.selector.move.generic.list.ListSwapMoveSelectorConfig();
            swap.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
            var union = new ai.timefold.solver.core.config.heuristic.selector.move.composite.UnionMoveSelectorConfig().withMoveSelectors(change, swap);
            union.setSelectionOrder(ai.timefold.solver.core.config.heuristic.selector.common.SelectionOrder.ORIGINAL);
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig();
            ls.setMoveSelectorConfig(union);
            ls.setAcceptorConfig(new ai.timefold.solver.core.config.localsearch.decider.acceptor.LocalSearchAcceptorConfig().withValueTabuSize(7));
            var forager = new ai.timefold.solver.core.config.localsearch.decider.forager.LocalSearchForagerConfig();
            forager.setAcceptedCountLimit(1000);
            ls.setForagerConfig(forager);
            if (args.length > 6) ls.setTerminationConfig(new TerminationConfig().withStepCountLimit(Integer.parseInt(args[6])));
            var ch = new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig()
                    .withConstructionHeuristicType(ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicType.FIRST_FIT);
            cfg.setPhaseConfigList(List.of(ch, ls));
        }
        // -Dreps=N: solve N fresh copies in one JVM (later runs show warm, JIT-compiled speed).
        int reps = Integer.getInteger("reps", 1);
        for (int rep = 1; rep < reps; rep++) {
            long w0 = System.nanoTime();
            Plan warm = SolverFactory.<Plan>create(cfg).buildSolver().solve(generate(nv, nc, seed));
            System.out.println("run " + rep + ": " + warm.score + " in " + (System.nanoTime() - w0) / 1_000_000 + " ms");
        }
        var solver = SolverFactory.<Plan>create(cfg).buildSolver();
        long t0 = System.nanoTime();
        Plan best = solver.solve(problem);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println("score " + best.score);
        System.out.println("spent " + ms + " ms");
        if (args.length > 1 && args[1].equals("dump")) {
            for (Vehicle v : best.vehicles) {
                StringBuilder b = new StringBuilder("R " + v.id);
                for (Visit x : v.visits) b.append(' ').append(x.id);
                System.out.println(b);
            }
        }
    }
}
