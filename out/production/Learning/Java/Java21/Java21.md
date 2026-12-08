# Java 21 (LTS) — Interview Preparation Guide

> Java 21 is a Long-Term Support (LTS) release (September 2023). It finalises virtual threads, sequenced collections, pattern matching for `switch`, record patterns and generational ZGC, and it introduces preview features such as structured concurrency, string templates and scoped values.

Companion code: [`examples\`](examples/). Preview examples require `--enable-preview`.

---

# Introduction

## Why was Java 21 released?
Java 21 is the LTS successor to Java 17. It is the first LTS since Java 11 to bring a major change in *concurrency* (virtual threads, JEP 444) along with language completeness for data-oriented programming (pattern matching for `switch`, JEP 441, and record patterns, JEP 440). It also finalises Generational ZGC (JEP 439) and adds a set of preview APIs (JEP 453 structured concurrency, JEP 430 string templates, JEP 446 scoped values) for community feedback.

## Problems solved
- **Thread-per-request scaling**: platform threads cost ~1 MB of stack and are limited to thousands. Virtual threads allow millions of blocking tasks.
- **Reactive complexity**: callback and reactive styles were used only to avoid blocking. Virtual threads restore straight-line code.
- **Unstructured concurrency**: subtask threads outlive their parent and leak. Structured concurrency bounds lifetimes.
- **ThreadLocal misuse**: `ThreadLocal` is mutable, unbounded in virtual-thread counts, and hard to reason about. Scoped values offer immutable, bounded inheritance.
- **Ordered collections**: `getFirst`/`getLast`/reversal were inconsistent across `List`, `Deque`, `LinkedHashSet`, `SortedSet`. `SequencedCollection` standardises this.
- **Verbose type dispatch**: `instanceof` chains and nested destructuring. Pattern matching for `switch` and record patterns make dispatch exhaustive and declarative.
- **GC pauses and throughput**: ZGC was non-generational; Generational ZGC improves throughput with the same low pauses.

## Business benefits
- **Higher throughput per node** for I/O-bound services (HTTP, DB, messaging) without rewriting to reactive frameworks.
- **Lower infrastructure cost** because fewer instances are needed for the same concurrency.
- **Lower operational risk** from structured concurrency and deterministic lifetimes.
- **Predictable latency** with Generational ZGC for latency-sensitive services.
- **Faster developer throughput**: clearer code, fewer callbacks, less boilerplate.

## Industry adoption
Spring Framework 6.1 and Spring Boot 3.2+ support virtual threads (`spring.threads.virtual.enabled=true`). Helidon 4, Quarkus and Jetty, Tomcat, and Netty-based services have added virtual-thread options. Many enterprises adopted 21 as the new LTS baseline in 2024–2025.

---

# Feature-by-Feature Deep Explanation

## 1. Virtual Threads (JEP 444, final)

1. **What is it?** Lightweight threads (`Thread.ofVirtual()`, `Executors.newVirtualThreadPerTaskExecutor()`) scheduled by the JVM onto a small pool of carrier (platform) threads. They are cheap to create and block without blocking the carrier.
2. **Why introduced?** To make the simple thread-per-request style scale to very high concurrency without reactive programming.
3. **Problem before feature.** A platform thread reserves a stack (default ~1 MB on Linux x64) and OS scheduling costs. Pools of 200–500 threads limited throughput when calls blocked on I/O.
4. **Internal implementation.** Virtual threads are `java.lang.VirtualThread` instances with continuation stacks (`jdk.internal.vm.Continuation`). When they block on supported operations, the continuation is unmounted from the carrier thread and the carrier runs another virtual thread. ForkJoinPool is the default scheduler.
5. **JVM changes.** New scheduler, continuation support, pinning detection (`jdk.tracePinnedThreads`), and JFR events `jdk.VirtualThreadStart/End/Pinned`. `synchronized` blocks pin the carrier in 21 (improved in later releases).
6. **Compiler changes.** None; the API is in `java.lang`.
7. **Memory impact.** A virtual thread's stack is stored on the heap and grows and shrinks as needed; typically a few hundred bytes to a few KB at rest. Millions are feasible, subject to heap size.
8. **Performance impact.** Excellent for I/O-bound workloads; no benefit for CPU-bound code. Avoid pinning (`synchronized` around blocking I/O); prefer `ReentrantLock`.
9. **Production use case.** Servlet-style HTTP handlers calling databases and downstream REST APIs; batch fan-out of 10,000 I/O calls.
10. **Interview questions.**
    - Are virtual threads faster than platform threads for CPU-bound work? (No.)
    - What is pinning? (A virtual thread cannot unmount while holding a monitor in 21, so the carrier blocks.)
    - Should you pool virtual threads? (No; create one per task.)

## 2. Structured Concurrency (JEP 453, preview in 21)

1. **What is it?** An API (`StructuredTaskScope`) that treats a group of related concurrent subtasks as a unit: they start together, finish together, and failures propagate to the owner.
2. **Why introduced?** To prevent thread leaks, make cancellation reliable and simplify error handling for fork/join style work.
3. **Problem before feature.** `ExecutorService` submissions could outlive the caller; cancellation and error propagation were manual and error-prone.
4. **Internal implementation.** A scope owns a virtual-thread factory; `fork` starts subtasks; `join` waits; `ShutdownOnFailure` cancels siblings when one fails.
5. **JVM changes.** Relies on virtual threads; preview classes are marked and require `--enable-preview` at runtime.
6. **Compiler changes.** None beyond preview flag checks.
7. **Memory impact.** Same as virtual threads per subtask.
8. **Performance impact.** Negligible overhead compared with raw executors; primary benefit is correctness.
9. **Production use case.** Aggregating a user profile from three microservices, returning on first success (`ShutdownOnSuccess`).
10. **Interview questions.**
    - Why is it preview in 21? (API is evolving; Java 22/23 add further revisions.)
    - What happens to subtasks when the scope closes? (They are cancelled or completed; scope close waits for them.)
    - What is `ShutdownOnFailure`? (Cancels remaining subtasks when one fails.)

## 3. String Templates (JEP 430, preview in 21; withdrawn later)

1. **What is it?** `STR."Hello \{name}"` embeds expressions in string literals via `StringTemplate.Processor`. Custom processors (`FMT`, `RAW`) can handle the fragments and values safely.
2. **Why introduced?** To improve readability over concatenation and `String.format`, and to enable safe domain-specific templates (SQL, JSON, HTML).
3. **Problem before feature.** Concatenation is error-prone; `String.format` loses type information and cannot be validated.
4. **Internal implementation.** The compiler generates a `StringTemplate` object with fragments and values; processors are invoked on it.
5. **JVM changes.** None beyond preview support; uses `invokedynamic` bootstraps for template creation.
6. **Compiler changes.** Lexer support for `\{...}` embedded expressions; `STR` is auto-imported.
7. **Memory impact.** Template object allocation per evaluation unless optimized.
8. **Performance impact.** Comparable to concatenation for simple cases; can be slower with complex processors.
9. **Production use case.** Safe SQL via a processor that binds parameters; HTML escaping processors.
10. **Interview questions.**
    - Is STR available in JDK 23? (No — see status note below.)
    - Why is `--enable-preview` needed? (Preview language feature.)
    - Why are processors important? (They receive fragments and values separately, enabling safe escaping.)

> **Status note (verified):** JEP 430 was delivered as a preview in JDK 21. A second preview (JEP 459) shipped in JDK 22. JEP 465, "String Templates (Preview Removed)", was then **withdrawn** — string templates are not part of JDK 23 or later. Do not rely on `STR` for new code; use `String.formatted`, text blocks or a safe template library.

## 4. Scoped Values (JEP 446, preview in 21)

1. **What is it?** `ScopedValue<T>` binds an immutable value for the duration of a `ScopedValue.where(...).run(...)` or `.call(...)` call and is inherited by structured child tasks.
2. **Why introduced?** `ThreadLocal` is mutable, unbounded, and expensive with millions of virtual threads.
3. **Problem before feature.** `ThreadLocal` values leak across pooled threads, are mutable, and copying them to children is costly.
4. **Internal implementation.** Bindings are stored in a per-thread snapshot; `get()` checks the binding chain; values are freed when the scope exits.
5. **JVM changes.** Adds scoped value bindings to thread-local-like storage; preview flag required.
6. **Compiler changes.** None.
7. **Memory impact.** Lower than `ThreadLocal`: bindings exist only during the scope.
8. **Performance impact.** Read cost is comparable to `ThreadLocal` read; much cheaper inheritance for structured children.
9. **Production use case.** Request IDs, authenticated user identity and tracing context passed to downstream calls.
10. **Interview questions.**
    - Is a scoped value mutable? (No — rebinding requires a new nested scope.)
    - What happens when the scope exits? (Binding is removed; `get()` throws `NoSuchElementException` outside.)
    - Why prefer it for virtual threads? (Bounded lifetime and cheap inheritance.)

## 5. Sequenced Collections (JEP 431, final)

1. **What is it?** New interfaces `SequencedCollection`, `SequencedSet`, `SequencedMap` with `getFirst`, `getLast`, `addFirst`, `addLast`, `removeFirst`, `removeLast`, `reversed()`.
2. **Why introduced?** To provide one consistent API for ordered collections.
3. **Problem before feature.** `List.get(0)` vs `Deque.peekFirst()` vs `LinkedHashMap` had no common API; reversal required copies.
4. **Internal implementation.** `reversed()` returns a view (where possible) implemented by delegating to the original.
5. **JVM changes.** None.
6. **Compiler changes.** None.
7. **Memory impact.** Views add a small wrapper object; no copying.
8. **Performance impact.** Equivalent to the underlying operations.
9. **Production use case.** LRU-style caches using `LinkedHashMap`, event queues, ordered deduplication.
10. **Interview questions.**
    - Does `reversed()` copy? (No — it is a view for most implementations.)
    - Does `List.getFirst()` throw on empty? (Yes, `NoSuchElementException`.)
    - Which new interface does `LinkedHashSet` implement? (`SequencedSet`.)

## 6. Pattern Matching for `switch` (JEP 441, final)

1. **What is it?** `switch` can match on types with patterns, `when` guards, `null` labels, and exhaustiveness for sealed types.
2. **Why introduced?** To make data-oriented dispatch concise and compiler-checked.
3. **Problem before feature.** `instanceof` chains with casts; missing cases were silent; `default` hid new variants.
4. **Internal implementation.** The compiler generates `typeSwitch` `invokedynamic` bootstraps (`SwitchBootstraps.typeSwitch`) that test cases in order.
5. **JVM changes.** Uses `invokedynamic`; no new opcodes.
6. **Compiler changes.** Dominance checks, exhaustiveness for sealed types, guard `when` clauses.
7. **Memory impact.** None beyond the match.
8. **Performance impact.** Dispatch is order-based; keep common cases first. The JIT can inline the bootstrap.
9. **Production use case.** Event handlers over a sealed `Event` hierarchy; error mapping for sealed `Result` types.
10. **Interview questions.**
    - What is pattern dominance? (An earlier pattern that covers a later one is a compile error.)
    - How does `case null` work? (Explicit null label; otherwise null throws NPE.)
    - How do guards work? (`case T t when cond ->`.)

## 7. Record Patterns (JEP 440, final)

1. **What is it?** Deconstruction patterns that match records and bind components: `if (o instanceof Point(int x, int y))`.
2. **Why introduced?** To complete data-oriented programming by destructuring nested records.
3. **Problem before feature.** Accessing components required accessor calls and temporary variables.
4. **Internal implementation.** The compiler calls accessors (not fields) and checks nested patterns in order.
5. **JVM changes.** None.
6. **Compiler changes.** Nested pattern syntax, exhaustiveness for record patterns.
7. **Memory impact.** None.
8. **Performance impact.** Same as calling accessors manually.
9. **Production use case.** Destructuring `Line(Point(x1,y1), Point(x2,y2))` in geometry or AST evaluation.
10. **Interview questions.**
    - Does record pattern call accessors or read fields? (Accessors.)
    - Can record patterns nest? (Yes.)
    - Can `var` be used in record patterns? (Yes, e.g., `Point(var x, var y)`.)

## 8. Generational ZGC (JEP 439, final in 21)

1. **What is it?** Generational mode for ZGC, separating young and old objects so young collections are cheaper.
2. **Why introduced?** Non-generational ZGC scanned the whole heap on each cycle; generational reduces CPU and improves throughput.
3. **Problem before feature.** Higher CPU overhead and allocation stalls for high allocation-rate workloads.
4. **Internal implementation.** Young and old generations within ZGC's colored pointers and load barriers; minor and major cycles.
5. **JVM changes.** New `ZGenerational` option; enable with `-XX:+UseZGC -XX:+ZGenerational` in 21.
6. **Compiler changes.** None.
7. **Memory impact.** Slightly more metadata; lower heap overhead for short-lived objects.
8. **Performance impact.** Higher throughput at sub-millisecond pauses, especially with high allocation rates.
9. **Production use case.** Latency-sensitive trading, real-time bidding and large-heap services.
10. **Interview questions.**
    - Is `-XX:+ZGenerational` needed in 21? (Yes.)
    - Did JDK 23 change the default? (Yes — JEP 474 made generational the default.)
    - Did JDK 24 remove non-generational ZGC? (Yes — JEP 490.)

---

# Code Examples

Full runnable versions are in [`examples\`](examples/).

## Simple Example

Virtual threads ([`VirtualThreadsExample.java`](examples/VirtualThreadsExample.java)):

```java
try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
    IntStream.range(0, 10_000).forEach(i ->
        executor.submit(() -> { Thread.sleep(Duration.ofMillis(100)); return i; }));
}
```

## Intermediate Example

Sequenced collections and record patterns ([`SequencedCollectionsExample.java`](examples/SequencedCollectionsExample.java), [`RecordPatternsExample.java`](examples/RecordPatternsExample.java)):

```java
List<String> items = new ArrayList<>(List.of("a", "b", "c"));
System.out.println(items.getFirst() + " " + items.reversed());

