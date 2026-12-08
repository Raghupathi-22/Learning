# Java 17 vs Java 21

> **Benchmark disclaimer.** All performance and memory numbers in this document are **INDICATIVE ONLY**. They are rough ranges from general experience and published claims, and were **not measured in this repository**. Methodology for reproducing them: fixed hardware, fixed heap, identical workload, at least 5 minutes of warm-up, median of 5 runs, JMH for microbenchmarks, GC logs enabled. Virtual-thread results depend heavily on whether the workload is blocking I/O.

## Feature comparison

| Area | Java 17 (LTS) | Java 21 (LTS) |
|---|---|---|
| Virtual threads | Not available | Final (JEP 444) |
| Pattern matching for `switch` | Not available | Final (JEP 441) |
| Record patterns | Not available | Final (JEP 440) |
| Sequenced collections | Not available | Final (JEP 431) |
| Generational ZGC | Not available | Final (JEP 439) |
| String templates | Not available | Preview (JEP 430) |
| Unnamed patterns and variables | Not available | Preview (JEP 443) |
| Scoped values | Not available | Preview (JEP 446) |
| Structured concurrency | Not available | Preview (JEP 453) |
| Foreign Function & Memory API | Incubator (JEP 412) | Third preview (JEP 442) |
| Vector API | Incubator | Incubator |

## Performance comparison (INDICATIVE)

| Metric | Java 17 | Java 21 | Notes |
|---|---|---|---|
| Blocking I/O, 10k concurrent requests | Thread pool limited | Virtual threads scale | Gain depends on I/O waiting share |
| CPU-bound throughput | Baseline | ~0-5% higher | JIT improvements |
| GC pause (large heap) | ZGC low-ms | Generational ZGC lower CPU cost | Gains from fewer young-gen scans |
| Startup | Baseline | Similar | |

## Memory comparison

- A platform thread reserves a stack of roughly 1 MB by default; a virtual thread's stack lives on the heap and grows as needed. Thousands of virtual threads cost far less memory than thousands of platform threads.
- Generational ZGC reduces the cost of collecting short-lived objects, which lowers heap headroom requirements in many services.
- Sequenced collections and record patterns do not change memory layout.

## Concurrency comparison

| Aspect | Java 17 | Java 21 |
|---|---|---|
| Thread per request | Pooled platform threads | Virtual thread per task (`Executors.newVirtualThreadPerTaskExecutor()`) |
| Blocking calls | Consume a platform thread | Unmount the virtual thread while waiting |
| Structured concurrency | Not available | Preview; scopes bound subtask lifetimes |
| Context propagation | `ThreadLocal` | `ScopedValue` (preview) for immutable, bounded context |
| Pinning | N/A | Pinning inside `synchronized` in 21 (fixed in later releases) |

## Use cases

- **Java 17:** stable production systems that do not need virtual threads; legacy Spring Boot 3 apps.
- **Java 21:** high-concurrency I/O services (API gateways, aggregators), modern pattern-matching domain code, LTS target for new greenfield work.

## Migration checklist (17 to 21)

- [ ] Replace thread pools for blocking I/O with `Executors.newVirtualThreadPerTaskExecutor()` where profiling shows thread starvation.
- [ ] Remove `synchronized` around long blocking calls on hot paths, or use `ReentrantLock`, to avoid pinning.
- [ ] Replace `ThreadLocal` context with `ScopedValue` only after preview is accepted in your team's policy.
- [ ] Update framework versions (Spring Boot 3.2+ supports virtual threads).
- [ ] Check libraries for `ThreadLocal`-heavy designs that conflict with virtual thread counts.
- [ ] Re-run load tests; compare p99 latency and memory.
- [ ] Use `--enable-preview` only for code you accept may change.

## Code diff examples

**Executor for blocking I/O**

```java
// Java 17
ExecutorService pool = Executors.newFixedThreadPool(200);
Future<String> f = pool.submit(() -> callRemote());

// Java 21
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
    Future<String> f = executor.submit(() -> callRemote());
}
```

**Switch with patterns**

```java
// Java 17
static String describe(Object o) {
    if (o instanceof Integer i) return "int " + i;
    if (o instanceof String s) return "string " + s;
    return "other";
}

// Java 21
static String describe(Object o) {
    return switch (o) {
        case Integer i when i > 0 -> "positive int " + i;
        case Integer i -> "int " + i;
        case String s -> "string " + s;
        default -> "other";
    };
}
```

