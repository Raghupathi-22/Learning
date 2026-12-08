import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

/**
 * Starts 100_000 virtual threads that each sleep 1 second. On a platform-thread pool this
 * would need 100_000 OS threads; here it completes in roughly one second of wall time.
 * Bounded on purpose (100_000 tasks, ~few hundred MB at most). Requires JDK 21+.
 * Run: java -Xmx512m MillionThreadsDemo
 */
public class MillionThreadsDemo {

    static final int TASKS = 100_000;

    public static void main(String[] args) throws Exception {
        AtomicInteger completed = new AtomicInteger();
        long t0 = System.nanoTime();

        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            IntStream.range(0, TASKS).forEach(i -> exec.submit(() -> {
                Thread.sleep(Duration.ofSeconds(1));
                completed.incrementAndGet();
                return null;
            }));
        }

        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.printf("completed=%d tasks in %d ms%n", completed.get(), ms);
    }
}
