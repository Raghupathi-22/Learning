import com.sun.management.HotSpotDiagnosticMXBean;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

/**
 * Builds a known object graph and writes a heap dump for analysis in Eclipse MAT
 * (Dominator Tree, Leak Suspects, OQL: SELECT * FROM Order).
 *
 * Usage:
 *   javac -d out HeapDumpDemo.java
 *   java -Xmx256m -cp out HeapDumpDemo [output.hprof]
 *
 * Equivalent CLI against any running JVM:
 *   jcmd <pid> GC.heap_dump -all=false heap.hprof
 *   jmap -dump:live,format=b,file=heap.hprof <pid>
 */
public class HeapDumpDemo {

    static final class Order {
        final String id;
        final byte[] payload;

        Order(String id, int size) {
            this.id = id;
            this.payload = new byte[size];
        }
    }

    // Retained on purpose: this is what MAT should show as the dominator
    static final Map<String, Order> ORDERS = new HashMap<>();

    public static void main(String[] args) throws Exception {
        String out = args.length > 0 ? args[0] : "heap-demo.hprof";

        for (int i = 0; i < 2_000; i++) {
            String id = "o-" + i;
            ORDERS.put(id, new Order(id, 4 * 1024));
        }

        // Unreachable garbage: excluded from a "live" dump
        for (int i = 0; i < 1_000; i++) {
            byte[] scratch = new byte[1024];
            scratch[0] = 1;
        }

        Path path = Paths.get(out).toAbsolutePath();
        Files.deleteIfExists(path); // dumpHeap refuses to overwrite an existing file

        HotSpotDiagnosticMXBean diag =
                ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
        diag.dumpHeap(path.toString(), true); // live=true triggers a full GC first

        System.out.println("Heap dump: " + path + " (" + Files.size(path) + " bytes)");
        System.out.println("Orders retained in ORDERS: " + ORDERS.size());
    }
}