**Record patterns**

```java
// Java 17
if (shape instanceof Circle c) {
    double r = c.radius();
}

// Java 21
if (shape instanceof Circle(double r)) {
    System.out.println(r);
}
```

**Sequenced collections**

```java
// Java 17
List<String> items = new ArrayList<>(list);
String last = items.get(items.size() - 1);

// Java 21
String last = list.getLast();
```

## Architecture diagram

```mermaid
flowchart TB
    J17["Java 17 LTS<br/>records, sealed, switch expr"] --> J18["Java 18-20<br/>Incubator/preview cycles"]
    J18 --> J21["Java 21 LTS<br/>virtual threads, pattern switch,<br/>record patterns, sequenced collections"]
    J21 --> VT["Virtual threads on carrier pool"]
    J21 --> SC["Structured concurrency (preview)"]
```

## Interview questions (30+)

**Basic**

1. What is a virtual thread? - A lightweight thread scheduled on a carrier platform thread by the JVM (JEP 444).
2. What is a carrier thread? - A platform thread that runs virtual threads.
3. What is a record pattern? - A pattern that deconstructs a record into its components (JEP 440).
4. What does a pattern `switch` require for exhaustiveness? - All cases covered, or a `default`, or a sealed hierarchy fully covered.
5. What is a sequenced collection? - A collection with defined encounter order and `getFirst`/`getLast` methods (JEP 431).
6. What is generational ZGC? - ZGC with separate young and old generations (JEP 439).
7. Are string templates final in 21? - No; they were a preview (JEP 430).
8. What is a scoped value? - An immutable, bounded alternative to `ThreadLocal` (preview in 21).
9. What is structured concurrency? - A model where subtasks have a lifetime bounded by their parent scope (preview).
10. Which Java 21 feature uses `when` guards? - Pattern matching for `switch`.

**Intermediate**

11. Why does a blocking call on a virtual thread not block a carrier? - The JVM unmounts the virtual thread while it waits.
12. What is pinning? - A virtual thread stays on its carrier during certain blocking operations, such as inside `synchronized` in Java 21.
13. Why replace `ThreadLocal` with `ScopedValue`? - Scoped values are immutable within the scope and cheap to inherit into subtasks.
14. What is the risk of too many `ThreadLocal`s with virtual threads? - Each virtual thread holds its own copy, increasing memory.
15. How do record patterns interact with nesting? - They can nest arbitrarily, deconstructing components recursively.
16. What does `getLast()` do on a `List` in 21? - Returns the last element, throwing if the list is empty.
17. Why are unnamed variables useful? - They mark intentionally unused bindings in patterns (preview in 21).
18. What is the main API change in the FFM API by 21? - It is in its third preview with changes to memory access.
19. How do you enable preview features? - `--enable-preview` with the matching `--release`.
20. Why is `Executors.newVirtualThreadPerTaskExecutor()` not a pool? - It creates a new virtual thread per task; there is no thread reuse to limit.

**Advanced**

21. When do virtual threads not help? - CPU-bound work, or very short blocking calls with little waiting.
22. How would you diagnose pinning? - Use JFR events and `-Djdk.tracePinnedThreads`.
23. What is the cost of a virtual thread switch versus platform thread switch? - Much cheaper, since it happens in user space.
24. How does generational ZGC reduce CPU? - It collects young objects more often and cheaply.
25. Why does structured concurrency help with cancellation? - Leaving the scope cancels unfinished subtasks automatically.
26. How do sequenced collections affect existing code? - Existing `List` code still compiles; new methods are added to interfaces.
27. What is the risk of relying on preview APIs in production? - Their signatures can change in the next release.

**Architect**

28. How do you introduce virtual threads into a large service? - Start with I/O-heavy endpoints, measure, and remove thread pool tuning gradually.
29. How do you handle database connection pools with virtual threads? - Keep the pool size bounded; virtual threads will wait on the pool, so add back-pressure.
30. What is your policy for preview features? - Allow in internal code; forbid in shared libraries without a sunset plan.
31. How do you measure the benefit of virtual threads? - Compare throughput and p99 latency under identical load with the same connection limits.
32. What is the upgrade path for a 17-based platform? - Plan 17 to 21 as the LTS hop, then to 25 for newer LTS features.
