# Java 8 – Interview Master Guide

> Code samples live in [`examples/`](examples/). Every example compiles with `javac --release 8` and runs standalone.

## Table of Contents
- [Introduction](#introduction)
- [Feature-by-Feature Deep Explanation](#feature-by-feature-deep-explanation)
- [Code Examples](#code-examples)
- [Internals](#internals)
- [Comparison Table](#comparison-table)
- [Best Practices](#best-practices)
- [Anti-Patterns](#anti-patterns)
- [Migration Guide](#migration-guide)
- [FAQ](#faq)
- [References](#references)
- [Screenshots placeholders](#screenshots-placeholders)
- [Common Interview Questions](#common-interview-questions)

---

# Introduction

Java 8 was released in March 2014 and is the largest language and library change since Java 5. It was built around one idea: move Java toward **data processing with functions** while keeping the JVM, bytecode and backwards compatibility intact.

**Why it was released**
- Multi-core CPUs made sequential, imperative loops the wrong default. Java needed a declarative way to express parallelisable work (Stream API, parallel streams).
- Anonymous inner classes were verbose for callbacks and comparators. Lambdas (JEP 126) fixed that.
- Libraries could not evolve safely: adding a method to `java.util.List` broke every implementation. Default methods solved this.
- `java.util.Date` and `Calendar` were mutable, not thread-safe and error-prone. `java.time` (JSR-310) replaced them.

**Problems solved**
- Verbose boilerplate for functional callbacks, comparators and listeners.
- Imperative collection processing that was hard to parallelise and compose.
- Null-pointer-driven control flow (`Optional`).
- Blocking, callback-hell async code (`CompletableFuture`).
- Thread-unsafe and mutable date handling (`java.time`).
- Scalability of contended counters and maps (`LongAdder`, `ConcurrentHashMap.compute`, `StampedLock`).

**Business benefits**
- Less code per feature, which means fewer defects and faster delivery.
- Better use of multi-core hardware with the same code.
- Fewer production incidents from date/time bugs and unhandled nulls.
- Safer library evolution: vendors could add APIs without breaking clients.

**Industry adoption**
- Java 8 became the long-lived baseline for enterprise platforms (Spring 4/5 era, Android for many years, banking and insurance stacks). Many organisations remained on Java 8 for a decade, so its APIs are still asked about in interviews.
- Nashorn was a JavaScript-on-JVM experiment; it was deprecated in 11 and removed in 15 (see below).

---

# Feature-by-Feature Deep Explanation

Each feature below follows the same 10 points.

## Lambda Expressions

1. **What is it?** An anonymous function that can be passed as a value, written `(a, b) -> a + b`. It implements a functional interface.
2. **Why introduced?** To remove the verbosity of anonymous inner classes and enable functional-style APIs such as Streams.
3. **Problem before feature.** Callbacks needed a full `new Comparator<T>() { ... }` class, with `this` pointing at the wrong object and a new class file per callback.
4. **Internal implementation.** The compiler desugars the lambda body into a `private static` (or instance) synthetic method `lambda$main$0`. At runtime `invokedynamic` bootstraps a call site via `LambdaMetafactory`, which generates a hidden class implementing the target interface on first use.
5. **JVM changes.** Introduced `invokedynamic` use in practice (added in Java 7, first widely exercised here). `LambdaMetafactory` and `MethodHandles` are the runtime support.
6. **Compiler changes.** `javac` performs target typing, lambda body analysis, capture analysis (effectively final locals) and generates the synthetic method. No inner class file is generated for lambdas.
7. **Memory impact.** Non-capturing lambdas are cached and allocated once per call site. Capturing lambdas allocate one small object per evaluation. Much lighter than an anonymous class per use.
8. **Performance impact.** First invocation pays bootstrap cost (tens of ms at startup for many lambdas). Steady-state is comparable to an inner class; the JIT inlines well.
9. **Production use case.** Event handlers, retry policies (`Supplier<T>`), strategy objects, and `Comparator` pipelines in order-processing services.
10. **Interview questions.** Why are lambdas not inner classes? What does "effectively final" mean? How does `this` differ inside a lambda? See the Common Interview Questions section.

Example: [`examples/LambdaExample.java`](examples/LambdaExample.java)

## Functional Interfaces

1. **What is it?** An interface with exactly one abstract method, annotated optionally with `@FunctionalInterface`. Core ones in `java.util.function`: `Predicate<T>`, `Function<T,R>`, `Supplier<T>`, `Consumer<T>`, `BiFunction<T,U,R>`, `UnaryOperator<T>`, `BinaryOperator<T>`, and primitive specialisations such as `IntPredicate`, `ToIntFunction`.
2. **Why introduced?** A standard vocabulary of function shapes so libraries interoperate without custom interfaces.
3. **Problem before feature.** Every library defined its own `Callback`, `Filter`, `Mapper` interfaces, making composition impossible.
4. **Internal implementation.** Plain interfaces; the lambda implements the single abstract method. Default methods such as `Predicate.and`, `Function.andThen` provide composition.
5. **JVM changes.** None beyond lambda support.
6. **Compiler changes.** `@FunctionalInterface` is checked at compile time; the compiler infers the target type.
7. **Memory impact.** Primitive specialisations (`IntFunction`, `IntPredicate`) avoid boxing and reduce allocation.
8. **Performance impact.** Using `IntUnaryOperator` instead of `UnaryOperator<Integer>` avoids boxing in hot loops.
9. **Production use case.** Pluggable validation rules (`Predicate<Order>`), pricing strategies (`Function<Quote, Price>`), lazy configuration (`Supplier<Config>`).
10. **Interview questions.** Difference between `Function` and `UnaryOperator`? Why do primitive specialisations exist? Can a functional interface extend another? (Yes, if it still has one abstract method.)

Example: [`examples/FunctionalInterfaceExample.java`](examples/FunctionalInterfaceExample.java)

## Method References

1. **What is it?** A shorthand for a lambda that only calls an existing method: `String::toUpperCase`, `System.out::println`, `ArrayList::new`.
2. **Why introduced?** Lambdas that merely forward to a method read worse than the method name itself.
3. **Problem before feature.** `s -> s.toUpperCase()` and `x -> new ArrayList<>()` repeated call structure everywhere.
4. **Internal implementation.** Four kinds: static (`Type::staticMethod`), bound instance (`obj::method`), unbound instance (`Type::instanceMethod`), constructor (`Type::new`). `LambdaMetafactory` links directly to the target method handle; no synthetic lambda body is generated.
5. **JVM changes.** Uses the same `invokedynamic` path as lambdas, with a direct method handle.
6. **Compiler changes.** `javac` resolves overloads against the functional descriptor. Ambiguity errors are common with overloaded methods (e.g. `String::valueOf`).
7. **Memory impact.** Same as lambdas; bound references capture the receiver.
8. **Performance impact.** Equivalent to a lambda; direct handles are inlined by the JIT.
9. **Production use case.** `map(Order::getTotal)`, `forEach(logger::info)`, `collect(Collectors.toCollection(TreeSet::new))`.
10. **Interview questions.** Four kinds of method references? When does `String::valueOf` fail to compile? Bound vs unbound receiver?

Example: [`examples/MethodReferenceExample.java`](examples/MethodReferenceExample.java)

## Stream API

1. **What is it?** A pipeline abstraction over a data source: a source, zero or more intermediate operations (`filter`, `map`, `sorted`, `distinct`, `limit`), and one terminal operation (`collect`, `reduce`, `forEach`, `findFirst`).
2. **Why introduced?** Declarative, composable data processing that can be parallelised without rewriting loops.
3. **Problem before feature.** Imperative loops mixed filtering, transformation and accumulation, were hard to reuse and parallelise.
4. **Internal implementation.** Pipelines are built as a linked chain of `Sink` stages. Nothing executes until the terminal operation. Short-circuiting operations (`findFirst`, `anyMatch`, `limit`) stop pulling elements early. Stateful operations (`sorted`, `distinct`) buffer.
5. **JVM changes.** None specific; relies on lambdas and default methods.
6. **Compiler changes.** Generic type inference of intermediate operations; `Spliterator` is the splitting mechanism.
7. **Memory impact.** Streams are lightweight objects but boxed primitives in `Stream<Integer>` allocate. Use `IntStream` for numbers.
8. **Performance impact.** For small collections, streams can be slower than loops due to setup and boxing. For large data and CPU-heavy functions, parallel streams can scale.
9. **Production use case.** Mapping DTOs, filtering orders by status, aggregating metrics per tenant.
10. **Interview questions.** Laziness? Why does `peek` not run without a terminal op? Can streams be reused? (No, `IllegalStateException`.)

Example: [`examples/StreamApiExample.java`](examples/StreamApiExample.java)

## Collectors

1. **What is it?** A reduction strategy passed to `Stream.collect`, provided by `Collectors`: `toList`, `toMap`, `groupingBy`, `partitioningBy`, `joining`, `counting`, `summingInt`, `mapping`.
2. **Why introduced?** Standard, composable reductions such as grouping and aggregation without hand-written accumulators.
3. **Problem before feature.** Grouping required nested maps and manual `containsKey`/`put` logic.
4. **Internal implementation.** A `Collector` is a supplier, accumulator, combiner and finisher. `groupingBy` uses a `HashMap` by default with a downstream collector per key.
5. **JVM changes.** None.
6. **Compiler changes.** Generic wildcards in collector signatures require explicit types in some chained calls.
7. **Memory impact.** `groupingBy` holds one intermediate container per key; `toMap` with a merge function avoids `IllegalStateException` but still stores all keys.
8. **Performance impact.** Use `Collectors.toMap` with a pre-sized map variant (`toMap(k, v, merge, TreeMap::new)`) only when ordering matters; the default `HashMap` is fast.
9. **Production use case.** Summaries per customer (`groupingBy(Order::getCustomerId, summingLong(...))`), partitioning valid vs invalid records.
10. **Interview questions.** `toMap` duplicate key behaviour? `groupingBy` default map type? Difference between `partitioningBy` and `groupingBy`?

Example: [`examples/CollectorsExample.java`](examples/CollectorsExample.java)

## Optional

1. **What is it?** A container that may or may not hold a non-null value: `Optional.of`, `ofNullable`, `empty`, `map`, `flatMap`, `orElse`, `orElseGet`, `orElseThrow`.
2. **Why introduced?** Make absence explicit in return types and reduce `NullPointerException`s.
3. **Problem before feature.** Callers forgot null checks; `null` meant different things in different APIs.
4. **Internal implementation.** A final class with a single `value` field; `empty()` is a singleton.
5. **JVM changes.** None.
6. **Compiler changes.** None; purely library.
7. **Memory impact.** One allocation per `Optional`. Avoid `Optional` fields and parameters (they add allocations and serialization issues).
8. **Performance impact.** Negligible in most code; avoid in tight loops over millions of elements.
9. **Production use case.** `repository.findById(id).map(...).orElseThrow(NotFoundException::new)`.
10. **Interview questions.** Should Optional be a field? Difference between `orElse` and `orElseGet`? Why not `Optional.get()` without `isPresent`?

Example: [`examples/OptionalExample.java`](examples/OptionalExample.java)

## CompletableFuture

1. **What is it?** A `Future` that can be completed manually and composed with `thenApply`, `thenCompose`, `thenCombine`, `allOf`, `anyOf`, `exceptionally`, `handle`.
2. **Why introduced?** Non-blocking composition of asynchronous work, replacing nested callbacks.
3. **Problem before feature.** `Future.get()` blocked; chaining required callback nesting.
4. **Internal implementation.** Stores a result plus a stack of dependent actions. Completion triggers dependents on the completing thread or the supplied `Executor`.
5. **JVM changes.** None; uses `ForkJoinPool.commonPool()` by default.
6. **Compiler changes.** None.
7. **Memory impact.** Each dependent action is an object; long chains allocate.
8. **Performance impact.** Always pass a dedicated `Executor` for I/O; the common pool is sized to CPU cores and blocking calls starve it.
9. **Production use case.** Fan-out calls to pricing, inventory and recommendation services and combine with `allOf`.
10. **Interview questions.** `thenApply` vs `thenCompose`? Why supply your own executor? Does `join` throw checked exceptions? (No, it throws `CompletionException`.)

Example: [`examples/CompletableFutureExample.java`](examples/CompletableFutureExample.java)

## Default and Static Interface Methods

1. **What is it?** Interfaces may contain method bodies marked `default`, and static methods such as `Comparator.naturalOrder()`.
2. **Why introduced?** Evolve interfaces (like `List.forEach`, `Collection.stream`) without breaking existing implementations.
3. **Problem before feature.** Adding a method to a public interface broke every implementation.
4. **Internal implementation.** Default methods are stored in the interface's class file; implementing classes inherit them. Conflict resolution: class methods win; otherwise the most specific interface wins; otherwise you must override.
5. **JVM changes.** Virtual dispatch resolves default methods through the itable/vtable machinery.
6. **Compiler changes.** Diamond inheritance rules; `Interface.super.method()` for explicit calls.
7. **Memory impact.** None.
8. **Performance impact.** Default method calls are as fast as regular virtual calls.
9. **Production use case.** Adding `Repository.findAllActive()` as a default method on a shared interface.
10. **Interview questions.** Diamond problem resolution? Can default methods override `Object` methods? (No.) Static methods in interfaces are not inherited.

Example: [`examples/DefaultMethodExample.java`](examples/DefaultMethodExample.java)

## Parallel Streams

1. **What is it?** `stream().parallel()` or `parallelStream()` splits the pipeline across the `ForkJoinPool.commonPool()` using `Spliterator`s.
2. **Why introduced?** Exploit multi-core CPUs for CPU-bound, associative reductions.
3. **Problem before feature.** Parallelising loops required manual thread pools and partitioning.
4. **Internal implementation.** Fork/join recursively splits the source until chunks are small, runs them, and merges results via the combiner.
5. **JVM changes.** Uses `ForkJoinPool` (Java 7).
6. **Compiler changes.** None.
7. **Memory impact.** Temporary per-task buffers; more boxing pressure with object streams.
8. **Performance impact.** Wins only for large, CPU-bound work on splittable sources (`ArrayList`, arrays, `IntStream.range`). Loses on small inputs, I/O, or `LinkedList`-like sources. Shared pool means one slow parallel stream can delay other parallel work in the JVM.
9. **Production use case.** CPU-heavy aggregation over a large in-memory dataset with no side effects; never for JDBC/HTTP calls.
10. **Interview questions.** Why is the common pool dangerous for blocking calls? Why must the reduction be associative? Why is `ArrayList.add` from a parallel `forEach` unsafe?

Example: [`examples/ParallelStreamExample.java`](examples/ParallelStreamExample.java)

## java.time API

1. **What is it?** Immutable, thread-safe date-time types: `LocalDate`, `LocalTime`, `LocalDateTime`, `ZonedDateTime`, `Instant`, `Duration`, `Period`, plus `DateTimeFormatter`.
2. **Why introduced?** Replace the mutable, buggy `Date`, `Calendar` and `SimpleDateFormat` (JSR-310).
3. **Problem before feature.** `SimpleDateFormat` was not thread-safe; `Date` months were 0-based; time zone handling was error-prone.
4. **Internal implementation.** Value types based on ISO-8601 chronology. `ZonedDateTime` combines a `LocalDateTime` with a `ZoneId` and uses the tzdb rules.
5. **JVM changes.** None; tzdb data is bundled.
6. **Compiler changes.** None.
7. **Memory impact.** Small immutable objects; safe to share.
8. **Performance impact.** Faster than `Calendar` for most operations; `DateTimeFormatter` instances should be constants.
9. **Production use case.** Business-day calculations, SLA deadlines, storing `Instant` in UTC and rendering per user `ZoneId`.
10. **Interview questions.** `Instant` vs `LocalDateTime`? Why store UTC? Why is `SimpleDateFormat` unsafe in a shared field?

Example: [`examples/DateTimeApiExample.java`](examples/DateTimeApiExample.java)

## Nashorn JavaScript Engine

1. **What is it?** A JavaScript engine implemented in Java, accessible through `javax.script` (`ScriptEngineManager.getEngineByName("nashorn")`), JEP 174.
2. **Why introduced?** Run JavaScript on the JVM, sharing Java objects with scripts, and provide a faster engine than Rhino.
3. **Problem before feature.** Rhino was slow and lacked modern ECMAScript features.
4. **Internal implementation.** Parses JavaScript into an AST, then generates JVM bytecode using `invokedynamic` for property and method access.
5. **JVM changes.** Heavy use of `invokedynamic`.
6. **Compiler changes.** None (javac is not involved).
7. **Memory impact.** Generated classes for each script; significant metaspace usage for large scripts.
8. **Performance impact.** Good throughput for scripts but startup cost is high.
9. **Production use case.** Rarely used now; examples were rules engines and config expressions.
10. **Interview questions.** Why was it deprecated in 11 (JEP 335) and removed in 15 (JEP 372)? What replaces it? (GraalVM JavaScript, or running JS in a separate process.)

Example: [`examples/NashornExample.java`](examples/NashornExample.java) (prints a skip message on JDK 15+ because the engine is absent)

## Type Inference

1. **What is it?** Improved generic inference for lambdas and method arguments (JEP 101 generalised target-type inference), so `Collections.emptyList()` infers its type from context.
2. **Why introduced?** Lambdas need target typing; without it, every generic call needed explicit type arguments.
3. **Problem before feature.** `Collections.<String>emptyList()` had to be spelled out in many argument positions.
4. **Internal implementation.** The compiler uses the target type (assignment, argument, return) to infer type variables, including through lambda return expressions.
5. **JVM changes.** None.
6. **Compiler changes.** Inference algorithm in `javac` extended; type annotations (JSR-308) added.
7. **Memory impact.** None.
8. **Performance impact.** None at runtime.
9. **Production use case.** Clean generic helper APIs for mapping and transformations.
10. **Interview questions.** What is target typing? What is a poly expression? Why does `var` not exist yet in Java 8? (It arrived in Java 10.)

Example: [`examples/TypeInferenceExample.java`](examples/TypeInferenceExample.java)

## Concurrency Improvements

1. **What is it?** `LongAdder`, `ConcurrentHashMap.compute/merge/computeIfAbsent`, `StampedLock`, `CompletableFuture`, `AtomicLong` improvements, and `ForkJoinPool` common pool.
2. **Why introduced?** Scale contended counters and maps better than `AtomicLong` and `synchronized` under high contention.
3. **Problem before feature.** Single-cell CAS (`AtomicLong`) spins under contention; `ConcurrentHashMap.get`-then-`put` races.
4. **Internal implementation.** `LongAdder` stripes updates across `Cell[]` and sums on read. `ConcurrentHashMap.compute` runs atomically per bin. `StampedLock` offers optimistic reads that validate a stamp.
5. **JVM changes.** Uses `Unsafe` and CAS intrinsics.
6. **Compiler changes.** None.
7. **Memory impact.** `LongAdder` uses more memory (cell array), roughly one cache line per cell.
8. **Performance impact.** `LongAdder` is much faster for write-heavy counters; `AtomicLong` is better when you need an exact value on every read.
9. **Production use case.** Request counters and metrics (`LongAdder`), per-key caches (`ConcurrentHashMap.compute`), read-mostly configuration (`StampedLock`).
10. **Interview questions.** `LongAdder` vs `AtomicLong`? Why is `get-then-put` on `ConcurrentHashMap` unsafe? What does `StampedLock.validate` do?

Example: [`examples/ConcurrencyImprovementsExample.java`](examples/ConcurrencyImprovementsExample.java)

---

# Code Examples

Each subsection shows an inline snippet and links to the full, compiling example.

## Simple Example

```java
List<String> names = Arrays.asList("ann", "bob", "carol");
names.forEach(System.out::println);                       // method reference
List<String> upper = names.stream()
        .map(String::toUpperCase)
        .collect(Collectors.toList());                    // ANN, BOB, CAROL
```
Full file: [`examples/LambdaExample.java`](examples/LambdaExample.java), [`examples/MethodReferenceExample.java`](examples/MethodReferenceExample.java)

## Intermediate Example

```java
Map<Boolean, List<Integer>> parts = IntStream.rangeClosed(1, 10).boxed()
        .collect(Collectors.partitioningBy(n -> n % 2 == 0));
Map<Integer, Long> byLength = Stream.of("a", "bb", "cc", "ddd")
        .collect(Collectors.groupingBy(String::length, Collectors.counting()));
```
Full file: [`examples/CollectorsExample.java`](examples/CollectorsExample.java)

## Production Example

```java
CompletableFuture<Price> price = CompletableFuture.supplyAsync(() -> pricing.quote(sku), ioPool);
CompletableFuture<Stock> stock = CompletableFuture.supplyAsync(() -> inventory.check(sku), ioPool);
Quote quote = price.thenCombine(stock, Quote::new)
        .exceptionally(ex -> Quote.unavailable(sku))
        .join();
```
Full file: [`examples/CompletableFutureExample.java`](examples/CompletableFutureExample.java)

## Enterprise Example

```java
Map<String, Long> revenueByRegion = orders.stream()
        .filter(o -> o.getStatus() == Status.PAID)
        .collect(Collectors.groupingBy(Order::getRegion,
                 Collectors.summingLong(Order::getAmountCents)));
```
Full file: [`examples/ConcurrencyImprovementsExample.java`](examples/ConcurrencyImprovementsExample.java) and [`examples/CollectorsExample.java`](examples/CollectorsExample.java)

## Microservice Example

```java
Optional<Customer> customer = repository.findById(id);
return customer.map(Customer::getEmail)
               .orElseThrow(() -> new NotFoundException("customer " + id));
```
Full file: [`examples/OptionalExample.java`](examples/OptionalExample.java)

---

# Internals

## How the JVM processes lambdas

```mermaid
flowchart LR
    A[Source: lambda expression] --> B[javac: desugar to private synthetic method lambda$x$0]
    B --> C[Emit invokedynamic call site with LambdaMetafactory bootstrap]
    C --> D[First execution: bootstrap creates hidden class implementing the interface]
    D --> E[Call site linked to a constant or factory MethodHandle]
    E --> F[Subsequent calls: JIT inlines the target]
```

## Stream pipeline sequence

```mermaid
sequenceDiagram
    participant C as Caller
    participant S as Stream pipeline
    participant Src as Source (List)
    participant T as Terminal op
    C->>S: filter(...).map(...).findFirst()
    Note over S: intermediate ops only build stages (lazy)
    C->>T: findFirst()
    T->>Src: pull element 1
    Src-->>S: element 1
    S->>S: filter, map
    alt matches
        S-->>T: value found, short-circuit
    else no match
        T->>Src: pull next element
    end
    T-->>C: Optional result
```

## Bytecode generated for a lambda (javap style)

```text
$ javap -p -c LambdaExample
  private static java.lang.String lambda$main$0(java.lang.String);
    Code:
       0: aload_0
       1: invokevirtual #7   // Method java/lang/String.toUpperCase:()Ljava/lang/String;
       4: areturn

  public static void main(java.lang.String[]);
    Code:
       0: invokedynamic #13,  0  // InvokeDynamic #0:apply:()Ljava/util/function/Function;
       5: ...
```
The `invokedynamic` target is `LambdaMetafactory.metafactory`, which links the call site to a generated implementation of `Function`.

## Memory allocation

- Non-capturing lambdas: one instance per call site, cached.
- Capturing lambdas: one object per evaluation holding captured values.
- Streams: pipeline stage objects per operation; primitive streams avoid boxing.
- `LongAdder`: `Cell[]` array sized with CPU count, padded to avoid false sharing.

## Garbage collection impact

- Short-lived lambda and stream objects die young and are handled by the young generation efficiently.
- `Stream<Integer>` boxing creates `Integer` objects that increase young-GC frequency in hot loops.
- Nashorn generated classes live in Metaspace until class unloading.

## Performance benchmarks (indicative only)

> The numbers below are **indicative**, not measured results. Real performance depends on hardware, JIT warm-up and data shape. Measure with JMH before drawing conclusions.

| Scenario (indicative) | Loop | Stream sequential | Stream parallel (8 cores) |
|---|---|---|---|
| Sum 10 M ints (primitive) | fastest | close to loop | faster for very large N |
| Sum 10 M `Integer` objects | fast | slower (boxing) | mixed |
| Small list (100 items) | fastest | slower (setup) | slowest (fork/join overhead) |

**Methodology guidance (JMH)**
- Use `@Benchmark`, `@Warmup(iterations = 5)`, `@Measurement(iterations = 5)`, `@Fork(2)`.
- Consume results with `Blackhole` to prevent dead-code elimination.
- Run on a quiet machine, pin CPU frequency, report mean and error, and include JVM flags.

---

# Comparison Table

| Topic | Before Java 8 | Java 8 | Notes |
|---|---|---|---|
| Callbacks | Anonymous inner class | Lambda | Less code, no new class file |
| Collection processing | Imperative loops | Stream API | Lazy, composable |
| Absent values | `null` | `Optional` | Explicit in signatures |
| Async | `Future.get()` blocking | `CompletableFuture` | Composable, non-blocking |
| Dates | `Date`, `Calendar`, `SimpleDateFormat` | `java.time` | Immutable, thread-safe |
| Interface evolution | Breaks implementations | Default methods | Diamond rules apply |
| Contended counter | `AtomicLong` | `LongAdder` | Write-heavy workloads |
| JavaScript on JVM | Rhino | Nashorn | Removed in 15 |

---

# Best Practices

- Prefer method references when they read clearly; prefer lambdas when logic is non-trivial.
- Keep lambdas short and side-effect free; extract named methods for anything over a few lines.
- Use primitive streams (`IntStream`, `LongStream`) for numeric work.
- Use `Optional` only as a return type; never as a field or parameter.
- Pass an explicit `Executor` to `CompletableFuture` for I/O work.
- Define `DateTimeFormatter` as constants; store instants in UTC.
- Use `LongAdder` for write-heavy counters, `AtomicLong` when exact reads are needed.
- Measure parallel streams with JMH before enabling them.

# Anti-Patterns

- Using `parallelStream()` for blocking I/O or database calls (starves the common pool).
- `Optional.get()` without a presence check, or `Optional.of(null)`.
- `forEach` with side effects into a shared `ArrayList` in a parallel stream.
- `peek` for business logic (it is a debugging aid and may be skipped by short-circuit optimisations).
- Reusing a consumed `Stream`.
- `SimpleDateFormat` stored in a static or instance field and used from multiple threads.
- `ConcurrentHashMap` `containsKey` followed by `put` (use `computeIfAbsent`).

---

# Migration Guide

**From Java 7 to Java 8**
1. Compile with `-source 8 -target 8` (or `--release 8`) and fix any compile warnings.
2. Replace anonymous `Comparator`s with `Comparator.comparing(...)`.
3. Replace loops that filter/map/collect with streams where readability improves.
4. Replace `Date`/`Calendar` with `java.time` at the boundaries first (serialisation, persistence).
5. Replace `AtomicLong` counters with `LongAdder` where contention is measured.
6. Verify parallel stream usage and executors under load.

**From Java 8 to Java 11 (see the Java 11 guide)**
- Nashorn is deprecated (JEP 335); migrate scripts to a supported engine or a separate process.
- `javax.xml.bind` and other Java EE modules are removed; add the external dependencies.
- Use `Optional.isEmpty()`, `Predicate.not`, and `String.strip` where they simplify code.

---

# FAQ

**Q: Are lambdas slower than inner classes?**
A: Generally no. Once linked, they perform similarly. Startup cost is slightly higher for the first use.

**Q: Why does `Optional` not implement `Serializable`?**
A: It was intentionally left out; store the nullable value and wrap it in `Optional` at the API boundary.

**Q: Is `parallelStream` always faster?**
A: No. It helps large, CPU-bound, splittable workloads. Measure first.

**Q: Can I put `Optional` in a DTO?**
A: Avoid it. Use nullable fields with clear documentation or dedicated types.

**Q: Why is `Nashorn` removed?**
A: Maintenance cost and low demand; JEP 372 removed it in JDK 15.

---

# References

- JEP 126: Lambda Expressions and Virtual Extension Methods – https://openjdk.org/jeps/126
- JEP 101: Generalized Target-Type Inference – https://openjdk.org/jeps/101
- JEP 174: Nashorn JavaScript Engine – https://openjdk.org/jeps/174
- JEP 335: Deprecate the Nashorn JavaScript Engine – https://openjdk.org/jeps/335
- JEP 372: Remove the Nashorn JavaScript Engine – https://openjdk.org/jeps/372
- JSR-310 (java.time) – https://jcp.org/en/jsr/detail?id=310
- Java 8 `java.util.stream` Javadoc – https://docs.oracle.com/javase/8/docs/api/java/util/stream/package-summary.html
- Java 8 `java.util.concurrent.CompletableFuture` Javadoc – https://docs.oracle.com/javase/8/docs/api/java/util/concurrent/CompletableFuture.html
- Java 8 `java.util.Optional` Javadoc – https://docs.oracle.com/javase/8/docs/api/java/util/Optional.html
- Java 8 `java.time` Javadoc – https://docs.oracle.com/javase/8/docs/api/java/time/package-summary.html
- JMH – https://github.com/openjdk/jmh

---

# Screenshots placeholders

![Lambda bytecode placeholder](../../Diagrams/placeholder.png)

![Stream pipeline diagram placeholder](../../Diagrams/placeholder.png)

![JConsole CompletableFuture thread pool placeholder](../../Diagrams/placeholder.png)

---

# Common Interview Questions

Answers are concise. Numbering is continuous across levels.

## Basic

1. **What is a lambda expression?** An anonymous function implementing a functional interface, e.g. `(a, b) -> a + b`.
2. **What is a functional interface?** An interface with exactly one abstract method.
3. **What does `@FunctionalInterface` do?** Asks the compiler to verify the single-abstract-method rule.
4. **Name four `java.util.function` interfaces.** `Predicate`, `Function`, `Supplier`, `Consumer`.
5. **What are the four kinds of method references?** Static, bound instance, unbound instance, constructor.
6. **What is a stream?** A lazily evaluated sequence of elements supporting aggregate operations.
7. **Intermediate vs terminal operation?** Intermediate returns a stream and is lazy; terminal produces a result and triggers execution.
8. **Are streams reusable?** No; reuse throws `IllegalStateException`.
9. **What does `Optional.empty()` return?** A shared empty `Optional` instance.
10. **What is `Optional.orElse` vs `orElseGet`?** `orElse` always evaluates its argument; `orElseGet` evaluates the supplier only when empty.
11. **What is a default method?** An interface method with an implementation, allowing interface evolution.
12. **What is `java.time.LocalDate`?** An immutable date without time or zone.
13. **What is `Instant`?** A point on the UTC timeline, nanosecond precision.
14. **What is `CompletableFuture`?** A future that can be completed manually and composed asynchronously.
15. **What is `parallelStream`?** A stream executed on the ForkJoin common pool.
16. **What does `Collectors.joining` do?** Concatenates strings with optional delimiter, prefix and suffix.
17. **What is `Collectors.partitioningBy`?** Splits elements into a map with `true` and `false` keys.
18. **What is `LongAdder`?** A striped counter optimised for high-contention increments.
19. **What is Nashorn?** A JavaScript engine for the JVM, deprecated in 11 and removed in 15.
20. **What is target typing?** The compiler infers a lambda's or generic call's type from its context.
21. **What is "effectively final"?** A local variable that is never reassigned after initialisation, required for capture by lambdas.
22. **Does `peek` always execute?** No; it may be skipped when short-circuiting or when the count is known.
23. **What is `ConcurrentHashMap.compute`?** An atomic remapping of a key's value.
24. **What is `StampedLock`?** A lock with optimistic read support using validation stamps.
25. **What is `ZonedDateTime`?** A date-time with a time zone identifier and offset.

## Intermediate

26. **Why are lambdas not inner classes?** They do not create a new class file per use, `this` refers to the enclosing instance, and they are linked with `invokedynamic`.
27. **How does `this` behave in a lambda?** It refers to the enclosing class instance, not the lambda.
28. **How does `LambdaMetafactory` work?** It bootstraps a call site that generates an implementation class of the functional interface on first use.
29. **Why must reductions be associative for parallel streams?** Chunks reduce independently and results combine in arbitrary order.
30. **Why is `ArrayList.add` from `parallel().forEach` unsafe?** Concurrent unsynchronised mutation corrupts the list; use `collect` instead.
31. **How do you handle `toMap` duplicate keys?** Provide a merge function as the third argument.
32. **What is the default map returned by `groupingBy`?** `HashMap`; use the four-argument form with `TreeMap::new` for ordering.
33. **Diamond problem with default methods?** If two interfaces provide the same default, the implementing class must override and may call `A.super.m()`.
34. **Can a default method override `Object.toString`?** No; compile error.
35. **Why is `SimpleDateFormat` not thread-safe?** It holds mutable internal calendar state.
36. **Why use `DateTimeFormatter` constants?** They are immutable and thread-safe, avoiding repeated parsing setup.
37. **What is `Optional.flatMap` for?** Chaining functions that already return `Optional`, avoiding `Optional<Optional<T>>`.
38. **What does `CompletableFuture.allOf` return?** A `CompletableFuture<Void>` completed when all inputs complete.
39. **What is the danger with the common pool?** Blocking tasks occupy workers, starving other parallel work.
40. **How do you give `CompletableFuture` a custom pool?** Pass an `Executor` to `supplyAsync` or other async methods.
41. **What is the difference between `thenApply` and `thenCompose`?** `thenApply` maps values; `thenCompose` flattens a dependent `CompletableFuture`.
42. **What does `exceptionally` do?** Recovers from a failure by computing a fallback value.
43. **`LongAdder.sum()` consistency?** It is not an atomic snapshot under concurrent writes.
44. **Why is `Stream<Integer>` slower than `IntStream`?** Boxing and unboxing allocate and add indirection.
45. **How does `sorted` behave in a stream?** It is stateful and buffers all elements before emitting.
46. **How does `limit` interact with `sorted`?** `sorted` still consumes all upstream elements before `limit` can emit.
47. **What is a `Spliterator`?** An iterator that can split its source, used by parallel streams.
48. **Why avoid `Optional` as a method parameter?** It adds overhead and gives callers two ways to express absence; overloads are clearer.
49. **How does `Comparator.thenComparing` help?** It chains secondary sort keys without manual branching.
50. **What is `Collectors.toUnmodifiableList`?** Not available in Java 8; it arrived in Java 10. Use `Collections.unmodifiableList`.

## Advanced

51. **How does the stream pipeline avoid intermediate collections?** Stages are chained `Sink`s; elements flow one at a time through the chain.
52. **What is fusion in streams?** The JVM and JIT can inline stages, reducing call overhead.
53. **How is `ForkJoinPool` work-stealing used?** Idle workers steal tasks from busy workers' deques, improving load balance.
54. **Why does parallel `reduce` need an identity and combiner?** The identity seeds each chunk; the combiner merges partial results.
55. **What is the cost of `LongAdder` on read?** `sum()` iterates all cells, so reads are slower than `AtomicLong.get`.
56. **Why does `LongAdder` reduce contention?** Threads update different cells, avoiding CAS retries on one memory location.
57. **How does `ConcurrentHashMap.compute` lock?** It synchronises on the bin's first node, not the whole map.
58. **How does `StampedLock` optimistic reading work?** Read the stamp, read fields, validate; if invalid, fall back to a read lock.
59. **Why is `StampedLock` not reentrant?** Reentrancy would complicate stamp validation; it is a design trade-off.
60. **Explain the `Nashorn` invokedynamic usage.** Property and method call sites are linked dynamically, improving performance over Rhino.
61. **Why did Nashorn's removal matter?** Projects depending on it needed GraalVM JS or an external engine.
62. **What is generalised target-type inference (JEP 101)?** Inference of generic method arguments from target types, enabling lambdas in generic call contexts.
63. **Why can `Collectors.toMap` with `HashMap` produce non-deterministic iteration?** `HashMap` order is not guaranteed; use `LinkedHashMap` or `TreeMap`.
64. **How do you test lambdas?** Extract them into named methods or inject functional interfaces, then test those directly.
65. **What is `CompletableFuture` exception wrapping?** `join` and `get` wrap failures in `CompletionException` or `ExecutionException`.
66. **How do you cancel a `CompletableFuture`?** `cancel(true)` completes exceptionally with `CancellationException`; underlying work may continue.
67. **What JIT optimisation helps lambdas?** Monomorphic call-site inlining of the linked target.
68. **Why are non-capturing lambdas cached?** The call site can return the same instance because no state is captured.
69. **What is the memory cost of `parallelStream` on a `LinkedList`?** Splitting is poor, so the pipeline degrades to near-sequential with extra overhead.
70. **How do default methods affect binary compatibility?** Adding a default method is binary compatible; removing or changing one is not.
71. **How does `java.time` store `Instant`?** As seconds since epoch plus nanosecond adjustment.
72. **Why are `java.time` classes immutable?** Thread safety and safe sharing without defensive copies.
73. **What is the purpose of `ZoneRules`?** Describe offset transitions for a region, including DST.
74. **How do you avoid DST bugs?** Store `Instant` and convert to `ZonedDateTime` only for display.
75. **How do primitive specialisations reduce GC pressure?** They avoid per-element boxing objects.

## Architect Level

76. **Design a parallel aggregation service: when do you use streams vs an executor?** Use parallel streams for pure CPU, splittable in-memory work; use a dedicated executor with bounded queues for I/O or mixed workloads.
77. **How would you isolate blocking work from the common pool?** Use a dedicated `ThreadPoolExecutor` per workload class, with bounded queues and rejection policies.
78. **Design backpressure for `CompletableFuture` chains.** Bound the executor queue, cap in-flight futures with a semaphore, and time out with `orTimeout` (Java 9+) or `completeOnTimeout`.
79. **How do you migrate a shared library to add an API without breaking clients?** Add a default method with a sensible implementation, and document binary compatibility.
80. **How do you guarantee correctness of a concurrent cache built on `ConcurrentHashMap`?** Use `computeIfAbsent` for atomic loads and avoid calling back into the map from the mapping function.
81. **What are the observability risks of lambdas in production stack traces?** Synthetic names like `lambda$main$0` make traces harder; name methods for hot paths.
82. **How do you choose between `LongAdder` and `AtomicLong` for a metric?** `LongAdder` for write-heavy counters read periodically; `AtomicLong` for values needing exact, frequent reads or CAS logic.
83. **How do you enforce time zone correctness across services?** Standardise on `Instant` in APIs and databases, document `ZoneId` at the edge, and test DST transitions.
84. **What is your strategy for removing Nashorn from a platform?** Inventory scripts, rewrite to Java or a supported engine, run regression tests, and deploy behind a feature flag.
85. **How do you reason about the cost of `Optional` in a hot path?** Benchmark with JMH; usually negligible, but avoid it in per-element loops over millions of items.
86. **How would you detect misuse of the common pool in production?** Monitor `ForkJoinPool` queue depth and active thread counts via JMX, and alert on blocked workers.
87. **What is the trade-off of using `StampedLock` over `ReentrantReadWriteLock`?** Better read throughput with optimistic reads, but no reentrancy and more complex code.
88. **How do you ensure ordering guarantees in a parallel pipeline?** Use `forEachOrdered` or ordered collectors, accepting the throughput cost.
89. **What is the impact of default methods on library design?** They enable evolution but create hidden implementation coupling; document overrides.
90. **Design an event pipeline using functional interfaces.** Define `Predicate` filters, `Function` transforms and `Consumer` sinks, then compose them and inject through configuration.
91. **How do you guard against thundering herds in `CompletableFuture`-based caches?** Use `computeIfAbsent` with a single loader and a short expiry.
92. **How do you test behaviour that depends on `ForkJoinPool` size?** Inject a custom pool or set `java.util.concurrent.ForkJoinPool.common.parallelism` in tests.
93. **How do you prevent lambdas from capturing too much memory?** Capture only needed values and avoid capturing large objects from enclosing scopes.
94. **Why is an unordered `Collectors.groupingBy` result a design concern?** Downstream consumers may depend on order; choose the map type explicitly.
95. **What is the role of `Spliterator` characteristics?** They let the pipeline skip work (e.g., `SIZED`, `SORTED`) and choose optimal algorithms.
96. **How would you measure the effect of boxing in a stream pipeline?** Compare `Stream<Integer>` and `IntStream` with JMH and allocation profiling (JFR or async-profiler).
97. **What is the risk of `CompletableFuture.get()` without a timeout?** Threads can block indefinitely; always use timed `get` or `orTimeout`.
98. **How do you handle partial failures in `allOf` fan-out?** Handle each future individually, aggregate fallbacks, and report which dependencies failed.
99. **Why prefer `java.time` over `Date` at API boundaries?** It is immutable, explicit about zones, and avoids month-indexing bugs.
100. **How do you choose between `ConcurrentHashMap` and `synchronized` maps for a service cache?** `ConcurrentHashMap` for concurrent reads and atomic compute operations; `synchronized` only for simple, low-contention cases.
101. **What is your checklist before enabling parallel streams in production?** Verify CPU-bound work, splittable source, associative and side-effect-free operations, JMH evidence, and isolation from blocking calls.
