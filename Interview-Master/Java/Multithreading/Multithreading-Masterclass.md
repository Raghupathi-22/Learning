# Multithreading Masterclass (Java 17 → 21+)

> Companion code (compile with `javac --release 17`; the virtual-thread notes in section 11 need JDK 21):
> [LifecycleDemo](examples/LifecycleDemo.java) · [SynchronizedCounter](examples/SynchronizedCounter.java) · [ReentrantLockDemo](examples/ReentrantLockDemo.java) · [ReadWriteCacheDemo](examples/ReadWriteCacheDemo.java) · [ExecutorDemo](examples/ExecutorDemo.java) · [ForkJoinSumDemo](examples/ForkJoinSumDemo.java) · [CompletableFutureDemo](examples/CompletableFutureDemo.java) · [DeadlockDemo](examples/DeadlockDemo.java) · [ConcurrentMapDemo](examples/ConcurrentMapDemo.java) · [ProducerConsumerDemo](examples/ProducerConsumerDemo.java) · [OddEvenPrinter](examples/OddEvenPrinter.java)
>
> Related: [JVM Deep Dive](../JVM/JVM-Deep-Dive.md) · [Virtual Threads](../VirtualThreads/VirtualThreads.md)

---

## 1. Concepts and vocabulary

| Term | Meaning |
|---|---|
| Race condition | Outcome depends on thread interleaving (check-then-act, read-modify-write) |
| Atomicity | An operation is indivisible to other threads |
| Visibility | A write by one thread is seen by another |
| Ordering | Reordering by compiler/CPU/JIT; constrained by happens-before |
| Critical section | Code that must run by one thread at a time for a given invariant |
| Thread-safe | Correct under any interleaving with no external synchronisation |
| Immutable | State cannot change after construction; safe to publish |

## 2. Thread lifecycle

```mermaid
stateDiagram-v2
    [*] --> NEW: new Thread()
    NEW --> RUNNABLE: start()
    RUNNABLE --> BLOCKED: waiting for monitor (synchronized)
    BLOCKED --> RUNNABLE: monitor acquired
    RUNNABLE --> WAITING: Object.wait() / LockSupport.park() / join()
    WAITING --> RUNNABLE: notify() / unpark() / join completes
    RUNNABLE --> TIMED_WAITING: sleep(n) / wait(n) / parkNanos / join(n)
    TIMED_WAITING --> RUNNABLE: timeout or notify
    RUNNABLE --> TERMINATED: run() returns or throws
    TERMINATED --> [*]
```

| State | Entered by | Left by |
|---|---|---|
| NEW | Constructor | `start()` |
| RUNNABLE | `start()`, or unblocked | Blocking call, monitor contention, completion |
| BLOCKED | Contending for a monitor held by another thread | Monitor acquired |
| WAITING | `wait()` without timeout, `park()`, `join()` | `notify`, `unpark`, joined thread ends |
| TIMED_WAITING | Same with timeout | Timeout or wake-up |
| TERMINATED | `run` finishes | Terminal |

`RUNNABLE` also covers threads blocked on I/O in the OS sense. [LifecycleDemo](examples/LifecycleDemo.java) prints each state.

## 3. synchronized and monitors

Every object has a monitor (lock). `synchronized` acquires it for the block or method; release happens on exit, including exceptions.

```java
public final class SynchronizedCounter {
    private long value;
    public synchronized void increment() { value++; }   // lock = this
    public synchronized long get() { return value; }
}
```

- **Reentrant:** the holder can acquire again.
- **Static synchronized** locks the `Class` object.
- Monitor implementation in HotSpot: lightweight locking (CAS on mark word) → inflated monitor on contention. Biased locking is removed (JDK 21).
- Use a private final lock object to avoid external code locking your instance.

[SynchronizedCounter](examples/SynchronizedCounter.java) compares an unsafe `long++` (loses updates), `synchronized`, and `AtomicLong`.

## 4. volatile and happens-before

`volatile` gives visibility and ordering for a single variable: a write happens-before every subsequent read of that variable. It does **not** make compound actions atomic.

