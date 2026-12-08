import java.util.List;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * CompletableFuture composition, exception handling, and a dedicated executor
 * for blocking I/O-like work. Run: java CompletableFutureDemo
 */
public class CompletableFutureDemo {

    static final ExecutorService IO_POOL = Executors.newFixedThreadPool(8, r -> {
        Thread t = new Thread(r, "io-worker");
        t.setDaemon(true);
        return t;
    });

    static String fetchUser(int id) {
        sleep(100);
        if (id == 3) throw new IllegalStateException("user " + id + " not found");
        return "user-" + id;
    }

    static String fetchOrders(String user) {
        sleep(100);
        return user + ":orders=2";
    }

    static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    public static void main(String[] args) {
        // Chained, non-blocking composition on a dedicated pool
        CompletableFuture<String> chain = CompletableFuture
                .supplyAsync(() -> fetchUser(1), IO_POOL)
                .thenCompose(u -> CompletableFuture.supplyAsync(() -> fetchOrders(u), IO_POOL))
                .thenApply(String::toUpperCase);
        System.out.println(chain.join());

        // Exception handling: recover with exceptionally / handle
        String recovered = CompletableFuture.supplyAsync(() -> fetchUser(3), IO_POOL)
                .exceptionally(ex -> "fallback (" + ex.getClass().getSimpleName() + ")")
                .join();
        System.out.println(recovered);

        // Fan-out / fan-in with allOf
        List<CompletableFuture<String>> futures = java.util.stream.IntStream.of(1, 2, 4, 5)
                .mapToObj(id -> CompletableFuture.supplyAsync(() -> fetchOrders(fetchUser(id)), IO_POOL))
                .collect(Collectors.toList());
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        futures.forEach(f -> System.out.println(f.join()));

        // Timeout (Java 9+): fail if the stage takes too long
        try {
            CompletableFuture.supplyAsync(() -> { sleep(500); return "slow"; }, IO_POOL)
                    .orTimeout(100, TimeUnit.MILLISECONDS)
                    .join();
        } catch (CompletionException e) {
            System.out.println("timeout -> " + e.getCause().getClass().getSimpleName());
        }
        IO_POOL.shutdown();
    }
}
