import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Consistent hashing ring with virtual nodes (MD5-based 64-bit positions, no external deps).
 * Adding or removing a node only remaps keys adjacent to it on the ring (~1/N of keys).
 * Compile: javac --release 17 ConsistentHashing.java
 */
public class ConsistentHashing {

    private final TreeMap<Long, String> ring = new TreeMap<>();
    private final int virtualNodesPerNode;

    public ConsistentHashing(int virtualNodesPerNode) {
        if (virtualNodesPerNode <= 0) throw new IllegalArgumentException("virtualNodesPerNode must be > 0");
        this.virtualNodesPerNode = virtualNodesPerNode;
    }

    public void addNode(String node) {
        for (int i = 0; i < virtualNodesPerNode; i++) {
            ring.put(hash(node + "#vn" + i), node);
        }
    }

    public void removeNode(String node) {
        for (int i = 0; i < virtualNodesPerNode; i++) {
            ring.remove(hash(node + "#vn" + i));
        }
    }

    /** Walk clockwise from the key's position to the first virtual node (wrap around at the end). */
    public String nodeFor(String key) {
        if (ring.isEmpty()) throw new IllegalStateException("ring is empty");
        long h = hash(key);
        SortedMap<Long, String> tail = ring.tailMap(h);
        Long pos = tail.isEmpty() ? ring.firstKey() : tail.firstKey();
        return ring.get(pos);
    }

    /** First 8 bytes of MD5 interpreted as a signed long. */
    static long hash(String s) {
        try {
            byte[] digest = MessageDigest.getInstance("MD5").digest(s.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest, 0, 8).getLong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }

    public static void main(String[] args) {
        ConsistentHashing ch = new ConsistentHashing(100);
        ch.addNode("cache-A");
        ch.addNode("cache-B");
        ch.addNode("cache-C");

        int keys = 10_000;
        Map<String, String> before = new java.util.HashMap<>();
        for (int i = 0; i < keys; i++) before.put("user:" + i, ch.nodeFor("user:" + i));

        System.out.println("Distribution with 3 nodes:");
        printDistribution(before);

        ch.addNode("cache-D");
        int moved = 0;
        for (int i = 0; i < keys; i++) {
            if (!before.get("user:" + i).equals(ch.nodeFor("user:" + i))) moved++;
        }
        double movedPct = 100.0 * moved / keys;
        System.out.printf("After adding cache-D: %.1f%% of keys moved (ideal ~25%%)%n", movedPct);
        assert movedPct < 40.0 : "too many keys moved";

        // Same key always maps to the same node while membership is stable.
        assert ch.nodeFor("user:42").equals(ch.nodeFor("user:42"));
        System.out.println("Node for user:42 = " + ch.nodeFor("user:42"));
    }

    private static void printDistribution(Map<String, String> assignments) {
        Map<String, Integer> counts = new TreeMap<>();
        assignments.values().forEach(n -> counts.merge(n, 1, Integer::sum));
        counts.forEach((node, c) -> System.out.println("  " + node + ": " + c));
    }
}