```java
class Flag {
    private volatile boolean running = true;     // visibility guaranteed
    void stop() { running = false; }
    void loop() { while (running) { /* work */ } }
}
```

### Happens-before rules (JLS 17.4.5)

| Rule | Example |
|---|---|
| Program order | Within one thread, statements appear in order |
| Monitor unlock → lock | Unlock happens-before the next lock of the same monitor |
| Volatile write → read | Write happens-before subsequent read of the same variable |
| Thread start | `start()` happens-before any action in the started thread |
| Thread join | Actions in a thread happen-before `join()` returns |
| Final fields | Correctly published final fields are visible after construction |
| Transitivity | Chains of the above |

```mermaid
flowchart LR
    W[Thread A: write data] --> VW[volatile write ready=true]
    VW -. happens-before .-> VR[Thread B: read ready == true]
    VR --> R[read data sees A's write]
```

## 5. wait / notify

Use a loop around `wait` (spurious wakeups are allowed), and hold the monitor.

```java
synchronized void put(T item) throws InterruptedException {
    while (full()) wait();
    add(item);
    notifyAll();
}
synchronized T take() throws InterruptedException {
    while (empty()) wait();
    T t = remove();
    notifyAll();
    return t;
}
```

Prefer `notifyAll` unless you can prove only one kind of waiter exists. `Condition` objects (section 6) offer separate queues.

## 6. ReentrantLock

```java
private final ReentrantLock lock = new ReentrantLock(true);  // fair
private final Condition notEmpty = lock.newCondition();

void put(T x) throws InterruptedException {
    lock.lock();
    try {
        while (count == items.length) notFull.await();
        enqueue(x);
        notEmpty.signal();
    } finally {
        lock.unlock();
    }
}

boolean tryTransfer(Account a, Account b, long amt) throws InterruptedException {
    if (a.lock.tryLock(50, TimeUnit.MILLISECONDS)) {
        try {
            if (b.lock.tryLock(50, TimeUnit.MILLISECONDS)) {
                try { a.debit(amt); b.credit(amt); return true; }
                finally { b.lock.unlock(); }
            }
        } finally { a.lock.unlock(); }
    }
    return false;   // back off, caller retries
}
```

| Feature | `synchronized` | `ReentrantLock` |
|---|---|---|
| Timed/try acquire | No | `tryLock(timeout)` |
| Interruptible acquire | No | `lockInterruptibly()` |
| Fairness | No | Optional |
| Multiple conditions | One (wait set) | `newCondition()` |
| Release | Automatic | Manual in `finally` |
| Diagnostics | Thread dumps | `isLocked`, `getQueueLength` |

[ReentrantLockDemo](examples/ReentrantLockDemo.java) shows `tryLock` and a fair lock.

## 7. ReadWriteLock and StampedLock

- `ReentrantReadWriteLock`: many readers, one writer. Downgrade allowed; upgrade (read → write) deadlocks.
- `StampedLock`: optimistic reads; stamp validated after reading. Not reentrant; no `Condition`.

```java
double distanceFromOrigin(double x, double y) {
    long stamp = sl.tryOptimisticRead();
    double cx = this.x, cy = this.y;               // read fields
    if (!sl.validate(stamp)) {                     // a writer intervened
        stamp = sl.readLock();
        try { cx = this.x; cy = this.y; }
        finally { sl.unlockRead(stamp); }
    }
    return Math.hypot(cx, cy);
}
```

[ReadWriteCacheDemo](examples/ReadWriteCacheDemo.java) demonstrates a read-mostly cache with both approaches.

## 8. Executors

### 8.1 Pool sizing

| Workload | Starting formula | Notes |
|---|---|---|
| CPU-bound | `N_cpu + 1` | Avoid oversubscription |
| I/O-bound (platform) | `N_cpu × (1 + wait/compute)` | Measure wait ratio |
| Blocking, massive concurrency | Virtual threads (JDK 21+) | See the virtual-thread doc |

`Runtime.getRuntime().availableProcessors()` is container-aware in modern JDKs.

