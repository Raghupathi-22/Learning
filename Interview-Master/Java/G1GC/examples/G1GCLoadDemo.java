import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * Bounded allocation load to observe G1 behavior: young pauses, mixed collections,
 * humongous allocations and remembered-set (cross-region reference) traffic.
 * Live set is capped at roughly RING x 1 MB plus a small node graph.
 *
 * Build and run (1 MB arrays are humongous when the region size is 1 MB, i.e. -Xmx512m):
 *   javac --release 17 -d out G1GCLoadDemo.java
 *   java -Xms512m -Xmx512m -XX:+UseG1GC -XX:MaxGCPauseMillis=100 \
 *        -Xlog:gc*:file=g1.log:time,uptime,level,tags -cp out G1GCLoadDemo 60
 *
 * Look in g1.log for: Pause Young (Normal), Pause Young (Mixed), Pause Remark,
 * Pause Cleanup, and "Humongous" region information.
 * Argument: seconds to run (default 10, capped at 120).
 */
public class G1GCLoadDemo {

    static final int RING = 64;                  // retained humongous arrays
    static final int HUMONGOUS_BYTES = 1 << 20;  // 1 MB
    static final int NODES = 50_000;

    static final class Node {
        Node next;
        final byte[] data;

        Node(byte[] data) {
            this.data = data;
        }
    }

    public static void main(String[] args) {
        int seconds = Math.min(args.length > 0 ? Integer.parseInt(args[0]) : 10, 120);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);

        byte[][] ring = new byte[RING][];
        Node[] nodes = new Node[NODES];
        Random rnd = new Random(42);
        long allocations = 0;
        int idx = 0;

        while (System.nanoTime() < deadline) {
            // Short-lived garbage: dies in Eden, cheap young collections
            for (int i = 0; i < 10_000; i++) {
                byte[] tmp = new byte[256 + rnd.nextInt(1024)];
                tmp[0] = 1;
                allocations++;
            }

            // Medium-lived humongous arrays: replacing ring slots creates old-gen garbage for mixed GCs
            ring[idx] = new byte[HUMONGOUS_BYTES];
            idx = (idx + 1) % RING;

            // Old-to-young and cross-region writes exercise remembered sets and card marking
            int j = rnd.nextInt(NODES);
            nodes[j] = new Node(new byte[128]);
            if (rnd.nextBoolean()) {
                nodes[j].next = nodes[rnd.nextInt(NODES)];
            }
        }

        long gcCount = 0;
        long gcMs = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            gcCount += gc.getCollectionCount();
            gcMs += gc.getCollectionTime();
            System.out.println(gc.getName() + ": collections=" + gc.getCollectionCount()
                    + " time=" + gc.getCollectionTime() + " ms");
        }
        System.out.printf("allocations=%d, total GC=%d ms across %d collections%n",
                allocations, gcMs, gcCount);
        System.out.println("ring/nodes reachable: " + (ring.length + nodes.length));
    }
}
