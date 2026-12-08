# Virtual Threads (Project Loom) — Deep Dive

> Status: **final in JDK 21** (JEP 444). Examples in this folder require `--release 21` or later.
> Companion examples: [`examples/`](examples/). Related: [Multithreading Masterclass](../Multithreading/Multithreading-Masterclass.md), [JVM Deep Dive](../JVM/JVM-Deep-Dive.md).

---

## 1. Why virtual threads exist

Platform threads map 1:1 to OS threads. Each costs roughly 1 MB of reserved native stack (configurable with `-Xss`/`ThreadStackSize`), kernel scheduling overhead, and context-switch cost. A server that handles a request per thread is limited to a few thousand concurrent requests before memory and scheduling dominate, even though most of that time is spent *waiting* on I/O.

Virtual threads are JVM-scheduled threads. Millions can exist; a blocking call parks only the virtual thread, and its carrier OS thread is free to run something else. The programming model stays **thread-per-request, blocking code**, which is easy to read, debug and profile.

## 2. Core concepts

| Term | Meaning |
|---|---|
| Virtual thread | `java.lang.Thread` instance whose `isVirtual()` is true. Its stack is stored on the heap as stack chunks when unmounted. |
| Carrier thread | A platform thread from the scheduler pool that runs a virtual thread while it is *mounted*. |
| Continuation | The suspended computation (stack + program counter) of a virtual thread. `jdk.internal.vm.Continuation` is the internal primitive. |
| Mount / unmount | Mounting copies the frames back onto the carrier stack (lazily, a few frames at a time); unmounting (yielding) copies them to heap stack chunks. |
| Scheduler | A `ForkJoinPool` in **asynchronous (FIFO) mode**, parallelism = `Runtime.availableProcessors()`, configurable via `jdk.virtualThreadScheduler.parallelism` and `...maxPoolSize` (default 256). |
| Pinning | A virtual thread cannot unmount, so it blocks its carrier. Causes in JDK 21–23: `synchronized` blocks/methods and native frames on the stack. |

## 3. Architecture

```mermaid
flowchart LR
    subgraph Heap
        VT1[VirtualThread A<br/>stack chunks]
        VT2[VirtualThread B<br/>stack chunks]
        VT3[VirtualThread C<br/>stack chunks]
    end
    subgraph Scheduler["ForkJoinPool (FIFO, parallelism = cores)"]
        C1[Carrier 1]
        C2[Carrier 2]
    end
    VT1 -- mounted --> C1
    VT2 -- mounted --> C2
    VT3 -. queued / unmounted .- Heap
    C1 -. runs .-> OS1((OS thread))
    C2 -. runs .-> OS2((OS thread))
```

### Lifecycle of a blocking call

```mermaid
sequenceDiagram
    participant VT as Virtual thread
    participant CT as Carrier thread
    participant IO as Socket / Lock / Sleep
    VT->>CT: mounted, running app code
    VT->>IO: read() / sleep() / lock.lock()
    Note over VT,IO: JDK-aware blocking op
    VT->>CT: yield: copy frames to heap, unmount
    CT->>CT: picks next runnable virtual thread
    IO-->>VT: readiness / timeout / unlock (scheduled as runnable)
    CT->>VT: remount (lazy copy of frames back)
    VT->>VT: continues after the call
```

### Which operations unmount?

| Operation | Unmounts? | Notes |
|---|---|---|
| `Thread.sleep`, `join`, `Object.wait`* | Yes | *`Object.wait` pins if inside `synchronized` on JDK 21–23 (see pinning) |
| `java.util.concurrent` locks, `BlockingQueue`, `Future.get` | Yes | Park via `LockSupport` |
| `java.net` sockets, `HttpClient`, `java.nio` channels | Yes | Implemented on non-blocking poller internally |
| `synchronized` block waiting for monitor | **Pins** (JDK 21–23) | Blocks the carrier |
| File I/O (`java.io.File*`, `RandomAccessFile`) | Compensates | Scheduler temporarily grows the pool (`maxPoolSize`) |
| `Thread.sleep` inside `synchronized` | **Pins** | Diagnose with `-Djdk.tracePinnedThreads=full` |
| Native method / foreign frame on stack | Pins | JNI callbacks etc. |