### 8.2 ThreadPoolExecutor internals

Submission order: fewer than `corePoolSize` → new thread; queue not full → queue; otherwise up to `maximumPoolSize`; otherwise rejection handler.

```java
ThreadPoolExecutor pool = new ThreadPoolExecutor(
        4, 8,                                   // core, max
        60, TimeUnit.SECONDS,                   // keep-alive for extra threads
        new ArrayBlockingQueue<>(100),          // bounded queue
        new ThreadFactory() { /* named threads */ },
        new ThreadPoolExecutor.CallerRunsPolicy());
```

| Rejection policy | Behaviour | Use when |
|---|---|---|
| `AbortPolicy` (default) | Throws `RejectedExecutionException` | Fail fast |
| `CallerRunsPolicy` | Submitter runs task | Natural back-pressure |
| `DiscardPolicy` | Silently drops | Loss acceptable |
| `DiscardOldestPolicy` | Drops oldest queued | Freshness matters |

**Anti-pattern:** `Executors.newFixedThreadPool` uses an unbounded `LinkedBlockingQueue`; queue grows until OOM. Use explicit bounded queues in services.

### 8.3 Shutdown

```java
pool.shutdown();                               // stop accepting; finish queued
if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
    pool.shutdownNow();                        // interrupt running
}
```

[ExecutorDemo](examples/ExecutorDemo.java) shows named workers, `invokeAll`, and shutdown.

## 9. Fork/Join framework

Work-stealing: each worker has a deque; it pushes and pops from its own end (LIFO, cache-friendly) and idle workers steal from the other end (FIFO, large tasks).

```java
class SumTask extends RecursiveTask<Long> {
    static final int THRESHOLD = 10_000;
    final long[] a; final int lo, hi;
    SumTask(long[] a, int lo, int hi) { this.a = a; this.lo = lo; this.hi = hi; }
    @Override protected Long compute() {
        if (hi - lo <= THRESHOLD) {
            long s = 0; for (int i = lo; i < hi; i++) s += a[i]; return s;
        }
        int mid = (lo + hi) >>> 1;
        SumTask left = new SumTask(a, lo, mid);
        SumTask right = new SumTask(a, mid, hi);
        left.fork();
        return right.compute() + left.join();
    }
}
// ForkJoinPool.commonPool().invoke(new SumTask(arr, 0, arr.length));
```

```mermaid
flowchart TD
    T[Task 0..N] --> S1[split]
    S1 --> L[left: fork]
    S1 --> R[right: compute]
    L --> J[join]
    R --> J
    W2[idle worker] -. steals .-> L
```

**Pitfalls:** blocking inside `compute` starves the common pool; use `ManagedBlocker` or a dedicated pool. Set `THRESHOLD` so tasks are not too small. [ForkJoinSumDemo](examples/ForkJoinSumDemo.java) shows a sequential baseline vs the pool.

## 10. CompletableFuture

```java
CompletableFuture<User> user = CompletableFuture.supplyAsync(() -> fetchUser(id), ioPool);
CompletableFuture<Orders> orders = CompletableFuture.supplyAsync(() -> fetchOrders(id), ioPool);

CompletableFuture<Page> page = user.thenCombine(orders, Page::new)
        .exceptionally(ex -> Page.fallback())
        .orTimeout(2, TimeUnit.SECONDS);       // JDK 9+
```

| Method | Purpose |
|---|---|
| `supplyAsync` / `runAsync` | Start work on executor |
| `thenApply` / `thenCompose` | Transform / flatMap |
| `thenCombine` / `allOf` / `anyOf` | Combine |
| `exceptionally` / `handle` / `whenComplete` | Errors |
| `orTimeout` / `completeOnTimeout` | Timeouts (JDK 9+) |

**Executor choice:** the default `ForkJoinPool.commonPool()` is for CPU work; I/O should use a dedicated pool, otherwise one slow call blocks everything. Use `*Async` variants to control which pool runs the continuation.

