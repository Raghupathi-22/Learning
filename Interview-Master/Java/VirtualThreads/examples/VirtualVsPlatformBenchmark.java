import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Compares throughput of blocking tasks (simulated 50 ms I/O) on a fixed platform-thread
 * pool versus a virtual-thread-per-task executor. Bounded: 10_000 tasks.
 * Numbers are indicative and depend on the machine. Requires JDK 21+.
 * Run: java VirtualVsPlatformBenchmark
 */
public class VirtualVsPlatformBenchmark {

    static final int TASKS = 10_000;
    static final Duration IO_LATENCY = Duration.ofMillis(50);

    public static void main(String[] args) throws Exception {
        for (int round = 0; round < 2; round++) {           // round 0 is warm-up
            long platform = run("platform pool(200)", Executors.newFixedThreadPool(200));
            long virtual = run("virtual per-task  ", Executors.newVirtualThreadPerTaskExecutor());
            if (round == 1) {
                System.out.printf("speed-up virtual vs platform: %.1fx%n", (double) platform / virtual);
            }
        }
    }

    private static long run(String label, ExecutorService exec) throws InterruptedException {
        AtomicInteger done = new AtomicInteger();
        long t0 = System.nanoTime();
        try (exec) {
            for (int i = 0; i < TASKS; i++) {
                exec.submit(() -> {
                    Thread.sleep(IO_LATENCY);
                    done.incrementAndGet();
                    return null;
                });
            }
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.printf("%s done=%d elapsed=%d ms%n", label, done.get(), ms);
        return ms;
    }
}