record Point(int x, int y) {}
record Line(Point from, Point to) {}
if (o instanceof Line(Point(var x1, var y1), Point(var x2, var y2))) { /* ... */ }
```

## Production Example

Pattern-matching `switch` over a sealed domain ([`PatternMatchingSwitchExample.java`](examples/PatternMatchingSwitchExample.java)):

```java
sealed interface PaymentResult permits Approved, Declined, Pending {}
record Approved(String authCode) implements PaymentResult {}
record Declined(String reason) implements PaymentResult {}
record Pending(Duration retryAfter) implements PaymentResult {}

String describe(PaymentResult r) {
    return switch (r) {
        case Approved a -> "approved:" + a.authCode();
        case Declined d when d.reason().isBlank() -> "declined:unknown";
        case Declined d -> "declined:" + d.reason();
        case Pending p -> "retry in " + p.retryAfter().toSeconds() + "s";
    };
}
```

## Enterprise Example

Structured concurrency with preview flags ([`StructuredConcurrencyExample.java.txt`](examples/StructuredConcurrencyExample.java.txt)):

```java
try (var scope = new StructuredTaskScope.ShutdownOnFailure()) {
    Subtask<User> user = scope.fork(() -> userService.load(id));
    Subtask<List<Order>> orders = scope.fork(() -> orderService.recent(id));
    scope.join().throwIfFailed();
    return new Profile(user.get(), orders.get());
}
```

Run with `javac --release 21 --enable-preview ...` and `java --enable-preview ...`.

Scoped values for request context ([`ScopedValuesExample.java.txt`](examples/ScopedValuesExample.java.txt)):

```java
static final ScopedValue<String> REQUEST_ID = ScopedValue.newInstance();
ScopedValue.where(REQUEST_ID, "REQ-1").run(() -> handle());
```

## Microservice Example

Virtual threads and scoped values inside an HTTP handler; the handler stays synchronous:

```java
ScopedValue.where(REQUEST_ID, requestId).call(() -> {
    String price = pricing.quote(sku);       // blocking, fine on virtual thread
    stock.reserve(sku);
    return new Quote(price);
});
```

Generational ZGC runner: [`GenerationalZgcExample.java`](examples/GenerationalZgcExample.java) — `java -XX:+UseZGC -XX:+ZGenerational GenerationalZgcExample`.

String templates: [`StringTemplatesExample.java.txt`](examples/StringTemplatesExample.java.txt) (preview, JDK 21 only; see the status note above). It is stored as `.txt` so IDEs without preview enabled don't report "illegal escape character". To run it, copy it to `StringTemplatesExample.java` and compile with `--enable-preview`.

### Running and compiling the examples

```text
# final features
javac --release 21 -d out examples\VirtualThreadsExample.java examples\SequencedCollectionsExample.java ...
java -cp out VirtualThreadsExample

