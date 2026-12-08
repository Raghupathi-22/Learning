# Java 8 vs Java 11

> **Benchmark disclaimer.** All performance and memory numbers in this document are **INDICATIVE ONLY**. They are rough ranges drawn from general industry experience and published JEP/vendor claims. They were **not measured in this repository**. Methodology for reproducing them: same hardware, same heap (`-Xms`/`-Xmx` fixed), same workload, warm-up of at least 5 minutes, median of 5 runs, JMH for microbenchmarks, and GC logs enabled. Always measure your own workload.

## Feature comparison

| Area | Java 8 (2014) | Java 11 (LTS, 2018) |
|---|---|---|
| Local variable inference | Not available | `var` (JEP 286 in Java 10) |
| HTTP client | `HttpURLConnection` (legacy) | Standard `java.net.http.HttpClient` (JEP 321) |
| String utilities | Basic | `isBlank`, `strip`, `lines`, `repeat`, `indent` |
| File reading | `Files.readAllLines` etc. | `Files.readString`, `Files.writeString` |
| Module system | None (classpath only) | JPMS (`module-info.java`, from Java 9) |
| Default GC | Parallel GC | G1 (default since Java 9) |
| Low-pause GC | CMS (experimental-ish) | ZGC experimental (JEP 333), Epsilon GC (JEP 318) |
| Profiling | Commercial tools only | Java Flight Recorder available in OpenJDK (JEP 328) |
| Nested class access | Synthetic accessors | Nestmates (JEP 181) |
| Java EE / CORBA | Bundled in JDK | Removed from JDK (deprecated in 9) |
| Nashorn JavaScript engine | Bundled | Deprecated (removed in 15) |

## Performance comparison (INDICATIVE)

| Metric | Java 8 | Java 11 | Notes |
|---|---|---|---|
| Startup (small app) | Baseline | ~similar to slightly faster | Mostly unchanged without CDS tuning |
| Throughput (web service) | Baseline | ~0-10% higher | Often from JIT and G1 defaults |
| Container memory awareness | Weak before 8u191 | Good | Container support matters more than the version gap |
| GC pause (default) | Tens to hundreds of ms | Similar with G1 | ZGC pauses are sub-ms but experimental in 11 |

## Memory comparison

- Java 8 ships with PermGen replaced by Metaspace (Java 8 already). Metaspace grows dynamically; it is not a fixed-size region.
- Java 11 adds Class Data Sharing (CDS) for the JDK's own classes by default, which reduces startup memory for multi-JVM hosts.
- Java 11 ZGC and Epsilon are experimental; they are not general-purpose defaults.
- Heap sizing in containers: Java 11 respects cgroup limits better than early Java 8 builds.

## Concurrency comparison

| Aspect | Java 8 | Java 11 |
|---|---|---|
| Async composition | `CompletableFuture` (new in 8) | Same, plus improved APIs (`orTimeout`, `completeOnTimeout` from Java 9) |
| Thread model | Platform threads only | Platform threads only (virtual threads arrive in Java 21) |
| Locks | `ReentrantLock`, `StampedLock` | Same, with fewer contention bugs in G1 |
| Flow API | Not available | `java.util.concurrent.Flow` (Java 9) |

## Use cases

- **Java 8 still common:** legacy enterprise systems, Android-adjacent tooling, bank core systems not yet migrated.
- **Java 11:** first realistic LTS target for cloud services; standard HTTP client removed the need for third-party HTTP libraries in many services.

## Migration checklist (8 to 11)

- [ ] Run `jdeps --jdk-internals` and replace any `sun.*` or `com.sun.*` imports with public APIs.
- [ ] Remove JAXB, JAX-WS, CORBA, and JavaFX dependencies that were bundled in 8 and must be added as Maven/Gradle dependencies in 11.
- [ ] Update build plugins (Maven compiler, Lombok, Mockito, ByteBuddy) to versions that support 11.
- [ ] Replace `Nashorn` usage or pin a separate engine.
- [ ] Check reflection against `java.base` internals (strong encapsulation starts in 16, but warnings begin in 9-11).
- [ ] Re-run GC tuning; G1 is the default, so drop `-XX:+UseConcMarkSweepGC`.
- [ ] Run the full test suite on 11 and compare throughput and heap usage.

## Code diff examples

**Local variable type inference**

```java
// Java 8
Map<String, List<Order>> byCustomer = new HashMap<String, List<Order>>();

// Java 11
var byCustomer = new HashMap<String, List<Order>>();
```

**Reading a file**

```java
// Java 8
String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);

// Java 11
String text = Files.readString(path);
```

