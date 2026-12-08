// Java 21 - Generational ZGC (JEP 439, final in Java 21; non-generational ZGC remains the default)
// Compile: javac --release 21 GenerationalZgcExample.java
// Run (generational ZGC):
//   java -XX:+UseZGC -XX:+ZGenerational GenerationalZgcExample
// Run (single-generation ZGC, for comparison):
//   java -XX:+UseZGC GenerationalZgcExample
// Optional: add -Xlog:gc to see ZGC minor/major cycles.
//
// Why generational: most objects die young. A young generation lets ZGC collect short-lived
// garbage frequently and cheaply, while the old generation is collected less often.

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.Deque;

public class GenerationalZgcExample {

    static final int ITERATIONS = 20_000_000;
    static final int RETAINED_WINDOW = 200_000;   // long-lived working set, churned slowly

    public static void main(String[] args) {
        boolean generational = ManagementFactory.getRuntimeMXBean().getInputArguments()
                .contains("-XX:+ZGenerational");
        System.out.println("ZGenerational requested: " + generational);

        // Mostly short-lived allocations plus a bounded, sliding window of longer-lived objects.
        Deque<byte[]> window = new ArrayDeque<>(RETAINED_WINDOW);
        long checksum = 0;
        long start = System.nanoTime();

        for (int i = 0; i < ITERATIONS; i++) {
            byte[] shortLived = new byte[64];          // dies immediately
            shortLived[0] = (byte) i;
            checksum += shortLived[0];

            if (i % 10 == 0) {                         // ~10% survive for a while
                if (window.size() == RETAINED_WINDOW) {
                    window.pollFirst();
                }
                window.addLast(shortLived);
            }
        }

        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        System.out.println("allocated " + ITERATIONS + " objects, retained window " + window.size()
                + ", checksum " + checksum);
        System.out.println("elapsed: " + elapsedMs + " ms");

        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            System.out.println("GC " + gc.getName() + ": collections=" + gc.getCollectionCount()
                    + ", time=" + gc.getCollectionTime() + " ms");
        }
    }
}
