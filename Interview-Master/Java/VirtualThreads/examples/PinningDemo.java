import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.IntConsumer;

/**
 * Pinning demo. A virtual thread is pinned when it blocks while holding a monitor
 * (synchronized) on JDK 21-23: it keeps its carrier thread blocked. ReentrantLock does not pin.
 * Each task uses its own lock, so tasks never contend with each other; the only difference
 * between the two runs is whether blocked tasks release their carrier threads.
 * Run with diagnostics:
 *   java -Djdk.tracePinnedThreads=full -cp <out> PinningDemo
 * Requires JDK 21+.
 */
public class PinningDemo {

    static final int TASKS = 64;
    static final long BLOCK_MS = 100;

    public static void main(String[] args) throws InterruptedException {
        System.out.println("available processors (approx. carrier count) = "
                + Runtime.getRuntime().availableProcessors());

        System.out.println("--- synchronized (pins carrier on JDK 21-23) ---");
        runBatch(i -> {
            Object monitor = new Object();
            synchronized (monitor) {
                sleep(BLOCK_MS);              // blocking while holding a monitor -> pinned
            }
        });

        System.out.println("--- ReentrantLock (no pinning) ---");
        runBatch(i -> {
            ReentrantLock lock = new ReentrantLock();
            lock.lock();
            try {
                sleep(BLOCK_MS);              // virtual thread unmounts while waiting
            } finally {
                lock.unlock();
            }
        });
    }

    private static void runBatch(IntConsumer body) throws InterruptedException {
        List<Thread> threads = new ArrayList<>();
        long t0 = System.nanoTime();
        for (int i = 0; i < TASKS; i++) {
            final int id = i;
            threads.add(Thread.ofVirtual().start(() -> body.accept(id)));
        }
        for (Thread t : threads) t.join();
        System.out.printf("%d tasks x %d ms blocking finished in %d ms%n",
                TASKS, BLOCK_MS, (System.nanoTime() - t0) / 1_000_000);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
