package bench;

import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.common.PlanningId;
import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.solution.ProblemFactCollectionProperty;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.domain.variable.PlanningVariable;
import ai.timefold.solver.core.api.score.HardSoftScore;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;
import ai.timefold.solver.core.api.score.stream.Joiners;
import ai.timefold.solver.core.api.solver.SolverFactory;
import ai.timefold.solver.core.config.solver.SolverConfig;
import ai.timefold.solver.core.config.solver.termination.TerminationConfig;

import java.util.ArrayList;
import java.util.List;

/** Same generator (SplitMix64) and constraints as bloodfold's examples/school.blood. */
public class SchoolBench {

    public record Timeslot(@PlanningId int id, int day, int start, int end) {}
    public record Room(@PlanningId int id) {}

    @PlanningEntity
    public static class Lesson {
        @PlanningId public int id;
        int subject, teacher, group;
        @PlanningVariable public Timeslot timeslot;
        @PlanningVariable public Room room;
        public Lesson() {}
        Lesson(int id, int subject, int teacher, int group) { this.id = id; this.subject = subject; this.teacher = teacher; this.group = group; }
        public int getTeacher() { return teacher; }
        public int getGroup() { return group; }
        public int getSubject() { return subject; }
        public Timeslot getTimeslot() { return timeslot; }
        public Room getRoom() { return room; }
        public void setTimeslot(Timeslot t) { timeslot = t; }
        public void setRoom(Room r) { room = r; }
    }

    @PlanningSolution
    public static class Timetable {
        @ProblemFactCollectionProperty @ValueRangeProvider public List<Timeslot> timeslots;
        @ProblemFactCollectionProperty @ValueRangeProvider public List<Room> rooms;
        @PlanningEntityCollectionProperty public List<Lesson> lessons;
        @PlanningScore public HardSoftScore score;
        public Timetable() {}
    }

    public static class Constraints implements ConstraintProvider {
        @Override
        public Constraint[] defineConstraints(ConstraintFactory f) {
            return new Constraint[] {
                f.forEachUniquePair(Lesson.class, Joiners.equal(Lesson::getTimeslot), Joiners.equal(Lesson::getRoom))
                    .penalize(HardSoftScore.ONE_HARD).asConstraint("Room conflict"),
                f.forEachUniquePair(Lesson.class, Joiners.equal(Lesson::getTimeslot), Joiners.equal(Lesson::getTeacher))
                    .penalize(HardSoftScore.ONE_HARD).asConstraint("Teacher conflict"),
                f.forEachUniquePair(Lesson.class, Joiners.equal(Lesson::getTimeslot), Joiners.equal(Lesson::getGroup))
                    .penalize(HardSoftScore.ONE_HARD).asConstraint("Student group conflict"),
                f.forEachUniquePair(Lesson.class, Joiners.equal(Lesson::getTeacher))
                    .filter((a, b) -> a.room != b.room)
                    .penalize(HardSoftScore.ONE_SOFT).asConstraint("Teacher room stability"),
                f.forEach(Lesson.class)
                    .join(Lesson.class, Joiners.equal(Lesson::getTeacher), Joiners.equal(l -> l.timeslot.day()))
                    .filter(SchoolBench::backToBack)
                    .reward(HardSoftScore.ONE_SOFT).asConstraint("Teacher time efficiency"),
                f.forEach(Lesson.class)
                    .join(Lesson.class, Joiners.equal(Lesson::getSubject), Joiners.equal(Lesson::getGroup),
                          Joiners.equal(l -> l.timeslot.day()))
                    .filter(SchoolBench::backToBack)
                    .penalize(HardSoftScore.ONE_SOFT).asConstraint("Student group subject variety"),
            };
        }
    }

