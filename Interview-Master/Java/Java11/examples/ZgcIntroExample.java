import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

/**
 * JEP 333 (Java 11, experimental): ZGC, a scalable low-latency collector with
 * pause times targeted below ~10 ms regardless of heap size.
 *
 * Run with ZGC on Java 11 (experimental, Linux x64 only in 11):
 *   java -XX:+UnlockExperimentalVMOptions -XX:+UseZGC -Xmx2g -Xlog:gc ZgcIntroExample
 * Without the flags this program still runs, using the default collector, and reports it.
 *
 * Compile: javac --release 11 ZgcIntroExample.java
 */
public class ZgcIntroExample {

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
        List<String> jvmArgs = ManagementFactory.getRuntimeMXBean().getInputArguments();
        boolean zgcRequested = jvmArgs.stream().anyMatch(a -> a.contains("UseZGC"));
        System.out.println("UseZGC flag present: " + zgcRequested);
        System.out.println("max heap MB: " + Runtime.getRuntime().maxMemory() / (1024 * 1024));
    }

    static void productionExample() {
        System.out.println("--- productionExample ---");
        // Allocation-heavy workload: ZGC keeps pauses short while the heap is churned.
        List<byte[]> window = new ArrayList<>();
        long allocatedMb = 0;
        for (int i = 0; i < 2_000; i++) {
            byte[] chunk = new byte[64 * 1024];
            if (window.size() >= 200) {
                window.remove(0);
            }
            window.add(chunk);
            allocatedMb += chunk.length / (1024 * 1024);
        }
        System.out.println("allocated ~" + (2_000 * 64 / 1024) + " MB total, live window=" + window.size() + " chunks");
        printGcCounts();
    }

    static void interviewExample() {
        System.out.println("--- interviewExample ---");
        System.out.println("Q: What makes ZGC different? A: Concurrent compaction using colored pointers and load barriers.");
        System.out.println("Q: Is ZGC production-ready in Java 11? A: No, it is experimental; it became production (JEP 377) in Java 15.");
    }

    static void performanceExample() {
        System.out.println("--- performanceExample ---");
        System.out.println("Compare pauses with: -Xlog:gc*  (run once with -XX:+UseG1GC and once with -XX:+UseZGC).");
        System.out.println("Pause numbers are workload dependent; measure with JMH or production telemetry.");
    }

    static void printGcCounts() {
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            System.out.println(gc.getName() + ": collections=" + gc.getCollectionCount()
                    + " timeMs=" + gc.getCollectionTime());
        }
    }
}