## 4. Creating virtual threads

```java
Thread vt = Thread.ofVirtual().name("worker-", 0).start(task);   // named factory
Thread.startVirtualThread(task);                                 // shortcut
Thread.Builder.OfVirtual b = Thread.ofVirtual().name("req-", 1); // reusable builder
try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
    exec.submit(() -> handle(request));                          // one VT per task
}                                                                // close() awaits completion
```

Rules of thumb:
- Virtual threads are **daemon** threads, always. Do not pool them. Create one per task.
- Do not cache them in a `ThreadLocal`-heavy design without care: memory is per-thread, so millions of entries leak like any other object graph.
- Keep thread names only for diagnostics; they are cheap but not free.

## 5. Pinning in depth

### 5.1 Why `synchronized` pins (JDK 21–23)

The JVM's monitor implementation records ownership on the platform thread's native stack. When a virtual thread blocks inside a monitor, unmounting would lose that native context, so the JVM keeps the carrier blocked instead. JEP 491 (JDK 24) reworked monitors so that a virtual thread can unmount while holding a monitor, removing this class of pinning.

### 5.2 Diagnosing pinning

```bash
java -Djdk.tracePinnedThreads=full -cp out PinningDemo
```

`full` prints the stack of each pinned carrier at the point the virtual thread tried to block. `short` prints only the first frame in user code. Also useful: JFR event `jdk.VirtualThreadPinned` (threshold configurable) and `jcmd <pid> Thread.dump_to_file -format=json` (JDK 21+ thread dump includes virtual threads).

### 5.3 Fixing pinning

```java
// Before (pins on JDK 21-23 when the sleep/IO runs inside the monitor)
synchronized (lock) {
    result = httpClient.send(request, handler);
}

// After: a ReentrantLock does not pin
private final ReentrantLock lock = new ReentrantLock();
lock.lock();
try {
    result = httpClient.send(request, handler);
} finally {
    lock.unlock();
}
```

Preferred fix: narrow the synchronized region to memory-only work, and do I/O outside it.

### 5.4 Compensation for pinning

`jdk.virtualThreadScheduler.maxPoolSize` (default 256) lets the scheduler add carriers temporarily when a blocking file operation would otherwise starve it. It does not cover pinned `synchronized` blocks. Do not raise parallelism to "fix" pinning; that hides the problem and wastes CPU.

## 6. Scheduler and carriers

| Setting | Default | Purpose |
|---|---|---|
| `jdk.virtualThreadScheduler.parallelism` | `availableProcessors()` | Target number of carriers |
| `jdk.virtualThreadScheduler.maxPoolSize` | 256 | Upper bound when compensating for blocked carriers |
| `jdk.virtualThreadScheduler.minRunnable` | parallelism / 2 | Minimum runnable carriers kept |

The scheduler is a `ForkJoinPool` in FIFO mode, so virtual threads are scheduled roughly in the order they became runnable. Work-stealing still applies across carriers.

## 7. Migrating from thread pools

| Before | After | Notes |
|---|---|---|
| `Executors.newFixedThreadPool(200)` for blocking I/O | `Executors.newVirtualThreadPerTaskExecutor()` | Remove the artificial limit; use a **semaphore** for backend capacity |
| `ThreadPoolExecutor` queue as back-pressure | `Semaphore` / rate limiter | Pools limited concurrency by thread count; with VTs you must limit *resources* explicitly |
| `ThreadLocal` caches of expensive objects | Pass objects explicitly or use `ScopedValue` | Millions of VTs multiply per-thread caches |
| `synchronized` around I/O | `ReentrantLock` or narrower critical section | Avoid pinning on JDK 21–23 |
| CPU-bound parallel tasks | `ForkJoinPool` / parallel streams | VTs do not add CPU throughput |

