import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.StampedLock;

/**
 * Java 8 concurrency improvements: LongAdder (low-contention counters), ConcurrentHashMap atomic
 * compute/merge operations, StampedLock (optimistic reads), and atomic accumulate methods.
 * CompletableFuture is covered separately in CompletableFutureExample.java.
 */
public class ConcurrencyImprovementsExample {

    public static void main(String[] args) throws InterruptedException {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    public static void simpleExample() {
        System.out.println("== simpleExample ==");
        ConcurrentHashMap<String, Integer> wordCounts = new ConcurrentHashMap<>();
        for (String w : "a b a c b a".split(" ")) {
            wordCounts.merge(w, 1, Integer::sum); // atomic read-modify-write
        }
        System.out.println("Word counts: " + wordCounts);
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        ConcurrentHashMap<String, List<String>> index = new ConcurrentHashMap<>();
        index.computeIfAbsent("java", k -> new ArrayList<String>()).add("doc1");
        index.computeIfAbsent("java", k -> new ArrayList<String>()).add("doc2");
        index.compute("java", (k, v) -> v == null ? null : new ArrayList<String>(v)); // atomic compute
        System.out.println("Index: " + index);

        AtomicInteger max = new AtomicInteger(Integer.MIN_VALUE);
        for (int v : new int[] {4, 19, 7}) {
            max.accumulateAndGet(v, Math::max); // Java 8 accumulate methods
        }
        System.out.println("AtomicInteger max via accumulateAndGet = " + max.get());
    }

    public static void productionExample() throws InterruptedException {
        System.out.println("== productionExample ==");
        // Request counter with high write contention: LongAdder spreads updates across cells.
        LongAdder requests = new LongAdder();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch done = new CountDownLatch(4);
        for (int t = 0; t < 4; t++) {
            pool.submit(() -> {
                for (int i = 0; i < 10_000; i++) {
                    requests.increment();
                }
                done.countDown();
            });
        }
        done.await(10, TimeUnit.SECONDS);
        pool.shutdown();
        System.out.println("Requests counted = " + requests.sum());
    }

    /** Small value holder using StampedLock: optimistic read first, read lock as fallback. */
    static class Point {
        private final StampedLock lock = new StampedLock();
        private double x;
        private double y;

        void move(double dx, double dy) {
            long stamp = lock.writeLock();
            try {
                x += dx;
                y += dy;
            } finally {
                lock.unlockWrite(stamp);
            }
        }

        double distanceFromOrigin() {
            long stamp = lock.tryOptimisticRead();
            double cx = x;
            double cy = y;
            if (!lock.validate(stamp)) {          // a writer intervened: fall back to a read lock
                stamp = lock.readLock();
                try {
                    cx = x;
                    cy = y;
                } finally {
                    lock.unlockRead(stamp);
                }
            }
            return Math.sqrt(cx * cx + cy * cy);
        }
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        Point p = new Point();
        p.move(3, 4);
        System.out.println("Distance from origin = " + p.distanceFromOrigin());
        System.out.println("StampedLock is NOT reentrant; do not call it from within its own lock.");
        System.out.println("ConcurrentHashMap.size() is an estimate under concurrent updates; mappingCount() returns long.");
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        Map<String, Integer> map = new ConcurrentHashMap<>();
        long start = System.nanoTime();
        for (int i = 0; i < 100_000; i++) {
            map.merge("k" + (i % 10), 1, Integer::sum);
        }
        System.out.println("100k merges into 10 keys in ~" + (System.nanoTime() - start) / 1_000_000 + "ms: " + map);
        System.out.println("Indicative only: LongAdder beats AtomicLong under heavy contention; verify with JMH.");
    }
}
