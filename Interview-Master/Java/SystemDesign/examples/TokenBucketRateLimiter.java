import java.util.function.LongSupplier;

/**
 * Token bucket rate limiter. Tokens refill at a steady rate up to a capacity (burst size).
 * Each request consumes one token; if none are available the request is rejected.
 * Compile: javac --release 17 TokenBucketRateLimiter.java
 */
public class TokenBucketRateLimiter {

    private final long capacity;          // max burst
    private final double refillPerNano;   // tokens per nanosecond
    private final LongSupplier clock;     // injectable for tests
    private double tokens;
    private long lastRefillNanos;

    public TokenBucketRateLimiter(long capacity, double tokensPerSecond, LongSupplier clock) {
        if (capacity <= 0 || tokensPerSecond <= 0) throw new IllegalArgumentException("capacity and rate must be > 0");
        this.capacity = capacity;
        this.refillPerNano = tokensPerSecond / 1_000_000_000.0;
        this.clock = clock;
        this.tokens = capacity;
        this.lastRefillNanos = clock.getAsLong();
    }

    public TokenBucketRateLimiter(long capacity, double tokensPerSecond) {
        this(capacity, tokensPerSecond, System::nanoTime);
    }

    /** Thread-safe: returns true if the request is allowed. */
    public synchronized boolean tryAcquire() {
        refill();
        if (tokens >= 1.0) {
            tokens -= 1.0;
            return true;
        }
        return false;
    }

    private void refill() {
        long now = clock.getAsLong();
        long elapsed = now - lastRefillNanos;
        if (elapsed > 0) {
            tokens = Math.min(capacity, tokens + elapsed * refillPerNano);
            lastRefillNanos = now;
        }
    }

    public static void main(String[] args) {
        long[] fakeNanos = {0L};
        // capacity 5 (burst), refill 2 tokens/second
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(5, 2.0, () -> fakeNanos[0]);

        int allowedBurst = 0;
        for (int i = 0; i < 10; i++) if (limiter.tryAcquire()) allowedBurst++;
        System.out.println("burst of 10 requests at t=0 -> allowed " + allowedBurst);
        assert allowedBurst == 5;

        fakeNanos[0] += 1_000_000_000L;   // +1 second -> +2 tokens
        int allowedAfterSecond = 0;
        for (int i = 0; i < 5; i++) if (limiter.tryAcquire()) allowedAfterSecond++;
        System.out.println("5 requests after 1s -> allowed " + allowedAfterSecond);
        assert allowedAfterSecond == 2;

        fakeNanos[0] += 60_000_000_000L;  // long idle -> bucket refills only to capacity
        int allowedAfterIdle = 0;
        for (int i = 0; i < 10; i++) if (limiter.tryAcquire()) allowedAfterIdle++;
        System.out.println("10 requests after long idle -> allowed " + allowedAfterIdle);
        assert allowedAfterIdle == 5;
    }
}