**HTTP call**

```java
// Java 8
HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
conn.setRequestMethod("GET");

// Java 11
HttpClient client = HttpClient.newHttpClient();
HttpResponse<String> res = client.send(
        HttpRequest.newBuilder(URI.create(url)).build(),
        HttpResponse.BodyHandlers.ofString());
```

**String checks**

```java
// Java 8
if (s == null || s.trim().isEmpty()) { ... }

// Java 11
if (s == null || s.isBlank()) { ... }
```

## Architecture diagram

```mermaid
flowchart LR
    J8["Java 8<br/>Classpath, Nashorn, CMS/Parallel GC"] --> J9["Java 9<br/>JPMS modules, G1 default"]
    J9 --> J10["Java 10<br/>var"]
    J10 --> J11["Java 11 LTS<br/>HttpClient, ZGC experimental, JFR OSS"]
    J8 -. removed .-> REM["Java EE, CORBA gone from JDK"]
```

## Interview questions (30+)

**Basic**

1. What is the main new language feature in Java 10 that appears in Java 11 code? - `var` local variable type inference.
2. What is the standard HTTP client added in Java 11? - `java.net.http.HttpClient` (JEP 321).
3. Which GC is the default in Java 11? - G1.
4. What does `String.isBlank()` check? - Whether the string is empty or only whitespace.
5. What does `Files.readString` return? - The entire file as a `String`, using UTF-8 by default.
6. What is JPMS? - The Java Platform Module System, introduced in Java 9.
7. Which Java 8 APIs were removed in Java 11? - Java EE and CORBA modules bundled with the JDK.
8. What is `Files.writeString` for? - Writing a `String` to a file in one call.
9. What is Epsilon GC? - A no-op GC used for testing and very short-lived processes (JEP 318).
10. What is Java Flight Recorder? - A low-overhead profiling and event recording facility, available in OpenJDK from Java 11 (JEP 328).

**Intermediate**

11. Why is `var` not a keyword? - It is a reserved type name; existing code that uses `var` as an identifier still compiles.
12. What changed about the JDK's internal APIs between 8 and 11? - Strong encapsulation of `sun.*` and `com.sun.*` internals starts to bite; use public APIs.
13. Why did Java 9+ make G1 the default? - Lower pause times for typical server workloads.
14. How does nestmate (JEP 181) change inner class access? - It removes synthetic accessor methods, which simplifies bytecode.
15. What does `CompletableFuture.orTimeout` add? - A deadline that completes the future exceptionally.
16. How would you migrate `HttpURLConnection` code to 11? - Replace with `HttpClient` and `HttpRequest`/`HttpResponse`.
17. What is the risk of `var` with diamond inference? - The inferred type can be broader than expected; check readability.
18. What does Class Data Sharing do? - Shares pre-parsed class metadata to cut startup time and memory.
19. Why might a Java 8 app fail on Java 11 at runtime? - Removed modules (JAXB, JAX-WS) or illegal reflective access.
20. How do you find internal API usage? - `jdeps --jdk-internals`.

**Advanced**

21. Why are Java 11 benchmark gains small for most apps? - Much of the gain comes from JIT and GC defaults, and the workload may be I/O bound.
22. What is the trade-off with Epsilon GC? - It never collects, so the process ends when the heap is exhausted.
23. Why did ZGC need to be experimental in 11? - It was still stabilising; production use came in Java 15.
24. How does Metaspace differ from PermGen? - Metaspace is native memory that grows on demand; PermGen was a fixed heap area.
25. How would you size a container for Java 11? - Set `-XX:MaxRAMPercentage` and leave headroom for metaspace and native memory.
26. What is the concurrency impact of `Flow` (Java 9)? - It standardises reactive-streams back-pressure across libraries.
27. Why is `StampedLock` relevant here? - It offers optimistic reads, which reduce contention compared with `ReentrantReadWriteLock`.

**Architect**

28. How would you plan a 300-service migration from 8 to 11? - Inventory with jdeps, group by dependency risk, migrate platform libraries first, run dual-JDK CI, then roll out per service.
29. What is the rollback strategy? - Keep the 8 runtime image available, use blue/green deployment, and keep the bytecode target at 8 during transition.
30. How do you decide whether to skip 11 and target 17? - Check framework support, team capacity, and LTS schedule; 17 has more language features and longer support.
31. How do you keep performance regressions visible? - Store baseline JMH and load-test results per release and fail CI on regression.
32. What is the security angle? - Java 11 receives security updates from vendors; 8 has longer vendor support tails, so the choice depends on the vendor.
