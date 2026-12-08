package Java.Java8.examples;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * Java 8 CompletableFuture: composable asynchronous computations with non-blocking callbacks,
 * combination (thenCombine, allOf) and error handling (exceptionally, handle).
 */
public class CompletableFutureExample {

    public static void main(String[] args) throws Exception {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    public static void simpleExample() throws Exception {
        System.out.println("== simpleExample ==");
        CompletableFuture<String> f = CompletableFuture.supplyAsync(() -> {
            sleep(50);
            return "hello";
        }).thenApply(String::toUpperCase);
        System.out.println("Result: " + f.get());
    }

    public static void intermediateExample() throws Exception {
        System.out.println("== intermediateExample ==");
        CompletableFuture<Integer> price = CompletableFuture.supplyAsync(() -> 100);
        CompletableFuture<Integer> tax = CompletableFuture.supplyAsync(() -> 18);
        // thenCombine: run both independently, then combine results
        CompletableFuture<Integer> total = price.thenCombine(tax, Integer::sum);
        System.out.println("Total = " + total.get());

        // thenCompose: flatten a dependent async step (like flatMap)
        CompletableFuture<String> user = CompletableFuture.supplyAsync(() -> 7)
                .thenCompose(id -> CompletableFuture.supplyAsync(() -> "user-" + id));
        System.out.println("Composed = " + user.get());

        // exceptionally: recover from failure
        String recovered = CompletableFuture.<String>supplyAsync(() -> {
            throw new IllegalStateException("boom");
        }).exceptionally(ex -> "fallback after: " + ex.getCause().getMessage()).get();
        System.out.println(recovered);
    }

    public static void productionExample() throws Exception {
        System.out.println("== productionExample ==");
        // Always supply a dedicated executor for blocking I/O rather than the common ForkJoin pool.
        ExecutorService io = Executors.newFixedThreadPool(4);
        try {
            List<CompletableFuture<String>> calls = new ArrayList<>();
            for (String service : new String[] {"inventory", "pricing", "shipping"}) {
                calls.add(CompletableFuture.supplyAsync(() -> callRemote(service), io)
                        .handle((result, ex) -> ex == null ? result : "degraded:" + service));
            }

            CompletableFuture<Void> all = CompletableFuture.allOf(calls.toArray(new CompletableFuture<?>[0]));
            all.get(2, TimeUnit.SECONDS);

            List<String> results = calls.stream()
                    .map(CompletableFuture::join)
                    .collect(Collectors.toList());
            System.out.println("Aggregated: " + results);
        } catch (TimeoutException e) {
            System.out.println("Timed out waiting for downstream services");
        } finally {
            io.shutdown(); // always release the executor
        }
    }

    private static String callRemote(String service) {
        sleep(20);
        return service + ":ok";
    }

    public static void interviewExample() throws Exception {
        System.out.println("== interviewExample ==");
        // join() throws CompletionException (unchecked); get() throws checked ExecutionException
        CompletableFuture<String> failing = CompletableFuture.supplyAsync(() -> {
            throw new IllegalArgumentException("bad input");
        });
        try {
            failing.get();
        } catch (ExecutionException e) {
            System.out.println("get() wrapped cause: " + e.getCause().getClass().getSimpleName());
        }

        // whenComplete observes the result without changing it
        CompletableFuture.supplyAsync(() -> 21 * 2)
                .whenComplete((v, ex) -> System.out.println("whenComplete saw value " + v))
                .get();
    }

    public static void performanceExample() throws Exception {
        System.out.println("== performanceExample ==");
        // Compare sequential vs parallel composition for independent I/O-like tasks.
        long start = System.nanoTime();
        int sequential = 0;
        for (int i = 0; i < 3; i++) {
            sequential += callRemoteValue(i);
        }
        long seqMs = (System.nanoTime() - start) / 1_000_000;

        start = System.nanoTime();
        List<CompletableFuture<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            final int n = i;
            futures.add(CompletableFuture.supplyAsync(() -> callRemoteValue(n)));
        }
        int parallel = futures.stream().map(CompletableFuture::join).mapToInt(Integer::intValue).sum();
        long parMs = (System.nanoTime() - start) / 1_000_000;

        System.out.println("sequential=" + sequential + " in ~" + seqMs + "ms, parallel=" + parallel + " in ~" + parMs + "ms");
        System.out.println("Indicative only: timings depend on I/O latency and pool size.");
    }

    private static int callRemoteValue(int n) {
        sleep(20);
        return n;
    }
}
