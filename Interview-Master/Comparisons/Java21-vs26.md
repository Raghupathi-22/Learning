# Java 21 vs Java 26

> **Benchmark disclaimer.** All performance and memory numbers in this document are **INDICATIVE ONLY**. They are rough ranges from general experience and published claims, and were **not measured in this repository**. Methodology for reproducing them: fixed hardware, fixed heap, identical workload, at least 5 minutes of warm-up, median of 5 runs, JMH for microbenchmarks, GC logs enabled. JDK 26 was not installed locally, so no Java 26 result here was observed.

## Feature comparison

| Area | Java 21 (LTS) | Java 26 (GA 17 Mar 2026) | Status in 26 |
|---|---|---|---|
| Foreign Function & Memory API | Third preview (JEP 442) | Final in 22 (JEP 454); available without preview | Final (since 22) |
| Final-field mutation | Silent | Warned by default (JEP 500) | Final |
| Applet API | Present | Removed (JEP 504) | Final |
| AOT object caching | Limited to certain GCs | Any GC (JEP 516) | Final |
| HTTP/3 client | Not available | Supported (JEP 517) | Final |
| G1 throughput | Baseline | Reduced synchronization (JEP 522) | Final |
| PEM encodings | Not available | Second preview (JEP 524) | Preview |
| Structured concurrency | First preview (JEP 453) | Sixth preview (JEP 525) | Preview |
| Lazy constants | Not available (StableValue preview in 25) | Second preview, `LazyConstant` (JEP 526) | Preview |
| Primitive patterns | Not available | Fourth preview (JEP 530) | Preview |
| Vector API | Incubator | Eleventh incubator (JEP 529) | Incubator |

Note: Java 21 features like virtual threads, record patterns, and pattern-matching `switch` are final in 21 and remain available in 26.

## Performance comparison (INDICATIVE)

| Metric | Java 21 | Java 26 | Notes |
|---|---|---|---|
| G1 throughput, reference-heavy | Baseline | 5-15% higher (JEP 522 claim range) | Verify on own workload |
| Cold start with AOT cache | Only with compatible GC | Any GC (JEP 516) | Startup gains are workload-specific |
| HTTP client over lossy networks | HTTP/2 | HTTP/3 option | Benefit appears on mobile paths |
| Primitive pattern code | Boxing in some paths | No boxing (JEP 530) | Micro-level gain |

## Memory comparison

- JEP 522 adds a second card table in G1, which costs extra memory proportional to heap size. Expect a small RSS increase in exchange for throughput.
- AOT cache files add disk and some memory for cached classes and objects.
- Removing the Applet API has no runtime memory effect; it reduces class-path size.

## Concurrency comparison

| Aspect | Java 21 | Java 26 |
|---|---|---|
| Virtual threads | Final | Final (unchanged) |
| Structured concurrency | Preview | Sixth preview with `Joiner.onTimeout()` and List-returning `allSuccessfulOrThrow()` |
| Lazy initialisation | Manual double-checked locking or holder classes | `LazyConstant` preview |
| Scoped values | Preview in 21 | Check JDK 26 status before relying on it **(unverified in this document)** |

## Use cases

- **Java 21:** the conservative LTS choice for production services in 2026 and onward.
- **Java 26:** early adoption for teams that want HTTP/3, lower G1 overhead, and the newest preview APIs in non-critical code. Not an LTS release, so plan the next hop carefully.

## Migration checklist (21 to 26)

- [ ] Run tests on 26 with final-field warnings visible; remove reflective final-field writes.
- [ ] Remove any use of `java.applet` or `JApplet`.
- [ ] Re-run `jdeps` for internal API use.
- [ ] Decide whether to enable AOT cache in CI and production.
- [ ] Evaluate HTTP/3 for mobile-facing endpoints; confirm UDP 443 in network policy.
- [ ] Pin preview features behind flags; compile with `--release 26 --enable-preview` only where accepted.
- [ ] Re-benchmark G1 on reference-heavy paths.

## Code diff examples

**Structured concurrency (preview)**

```java
// Java 21 (preview API from JDK 21)
try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
    var user = scope.fork(() -> fetchUser(id));
    var orders = scope.fork(() -> fetchOrders(id));
    scope.join().throwIfFailed();
    return new Profile(user.get(), orders.get());
}

// Java 26 (sixth preview, Joiner-based; verify against javadoc)
try (var scope = StructuredTaskScope.open(Joiner.<Object>allSuccessfulOrThrow())) {
    var user = scope.fork(() -> fetchUser(id));
    var orders = scope.fork(() -> fetchOrders(id));
    scope.join();
    return new Profile(user.get(), orders.get());
}
```

