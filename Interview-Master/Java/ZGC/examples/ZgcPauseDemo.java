import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

/**
 * Measures application-visible stalls with a probe thread while the main thread generates
 * GC pressure with a bounded live set (~128 MB). Stalls include GC pauses and any safepoint or
 * allocation stall, so they are the number that matters for latency-sensitive services.
 *
 * Run (compare collectors on the same workload):
 *   javac --release 17 -d out ZgcPauseDemo.java
 *   java -XX:+UseZGC -Xms1g -Xmx1g -cp out ZgcPauseDemo 20                 (JDK 17-20: non-generational)
 *   java -XX:+UseZGC -XX:+ZGenerational -Xms1g -Xmx1g -cp out ZgcPauseDemo 20   (JDK 21+)
 *   java -XX:+UseG1GC -Xms1g -Xmx1g -cp out ZgcPauseDemo 20                 (baseline)
 *   java -XX:+UseShenandoahGC -Xms1g -Xmx1g -cp out ZgcPauseDemo 20         (OpenJDK builds only)
 *
 * Argument: seconds to run (default 20, capped at 120).
 */
public class ZgcPauseDemo {

    static final int BUCKET_NS_RES = 10_000;       // 10 us histogram buckets
    static final int BUCKETS = 10_000;             // up to 100 ms; larger stalls land in the last bucket
    static final long HICCUP_NS = 100_000;         // gaps >= 100 us count as application-visible stalls
    static final int RING = 256;                   // 256 x 512 KB = 128 MB live set

    public static void main(String[] args) throws InterruptedException {
        int seconds = Math.min(args.length > 0 ? Integer.parseInt(args[0]) : 20, 120);
        long[] hist = new long[BUCKETS];
        long[] maxStall = {0};
        AtomicBoolean stop = new AtomicBoolean(false);

        // Spin-based probe: measures gaps between consecutive clock reads, so it is not
        // limited by OS timer granularity (parkNanos is ~15 ms on default Windows timers).
        Thread probe = new Thread(() -> {
            long prev = System.nanoTime();
            while (!stop.get()) {
                long now = System.nanoTime();
                long gap = now - prev;
                prev = now;
                if (gap >= HICCUP_NS) {
                    int bucket = (int) Math.min(BUCKETS - 1, gap / BUCKET_NS_RES);
                    hist[bucket]++;
                    maxStall[0] = Math.max(maxStall[0], gap);
                }
            }
        }, "latency-probe");
        probe.setDaemon(true);
        probe.start();

        byte[][] ring = new byte[RING][];
        Random rnd = new Random(7);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        long allocs = 0;
        int idx = 0;
        while (System.nanoTime() < deadline) {
            for (int i = 0; i < 5_000; i++) {
                byte[] junk = new byte[64 + rnd.nextInt(2048)];
                junk[0] = 1;
                allocs++;
            }
            ring[idx] = new byte[512 * 1024];
            idx = (idx + 1) % RING;
        }
        stop.set(true);
        probe.join(1_000);

        long total = 0;
        for (long c : hist) {
            total += c;
        }
        System.out.printf("hiccups (gap >= 0.1 ms)=%d, max gap=%.2f ms%n", total, maxStall[0] / 1e6);
        System.out.printf("hiccup p50=%.2f ms  p99=%.2f ms  p99.9=%.2f ms (approx, 10 us buckets)%n",
                percentileMs(hist, total, 0.50), percentileMs(hist, total, 0.99), percentileMs(hist, total, 0.999));

        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            System.out.println(gc.getName() + ": collections=" + gc.getCollectionCount()
                    + " cumulativeTime=" + gc.getCollectionTime() + " ms");
        }
        System.out.println("allocations=" + allocs);
    }

    static double percentileMs(long[] hist, long total, double p) {
        if (total == 0) {
            return 0;
        }
        long target = (long) Math.ceil(total * p);
        long seen = 0;
        for (int b = 0; b < hist.length; b++) {
            seen += hist[b];
            if (seen >= target) {
                return (b + 1) * (BUCKET_NS_RES / 1e6);
            }
        }
        return BUCKETS * (BUCKET_NS_RES / 1e6);
    }
}