Preview samples are stored as `.java.txt` (the `StringTemplatesExample` note below applies to all of them). Copy the file to `.java` before compiling.

# preview features (needs --enable-preview for both compile and run)
copy examples\StructuredConcurrencyExample.java.txt examples\StructuredConcurrencyExample.java
copy examples\ScopedValuesExample.java.txt examples\ScopedValuesExample.java
javac --release 21 --enable-preview -d out examples\StructuredConcurrencyExample.java examples\ScopedValuesExample.java
java --enable-preview -cp out StructuredConcurrencyExample

# string templates (copy the .txt sample to a .java file first)
copy examples\StringTemplatesExample.java.txt examples\StringTemplatesExample.java
javac --release 21 --enable-preview -d out examples\StringTemplatesExample.java
java --enable-preview -cp out StringTemplatesExample

# Generational ZGC
java -XX:+UseZGC -XX:+ZGenerational -cp out GenerationalZgcExample
```

---

# Internals

## How the JVM processes these features
- **Virtual threads**: continuation objects are mounted on a carrier thread from a ForkJoinPool; blocking operations unmount them. Monitors pin carriers in 21.
- **Pattern switch**: `invokedynamic` `typeSwitch` bootstrap tests cases in declaration order.
- **Record patterns**: compiled to accessor calls and type checks.
- **Generational ZGC**: young and old generations with colored-pointer load barriers.

## Bytecode generated (javap-style snippet)

For `switch (o) { case String s -> ...; case Integer i -> ...; default -> ...; }`:

```text
aload_1
dup
invokestatic Objects.requireNonNull
pop
astore_2
iconst_0
istore_3
aload_2
iload_3
invokedynamic typeSwitch(Object,int)int [
   // bootstrap SwitchBootstraps.typeSwitch
   String, Integer
]
tableswitch { 0: ..., 1: ..., default: ... }
```

## Memory allocation
- Virtual thread stacks live on the heap as continuation chunks; small at rest.
- Scoped value bindings are short-lived objects tied to scope lifetime.
- Sequenced views allocate wrapper objects only.

## Garbage collection impact
- Virtual threads produce more short-lived objects per request but avoid large native stacks.
- Generational ZGC reduces the amount of heap scanned on each cycle; expect better throughput for high allocation rates.

Enable and observe:

```text
java -XX:+UseZGC -XX:+ZGenerational -Xlog:gc*:file=gc.log -cp out GenerationalZgcExample
```

## Performance benchmarks (illustrative)

These numbers are **illustrative**, not measured results.

| Scenario (illustrative) | Platform threads (200 pool) | Virtual threads | Notes |
|---|---|---|---|
| 10,000 blocking calls of 100 ms | ~5 s with pool | ~0.1–1.5 s | Limited by downstream, not pool |
| CPU-bound hashing | similar | similar | Virtual threads do not add CPU |
| Generational ZGC vs non-gen | — | — | Often lower GC CPU; measure |

The sample `VirtualThreadsExample` prints its own timing; treat it as a demonstration only.

### Methodology and JMH guidance
- Use JMH with `@Fork`, `@Warmup`, `@Measurement`, and `Blackhole`.
- Measure throughput and latency percentiles (p50/p95/p99) under realistic load (for example with `wrk` or Gatling).
- Use `-prof gc` and JFR to capture pinning and allocation.
- Compare JDK builds and flags on identical hardware; report confidence intervals.

---

# Common Interview Questions

## Basic

1. **What is LTS?** A release supported for years by vendors. Java 21 is LTS.
2. **Which JEP delivered virtual threads?** JEP 444.
3. **Is `Thread.ofVirtual()` available in 21?** Yes, final.
4. **Are virtual threads daemon threads?** Yes, always.
5. **What is a carrier thread?** A platform thread that runs virtual threads.
6. **What API creates a virtual-thread-per-task executor?** `Executors.newVirtualThreadPerTaskExecutor()`.
7. **Do you pool virtual threads?** No.
8. **Which JEP is sequenced collections?** JEP 431.
9. **What does `getFirst()` do on an empty list?** Throws `NoSuchElementException`.
10. **What does `reversed()` return?** A reversed view.
11. **Which JEP is pattern matching for switch?** JEP 441.
12. **What is `case null`?** An explicit null label in a switch.
13. **What is a `when` guard?** A boolean condition added to a pattern label.
14. **Which JEP is record patterns?** JEP 440.
15. **Can record patterns be nested?** Yes.
16. **Which JEP is generational ZGC?** JEP 439.
17. **What flag enables generational ZGC in 21?** `-XX:+ZGenerational` with `-XX:+UseZGC`.
18. **Which JEP is structured concurrency?** JEP 453 (preview in 21).
19. **Which JEP is scoped values?** JEP 446 (preview in 21).
20. **Which JEP is string templates?** JEP 430 (preview in 21).
21. **How do you run a preview feature?** `--enable-preview` with compile and run.
22. **Is structured concurrency final in 21?** No, it is preview.
23. **What does `ShutdownOnFailure` do?** Cancels siblings when one subtask fails.
24. **What does `ShutdownOnSuccess` do?** Returns first successful result.
25. **Is `ScopedValue` mutable?** No.
26. **What does `ThreadLocal` lack that scoped values fix?** Bounded lifetime and cheap inheritance.
27. **What is `SequencedMap`?** Map with ordered first/last entries.
28. **What interface do `LinkedHashSet` implement in 21?** `SequencedSet`.
29. **What happens when a switch is not exhaustive?** Compile error for sealed/enum without default.
30. **What is `SwitchBootstraps`?** Bootstrap methods used by pattern switch.
31. **What does `Thread.ofPlatform()` create?** Platform thread builder.
32. **Can virtual threads be used with `synchronized`?** Yes, but may pin carriers in 21.
33. **Which tool shows pinned threads?** `-Djdk.tracePinnedThreads=full`.
34. **What JFR event shows virtual thread start?** `jdk.VirtualThreadStart`.
35. **What is `Thread.currentThread().isVirtual()`?** Returns true on virtual threads.
36. **Does Java 21 have text blocks?** Yes (from 15).
37. **Does Java 21 have records?** Yes (from 16).
38. **What is `StringTemplate.Processor`?** Interface that processes string templates.
39. **Is STR available in JDK 23?** No; JEP 465 withdrew it.
40. **Which JEP is the second preview of scoped values?** JEP 464, shipped in JDK 22.

## Intermediate

41. **Why are virtual threads cheap?** Stacks are heap-allocated continuations that grow on demand.
42. **What causes pinning in 21?** Blocking while holding a `synchronized` monitor, or native frames.
43. **How do you avoid pinning?** Use `ReentrantLock` for blocking code.
44. **What is the default scheduler for virtual threads?** A ForkJoinPool.
45. **Why not use virtual threads for CPU-bound work?** No extra CPU; parallelism limited by cores.
46. **How do you limit concurrency with virtual threads?** Use a `Semaphore` or bulkhead.
47. **What is the risk of unbounded virtual thread creation?** Downstream overload; apply rate limits.
48. **How does `ShutdownOnFailure` propagate errors?** `throwIfFailed` rethrows an `ExecutionException`.
49. **Why must you call `join()` before `get()`?** Subtask results are available only after join.
50. **How do scoped values inherit to children?** Structured child tasks created within the scope see the bindings.
51. **Why are scoped values preferred to `InheritableThreadLocal`?** They are immutable and bounded.
52. **How does `reversed()` affect iteration?** Iteration order reverses in the view.
53. **What does `addFirst` on `LinkedHashSet` do?** Re-inserts element at head (sequenced API).
54. **What is pattern dominance in switch?** Compile error if a later label is unreachable.
55. **What is record pattern exhaustiveness?** The compiler checks component patterns are exhaustive for the record type.
56. **Does pattern switch use `instanceof` internally?** It uses type tests via `typeSwitch` bootstrap.
57. **What is the difference between `case null, default`?** Combined label that handles null and default.
58. **How does `var` help in record patterns?** Infers component types.
59. **How do you structure sealed domains for pattern matching?** Sealed interface + records; exhaustive switch.
60. **What is `StructuredTaskScope.Subtask.State`?** Enum of subtask outcomes.
61. **What happens to subtasks when a scope is closed without join?** They are cancelled.
62. **Why is structured concurrency better than `CompletableFuture`?** Clear ownership and cancellation.
63. **How do string templates handle values safely?** Processors receive fragments and values separately.
64. **How do you write a custom string template processor?** Implement `StringTemplate.Processor` and process values.
65. **What does `ZGenerational` change?** Enables young/old generations in ZGC.
66. **When would Generational ZGC help?** High allocation rates with mostly short-lived objects.
67. **What is the risk of enabling ZGC with a tiny heap?** Overheads; size heap appropriately.
68. **How do you monitor ZGC?** `-Xlog:gc*` and JFR.
69. **What does `Thread.Builder` provide?** Naming, daemon, factory creation for threads.
70. **Can virtual threads have names?** Yes, via `Thread.ofVirtual().name(...)`.
71. **What is a `ThreadLocal` memory leak risk with virtual threads?** Many instances; avoid large thread-locals.
72. **What is `Executors.newThreadPerTaskExecutor`?** Creates a per-task executor with a given thread factory.
73. **Why is `Semaphore` useful with virtual threads?** Limits concurrent downstream calls.
74. **Explain back-pressure with virtual threads.** Blocking on bounded queues or semaphores.
75. **What is Spring's flag for virtual threads?** `spring.threads.virtual.enabled=true` (Boot 3.2+).
76. **How do you test pinning?** Run with `-Djdk.tracePinnedThreads=full`.
77. **What is `Thread.sleep` behavior on virtual threads?** Unmounts; carrier is free.
78. **Explain `Executor` close semantics in 21.** `close()` waits for tasks, as `AutoCloseable`.
79. **How do you cancel a virtual thread?** Interrupt it; check interruption in the task.
80. **What is `Thread.Builder.OfVirtual`?** Builder interface for virtual threads.

## Advanced

81. **Describe continuation mounting.** The scheduler mounts the continuation on a carrier; yield unmounts and stores frames.
82. **How is the stack stored?** In heap "stack chunks" that are copied lazily.
83. **What is the JFR event for pinned threads?** `jdk.VirtualThreadPinned`.
84. **Why does `synchronized` pin in 21?** Monitor ownership is tied to the carrier thread.
85. **How would you analyse thread dumps with virtual threads?** Use `jcmd Thread.dump_to_file` with JSON format.
86. **Explain scoped value binding internals.** Snapshot of bindings stored per thread; child inherits pointer.
87. **Why was `ScopedValue` designed immutable?** To prevent action at a distance and enable safe inheritance.
88. **What is pattern switch's performance model?** Linear tests in order; JIT may optimize; put common cases first.
89. **What is the cost of record pattern deconstruction?** Accessor calls; JIT can inline.
90. **Explain exhaustiveness with generics and sealed types.** Compiler checks permitted types and generic instantiation.
91. **How does generational ZGC interact with `-Xmx`?** Heap sizing still governs; generational reduces young scan cost.
92. **What metrics indicate GC trouble?** Allocation stalls, GC CPU percentage, pause times.
93. **How do you migrate `CompletableFuture` chains to structured concurrency?** Replace joins with `fork` and `join`.
94. **What is the risk of nested structured scopes?** Shutdown propagation; keep scopes shallow.
95. **How do you avoid leaking scoped values?** Keep binding scopes lexical.
96. **Why does `getFirst` default to `SequencedCollection`?** Standardises ordering on many types.
97. **What does `SequencedMap.pollFirstEntry()` do?** Removes and returns the first entry (or null if empty); `firstEntry()` only reads it.
98. **How do virtual threads affect JDBC pools?** Pool size still limits DB concurrency; use bulkheads.
99. **How do you size connection pools with virtual threads?** Size to DB capacity, not thread count.
100. **What is the risk of ThreadLocal caches with virtual threads?** Memory growth; prefer scoped values or explicit parameters.
101. **How do you migrate from Java 17?** Compile with 21, test pinning, adopt `switch` patterns, sequenced APIs.
102. **What default GC does 21 use?** G1 on server-class machines.
103. **Why must you explicitly opt into generational ZGC in 21?** It was not default.
104. **What is `jdk.internal.vm.Continuation` used for?** Internal JDK mechanism underpinning virtual threads.
105. **How do you detect thread-per-request leaks?** Thread dump analysis and JFR counts.
106. **Explain how record patterns affect binary compatibility.** Changing components alters deconstruction shape.
107. **How do you test pattern dispatch?** Unit tests for each permitted subtype and null.
108. **What is the cost of preview features in production?** They can change; avoid unless pinned.
109. **How do you roll out ZGC generational mode safely?** Canary with GC logs and SLO comparison.
110. **Explain virtual thread scheduling fairness.** ForkJoinPool work-stealing; not strictly FIFO.

## Architect Level

111. **When would you choose Java 21 over 17?** When I/O concurrency is central and you can adopt virtual threads and pattern switch.
112. **How do you adopt virtual threads across 50 services?** Feature flags, load tests, pinning audits, and capacity planning.
113. **What is your strategy for preview features?** Use in non-critical code, pin flags, track JEP status.
114. **How do you govern data-oriented models?** Sealed hierarchies as shared libraries with compatibility tests.
115. **How do you prevent thread explosion?** Concurrency limits at boundaries, bulkheads, queues.
116. **How do you design back-pressure in a virtual-thread system?** Bounded queues, semaphores, and reject policies.
117. **What is your observability strategy?** JFR, OpenTelemetry context propagation via scoped values, GC logs.
118. **How do you evaluate Generational ZGC for a service?** Benchmark with production traffic; compare p99 and CPU.
119. **What is the risk of relying on preview APIs?** API churn; plan migrations, as STR shows.
120. **How do you handle JEP withdrawal in strategy?** Abstract behind an adapter; monitor JEP status.
121. **How do you choose between structured concurrency and reactive?** Structured for simple fan-out; reactive for streaming back-pressure.
122. **How does pinning affect capacity planning?** Pinned carriers reduce effective concurrency; measure.
123. **Design an authenticated request context with scoped values.** Bind user principal at ingress; read in services.
124. **How do you ensure data safety with templates?** Processors that escape or bind parameters.
125. **How do you size heap for generational ZGC?** Start with 2–3x live set; tune by GC logs.
126. **What are the trade-offs of sequenced views?** Views reflect changes; mutation semantics must be understood.
127. **How would you train teams on virtual threads?** Workshops, code review checklists, pinning lint rules.
128. **What is your rollback plan for a virtual-thread rollout?** Feature flag to platform pool; monitor.
129. **How do you measure ROI of Java 21?** Throughput per node, infra cost, incident rate.
130. **What is your policy on incubator and preview features?** Allowed only in experiments and labelled modules.

---

# Best Practices

- Use `Executors.newVirtualThreadPerTaskExecutor()` for blocking I/O tasks; do not pool virtual threads.
- Replace `synchronized` around blocking I/O with `ReentrantLock` to avoid pinning.
- Bound downstream concurrency with semaphores or connection pools.
- Use scoped values for request-scoped context; avoid `ThreadLocal` in new code.
- Prefer pattern-matching `switch` on sealed types, with no `default` so the compiler flags new variants.
- Use `getFirst`/`getLast`/`reversed` from sequenced APIs for ordered collections.
- Run preview features only with explicit `--enable-preview` and document the risk.

# Anti-Patterns

- Pooling virtual threads or using `ThreadPoolExecutor` with virtual threads.
- Long `synchronized` blocks around network calls (pinning).
- Using `ThreadLocal` to carry request state into millions of virtual threads.
- Leaving subtasks running after a scope fails (structured concurrency avoids this).
- Adding `default ->` to every sealed switch, hiding missing variants.
- Depending on preview APIs (string templates) in production libraries.
- Assuming virtual threads speed up CPU-bound code.

---

# Comparison Tables

| Feature | Java 17 | Java 21 | Notes |
|---|---|---|---|
| Concurrency | Platform threads, pools | Virtual threads (final) | Thread-per-request scales |
| Subtask management | `ExecutorService` / `CompletableFuture` | `StructuredTaskScope` (preview) | Bounded lifetimes |
| Request context | `ThreadLocal` | `ScopedValue` (preview) | Immutable, bounded |
| Ordered collections | Ad hoc methods | `SequencedCollection` | Uniform API |
| Dispatch | `instanceof` pattern | Pattern `switch` + record patterns | Exhaustive for sealed |
| String building | Concatenation, `formatted` | String templates (preview; withdrawn later) | Do not rely on STR |
| ZGC | Non-generational | Generational with flag | Default in 23, removed mode in 24 |

# Architecture Diagrams

## Flowchart: choosing a concurrency model in Java 21

```mermaid
flowchart TD
    A[Blocking I/O tasks?] -->|Yes| B[Virtual threads]
    A -->|No, CPU bound| C[Platform ForkJoin / parallel streams]
    B --> D{Fan-out with shared lifetime?}
    D -->|Yes| E[StructuredTaskScope preview]
    D -->|No| F[newVirtualThreadPerTaskExecutor]