**Exceptions:** `join()` throws `CompletionException` wrapping the cause; `get()` throws `ExecutionException`. Check the cause.

[CompletableFutureDemo](examples/CompletableFutureDemo.java) shows composition, combine, exception handling, and timeouts.

## 11. Virtual threads (JDK 21 final)

Cheap, JVM-scheduled threads for blocking I/O. Use `Executors.newVirtualThreadPerTaskExecutor()` or `Thread.ofVirtual().start(r)`. Pitfalls: `synchronized` pins the carrier in JDK 21–23 (use `ReentrantLock` in hot paths), and pooling virtual threads is an anti-pattern. Full detail: [Virtual Threads doc](../VirtualThreads/VirtualThreads.md).

## 12. Structured concurrency (preview)

`StructuredTaskScope` (JDK 21 preview, still preview through JDK 25) treats a group of subtasks as one unit: they all finish or are cancelled together, and failures propagate. Requires `--enable-preview`. Use it when you need the "fan-out and join" pattern; for production use, check the release status for your JDK.

```java
// JDK 21 preview; compile and run with --enable-preview
try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
    var user = scope.fork(() -> fetchUser(id));
    var orders = scope.fork(() -> fetchOrders(id));
    scope.join().throwIfFailed();
    return new Page(user.get(), orders.get());
}
```

## 13. ThreadLocal and ScopedValue

- `ThreadLocal`: per-thread value. Leaks in pools unless `remove()` is called. Each virtual thread has its own copy, so many VTs multiply memory use.
- `ScopedValue` (preview in JDK 21–24, final in JDK 25): immutable, bound for a dynamic scope, cheap with virtual threads and inherited by child structured tasks.

```java
static final ScopedValue<String> USER = ScopedValue.newInstance();
ScopedValue.where(USER, "alice").run(() -> handle());   // JDK 21+ preview
```

## 14. Concurrent collections

| Type | Internals | Use |
|---|---|---|
| `ConcurrentHashMap` | Bins with CAS on empty bin and `synchronized` on head node; tree bins over threshold; resize with forwarding nodes | General concurrent map |
| `CopyOnWriteArrayList` | Copy array on write; snapshot iterator | Read-heavy, few writes (listeners) |
| `ArrayBlockingQueue` | Single lock, two conditions, bounded | Bounded producer/consumer |
| `LinkedBlockingQueue` | Two locks (put/take), optionally bounded | Higher throughput producer/consumer |
| `ConcurrentLinkedQueue` | Lock-free (Michael-Scott), unbounded | Non-blocking queues |
| `PriorityBlockingQueue` | Heap with lock | Priority hand-off |
| `SynchronousQueue` | Direct hand-off, no capacity | `newCachedThreadPool` |

`ConcurrentHashMap` details:
- `get` is lock-free (volatile reads).
- `put` into empty bin uses CAS; collisions lock the bin head.
- `computeIfAbsent` holds a bin lock during the mapping function. Do not do long work or recursive updates inside it (the JDK warns against recursion).
- `size()` is an estimate under concurrent updates; use `mappingCount()` for long counts.

[ConcurrentMapDemo](examples/ConcurrentMapDemo.java) shows counters with `merge`, `computeIfAbsent`, and contention.

## 15. Deadlock, livelock, starvation

```mermaid
flowchart LR
    A[Thread A holds L1] -- wants --> L2[(L2)]
    B[Thread B holds L2] -- wants --> L1[(L1)]
    L1 -. held by .-> A
    L2 -. held by .-> B
```

| Problem | Symptom | Cause | Fix |
|---|---|---|---|
| Deadlock | Threads blocked forever | Circular lock wait | Global lock order, `tryLock` with timeout |
| Livelock | Threads active but no progress | Both retry in lockstep | Randomised back-off |
| Starvation | Some threads never run | Unfair locks, priority, long holders | Fair locks, smaller critical sections |

[DeadlockDemo](examples/DeadlockDemo.java) creates a deadlock and detects it with `ThreadMXBean.findDeadlockedThreads()`. Detection in production: `jstack` reports "Found one Java-level deadlock".

