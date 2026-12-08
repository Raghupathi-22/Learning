import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import java.util.Queue;

/**
 * Atomic compute on ConcurrentHashMap, plus CopyOnWriteArrayList and ConcurrentLinkedQueue.
 * Run: java ConcurrentMapDemo
 */
public class ConcurrentMapDemo {

    public static void main(String[] args) throws InterruptedException {
        ConcurrentHashMap<String, Integer> counts = new ConcurrentHashMap<>();
        Runnable task = () -> {
            for (int i = 0; i < 100_000; i++) {
                counts.merge("k" + (i % 10), 1, Integer::sum);   // atomic per key
            }
        };
        Thread a = new Thread(task), b = new Thread(task);
        a.start(); b.start();
        a.join(); b.join();
        System.out.println("k0=" + counts.get("k0") + " total=" + counts.values().stream().mapToInt(Integer::intValue).sum());

        // computeIfAbsent: the mapping function runs at most once per absent key
        ConcurrentHashMap<String, String> cache = new ConcurrentHashMap<>();
        String v = cache.computeIfAbsent("user:1", k -> "loaded-" + k);
        System.out.println(v + " size=" + cache.size());

        // Copy-on-write: iterators see a snapshot, so no ConcurrentModificationException
        List<String> listeners = new CopyOnWriteArrayList<>(List.of("l1", "l2"));
        for (String l : listeners) {
            if (l.equals("l1")) listeners.add("l3");          // safe: iterating a snapshot
        }
        System.out.println("listeners=" + listeners);

        // Lock-free unbounded queue
        Queue<Integer> q = new ConcurrentLinkedQueue<>();
        q.offer(1); q.offer(2);
        System.out.println("poll=" + q.poll() + " remaining=" + q.size());
    }
}
