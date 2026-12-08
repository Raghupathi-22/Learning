import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;

/**
 * JEP 318 (Java 11, experimental): Epsilon, a no-op garbage collector that allocates
 * memory but never reclaims it. The JVM exits with OutOfMemoryError when the heap is exhausted.
 * Use for performance testing, short-lived jobs, and measuring allocation rates.
 *
 * Run with Epsilon:
 *   java -XX:+UnlockExperimentalVMOptions -XX:+UseEpsilonGC -Xmx256m -Xlog:gc EpsilonGcExample
 * Without these flags the program runs under the default collector and reports it.
 *
 * Compile: javac --release 11 EpsilonGcExample.java
 */
public class EpsilonGcExample {

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    static void simpleExample() {
        System.out.println("--- simpleExample ---");
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            System.out.println("collector: " + gc.getName());
        }
    }

    static void intermediateExample() {
        System.out.println("--- intermediateExample ---");
        Runtime rt = Runtime.getRuntime();
        System.out.println("max heap MB=" + rt.maxMemory() / (1024 * 1024)
                + " used MB=" + (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024));
    }

    static void productionExample() {
        System.out.println("--- productionExample ---");
        // Bounded allocation (about 16 MB) so the demo also succeeds under Epsilon with -Xmx256m.
        Object[] sink = new Object[16_000];
        for (int i = 0; i < sink.length; i++) {
            sink[i] = new byte[1024];
        }
        System.out.println("allocated " + sink.length + " x 1 KB blocks, never reclaimed under Epsilon");
    }

    static void interviewExample() {
        System.out.println("--- interviewExample ---");
        System.out.println("Q: When would you use Epsilon? A: Performance tests isolating allocation cost, and jobs that finish before the heap fills.");
        System.out.println("Q: What happens at heap exhaustion? A: The JVM throws OutOfMemoryError and exits; there is no collection.");
    }

    static void performanceExample() {
        System.out.println("--- performanceExample ---");
        long start = System.nanoTime();
        long checksum = 0;
        for (int i = 0; i < 200_000; i++) {
            byte[] tiny = new byte[32];
            checksum += tiny.length;
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        System.out.println("200000 small allocations in ~" + elapsedMs + " ms, checksum=" + checksum
                + " (indicative; run with and without -XX:+UseEpsilonGC to compare)");
    }
}