## 16. Interview scenarios (with solutions)

### 16.1 Bounded buffer (wait/notify)

```java
class BoundedBuffer<T> {
    private final Object[] items;
    private int head, tail, count;
    BoundedBuffer(int cap) { items = new Object[cap]; }

    public synchronized void put(T x) throws InterruptedException {
        while (count == items.length) wait();
        items[tail] = x; tail = (tail + 1) % items.length; count++;
        notifyAll();
    }
    @SuppressWarnings("unchecked")
    public synchronized T take() throws InterruptedException {
        while (count == 0) wait();
        T x = (T) items[head]; items[head] = null;
        head = (head + 1) % items.length; count--;
        notifyAll();
        return x;
    }
}
```

### 16.2 Producer-consumer (BlockingQueue)

```java
BlockingQueue<Task> q = new ArrayBlockingQueue<>(100);
Runnable producer = () -> { try { for (Task t : source()) q.put(t); q.put(POISON); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } };
Runnable consumer = () -> { try { for (Task t; (t = q.take()) != POISON; ) handle(t); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } };
```

[ProducerConsumerDemo](examples/ProducerConsumerDemo.java) is the runnable form.

### 16.3 Print odd-even with two threads

```java
class OddEven {
    private int n = 1; private final int max;
    OddEven(int max) { this.max = max; }
    private synchronized void run(boolean odd) {
        while (n <= max) {
            if ((n % 2 == 1) == odd) { System.out.println(Thread.currentThread().getName() + ": " + n++); notifyAll(); }
            else try { wait(); } catch (InterruptedException e) { return; }
        }
        notifyAll();
    }
}
// new Thread(() -> oe.run(true), "odd").start(); new Thread(() -> oe.run(false), "even").start();
```

[OddEvenPrinter](examples/OddEvenPrinter.java) is the runnable version (1–20).

### 16.4 Dining philosophers (lock ordering)

```java
void eat(int i, ReentrantLock[] forks) {
    int a = Math.min(i, (i + 1) % forks.length);
    int b = Math.max(i, (i + 1) % forks.length);   // always acquire lower index first
    forks[a].lock();
    try { forks[b].lock();
        try { eatMeal(i); } finally { forks[b].unlock(); }
    } finally { forks[a].unlock(); }
}
```

Ordering breaks the cycle, so no deadlock.

### 16.5 Thread-safe singleton (holder idiom)

```java
final class Registry {
    private Registry() {}
    private static final class Holder { static final Registry INSTANCE = new Registry(); }
    static Registry get() { return Holder.INSTANCE; }   // JVM class-init guarantees safe publication
}
```

Alternative: enum singleton; double-checked locking only with a `volatile` field.

### 16.6 Rate limiter (token bucket)

```java
final class TokenBucket {
    private final long capacity, refillPerNanos;
    private long tokens; private long last = System.nanoTime();
    TokenBucket(long capacity, double perSecond) {
        this.capacity = capacity; this.refillPerNanos = (long) (1e9 / perSecond);
        this.tokens = capacity;
    }
    synchronized boolean tryAcquire() {
        long now = System.nanoTime();
        tokens = Math.min(capacity, tokens + (now - last) / refillPerNanos);
        last = now;
        if (tokens > 0) { tokens--; return true; }
        return false;
    }
}
```

Note: this simplified bucket loses fractional refill; for production use a precise nanosecond accumulator.

### 16.7 Count with a thread-safe LongAdder

```java
LongAdder hits = new LongAdder();
// many threads: hits.increment();
long total = hits.sum();    // approximate while updates run; exact after joins
```

### 16.8 Parallel fetch with timeout

```java
List<CompletableFuture<String>> calls = urls.stream()
        .map(u -> CompletableFuture.supplyAsync(() -> http(u), io)
                .completeOnTimeout("timeout", 1, TimeUnit.SECONDS))
        .toList();
CompletableFuture.allOf(calls.toArray(CompletableFuture[]::new)).join();
```

### 16.9 Cache with computeIfAbsent (no duplicate loads)

