import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.StampedLock;

/**
 * Read-mostly cache guarded by ReentrantReadWriteLock, and an optimistic-read
 * variant guarded by StampedLock. Run: java ReadWriteCacheDemo
 */
public class ReadWriteCacheDemo {

    static class RwCache {
        private final Map<String, Integer> map = new HashMap<>();
        private final ReadWriteLock rw = new ReentrantReadWriteLock();

        Integer get(String k) {
            rw.readLock().lock();
            try { return map.get(k); } finally { rw.readLock().unlock(); }
        }

        void put(String k, int v) {
            rw.writeLock().lock();
            try { map.put(k, v); } finally { rw.writeLock().unlock(); }
        }
    }

    static class Point {
        private double x, y;
        private final StampedLock sl = new StampedLock();

        void move(double dx, double dy) {
            long stamp = sl.writeLock();
            try { x += dx; y += dy; } finally { sl.unlockWrite(stamp); }
        }

        /** Optimistic read: no lock taken unless a write raced with us. */
        double distanceFromOrigin() {
            long stamp = sl.tryOptimisticRead();
            double cx = x, cy = y;
            if (!sl.validate(stamp)) {               // a writer intervened, fall back to a read lock
                stamp = sl.readLock();
                try { cx = x; cy = y; } finally { sl.unlockRead(stamp); }
            }
            return Math.hypot(cx, cy);
        }
    }

    public static void main(String[] args) throws InterruptedException {
        RwCache cache = new RwCache();
        cache.put("a", 1);
        Thread[] readers = new Thread[4];
        for (int i = 0; i < readers.length; i++) {
            readers[i] = new Thread(() -> {
                long sum = 0;
                for (int j = 0; j < 1_000_000; j++) sum += cache.get("a");
                System.out.println(Thread.currentThread().getName() + " sum=" + sum);
            }, "reader-" + i);
            readers[i].start();
        }
        for (Thread t : readers) t.join();

        Point p = new Point();
        p.move(3, 4);
        System.out.println("distance (StampedLock optimistic) = " + p.distanceFromOrigin());   // 5.0
    }
}