```

## Sequence diagram: structured fan-out

```mermaid
sequenceDiagram
    participant Handler
    participant Scope as StructuredTaskScope
    participant UserSvc
    participant OrderSvc
    Handler->>Scope: open
    Scope->>UserSvc: fork (virtual thread)
    Scope->>OrderSvc: fork (virtual thread)
    UserSvc-->>Scope: result
    OrderSvc-->>Scope: result
    Handler->>Scope: join
    Scope-->>Handler: combined profile
    Handler->>Scope: close
```

## Screenshot placeholders

![placeholder](../../Diagrams/placeholder.png)

---

# Migration Guide (from Java 17)

1. **Compile with `--release 21`** and address removed or changed APIs.
2. **Audit `synchronized`** blocks around blocking I/O; replace with `ReentrantLock` where virtual threads are used.
3. **Switch executors** for I/O-bound tasks to `newVirtualThreadPerTaskExecutor()`; keep bounded pools for DB connections.
4. **Replace `ThreadLocal`** request state with scoped values only if you accept preview flags; otherwise keep `ThreadLocal` and monitor.
5. **Adopt pattern `switch`** on sealed types and remove `default` branches where exhaustiveness is desired.
6. **Use sequenced APIs** (`getFirst`, `reversed`) to simplify ordered collection code.
7. **Do not adopt string templates in production** (withdrawn after preview).
8. **Enable Generational ZGC** only after benchmarks; it is default in 23+.

---

# FAQ

**Q: Are virtual threads a replacement for reactive programming?** Not always. They simplify blocking I/O; reactive still suits streaming and back-pressure.

**Q: Do I need `--enable-preview` for virtual threads?** No, they are final in 21.

**Q: Why does `StructuredTaskScope` fail to compile?** You forgot `--enable-preview` at compile time.

**Q: Is `STR` in JDK 23?** No. JEP 465 withdrew the feature after JDK 22's second preview.

**Q: Should I pin `-XX:+ZGenerational` in JDK 23+?** Not needed; it's the default in 23 and the flag is obsolete in 24.

**Q: Are scoped values a replacement for `ThreadLocal`?** For structured, immutable request context, yes; for mutable caches, no.

---

# References

- JEP 444: Virtual Threads — https://openjdk.org/jeps/444
- JEP 453: Structured Concurrency (Preview) — https://openjdk.org/jeps/453
- JEP 430: String Templates (Preview) — https://openjdk.org/jeps/430
- JEP 459: String Templates (Second Preview) — https://openjdk.org/jeps/459
- JEP 465: String Templates (Preview Removed) — https://openjdk.org/jeps/465
- JEP 446: Scoped Values (Preview) — https://openjdk.org/jeps/446
- JEP 431: Sequenced Collections — https://openjdk.org/jeps/431
- JEP 441: Pattern Matching for switch — https://openjdk.org/jeps/441
- JEP 440: Record Patterns — https://openjdk.org/jeps/440
- JEP 439: Generational ZGC — https://openjdk.org/jeps/439
- JEP 474: ZGC Generational Mode by Default — https://openjdk.org/jeps/474
- JEP 490: ZGC Remove Non-Generational Mode — https://openjdk.org/jeps/490
- Java 21 Javadoc: https://docs.oracle.com/en/java/javase/21/docs/api/
- Java 21 release notes: https://www.oracle.com/java/technologies/javase/21-relnote-issues.html