```java
ConcurrentHashMap<String, CompletableFuture<Value>> cache = new ConcurrentHashMap<>();
CompletableFuture<Value> get(String key) {
    return cache.computeIfAbsent(key, k -> CompletableFuture.supplyAsync(() -> load(k), io));
}
```

Caches the future so concurrent callers share one load; remove on failure if you need retries.

### 16.10 Print the same message from N threads in order (semaphore)

```java
Semaphore s1 = new Semaphore(1), s2 = new Semaphore(0);
// thread A: s1.acquire(); print("A"); s2.release();
// thread B: s2.acquire(); print("B"); s1.release();
```

### 16.11 Stop a thread cleanly

```java
Thread t = new Thread(() -> {
    while (!Thread.currentThread().isInterrupted()) { work(); }
});
t.start(); /* later */ t.interrupt();    // blocking calls throw InterruptedException; re-set flag
```

### 16.12 Wait for N tasks with CountDownLatch

```java
CountDownLatch done = new CountDownLatch(n);
for (int i = 0; i < n; i++) pool.execute(() -> { try { work(); } finally { done.countDown(); } });
done.await();
```

### 16.13 Read-mostly configuration (volatile snapshot)

```java
final class Config {
    private volatile Map<String, String> snapshot = Map.of();
    void reload(Map<String, String> fresh) { snapshot = Map.copyOf(fresh); }   // immutable publish
    String get(String k) { return snapshot.get(k); }
}
```

### 16.14 Bank transfer with consistent lock order

```java
void transfer(Account from, Account to, long amt) {
    Account first = from.id < to.id ? from : to;
    Account second = first == from ? to : from;
    synchronized (first) { synchronized (second) { from.debit(amt); to.credit(amt); } }
}
```

### 16.15 Pipeline with bounded parallelism (Semaphore)

```java
Semaphore permits = new Semaphore(10);
void submit(Runnable r) throws InterruptedException {
    permits.acquire();
    pool.execute(() -> { try { r.run(); } finally { permits.release(); } });
}
```

### 16.16 Detect deadlock at runtime

```java
ThreadMXBean mx = ManagementFactory.getThreadMXBean();
long[] ids = mx.findDeadlockedThreads();   // null if none
```

[DeadlockDemo](examples/DeadlockDemo.java) uses this.

## 17. Best practices

1. Prefer immutable objects and confinement over locking.
2. Keep critical sections small; never call unknown code while holding a lock.
3. Use `java.util.concurrent` before hand-rolled wait/notify.
4. Always `finally { unlock(); }` with explicit locks.
5. Restore the interrupt flag when catching `InterruptedException`.
6. Name threads and pools for diagnosis.
7. Bound queues and set rejection policies.
8. Use a global lock order when acquiring multiple locks.
9. Prefer `LongAdder` for high-contention counters.
10. Keep `volatile` for single-writer flags and publication.
11. Test with stress and tools (jcstress for memory-model issues).

## 18. Anti-patterns

| Anti-pattern | Problem | Fix |
|---|---|---|
| `Thread.stop()` | Unsafe, deprecated | Interrupt |
| Double-checked locking without volatile | Broken publication | Holder idiom or volatile |
| Sleep to "wait" for a thread | Flaky | Latches, futures |
| `synchronized` on a String literal or boxed value | Shared unrelated locks | Private final lock object |
| Unbounded `newFixedThreadPool` queue | OOM | Bounded `ThreadPoolExecutor` |
| Blocking I/O in `ForkJoinPool.commonPool()` | Starvation | Dedicated pool |
| Ignoring `InterruptedException` | Lost cancellation | Re-interrupt |
| `size()` for decisions on concurrent map | Race | Atomic operations |
| `ThreadLocal` in pooled threads without `remove` | Leaks | `remove` in finally |

## 19. Benchmarks (indicative)

> Indicative, from the examples on a 12-logical-CPU Windows machine, JDK 21.0.2; results vary.