**Lazy initialisation**

```java
// Java 21 (holder idiom)
final class Config {
    private static final class Holder {
        static final String VALUE = load();
    }
    static String value() { return Holder.VALUE; }
}

// Java 26 (LazyConstant preview; verify import and factory names)
static final LazyConstant<String> VALUE = LazyConstant.of(Config::load);
```

**HTTP client**

```java
// Java 21
HttpClient client = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_2)
        .build();

// Java 26
HttpClient client = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_3)
        .build();
```

**Primitive record deconstruction (preview)**

```java
// Java 21
if (p instanceof Point(Integer x, Integer y) && x.equals(y)) { ... }

// Java 26 (preview)
if (p instanceof Point(int x, int y) && x == y) { ... }
```

## Architecture diagram

```mermaid
flowchart LR
    J21["Java 21 LTS<br/>virtual threads, pattern switch,<br/>generational ZGC"] --> J22["Java 22-25<br/>FFM final, gatherers,<br/>class-file API, LTS 25"]
    J22 --> J26["Java 26<br/>HTTP/3, AOT any GC,<br/>G1 sync reduction, previews"]
    J26 --> P["Preview: PEM, structured concurrency,<br/>lazy constants, primitive patterns"]
    J26 --> I["Incubator: Vector API"]
```

## Interview questions (30+)

**Basic**

1. Is Java 26 an LTS release? - No; the LTS releases in this period are 21 and 25.
2. What is HTTP/3? - HTTP over QUIC (UDP), available in `HttpClient` from Java 26.
3. What does JEP 504 remove? - The Applet API and `appletviewer`.
4. What does JEP 500 change for final fields? - Deep reflective mutation now issues a warning.
5. What is `LazyConstant`? - A preview API for a value computed on first access and then treated as constant (JEP 526).
6. What module does the Vector API use? - `jdk.incubator.vector`.
7. What does `--enable-preview` require? - Matching `--release` and must be used at both compile and run.
8. What is an incubator feature? - An API in a separate module that may change or be removed.
9. Are virtual threads still preview in 26? - No; they were final in 21.
10. What is a card table in G1? - A structure that records cross-region references for collection.

**Intermediate**

11. Why does JEP 522 help throughput? - It reduces contention between mutator threads and card-refinement threads.
12. What is the memory cost of JEP 522? - The second card table adds memory proportional to heap size.
13. How does AOT caching differ from CDS? - AOT caches more pre-processed state including objects; CDS shares class metadata.
14. What is the risk of AOT caches in CI? - They are tied to exact JDK builds and classpaths.
15. What does `Joiner.onTimeout()` enable? - A reaction to a scope deadline (JEP 525, sixth preview).
16. Why does `LazyConstant` disallow null? - So a "computed but absent" state cannot be confused with "not yet computed".
17. What did JEP 526 rename? - `StableValue` to `LazyConstant`.
18. What is a primitive type pattern? - A pattern using `int`, `long`, etc., in `instanceof` or `switch` (JEP 530).
19. Can a nested `int` pattern match a `double` component? - No.
20. What is PEM? - Base64 text with headers used for keys and certificates.

**Advanced**

21. How would you decide whether to adopt HTTP/3? - Measure on mobile paths and confirm UDP 443 support in the network.
22. What is the trade-off of using preview APIs in a library? - Downstream users must enable preview, which spreads the cost.
23. How would you detect final-field mutation in CI? - Run tests on 26 and fail on the warning, then move to `deny`.
24. Why keep a scalar fallback for the Vector API? - Not all hardware gives speedups; the fallback keeps behaviour correct.
25. Why is the FFM API final in 22 relevant to 21 migration? - It removes the need for preview flags if you upgrade past 21.
26. How do you measure G1 improvements safely? - Same heap, same load, compare p99 pauses and throughput over long runs.
27. What is the downside of AOT caching with frequent deployments? - Cache regeneration cost in the pipeline.

**Architect**

28. Would you move production to 26 now? - Usually no; use 21 or 25 for LTS production and pilot 26 for new non-critical services.
29. How do you manage a preview feature across 50 services? - Central flag, a shared adapter, and a sunset date.
30. How would you use JEP 500 warnings in governance? - Track warning counts as a debt metric.
31. What is your rollback plan for a 26 upgrade? - Keep the 21 runtime image and use blue/green deployments.
32. How do you evaluate Java 26 benefits for your org? - Pilot with the same workload on 21 and 26, compare latency, memory, and operational cost.
