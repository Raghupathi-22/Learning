// Java 21 - Virtual Threads (JEP 444, final in Java 21)
// Compile: javac --release 21 VirtualThreadsExample.java
// Run:     java VirtualThreadsExample
//
// Virtual threads are cheap, JVM-scheduled threads. Blocking calls park the virtual thread
// and free its carrier thread, so one-thread-per-request code scales to very high concurrency.
// Diagnose pinning (synchronized blocks in 21) with: java -Djdk.tracePinnedThreads=full ...

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

public class VirtualThreadsExample {

    // Simulates a blocking remote call (HTTP/JDBC style). Virtual threads park here cheaply.
    static String callRemoteService(int requestId) throws InterruptedException {
        Thread.sleep(Duration.ofMillis(100));
        return "response-" + requestId;
    }

    public static void main(String[] args) throws Exception {
        // 1. Simple: start a single virtual thread.
        Thread vt = Thread.ofVirtual().name("demo-vt").start(() ->
                System.out.println("hello from " + Thread.currentThread().getName()
                        + " virtual=" + Thread.currentThread().isVirtual()));
        vt.join();

        // 2. Production pattern: one virtual thread per task, bounded by try-with-resources.
        int requests = 10_000;
        AtomicInteger completed = new AtomicInteger();
        long start = System.nanoTime();

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<String>> futures = new ArrayList<>(requests);
            for (int i = 0; i < requests; i++) {
                final int id = i;
                futures.add(executor.submit(() -> {
                    String result = callRemoteService(id);
                    completed.incrementAndGet();
                    return result;
                }));
            }
            for (Future<String> f : futures) {
                f.get();
            }
        }   // close() waits for all submitted tasks to finish

        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        System.out.println("completed " + completed.get() + " blocking calls in " + elapsedMs + " ms");
        System.out.println("(serially this would take ~" + (requests * 100L / 1000) + " s; "
                + "a 200-thread platform pool would need ~" + (requests * 100L / 200 / 1000) + " s)");

        // 3. Named virtual threads via a factory, useful for logs and thread dumps.
        Thread.Builder builder = Thread.ofVirtual().name("worker-", 0);
        Thread w1 = builder.start(() -> System.out.println(Thread.currentThread().getName() + " running"));
        Thread w2 = builder.start(() -> System.out.println(Thread.currentThread().getName() + " running"));
        w1.join();
        w2.join();
    }
}