| Example | Observation |
|---|---|
| `SynchronizedCounter` (4 threads × 1M) | Unsafe plain `long++` loses about 0.7M increments (≈3.29M of 4M); `synchronized` about 126 ms; `AtomicLong` about 40 ms |
| `ForkJoinSumDemo` | Parallel sum faster than sequential for large arrays; gain depends on threshold |
| `DeadlockDemo` | Deadlock detected by `ThreadMXBean` within the timeout |
| `ConcurrentMapDemo` | Merge-based counters outperform external synchronization |

## 20. FAQ

1. **Is `volatile` enough for `count++`?** No; it is read-modify-write. Use atomics or locks.
2. **Difference between `wait` and `sleep`?** `wait` releases the monitor; `sleep` does not.
3. **Why loop around `wait`?** Spurious wakeups and condition re-check.
4. **`notify` vs `notifyAll`?** `notify` wakes one; prefer `notifyAll` unless proven safe.
5. **What does `tryLock` solve?** It avoids deadlock by backing off.
6. **What is a fair lock?** FIFO acquisition order; lower throughput.
7. **When use `StampedLock`?** Read-mostly data with short reads; optimistic reads.
8. **Why not upgrade read to write in `ReentrantReadWriteLock`?** It deadlocks.
9. **What is pool sizing for CPU-bound?** About `N_cpu + 1`.
10. **What does `CallerRunsPolicy` do?** Backpressure: caller runs the task.
11. **Why `shutdown` then `awaitTermination`?** Graceful stop, then force.
12. **What is work-stealing?** Idle threads steal tasks from others' deques.
13. **Why `fork` then `compute` then `join`?** Overlap work and avoid idle waiting.
14. **Why avoid blocking in `commonPool`?** It starves other tasks.
15. **`thenApply` vs `thenCompose`?** Map vs flatMap.
16. **Which thread runs `thenApply` callbacks?** The completing thread, or the caller if already complete.
17. **`join` vs `get`?** `join` throws unchecked `CompletionException`.
18. **What is `orTimeout`?** Completes exceptionally after a timeout (JDK 9+).
19. **What is a virtual thread?** A JVM-scheduled thread mounted on a carrier.
20. **Does `synchronized` pin virtual threads?** Yes in JDK 21–23.
21. **What is `ScopedValue` for?** Immutable context passing for scopes.
22. **Why is `ThreadLocal` costly with millions of VTs?** One copy per thread.
23. **How does `ConcurrentHashMap.get` avoid locks?** Volatile reads of nodes.
24. **Why does `computeIfAbsent` need care?** It locks a bin during the function.
25. **When to use `CopyOnWriteArrayList`?** Many reads, rare writes, snapshot iteration.
26. **Difference between `ArrayBlockingQueue` and `LinkedBlockingQueue`?** One lock vs two; bounded in both if configured.
27. **What is `SynchronousQueue`?** Zero-capacity hand-off.
28. **What is `ConcurrentLinkedQueue`?** Lock-free unbounded queue.
29. **What is a deadlock's four conditions?** Mutual exclusion, hold-and-wait, no preemption, circular wait.
30. **How to prevent deadlock?** Lock ordering, timeouts, fewer locks.
31. **What is livelock?** Threads keep reacting to each other without progress.
32. **What is starvation?** A thread is never scheduled or never gets the lock.
33. **What is a race condition vs data race?** Race is logic-level; data race is an unsynchronized conflicting access.
34. **What is `happens-before`?** A partial order guaranteeing visibility and ordering.
35. **Does `final` guarantee visibility?** Yes, if correctly constructed (no `this` leak).
36. **What is safe publication?** Using final fields, volatile, locks, or static init.
37. **What is `Thread.interrupted()`?** Returns and clears the flag.
38. **Why re-interrupt?** So callers see the cancellation.
39. **What is `CountDownLatch` vs `CyclicBarrier`?** One-shot vs reusable.
40. **What is `Phaser`?** Flexible reusable barrier with registration.
41. **What is `Semaphore` used for?** Bounding concurrent access.
42. **What is `Exchanger`?** Two-thread data swap.
43. **What is `LongAdder`?** Striped counter for high contention.
44. **Why is `AtomicInteger` sometimes slower?** CAS contention on one cell.
45. **What is ABA?** A value changes A→B→A so CAS succeeds wrongly; use `AtomicStampedReference`.
46. **What is `ThreadPoolExecutor` queue order?** Core threads first, then queue, then max threads.
47. **Why does `Executors.newCachedThreadPool` risk OOM?** Unbounded thread creation.
48. **What is `ForkJoinPool` parallelism default?** Available processors minus one.
49. **What is `invokeAny`?** Returns the first successful result, cancels others.
50. **What is `Future.cancel(true)`?** Interrupts the running task.
51. **How to handle exceptions in `execute` vs `submit`?** `submit` captures in the Future; `execute` goes to the uncaught handler.
52. **What is `ThreadFactory` for?** Naming, daemon flags, uncaught handlers.
53. **What is `daemon` thread?** Does not keep the JVM alive.
54. **What does `Thread.setPriority` do?** A hint; avoid relying on it.
55. **What is a memory fence?** Barrier preventing reordering; `VarHandle` fences.
56. **What is `VarHandle` for?** Fine-grained atomic and ordered access to fields.
57. **What is false sharing?** Unrelated variables on one cache line; use padding (`@Contended`) or separate objects.
58. **Why `ConcurrentHashMap` over `Collections.synchronizedMap`?** Finer concurrency and lock-free reads.
59. **What is `Collections.synchronizedList` iteration issue?** Must synchronize manually while iterating.
60. **What is `BlockingQueue.offer` vs `put`?** Non-blocking vs blocking.
61. **How does `poll(timeout)` help?** Bounded waiting in consumers.
62. **What is a poison pill?** A sentinel that tells consumers to stop.
63. **What is a thread-safe singleton?** Holder idiom or enum.
64. **Why is double-checked locking tricky?** Without volatile, partially constructed objects can be seen.
65. **What is a spin lock?** Busy-wait lock; useful only for very short holds.
66. **What is `Thread.onSpinWait`?** Hint to the CPU in spin loops (JDK 9+).
67. **What is lock coarsening?** The JIT merges adjacent lock regions.
68. **What is lock elision?** The JIT removes locks on non-escaping objects.
69. **What is lock inflation?** Upgrading from lightweight to heavyweight monitor under contention.
70. **What is `CompletableFuture` cancellation?** `cancel` completes exceptionally; it does not stop the running work.
71. **What is `StructuredTaskScope`?** Preview API for grouped subtasks with joined lifetimes.
72. **What is a `ReadWriteLock` writer starvation?** Continuous readers can delay writers unless fair.
73. **What is `Condition.await` requirement?** Must hold the lock.
74. **What is `Thread.join`?** Waits for termination; establishes happens-before.
75. **What is the default stack size for threads?** Platform dependent (1 MB typical on 64-bit).

## 21. References

- JLS Chapter 17: Threads and Locks: https://docs.oracle.com/javase/specs/jls/se21/html/jls-17.html
- Brian Goetz et al., *Java Concurrency in Practice* (2006)
- Doug Lea, `java.util.concurrent` design notes
- Javadoc: `java.util.concurrent`, `ForkJoinPool`, `CompletableFuture`, `StructuredTaskScope`
- JEP 444 (virtual threads), JEP 453 (structured concurrency preview), JEP 491 (synchronize without pinning, JDK 24)
- jcstress: https://github.com/openjdk/jcstress
- Local: [JVM Deep Dive](../JVM/JVM-Deep-Dive.md) · [Virtual Threads](../VirtualThreads/VirtualThreads.md)

## 22. Diagrams usage

This document uses Mermaid for: thread lifecycle state diagram, happens-before, deadlock cycle, fork/join split-steal, and lock ordering. Add new ` ```mermaid ` blocks for any new state machine or flow.

## 23. Summary

Prefer high-level `java.util.concurrent` building blocks, keep shared state small or immutable, bound every queue, and verify with deadlock detection, thread dumps, and stress tests.
