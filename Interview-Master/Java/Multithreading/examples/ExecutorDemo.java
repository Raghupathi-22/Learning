import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/**
 * Bounded ThreadPoolExecutor with a custom rejection policy, plus graceful shutdown.
 * Run: java ExecutorDemo
 */
public class ExecutorDemo {

    private static final java.util.concurrent.atomic.AtomicInteger WORKER_SEQ =
            new java.util.concurrent.atomic.AtomicInteger();

    public static void main(String[] args) throws Exception {
        // core=2, max=4, queue=2: at most 6 tasks in flight; extra submissions are rejected.
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
                2, 4, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(2),
                r -> new Thread(r, "pool-worker-" + WORKER_SEQ.incrementAndGet()),
                new ThreadPoolExecutor.CallerRunsPolicy());   // back-pressure: caller runs the task

        List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            final int id = i;
            futures.add(pool.submit(() -> {
                Thread.sleep(100);
                return "task-" + id + " on " + Thread.currentThread().getName();
            }));
        }
        for (Future<String> f : futures) System.out.println(f.get());

        pool.shutdown();                                   // stop accepting new tasks
        if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
            pool.shutdownNow();                            // interrupt stragglers
        }
        System.out.println("terminated=" + pool.isTerminated());
    }
}
