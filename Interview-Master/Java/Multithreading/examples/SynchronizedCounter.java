import java.util.concurrent.atomic.AtomicInteger;

/**
 * Compares an unsynchronized counter (lost updates), a synchronized counter,
 * and an AtomicInteger. Run: java SynchronizedCounter
 */
public class SynchronizedCounter {

    static class UnsafeCounter {
        private int count;
        void increment() { count++; }          // read-modify-write race
        int get() { return count; }
    }

    static class SafeCounter {
        private int count;
        synchronized void increment() { count++; }   // monitor gives mutual exclusion + visibility
        synchronized int get() { return count; }
    }

    static final int THREADS = 4;
    static final int PER_THREAD = 1_000_000;

    public static void main(String[] args) throws InterruptedException {
        UnsafeCounter unsafe = new UnsafeCounter();
        SafeCounter safe = new SafeCounter();
        AtomicInteger atomic = new AtomicInteger();

        run("unsafe", () -> unsafe.increment());
        System.out.println("unsafe   expected=" + THREADS * PER_THREAD + " actual=" + unsafe.get());

        long t0 = System.nanoTime();
        run("synchronized", () -> safe.increment());
        System.out.printf("synchronized actual=%d in %d ms%n", safe.get(), (System.nanoTime() - t0) / 1_000_000);

        t0 = System.nanoTime();
        run("atomic", atomic::incrementAndGet);
        System.out.printf("atomic       actual=%d in %d ms%n", atomic.get(), (System.nanoTime() - t0) / 1_000_000);
    }

    private static void run(String name, Runnable op) throws InterruptedException {
        Thread[] ts = new Thread[THREADS];
        for (int i = 0; i < THREADS; i++) {
            ts[i] = new Thread(() -> {
                for (int j = 0; j < PER_THREAD; j++) op.run();
            }, name + "-" + i);
        }
        for (Thread t : ts) t.start();
        for (Thread t : ts) t.join();
    }
}
