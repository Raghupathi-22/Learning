// Java 26 - JEP 522: G1 GC: Improve Throughput by Reducing Synchronization (Final in JDK 26)
// Compile: javac --release 26 Jep522_G1Throughput.java
// Run:     java -XX:+UseG1GC -Xlog:gc*:file=g1.log Jep522_G1Throughput
// Compare: run the same command on JDK 25 and JDK 26 with the same heap settings.
//
// No source change is needed to benefit; G1 is the default collector.
// NOTE: Not compiled or executed against JDK 26 in this repo.

import java.util.ArrayList;
import java.util.List;

public class Jep522_G1Throughput {

    static final class Node {
        Node next;
        final int[] payload;
        Node(int size) { payload = new int[size]; }
    }

    // Reference-heavy workload: builds and walks a linked graph, which stresses card marking.
    static long buildAndLink(int nodes) {
        Node head = null;
        for (int i = 0; i < nodes; i++) {
            Node n = new Node(4);
            n.next = head;
            head = n;
        }
        long count = 0;
        for (Node n = head; n != null; n = n.next) count++;
        return count;
    }

    static void simpleExample() {
        System.out.println("== simpleExample ==");
        System.out.println("linked nodes: " + buildAndLink(100_000));
    }

    static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        List<Node> cache = new ArrayList<>();
        for (int i = 0; i < 50_000; i++) cache.add(new Node(8));
        // Mutate references across the cache to create cross-region pointers.
        for (int i = 1; i < cache.size(); i++) cache.get(i).next = cache.get(i - 1);
        System.out.println("cache size: " + cache.size());
    }

    static void productionExample() {
        System.out.println("== productionExample ==");
        // Validate in staging: compare throughput, pause times, and RSS (second card table costs memory).
        System.out.println("Check GC logs (g1.log) for pause and heap changes before rollout.");
    }

    static void interviewExample() {
        System.out.println("== interviewExample ==");
        // Q: What does JEP 522 change? A: Reduces synchronization between mutators and
        // card-table refinement threads by adding a second card table.
        System.out.println("Expect gains mainly on reference-heavy workloads.");
    }

    static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Indicative only: best of several rounds to reduce noise.
        long best = Long.MAX_VALUE;
        for (int round = 0; round < 5; round++) {
            long t0 = System.nanoTime();
            buildAndLink(200_000);
            best = Math.min(best, System.nanoTime() - t0);
        }
        System.out.println("best of 5 ms=" + best / 1_000_000);
    }

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }
}
