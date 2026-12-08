// Java 26 - JEP 516: Ahead-of-Time Object Caching with Any GC (Final in JDK 26)
// Create cache (training run, any GC):
//   java -XX:AOTCacheOutput=app.aot -XX:+UseZGC -cp . Jep516_AotCacheAnyGc train
// Run with cache:
//   java -XX:AOTCache=app.aot -XX:+UseZGC -cp . Jep516_AotCacheAnyGc
// Compile: javac --release 26 Jep516_AotCacheAnyGc.java
//
// Flag names follow JEP 483/514 lineage; confirm exact JDK 26 spelling in the release notes.
// NOTE: Not compiled or executed against JDK 26 in this repo.

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

public class Jep516_AotCacheAnyGc {

    record Order(long id, String sku, int qty) {}

    static List<Order> buildOrders(int n) {
        List<Order> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(new Order(i, "SKU-" + (i % 100), i % 7));
        return out;
    }

    static void simpleExample() {
        System.out.println("== simpleExample ==");
        System.out.println("GC beans: " + ManagementFactory.getGarbageCollectorMXBeans()
                .stream().map(b -> b.getName()).toList());
    }

    static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        // The AOT cache helps the first requests; this measures the first-batch time.
        long t0 = System.nanoTime();
        List<Order> orders = buildOrders(10_000);
        System.out.println("first batch of " + orders.size() + " ms=" + (System.nanoTime() - t0) / 1_000_000);
    }

    static void productionExample() {
        System.out.println("== productionExample ==");
        // Pipeline: run the training workload with the same classpath and JVM options,
        // store app.aot as a build artifact tied to the exact JDK build, and start prod with -XX:AOTCache.
        System.out.println("Store app.aot per JDK build; measure time-to-first-request with and without it.");
    }

    static void interviewExample() {
        System.out.println("== interviewExample ==");
        // Q: What did JEP 516 change? A: The AOT cache now works with any GC, including ZGC.
        System.out.println("Cache is usable with ZGC, Shenandoah, G1, Parallel, and Serial collectors.");
    }

    static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Indicative only: compare startup/first-batch timings with and without -XX:AOTCache.
        for (int run = 1; run <= 3; run++) {
            long t0 = System.nanoTime();
            List<Order> orders = buildOrders(50_000);
            System.out.println("run " + run + " size=" + orders.size()
                    + " ms=" + (System.nanoTime() - t0) / 1_000_000);
        }
    }

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }
}
