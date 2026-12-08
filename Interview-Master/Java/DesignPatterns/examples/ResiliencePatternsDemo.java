import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Resilience patterns: Circuit Breaker, Retry with exponential backoff + full jitter,
 * Bulkhead (Semaphore), and an Idempotency store (dedupe by key).
 * Compile: javac --release 17 ResiliencePatternsDemo.java
 */
public class ResiliencePatternsDemo {

    // ===================== Circuit Breaker =====================
    static final class CircuitBreaker {
        enum State { CLOSED, OPEN, HALF_OPEN }

        private final int failureThreshold;
        private final long openNanos;
        private final LongSupplier clockNanos;
        private State state = State.CLOSED;
        private int consecutiveFailures = 0;
        private long openedAt = 0L;

        CircuitBreaker(int failureThreshold, long openNanos, LongSupplier clockNanos) {
            this.failureThreshold = failureThreshold;
            this.openNanos = openNanos;
            this.clockNanos = clockNanos;
        }

        synchronized State state() { return state; }

        synchronized <T> T execute(Supplier<T> call) {
            if (state == State.OPEN) {
                if (clockNanos.getAsLong() - openedAt >= openNanos) {
                    state = State.HALF_OPEN;       // allow one trial call
                } else {
                    throw new IllegalStateException("circuit OPEN: failing fast");
                }
            }
            try {
                T result = call.get();
                onSuccess();
                return result;
            } catch (RuntimeException ex) {
                onFailure();
                throw ex;
            }
        }

        private void onSuccess() {
            consecutiveFailures = 0;
            state = State.CLOSED;
        }

        private void onFailure() {
            consecutiveFailures++;
            if (state == State.HALF_OPEN || consecutiveFailures >= failureThreshold) {
                state = State.OPEN;
                openedAt = clockNanos.getAsLong();
            }
        }
    }

    // ===================== Retry with exponential backoff + full jitter =====================
    static final class Retry {
        private final int maxAttempts;
        private final long baseMillis;
        private final long capMillis;
        private final Random random;

        Retry(int maxAttempts, long baseMillis, long capMillis, Random random) {
            this.maxAttempts = maxAttempts;
            this.baseMillis = baseMillis;
            this.capMillis = capMillis;
            this.random = random;
        }

        /** Full jitter: sleep = random(0, min(cap, base * 2^attempt)). */
        long backoffMillis(int attempt) {
            long exp = Math.min(capMillis, baseMillis * (1L << Math.min(attempt, 30)));
            return (long) (random.nextDouble() * exp);
        }

        <T> T run(Callable<T> task, java.util.function.LongConsumer sleeper) throws Exception {
            Exception last = null;
            for (int attempt = 0; attempt < maxAttempts; attempt++) {
                try {
                    return task.call();
                } catch (Exception ex) {
                    last = ex;
                    if (attempt == maxAttempts - 1) break;
                    long wait = backoffMillis(attempt);
                    System.out.println("  attempt " + (attempt + 1) + " failed (" + ex.getMessage() + "), sleeping " + wait + "ms");
                    sleeper.accept(wait);
                }
            }
            throw last;
        }
    }

    // ===================== Bulkhead =====================
    static final class Bulkhead {
        static final class BulkheadFullException extends RuntimeException {
            private static final long serialVersionUID = 1L;
            BulkheadFullException(String msg) { super(msg); }
        }

        private final Semaphore permits;
        private final String name;

        Bulkhead(String name, int maxConcurrent) {
            this.name = name;
            this.permits = new Semaphore(maxConcurrent);
        }

        <T> T execute(Supplier<T> call) {
            if (!permits.tryAcquire()) {
                throw new BulkheadFullException("bulkhead '" + name + "' is full");
            }
            try {
                return call.get();
            } finally {
                permits.release();
            }
        }
    }

    // ===================== Idempotency store =====================
    /** Stores the first result per idempotency key; retries get the same answer, no double side effect. */
    static final class IdempotencyStore<R> {
        private final Map<String, R> results = new ConcurrentHashMap<>();

        R execute(String idempotencyKey, Supplier<R> operation) {
            R cached = results.get(idempotencyKey);
            if (cached != null) return cached;
            // computeIfAbsent runs the operation at most once per key for concurrent callers on the same key.
            return results.computeIfAbsent(idempotencyKey, k -> operation.get());
        }

        int size() { return results.size(); }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("== Circuit Breaker ==");
        long[] fakeClock = {0L};
        CircuitBreaker cb = new CircuitBreaker(2, 1_000L, () -> fakeClock[0]);
        Supplier<String> flaky = () -> { throw new RuntimeException("timeout"); };
        Supplier<String> healthy = () -> "OK";
        for (int i = 0; i < 2; i++) {
            try { cb.execute(flaky); } catch (RuntimeException e) { System.out.println("call failed: " + e.getMessage()); }
        }
        System.out.println("state after 2 failures: " + cb.state());
        try { cb.execute(healthy); } catch (RuntimeException e) { System.out.println("fail-fast: " + e.getMessage()); }
        fakeClock[0] = 1_500L;                 // advance past open window
        System.out.println("trial result: " + cb.execute(healthy) + ", state=" + cb.state());

        System.out.println("== Retry with jitter ==");
        Retry retry = new Retry(4, 100, 1_000, new Random(42));
        int[] calls = {0};
        String result = retry.run(() -> {
            if (++calls[0] < 3) throw new RuntimeException("503 from upstream");
            return "payload";
        }, ms -> { /* demo: do not actually sleep */ });
        System.out.println("result=" + result + " after " + calls[0] + " calls");

        System.out.println("== Bulkhead ==");
        Bulkhead bh = new Bulkhead("payments", 1);
        System.out.println("inner call returns: " + bh.execute(() ->
                {
                    try {
                        bh.execute(() -> "should not happen");
                        return "no rejection";
                    } catch (Bulkhead.BulkheadFullException ex) {
                        return "nested call rejected: " + ex.getMessage();
                    }
                }));

        System.out.println("== Idempotency store ==");
        IdempotencyStore<String> store = new IdempotencyStore<>();
        int[] charges = {0};
        Supplier<String> charge = () -> { charges[0]++; return "charge-" + charges[0]; };
        System.out.println(store.execute("req-123", charge));
        System.out.println(store.execute("req-123", charge));   // duplicate retry
        System.out.println("actual side effects: " + charges[0] + ", keys stored: " + store.size());
    }
}
