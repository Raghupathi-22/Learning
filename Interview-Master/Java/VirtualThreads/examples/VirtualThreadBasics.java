import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

/**
 * Basic virtual thread creation: Thread.ofVirtual(), Thread.startVirtualThread(),
 * and an executor that creates one virtual thread per task.
 * Requires JDK 21+. Run: java VirtualThreadBasics
 */
public class VirtualThreadBasics {

    public static void main(String[] args) throws Exception {
        Thread vt = Thread.ofVirtual().name("vt-1").start(() ->
                System.out.println("hello from " + Thread.currentThread()));
        vt.join();

        Thread.startVirtualThread(() ->
                System.out.println("isVirtual=" + Thread.currentThread().isVirtual())).join();

        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            IntStream.range(0, 5).forEach(i -> exec.submit(() -> {
                Thread.sleep(Duration.ofMillis(100));          // blocking call unmounts the virtual thread
                System.out.println("task " + i + " virtual=" + Thread.currentThread().isVirtual());
                return i;
            }));
        }                                                       // close() waits for all tasks
        System.out.println("all tasks finished");
    }
}