Spring Boot 3.2+ can enable VTs for the servlet container with `spring.threads.virtual.enabled=true`. Check connection pool sizes (JDBC) because the thread count is no longer the limit.

## 8. When NOT to use virtual threads

- CPU-bound work with no blocking: no benefit; use a fixed pool sized to cores.
- Code that holds `synchronized` across long blocking calls on JDK 21–23 and cannot be changed.
- Code relying on `ThreadLocal` for large caches or on thread identity for locking.
- Latency-critical systems where you need explicit thread priorities or affinity.
- Workloads already fully async (reactive) with a small fixed event-loop model; the benefit is smaller.

## 9. Virtual threads vs reactive (WebFlux / Reactor / Vert.x)

| Dimension | Virtual threads | Reactive |
|---|---|---|
| Programming model | Blocking, sequential code | Operators, `Mono`/`Flux`, callbacks |
| Stack traces | Full, meaningful | Fragmented by async hops |
| Debugging / profiling | Standard tools | Specialized (checkpoints, reactor debug agent) |
| Backpressure | Explicit (semaphores, queues) | Built into the streams model |
| Streaming / infinite flows | Awkward | Natural |
| Library ecosystem | Works with all blocking libraries (JDBC, etc.) | Needs non-blocking drivers |
| Memory per concurrent task | Stack chunk (grows with depth) | Small object graph |
| Ceiling | Limited by downstream, not threads | Limited by event loop design |

Both reach similar throughput for I/O-bound services. Virtual threads win on developer productivity and compatibility; reactive wins on streaming, backpressure and fine-grained composition.

## 10. Benchmarks (indicative)

> The numbers below are **indicative only**, measured on a developer laptop (12 logical CPUs, Windows, JDK 21.0.2) with `VirtualVsPlatformBenchmark` (10,000 tasks, each sleeping 50 ms). Your results will differ. Always benchmark your own workload with JMH and realistic I/O.

| Scenario | Platform pool (200 threads) | Virtual per-task | Ratio |
|---|---|---|---|
| 10,000 blocking tasks, 50 ms each (warm) | ~3.1 s | ~0.1–0.3 s | ~10–40x |
| 100,000 tasks sleeping 1 s (`MillionThreadsDemo`) | not feasible with 100k OS threads | ~4.5 s total | — |
| 64 tasks, 100 ms `synchronized` pinned (`PinningDemo`) | ~670 ms | ~115 ms (ReentrantLock) | pinning cost visible |

Memory: a parked virtual thread's footprint is typically a few hundred bytes to a few KB plus its stack depth, versus about 1 MB reserved for a platform thread.

## 11. Best practices

1. Use `Executors.newVirtualThreadPerTaskExecutor()` and close it with try-with-resources.
2. Bound downstream concurrency with `Semaphore` or rate limiters, not thread counts.
3. Do not pool virtual threads.
4. Avoid `synchronized` around blocking calls on JDK 21–23; prefer `ReentrantLock`.
5. Test with `-Djdk.tracePinnedThreads=full` in CI for critical paths.
6. Keep `ThreadLocal` usage small; prefer explicit parameters or `ScopedValue`.
7. Watch JDBC connection pool and HTTP client limits; they become the new bottleneck.
8. Use JFR (`jdk.VirtualThreadStart`, `jdk.VirtualThreadEnd`, `jdk.VirtualThreadPinned`) for monitoring.
9. Do not use `Thread.getAllStackTraces()`-style loops that assume small thread counts.
10. Keep CPU-bound work on a platform pool sized to cores.

## 12. Anti-patterns