    static boolean backToBack(Lesson a, Lesson b) {
        int gap = b.timeslot.start() - a.timeslot.end();
        return gap >= 0 && gap <= 30;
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

    static Timetable generate(int days, int slots, int rooms, int lessons, int teachers, int groups, long seed) {
        state = seed;
        Timetable t = new Timetable();
        t.timeslots = new ArrayList<>();
        int id = 0;
        for (int d = 0; d < days; d++)
            for (int k = 0; k < slots; k++) {
                int start = 8 * 60 + 30 + k * 60;
                t.timeslots.add(new Timeslot(id++, d, start, start + 50));
            }
        t.rooms = new ArrayList<>();
        for (int r = 0; r < rooms; r++) t.rooms.add(new Room(r));
        t.lessons = new ArrayList<>();
        for (int i = 0; i < lessons; i++) {
            int group = i % groups;
            int teacher = below(teachers);
            int subject = below(8);
            t.lessons.add(new Lesson(i, subject, teacher, group));
        }
        return t;
    }

    public static void main(String[] args) {
        long secs = args.length > 0 ? Long.parseLong(args[0]) : 10;
        Timetable problem = generate(5, 10, 10, 400, 40, 20, 1);
        if (args.length > 1 && args[1].equals("score")) {
            // Score an assignment read from stdin ("L lesson timeslot room" lines).
            var in = new java.util.Scanner(System.in);
            while (in.hasNextLine()) {
                String[] p = in.nextLine().trim().split(" ");
                if (p.length == 4 && p[0].equals("L")) {
                    Lesson l = problem.lessons.get(Integer.parseInt(p[1]));
                    l.timeslot = problem.timeslots.get(Integer.parseInt(p[2]));
                    l.room = problem.rooms.get(Integer.parseInt(p[3]));
                }
            }
            SolverConfig c = new SolverConfig().withSolutionClass(Timetable.class).withEntityClasses(Lesson.class)
                    .withConstraintProviderClass(Constraints.class);
            var sm = ai.timefold.solver.core.api.solver.SolutionManager.create(SolverFactory.<Timetable>create(c));
            System.out.println("timefold score " + sm.update(problem));
            return;
        }
        int teacherSum = problem.lessons.stream().mapToInt(l -> l.teacher).sum();
        System.out.println("teacher checksum " + teacherSum);
        SolverConfig cfg = new SolverConfig()
                .withSolutionClass(Timetable.class)
                .withEntityClasses(Lesson.class)
                .withConstraintProviderClass(Constraints.class)
                .withTerminationConfig(new TerminationConfig().withSecondsSpentLimit(secs));
        if (args.length > 3 && args[3].equals("ch")) {
            var ch = new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig()
                    .withConstructionHeuristicType(ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicType.FIRST_FIT);
            cfg.setPhaseConfigList(List.of(ch));
        }
        if (args.length > 3 && args[3].equals("ls")) {
            var ls = new ai.timefold.solver.core.config.localsearch.LocalSearchPhaseConfig()
                    .withTerminationConfig(new TerminationConfig().withStepCountLimit(args.length > 4 ? Integer.parseInt(args[4]) : 1000));
            cfg.setPhaseConfigList(List.of(new ai.timefold.solver.core.config.constructionheuristic.ConstructionHeuristicPhaseConfig(), ls));
        }
        // -Dreps=N: solve N fresh copies in one JVM (later runs show warm, JIT-compiled speed).
        int reps = Integer.getInteger("reps", 1);
        for (int rep = 1; rep < reps; rep++) {
            long w0 = System.nanoTime();
            Timetable warm = SolverFactory.<Timetable>create(cfg).buildSolver().solve(generate(5, 10, 10, 400, 40, 20, 1));
            System.out.println("run " + rep + ": " + warm.score + " in " + (System.nanoTime() - w0) / 1_000_000 + " ms");
        }
        var solver = SolverFactory.<Timetable>create(cfg).buildSolver();
        long t0 = System.nanoTime();
        Timetable best = solver.solve(problem);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println("score " + best.score);
        System.out.println("spent " + ms + " ms");
        if (args.length > 1 && args[1].equals("dump")) {
            for (Lesson l : best.lessons) System.out.println("L " + l.id + " " + l.timeslot.id() + " " + l.room.id());
        }
    }
}
