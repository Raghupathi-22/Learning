/**
 * Escape analysis and scalar replacement, side by side.
 *  - noEscape(): Vec temporaries never leave the loop; after inlining C2 can scalar-replace them (no allocation).
 *  - escapes():  each Vec is stored in a static array, so it must be heap-allocated.
 *
 * Compare:
 *   java EscapeAnalysisDemo                         (default: EA on)
 *   java -XX:-DoEscapeAnalysis EscapeAnalysisDemo   (EA off: noEscape gets slower)
 *   java -Xlog:gc EscapeAnalysisDemo                (fewer GC events for noEscape)
 *
 * Timings are indicative only. Use JMH for real measurements.
 */
public class EscapeAnalysisDemo {

    static final class Vec {
        final double x;
        final double y;

        Vec(double x, double y) {
            this.x = x;
            this.y = y;
        }

        Vec add(Vec o) {
            return new Vec(x + o.x, y + o.y);
        }

        double len2() {
            return x * x + y * y;
        }
    }

    static double noEscape(int n) {
        double acc = 0;
        for (int i = 0; i < n; i++) {
            Vec v = new Vec(i, i + 1).add(new Vec(1, 1));
            acc += v.len2();
        }
        return acc;
    }

    static final Vec[] SINK = new Vec[1024];

    static double escapes(int n) {
        double acc = 0;
        for (int i = 0; i < n; i++) {
            Vec v = new Vec(i, i + 1).add(new Vec(1, 1));
            SINK[i & 1023] = v; // escapes to a static field
            acc += v.len2();
        }
        return acc;
    }

    public static void main(String[] args) {
        int n = 50_000_000;
        for (int round = 0; round < 3; round++) {
            long t0 = System.nanoTime();
            double a = noEscape(n);
            long t1 = System.nanoTime();
            double b = escapes(n);
            long t2 = System.nanoTime();
            System.out.printf("round %d: noEscape=%d ms, escapes=%d ms (checksums %.3e / %.3e)%n",
                    round, (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, a, b);
        }
    }
}