| Anti-pattern | Why it hurts | Fix |
|---|---|---|
| `newFixedThreadPool` of virtual threads | Defeats the model; VTs are cheap, the limit is artificial | Use per-task executor + semaphores |
| `synchronized` + `Thread.sleep` / HTTP call | Pins a carrier, starves the scheduler | Narrow lock scope or `ReentrantLock` |
| `ThreadLocal<ExpensiveObject>` per request | Per-VT objects multiply memory | Pool the resource or pass explicitly |
| Assuming a VT is a platform thread (`Thread.currentThread().getName()` identity, priorities) | Priorities are ignored | Design without thread identity |
| Using VTs for CPU-bound tight loops | No gain; more context overhead | Use `ForkJoinPool` / parallel streams |
| Unbounded fan-out to a database | Overloads DB | Semaphore sized to DB pool |

## 13. Structured concurrency (preview)

`StructuredTaskScope` (JEP 453 in JDK 21, revised in 22, 23, 24, 25) groups subtasks so that their lifetimes are bounded by a scope. It is **preview** in JDK 21–25 and requires `--enable-preview`. Its API has changed between previews; treat code as experimental.

```java
// JDK 21+ with --enable-preview (preview API, subject to change)
try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
    Subtask<User> user = scope.fork(() -> fetchUser(id));
    Subtask<Orders> orders = scope.fork(() -> fetchOrders(id));
    scope.join().throwIfFailed();
    return new Profile(user.get(), orders.get());
}
```

Check the current status for your JDK before using it in production.

## 14. Diagrams usage

The diagrams above show: (1) the scheduler/carrier relationship, (2) the mount/unmount sequence on a blocking call. When extending this doc, add diagrams for pinning decision trees and migration paths using the same `mermaid` fences.

```mermaid
flowchart TD
    A[Blocking call inside synchronized?] -->|yes, JDK 21-23| P[Pinned: carrier blocked]
    A -->|no| U[Unmounts: carrier freed]
    P --> F[Replace with ReentrantLock or narrow region]
```

## 15. FAQ

1. **Are virtual threads faster than platform threads?** Not per operation. They win when throughput is limited by waiting on blocked threads.
2. **Do I need to change my code?** Not necessarily; blocking code works. Replace pools with per-task executors where appropriate.
3. **Does `Thread.sleep` pin?** No, unless inside a pinned `synchronized` block.
4. **What about `ThreadLocal`?** Works, but each VT has its own copy; watch memory.
5. **How many can I create?** Millions, bounded by heap and downstream limits.
6. **Can I set priority?** Ignored for virtual threads.
7. **How do I see them in a thread dump?** `jcmd <pid> Thread.dump_to_file -format=json file.json` or `jstack` on JDK 21+ (carrier and VT frames).
8. **Do they help CPU-bound code?** No.
9. **Are they daemon threads?** Yes, always.
10. **Can I use `synchronized` in libraries?** Yes, but avoid blocking inside it on JDK 21–23.
11. **Is `ReentrantLock` safe with VTs?** Yes; it does not pin.
12. **What does `Executors.newVirtualThreadPerTaskExecutor` return?** An `ExecutorService` that starts one VT per submitted task.
13. **Why does my DB pool time out now?** More concurrent requests reach it; size the pool and add semaphores.
14. **Does JFR support VTs?** Yes: `jdk.VirtualThreadStart/End/Pinned/SubmitFailed`.
15. **What is a continuation?** The suspended state of a VT, stored in heap stack chunks.
16. **Can a VT run on any carrier?** Yes; it may migrate between carriers after unmounting.
17. **Is `ThreadLocal` inherited to child VTs?** Only with `InheritableThreadLocal`, which copies at creation.
18. **Do virtual threads require `--enable-preview`?** No in JDK 21+ (final).
19. **Do VTs change `Future` semantics?** No.
20. **What is `jdk.tracePinnedThreads`?** A diagnostic property that prints stacks of pinned carriers.

## 16. JVM interview questions (virtual threads focus)

Format: question, then answer. At least 60 are listed below to cover the topic thoroughly.

