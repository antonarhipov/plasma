package bench;

import java.math.BigDecimal;

import ai.timefold.solver.core.api.score.BendableScore;
import ai.timefold.solver.core.api.score.HardMediumSoftScore;
import ai.timefold.solver.core.api.score.HardSoftBigDecimalScore;
import ai.timefold.solver.core.api.score.HardSoftScore;
import ai.timefold.solver.core.api.score.Score;
import ai.timefold.solver.core.api.score.SimpleScore;

/** Score arithmetic on the pairs bench/score_bench.blood prints (same MINSTD generator). */
public class ScoreBench {
    static long x = 1;

    static long next() {
        x = (x * 48271) % 2147483647;
        return x % 21 - 10;
    }

    static <S extends Score<S>> void line(S a, S b) {
        int c = Integer.signum(a.compareTo(b));
        System.out.println(a + " " + b + " " + a.add(b) + " " + a.subtract(b) + " " + a.multiply(-3) + " "
                + a.negate() + " " + c + " " + a.isFeasible());
    }

    public static void main(String[] args) {
        int[] levels = {1, 2, 3, 5, 2};
        for (int k = 0; k < 5; k++) {
            for (int n = 0; n < 200; n++) {
                long[] a = new long[levels[k]];
                long[] b = new long[levels[k]];
                for (int i = 0; i < levels[k]; i++) {
                    a[i] = next();
                    b[i] = next();
                }
                switch (k) {
                    case 0 -> line(SimpleScore.of(a[0]), SimpleScore.of(b[0]));
                    case 1 -> line(HardSoftScore.of(a[0], a[1]), HardSoftScore.of(b[0], b[1]));
                    case 2 -> line(HardMediumSoftScore.of(a[0], a[1], a[2]), HardMediumSoftScore.of(b[0], b[1], b[2]));
                    case 3 -> line(BendableScore.of(new long[] {a[0], a[1]}, new long[] {a[2], a[3], a[4]}),
                            BendableScore.of(new long[] {b[0], b[1]}, new long[] {b[2], b[3], b[4]}));
                    default -> line(HardSoftBigDecimalScore.of(BigDecimal.valueOf(a[0], 2), BigDecimal.valueOf(a[1], 2)),
                            HardSoftBigDecimalScore.of(BigDecimal.valueOf(b[0], 2), BigDecimal.valueOf(b[1], 2)));
                }
            }
        }
    }
}