1. **What is a virtual thread?** A JVM-scheduled thread that runs on a carrier thread only while mounted; it is cheap to create and block.
2. **What is a carrier thread?** A platform thread from the scheduler pool that executes virtual threads.
3. **What is a continuation?** The suspended stack and program counter of a virtual thread, saved when it unmounts.
4. **Where are unmounted stacks stored?** On the Java heap as stack chunk objects.
5. **What does "mount" mean?** Attaching a VT's frames to a carrier so it can execute.
6. **What does "unmount" mean?** Yielding the carrier by copying the VT's frames to the heap.
7. **Why is unmounting cheap?** Frames are copied lazily and only as needed on remount.
8. **What is the default scheduler?** A `ForkJoinPool` in asynchronous (FIFO) mode.
9. **What is the default parallelism?** `Runtime.availableProcessors()`.
10. **What is `jdk.virtualThreadScheduler.maxPoolSize`?** The maximum number of carriers the scheduler may grow to, default 256.
11. **What is pinning?** A VT that cannot unmount while blocked, so its carrier blocks.
12. **Which constructs pin on JDK 21–23?** `synchronized` blocks/methods that block inside, and native frames.
13. **How does JEP 491 change this?** In JDK 24 a VT can unmount while holding a monitor.
14. **How do you diagnose pinning?** `-Djdk.tracePinnedThreads=full` or JFR `jdk.VirtualThreadPinned`.
15. **Does `ReentrantLock` pin?** No.
16. **Does `Thread.sleep` pin?** No, unless inside a pinned monitor.
17. **Do file I/O operations pin?** They are compensated by temporarily expanding the scheduler.
18. **Should I pool virtual threads?** No.
19. **Are virtual threads daemon?** Yes, always.
20. **Can I set a priority?** It has no effect.
21. **How do I create one?** `Thread.ofVirtual().start(r)` or `Thread.startVirtualThread(r)`.
22. **What is `newVirtualThreadPerTaskExecutor`?** An executor that starts one VT per task.
23. **Why use try-with-resources on that executor?** `close()` waits for all submitted tasks.
24. **How big is a VT's memory footprint?** Hundreds of bytes to a few KB plus stack depth.
25. **How big is a platform thread's stack reservation?** Typically 1 MB (configurable).
26. **Why are VTs good for I/O-bound services?** Blocking parks only the VT; the carrier serves others.
27. **Why are VTs bad for CPU-bound work?** No additional cores; overhead without benefit.
28. **What about `ThreadLocal`?** Each VT has its own copy; millions of copies can use lots of memory.
29. **What is `ScopedValue`?** An immutable, scoped alternative to ThreadLocal for passing context down a call tree (preview in 21–22; final in JDK 25).
30. **What is structured concurrency?** Scoping subtasks to a parent so lifetimes and errors are managed together.
31. **Is `StructuredTaskScope` final?** No, it is still preview in JDK 21–25.
32. **How do VTs affect GC?** More stack chunks on the heap; GC roots include mounted stacks.
33. **How do VTs interact with JIT?** Compiled code runs on carriers as usual.
34. **Can VTs starve each other?** Only if they pin or run CPU-bound loops that never yield.
35. **Does a CPU-bound loop yield?** No; there are no implicit safepoint yields for scheduling.
36. **How do you limit concurrency to a DB?** A `Semaphore` or the connection pool size.
37. **How do you find VT leaks?** Thread dumps (JSON), JFR, heap dumps (VT stack chunks show as objects).
38. **Does `synchronized` plus `wait()` pin?** Yes on JDK 21–23 when `wait` is inside `synchronized` (the monitor is held).
39. **What does `jstack` show for VTs?** JDK 21+ includes virtual threads in JSON thread dumps.
40. **Is `Thread.currentThread()` the VT?** Yes, from the VT's perspective.
41. **What is the carrier identity?** Visible in the stack dumps via `ForkJoinPool-1-worker-N`.
42. **Can you run VTs on a custom scheduler?** Not with public APIs in JDK 21 (internal only).
43. **What is `jdk.virtualThreadScheduler.parallelism`?** The target number of carriers.
44. **How do VTs affect `Object.wait()`?** Unmount normally unless pinned by monitor ownership (JDK 21–23).
45. **Do VTs affect JNI?** Native frames pin the carrier.
46. **Do VTs change thread interruption?** No; `interrupt` still works on blocking calls.
47. **What happens when a VT is interrupted during sleep?** It throws `InterruptedException` as usual.
48. **What is `Thread.Builder`?** The API for creating platform or virtual threads with names and other attributes.
49. **Is `Thread.ofVirtual().name("x", 0)` valid?** Yes; it creates numbered names x0, x1, ...
50. **Can VTs be used with `CompletableFuture`?** Yes; supply a VT executor.
51. **Are there limits on the number of VTs?** Heap and downstream capacity; no fixed OS limit.
52. **What is the JDK 21 status of VTs?** Final (JEP 444).
53. **What changed in JDK 22-23 for VTs?** Scheduler and diagnostics improvements; pinning still present.
54. **What is "compensation" in the scheduler?** Temporarily adding carriers when a pinned or blocking native op would otherwise starve progress.
55. **Why not use `synchronized` for simplicity in VT code?** It pins on JDK 21–23 when blocking inside it.
56. **How does HttpClient behave with VTs?** Blocking `send` unmounts the VT.
57. **Does Spring use VTs?** Spring Boot 3.2+ supports them via configuration.
58. **What is the difference between concurrency and parallelism here?** VTs increase concurrency (many waiting tasks); parallelism is bounded by cores.
59. **When would you choose reactive over VTs?** Streaming, backpressure-heavy pipelines, or when the ecosystem is already reactive.
60. **How do VTs affect latency?** Scheduling adds small overhead; tail latency depends on downstream and GC.
61. **Do VTs need `-Xss` tuning?** Stack depth limits still apply per VT; default VT stack limits follow the platform defaults.
62. **Can a VT run `synchronized` safely?** Yes, correctness is unaffected; only pinning is a concern.
63. **How do you test VT code?** Use JUnit with `newVirtualThreadPerTaskExecutor`, and check for pinning with the trace flag.
64. **What is a stack chunk?** A heap object holding a segment of a VT's frames.
65. **What is lazy copy on remount?** Only a few frames are copied back initially; more are copied on return.
66. **What is `Thread.yield()` for VTs?** It yields the carrier and reschedules the VT.
67. **Can VTs reach the same carrier simultaneously?** No, a carrier runs one VT at a time.
68. **What happens at JVM exit with VTs running?** Daemon threads do not keep the JVM alive.
69. **Why use `Semaphore` with VTs?** It bounds concurrency to protect downstreams.
70. **What is the best first step to migrate?** Replace the request executor with a per-task VT executor, then add limits and fix pinning.

## 17. References

- JEP 444: Virtual Threads (JDK 21): https://openjdk.org/jeps/444
- JEP 491: Synchronize Virtual Threads without Pinning (JDK 24): https://openjdk.org/jeps/491
- JEP 453: Structured Concurrency (Preview, JDK 21): https://openjdk.org/jeps/453
- JEP 506: Scoped Values (JDK 25): https://openjdk.org/jeps/506
- Oracle docs: Virtual Threads (JDK 21): https://docs.oracle.com/en/java/javase/21/core/virtual-threads.html
- Ron Pressler, "Loom" talks and the Loom wiki on OpenJDK.
- Related local docs: [Multithreading Masterclass](../Multithreading/Multithreading-Masterclass.md).

## 18. Summary

Virtual threads make blocking code scalable by unmounting blocked tasks from carrier threads. Use per-task executors, bound downstream resources explicitly, avoid pinning on JDK 21–23, and measure with real workloads.
