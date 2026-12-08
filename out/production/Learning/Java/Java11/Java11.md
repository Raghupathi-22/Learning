# Java 11 – Interview Master Guide

> Code samples live in [`examples/`](examples/). Every example compiles with `javac --release 11` and runs standalone.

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

Java 11 was released in September 2018. It is the first **Long-Term Support (LTS)** release under the new six-month cadence that began with Java 9, and it is the version most enterprises standardised on after Java 8.

**Why it was released**
- Make the six-month release train sustainable: Java 11 consolidated Java 9 and 10 features into an LTS baseline.
- Modernise the standard library: HTTP/2 client, string and file helpers, and collection conveniences.
- Improve operations: Java Flight Recorder (JFR) is open-sourced, ZGC arrives as an experimental low-latency collector, and Epsilon GC supports performance testing.
- Simplify tooling: single-file source launch lets developers run `java Hello.java` without a build step.

**Problems solved**
- `HttpURLConnection` was dated and hard to use; `java.net.http.HttpClient` adds HTTP/2, async and WebSocket.
- Common string and file tasks required utility libraries (`StringUtils`, `commons-io`).
- Production profiling needed agents or expensive tooling; JFR is built in with low overhead.
- Long GC pauses on large heaps; ZGC targets pauses under about 10 ms.
- Synthetic accessor methods (`access$000`) bloated bytecode and confused stack analysis; nestmates fixed that.
- TLS 1.0/1.1 and weak ciphers: TLS 1.3 is now supported by default.

**Business benefits**
- Lower operational cost: JFR and Epsilon reduce diagnosis and benchmarking effort.
- Fewer third-party dependencies for HTTP and file handling, reducing supply-chain risk.
- Lower tail latency for latency-sensitive services with ZGC.
- LTS support gives a stable platform for multi-year roadmaps.

**Industry adoption**
- Java 11 became a widely deployed LTS in banking, cloud-native services and Android-adjacent tooling. Many frameworks (Spring Boot 2.x, Quarkus, Micronaut) certified it early. Java 17 and 21 later succeeded it as LTS releases; Java 11 remains common in production.

---

# Feature-by-Feature Deep Explanation

Each feature below follows the same 10 points.

## `var` in Lambda Parameters

1. **What is it?** Allows `var` as the type of implicitly typed lambda parameters, `(var a, var b) -> a + b`, primarily so annotations can be added to them.
2. **Why introduced?** To let developers put annotations such as `@NotNull` on lambda parameters without writing the type. Introduced by JEP 323.
3. **Problem before feature.** Annotated lambda parameters required explicit types, which were verbose and duplicated generics.
4. **Internal implementation.** Purely a compile-time construct; `var` is replaced by the inferred type, and the lambda is compiled exactly as before.
5. **JVM changes.** None.
6. **Compiler changes.** `javac` allows `var` in lambda parameter lists, but you cannot mix `var` with implicit types or explicit types in one lambda.
7. **Memory impact.** None.
8. **Performance impact.** None; identical bytecode.
9. **Production use case.** Declarative validation annotations on lambda parameters in framework code.
10. **Interview questions.** Can you mix `var` with implicit parameters? Why does `var` exist in lambdas if implicit typing already works? (For annotations.)

Example: [`examples/VarInLambdaExample.java`](examples/VarInLambdaExample.java)

## HTTP Client (`java.net.http`)

1. **What is it?** A standard HTTP client supporting HTTP/1.1 and HTTP/2, synchronous and asynchronous calls, and WebSocket. Introduced as a standard API by JEP 321.
2. **Why introduced?** `HttpURLConnection` was hard to use, lacked HTTP/2 and async support, and was difficult to test.
3. **Problem before feature.** Developers used Apache HttpClient or OkHttp, or wrote fragile `HttpURLConnection` code with manual stream handling.
4. **Internal implementation.** `HttpClient` owns a connection pool and selector threads; `sendAsync` returns a `CompletableFuture`. HTTP/2 multiplexes streams over one connection.
5. **JVM changes.** None; implemented in Java inside the `java.net.http` module.
6. **Compiler changes.** None.
7. **Memory impact.** The client holds connection pools and buffers; reuse one instance.
8. **Performance impact.** HTTP/2 multiplexing reduces connection count; async enables high concurrency with fewer threads.
9. **Production use case.** Service-to-service calls with timeouts, retry, and async fan-out to downstream APIs.
10. **Interview questions.** Why reuse `HttpClient`? What does `sendAsync` return? How do you set timeouts?

Example: [`examples/HttpClientExample.java`](examples/HttpClientExample.java)

## String Methods (`isBlank`, `strip`, `lines`, `repeat`)

1. **What is it?** New `String` methods: `isBlank`, `strip`, `stripLeading`, `stripTrailing`, `lines`, `repeat`.
2. **Why introduced?** Common text tasks needed utility libraries; `trim` was not Unicode-aware.
3. **Problem before feature.** `trim().isEmpty()` missed Unicode whitespace; splitting lines was clumsy.
4. **Internal implementation.** `strip` uses `Character.isWhitespace`; `lines` returns a lazy `Stream<String>` splitting on `\n`, `\r`, or `\r\n`; `repeat` pre-sizes its buffer.
5. **JVM changes.** None.
6. **Compiler changes.** None.
7. **Memory impact.** `lines` is lazy; `repeat` allocates one result string.
8. **Performance impact.** `repeat` is efficient for padding; `strip` avoids copies when there is nothing to strip.
9. **Production use case.** Sanitising user input, parsing config text, building fixed-width reports.
10. **Interview questions.** `trim` vs `strip`? Does `lines` handle `\r\n`? Is `isBlank` the same as `isEmpty`?

Example: [`examples/StringMethodsExample.java`](examples/StringMethodsExample.java)

## Files API (`readString`, `writeString`)

1. **What is it?** `Files.readString` and `Files.writeString` read or write an entire file as a `String` with an explicit `Charset`.
2. **Why introduced?** Eliminate boilerplate around `BufferedReader`/`BufferedWriter` for small-to-medium files.
3. **Problem before feature.** Reading a file into a string needed a loop or `new String(Files.readAllBytes(...))` with a manual charset.
4. **Internal implementation.** Uses a `ByteBuffer`-backed decoder/encoder; reads the entire file into memory.
5. **JVM changes.** None.
6. **Compiler changes.** None.
7. **Memory impact.** Whole file loaded: memory equal to file size times decode overhead; strings are limited to about 2 GB.
8. **Performance impact.** Fast for small files; for large files, stream with `Files.lines` or `BufferedReader`.
9. **Production use case.** Reading JSON templates, writing generated reports, atomic config replacement.
10. **Interview questions.** `readString` vs `readAllBytes`? Are BOMs stripped? When should you stream?

Example: [`examples/FilesApiExample.java`](examples/FilesApiExample.java)

## Collection Improvements

1. **What is it?** `Collection.toArray(IntFunction<T[]>)`, `Predicate.not`, `Optional.isEmpty`, and Java 10 factories `List.copyOf`, `Set.copyOf`, `Map.copyOf`, `Collectors.toUnmodifiableList/Set/Map`.
2. **Why introduced?** Remove common idioms: `toArray(new String[0])`, `s -> !s.isBlank()`, and defensive copies.
3. **Problem before feature.** Developers passed `new T[0]` or wrote negated lambdas; defensive copies were ad hoc.
4. **Internal implementation.** `toArray(IntFunction)` is a default method calling the generator with the size; `Predicate.not` wraps the predicate; `copyOf` produces immutable collections, rejecting nulls.
5. **JVM changes.** None.
6. **Compiler changes.** None.
7. **Memory impact.** `copyOf` allocates a new collection; unmodifiable factories are compact.
8. **Performance impact.** Immutable collections are efficient for reads; copying costs O(n).
9. **Production use case.** Publishing immutable snapshots of configuration, filtering null/blank entries.
10. **Interview questions.** Is `List.copyOf` a view? Why does `toArray(String[]::new)` exist? How does `Predicate.not` help method references?

Example: [`examples/CollectionImprovementsExample.java`](examples/CollectionImprovementsExample.java)

## Java Flight Recorder (JFR)

1. **What is it?** A low-overhead event recording framework built into the JVM, open-sourced in Java 11 (JEP 328). Records JVM and application events to `.jfr` files.
2. **Why introduced?** Production diagnostics without attaching heavyweight profilers or restarting services.
3. **Problem before feature.** Profiling required commercial tools or agents with significant overhead.
4. **Internal implementation.** Events are written to thread-local buffers and flushed to a global repository; sampling and settings are configured per event (`default` and `profile` settings).
5. **JVM changes.** Event instrumentation points in the interpreter, JIT and runtime; `jcmd JFR.*` commands.
6. **Compiler changes.** None; custom events are subclasses of `jdk.jfr.Event`.
7. **Memory impact.** Buffers are small and bounded; recordings can use disk space significantly.
8. **Performance impact.** Typically about 1 percent overhead with default settings; more with aggressive sampling.
9. **Production use case.** Continuous recording of allocation, GC and lock contention on a live service; post-incident analysis.
10. **Interview questions.** How do you start JFR at launch? What is the difference between `default` and `profile` settings? How do you read a `.jfr` file?

Example: [`examples/FlightRecorderExample.java`](examples/FlightRecorderExample.java) (run flags are in the file comments)

## ZGC (Experimental)

1. **What is it?** A scalable low-latency garbage collector with pause times targeted under 10 ms regardless of heap size (JEP 333). Experimental in Java 11, Linux x64 only.
2. **Why introduced?** Large heaps with G1 can produce long pauses; many services need predictable latency.
3. **Problem before feature.** Stop-the-world pauses grew with heap size and live set.
4. **Internal implementation.** Concurrent marking, relocation and reference processing using colored pointers and load barriers. Objects can be moved while application threads run.
5. **JVM changes.** New collector implementation, load barriers in the JIT and interpreter.
6. **Compiler changes.** None beyond barrier code generation.
7. **Memory impact.** Needs extra heap headroom; multi-mapped address space.
8. **Performance impact.** Lower pause times with some throughput cost; benchmark your workload.
9. **Production use case.** Trading or real-time APIs with strict p99 latency targets.
10. **Interview questions.** How do you enable ZGC in Java 11? Why is it "experimental"? What are colored pointers?

Example: [`examples/ZgcIntroExample.java`](examples/ZgcIntroExample.java)

## Nest-Based Access Control

1. **What is it?** Nested classes and their enclosing class form a "nest" in which private members are accessible directly (JEP 181).
2. **Why introduced?** Remove synthetic `access$NNN` accessor methods that javac generated for private access between nested classes.
3. **Problem before feature.** Accessors bloated class files, confused stack traces, and complicated debugging and tooling.
4. **Internal implementation.** Class files carry `NestHost` and `NestMembers` attributes; the JVM checks nestmate membership at access time.
5. **JVM changes.** New class file attributes and access checks; class file version 55.
6. **Compiler changes.** javac emits nest attributes instead of accessors.
7. **Memory impact.** Fewer classes and methods loaded.
8. **Performance impact.** Slight improvement from removing accessor calls; JIT inlines direct access.
9. **Production use case.** Cleaner generated code for builders and inner helper classes; better debugging.
10. **Interview questions.** What are nestmates? How do you inspect a nest with `Class.getNestHost`? Does this change reflection behaviour?

Example: [`examples/NestBasedAccessExample.java`](examples/NestBasedAccessExample.java)

## Epsilon GC (Experimental)

1. **What is it?** A no-op garbage collector that allocates but never reclaims memory (JEP 318). The JVM exits with `OutOfMemoryError` when the heap is exhausted.
2. **Why introduced?** Isolate allocation and GC costs for performance testing, and support short-lived batch jobs.
3. **Problem before feature.** Benchmarks were skewed by GC behaviour, and it was hard to measure allocation alone.
4. **Internal implementation.** Only bump-pointer allocation; no collection code.
5. **JVM changes.** New collector implementation, selected with `-XX:+UseEpsilonGC`.
6. **Compiler changes.** None.
7. **Memory impact.** Memory grows monotonically until exhaustion.
8. **Performance impact.** Lowest possible allocation overhead; excellent for measuring code without GC noise.
9. **Production use case.** Not for long-running services; used in testing, microbenchmarks, and short jobs.
10. **Interview questions.** Why would you use a GC that never collects? What happens when the heap is full? How does it help benchmarking?

Example: [`examples/EpsilonGcExample.java`](examples/EpsilonGcExample.java)

## Flow API (Reactive Streams in the JDK)

1. **What is it?** `java.util.concurrent.Flow` interfaces (`Publisher`, `Subscriber`, `Subscription`, `Processor`) that implement the Reactive Streams specification. Introduced in Java 9 (JEP 266); widely used with Java 11 HTTP and reactive libraries.
2. **Why introduced?** A standard interop contract for asynchronous, back-pressured streams.
3. **Problem before feature.** Each reactive library had incompatible interfaces.
4. **Internal implementation.** Interfaces only; `SubmissionPublisher` provides a reference implementation with bounded buffers.
5. **JVM changes.** None.
6. **Compiler changes.** None.
7. **Memory impact.** Bounded buffers prevent unbounded memory growth when configured.
8. **Performance impact.** Depends on implementation; back-pressure avoids overload.
9. **Production use case.** Event pipelines with producer-consumer back-pressure.
10. **Interview questions.** What is back-pressure? Why does `Flow` exist if Reactor and RxJava exist? (Interop.)

## TLS 1.3

1. **What is it?** Java 11 enables TLS 1.3 by default and it is the preferred protocol (JEP 332 implements TLS 1.3 support in the JDK).
2. **Why introduced?** Faster handshakes (1-RTT), stronger cryptography, and removal of legacy ciphers.
3. **Problem before feature.** TLS 1.2 handshakes were slower and carried weaker legacy options.
4. **Internal implementation.** New handshake state machine and cipher suite negotiation in the JSSE provider.
5. **JVM changes.** JSSE provider updates; `jdk.tls.client.protocols` controls enabled versions.
6. **Compiler changes.** None.
7. **Memory impact.** Negligible.
8. **Performance impact.** Fewer round trips improve connection setup latency.
9. **Production use case.** Hardened internal APIs and external integrations with modern clients.
10. **Interview questions.** Why is TLS 1.3 faster? How do you disable it? What are the risks of older protocols?

## Single-File Source Code Launch

1. **What is it?** `java Hello.java` compiles and runs a single source file in memory without a separate `javac` step (JEP 330).
2. **Why introduced?** Faster scripting and learning; less ceremony for small tools.
3. **Problem before feature.** Every experiment needed a build directory and two commands.
4. **Internal implementation.** The launcher invokes the compiler in memory and runs the first top-level class found in the file.
5. **JVM changes.** Launcher changes only.
6. **Compiler changes.** Compiler is embedded in the launcher path.
7. **Memory impact.** Compiled classes stay in memory; nothing is written to disk.
8. **Performance impact.** Compile cost at each launch; not for production deployment.
9. **Production use case.** Scripts, quick tooling, and CI helpers; production should still use build tools.
10. **Interview questions.** Which class runs? Can you pass multiple files? (Not with this mode in 11.)

---

# Code Examples

## Simple Example

```java
BiFunction<String, String, String> join = (var a, var b) -> a + " " + b;
System.out.println(join.apply("Hello", "Java11"));
System.out.println("  ".isBlank());          // true
System.out.println("ab".repeat(3));            // ababab
```
Files: [`examples/VarInLambdaExample.java`](examples/VarInLambdaExample.java), [`examples/StringMethodsExample.java`](examples/StringMethodsExample.java)

## Intermediate Example

```java
List<String> cleaned = raw.stream()
        .filter(Predicate.not(String::isBlank))
        .collect(Collectors.toList());
String[] array = cleaned.toArray(String[]::new);
List<String> snapshot = List.copyOf(cleaned);
```
File: [`examples/CollectionImprovementsExample.java`](examples/CollectionImprovementsExample.java)

## Production Example

```java
HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(2))
        .build();
HttpRequest request = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofSeconds(3))
        .GET().build();
CompletableFuture<String> body = client
        .sendAsync(request, HttpResponse.BodyHandlers.ofString())
        .thenApply(HttpResponse::body);
```
File: [`examples/HttpClientExample.java`](examples/HttpClientExample.java)

## Enterprise Example

```java
// Start recording continuously on a production JVM:
//   jcmd <pid> JFR.start name=prod duration=2m filename=prod.jfr settings=profile
Files.writeString(Path.of("report.csv"), csv, StandardCharsets.UTF_8);
```
Files: [`examples/FlightRecorderExample.java`](examples/FlightRecorderExample.java), [`examples/FilesApiExample.java`](examples/FilesApiExample.java)

## Microservice Example

```java
// Run a service with ZGC for low pauses:
//   java -XX:+UnlockExperimentalVMOptions -XX:+UseZGC -Xmx4g -jar orders.jar
String json = Files.readString(Path.of("config/orders.json"));
```
Files: [`examples/ZgcIntroExample.java`](examples/ZgcIntroExample.java), [`examples/NestBasedAccessExample.java`](examples/NestBasedAccessExample.java)

---

# Internals

## How the JVM processes Java 11 features

```mermaid
flowchart TD
    A[java Hello.java or javac --release 11] --> B{Source type}
    B -->|single file| C[Launcher compiles in memory]
    B -->|class files| D[Class loader]
    C --> D
    D --> E[Nestmate attributes checked on private access]
    D --> F[JIT compiles hot methods]
    F --> G{GC selected}
    G -->|G1 default| H[Region-based collection]
    G -->|ZGC experimental| I[Concurrent colored-pointer collection]
    G -->|Epsilon| J[Bump allocation only, no reclamation]
    F --> K[JFR events written to thread buffers]
    K --> L[.jfr recording]
```

## HTTP request sequence

```mermaid
sequenceDiagram
    participant App as Application
    participant HC as HttpClient
    participant Pool as Connection pool
    participant Srv as Server
    App->>HC: sendAsync(request, handler)
    HC->>Pool: get or open connection (HTTP/2 preferred)
    Pool->>Srv: TLS 1.3 handshake
    Srv-->>Pool: handshake complete
    HC->>Srv: request frames
    Srv-->>HC: response frames
    HC-->>App: CompletableFuture completes with HttpResponse
```

## Bytecode for nestmates (javap style)

```text
$ javap -v NestBasedAccessExample
  ...
  NestMembers:
    NestBasedAccessExample$Inner
    NestBasedAccessExample$Member
  NestHost: class NestBasedAccessExample   // on the nested class
```
Before Java 11 the compiler emitted `static int access$000(NestBasedAccessExample)` accessors; those are absent in 11+.

## Memory allocation

- `HttpClient`: connection pool and selector buffers; share one instance.
- `Files.readString`: allocates the file contents as bytes plus decoded `String`.
- Epsilon: bump-pointer allocation; no reclaimed space until the process exits.
- ZGC: needs extra headroom for concurrent relocation.

## Garbage collection impact

- ZGC keeps pauses short by doing most work concurrently.
- Epsilon never collects; use `-Xlog:gc` to confirm no GC cycles occur.
- JFR itself allocates small buffers; monitor with `jdk.ObjectAllocationSample` if needed.

## Performance benchmarks (indicative only)

> The table below is **indicative**, not measured. Measure your own workload with JMH and JFR before making decisions.

| Scenario (indicative) | Java 8 approach | Java 11 approach | Notes |
|---|---|---|---|
| Read small text file | `Files.readAllBytes` + `new String` | `Files.readString` | Similar; API is clearer |
| HTTP fan-out to 50 endpoints | Thread pool + `HttpURLConnection` | `HttpClient.sendAsync` | Fewer threads with async |
| p99 pause on 16 GB heap | G1 | ZGC (experimental) | Workload dependent |
| Allocation-only benchmark | Any GC | Epsilon | Removes GC noise |

**Methodology guidance (JMH)**
- Use `@State`, `@Benchmark`, `@Warmup`, `@Measurement`, and `@Fork` annotations.
- Use `Blackhole.consume` for results; avoid constant folding.
- Compare collectors with the same JVM build and flags, reporting GC logs with `-Xlog:gc*`.

---

# Comparison Table

| Feature | Java 8 | Java 11 | JEP / Source |
|---|---|---|---|
| HTTP client | `HttpURLConnection` | `java.net.http.HttpClient` | JEP 321 |
| Lambda params | Implicit or explicit types | `var` allowed | JEP 323 |
| String utilities | `trim`, `isEmpty` | `strip`, `isBlank`, `lines`, `repeat` | JDK 11 API |
| File read/write | `Files.readAllBytes`, `BufferedReader` | `Files.readString`, `writeString` | JDK 11 API |
| Diagnostics | Commercial profiler / JMX | JFR (open source) | JEP 328 |
| Low-latency GC | G1 | ZGC (experimental) | JEP 333 |
| Nested private access | Synthetic accessors | Nestmates | JEP 181 |
| No-op GC | Not available | Epsilon (experimental) | JEP 318 |
| Scripting | Nashorn | Nashorn deprecated | JEP 335 |
| Single-file launch | Not available | `java File.java` | JEP 330 |

---

# Best Practices

- Reuse one `HttpClient` per application and set connect and request timeouts.
- Prefer `Files.readString` for small files; stream large ones with `Files.lines`.
- Use `List.copyOf` and `Collectors.toUnmodifiableList` to publish immutable data.
- Enable JFR continuously in production with `profile` or `default` settings, and retain recordings.
- Use ZGC only after testing on your workload, and keep `-Xlog:gc` enabled.
- Use Epsilon only in benchmarks or bounded jobs.
- Use `strip()` instead of `trim()` for Unicode input.

# Anti-Patterns

- Creating a new `HttpClient` per request (wastes connection pools and threads).
- Calling `HttpClient.send` without a timeout.
- Reading a large file into memory with `Files.readString`.
- Enabling experimental collectors (ZGC, Epsilon) in production without evaluation.
- Relying on `Collection.toArray(new T[0])` in new code; prefer `toArray(T[]::new)`.
- Using `var` in lambdas just for style; it has no benefit without annotations.
- Using `Nashorn` in new code.

---

# Migration Guide

**From Java 8 to Java 11**
1. Compile with `--release 11` and fix removed APIs (`javax.xml.bind`, `javax.activation`, JAXB, JAX-WS) by adding dependencies.
2. Replace `HttpURLConnection` with `HttpClient` where async or HTTP/2 is needed.
3. Replace `trim().isEmpty()` with `isBlank()`, and `new T[0]` with `T[]::new`.
4. Replace `!s.isBlank()` lambdas with `Predicate.not`.
5. Replace Nashorn with a supported engine or a separate process.
6. Update build tooling (Maven/Gradle plugins) to versions that support Java 11.

**From Java 11 to Java 17 / 21 (next LTS)**
- Text blocks, records, sealed classes and pattern matching for `instanceof` become available.
- Nashorn is removed in 15; ZGC is production-ready in 15.
- Review strong encapsulation of internal APIs (`--add-opens`) per release notes.

---

# FAQ

**Q: Is Java 11 an LTS release?**
A: Yes. Java 11 is an LTS release.

**Q: Is ZGC production-ready in Java 11?**
A: No, it is experimental and Linux x64 only. It became production-ready in Java 15.

**Q: Can I run `java Hello.java` without `javac`?**
A: Yes, with the single-file source launcher (JEP 330).

**Q: Does JFR cost much in production?**
A: With default settings, typically about 1 percent overhead. Measure with your workload.

**Q: Is the HTTP client in `java.net.http` still incubating?**
A: No. It was incubating in Java 9 and 10 and became standard in Java 11.

**Q: Should I use `Epsilon` for performance tests?**
A: Yes, to remove GC noise, but ensure the test allocates within the heap limit.

---

# References

- JEP 321: HTTP Client (Standard) – https://openjdk.org/jeps/321
- JEP 323: Local-Variable Syntax for Lambda Parameters – https://openjdk.org/jeps/323
- JEP 328: Flight Recorder – https://openjdk.org/jeps/328
- JEP 333: ZGC: A Scalable Low-Latency Garbage Collector (Experimental) – https://openjdk.org/jeps/333
- JEP 181: Nest-Based Access Control – https://openjdk.org/jeps/181
- JEP 318: Epsilon: A No-Op Garbage Collector (Experimental) – https://openjdk.org/jeps/318
- JEP 266: More Concurrency Updates (Flow API) – https://openjdk.org/jeps/266
- JEP 332: Transport Layer Security (TLS) 1.3 – https://openjdk.org/jeps/332
- JEP 330: Launch Single-File Source-Code Programs – https://openjdk.org/jeps/330
- JEP 335: Deprecate the Nashorn JavaScript Engine – https://openjdk.org/jeps/335
- Java 11 `java.net.http` Javadoc – https://docs.oracle.com/en/java/javase/11/docs/api/java.net.http/java/net/http/package-summary.html
- Java 11 `java.lang.String` Javadoc – https://docs.oracle.com/en/java/javase/11/docs/api/java.base/java/lang/String.html
- Java 11 `java.nio.file.Files` Javadoc – https://docs.oracle.com/en/java/javase/11/docs/api/java.base/java/nio/file/Files.html
- Java 11 `jdk.jfr` Javadoc – https://docs.oracle.com/en/java/javase/11/docs/api/jdk.jfr/jdk/jfr/package-summary.html
- Java 11 release notes – https://www.oracle.com/java/technologies/javase/11-relnote-issues.html

---

# Screenshots placeholders

![JFR screenshot placeholder](../../Diagrams/placeholder.png)

![Java Mission Control flight recording placeholder](../../Diagrams/placeholder.png)

![ZGC GC log placeholder](../../Diagrams/placeholder.png)

---

# Common Interview Questions

Numbering is continuous across levels.

## Basic

1. **What is Java 11?** The second LTS release after Java 8, released September 2018.
2. **What does `var` in a lambda enable?** Annotations on implicitly typed lambda parameters.
3. **Can `var` and implicit parameters be mixed?** No; all parameters must be `var` or all implicit.
4. **What is `java.net.http.HttpClient`?** The standard HTTP client supporting HTTP/2 and async calls.
5. **How do you make an async HTTP call?** `client.sendAsync(request, handler)` returns a `CompletableFuture`.
6. **What does `String.isBlank` check?** Whether the string is empty or only whitespace.
7. **How is `strip` different from `trim`?** `strip` uses Unicode whitespace rules; `trim` uses code points up to U+0020.
8. **What does `String.lines` return?** A `Stream<String>` split on line terminators.
9. **What does `String.repeat(n)` do?** Returns the string concatenated n times.
10. **What does `Files.readString` do?** Reads a whole file as a String using a charset.
11. **What does `Files.writeString` do?** Writes a CharSequence to a file with a charset.
12. **What is `Predicate.not`?** A static method that negates a predicate, useful for method references.
13. **What is `Collection.toArray(IntFunction)`?** An overload that creates the array with the generator, e.g. `String[]::new`.
14. **What is JFR?** Java Flight Recorder, a low-overhead event recording framework built into the JVM.
15. **How do you start JFR at launch?** `-XX:StartFlightRecording=...`.
16. **What is ZGC?** A scalable low-latency garbage collector, experimental in Java 11.
17. **What are nestmates?** Classes sharing a nest host that can access each other's private members directly.
18. **What is Epsilon GC?** A no-op garbage collector that never reclaims memory.
19. **Which Java 11 feature runs a file without `javac`?** Single-file source launch (JEP 330).
20. **What is the Flow API?** `java.util.concurrent.Flow`, the Reactive Streams interfaces added in Java 9.
21. **Is TLS 1.3 enabled by default in Java 11?** Yes, it is supported and preferred.
22. **Which Java 11 GC is experimental and no-op?** Epsilon.
23. **What does `jcmd <pid> JFR.start` do?** Starts a recording on a running JVM.
24. **What flags enable ZGC in Java 11?** `-XX:+UnlockExperimentalVMOptions -XX:+UseZGC`.
25. **Why is Nashorn deprecated in Java 11?** JEP 335 deprecated it in favour of removal (done in 15).

## Intermediate

26. **Why was `var` added to lambdas instead of just allowing implicit types?** To allow annotations on parameters without writing types.
27. **Why reuse `HttpClient`?** It owns connection pools and selector threads; reuse reduces setup cost.
28. **How do you set a per-request timeout?** `HttpRequest.Builder.timeout(Duration)`.
29. **How do you set a connect timeout?** `HttpClient.Builder.connectTimeout(Duration)`.
30. **Does `HttpClient` support HTTP/2 by default?** It negotiates HTTP/2 when available; you can force HTTP/1.1 with `version`.
31. **Why is `Files.readString` risky for large files?** It loads the entire file into memory and is limited by String length.
32. **How do you stream a large file in Java 11?** Use `Files.lines` inside try-with-resources.
33. **Does `Files.readString` strip a BOM?** No.
34. **What is the difference between `List.copyOf` and `Collections.unmodifiableList`?** `copyOf` copies and rejects nulls; `unmodifiableList` is a view over the original.
35. **Why does `toArray(IntFunction)` help?** It removes the need to pass a zero-length array and is type-safe.
36. **What are the JFR default and profile settings?** `default` is low overhead; `profile` samples more aggressively for diagnosis.
37. **How do you read a `.jfr` file?** Use `jfr print` or JDK Mission Control.
38. **What JFR event would show allocation hot spots?** `jdk.ObjectAllocationInNewTLAB` / sample events.
39. **What is a load barrier in ZGC?** Code the JIT inserts on reference loads that fixes pointers during concurrent relocation.
40. **What are colored pointers?** Metadata bits in object references that record GC state.
41. **Why does ZGC need more memory headroom?** It relocates objects concurrently and needs free space.
42. **How do nestmates change bytecode?** They replace synthetic accessor methods with `NestHost` and `NestMembers` attributes.
43. **What are `NestHost` and `NestMembers` used for?** The JVM verifies nest membership at private access.
44. **Does nest-based access change reflection?** Reflection still follows normal access and module rules; nestmates affect direct access.
45. **When is Epsilon useful?** To measure allocation overhead without GC interference.
46. **What happens when Epsilon runs out of heap?** The JVM throws `OutOfMemoryError`.
47. **Why is single-file launch not for production?** It compiles at each launch and lacks build-time checks and dependency management.
48. **Can single-file launch use multiple files?** Not in Java 11; only the first file is compiled and run.
49. **What does TLS 1.3 remove?** Legacy and weak cipher suites and RSA key exchange.
50. **Why is TLS 1.3 faster?** The handshake completes in one round trip for most connections.

## Advanced

51. **How does `HttpClient` multiplex HTTP/2?** It opens one connection per origin and sends multiple streams as frames.
52. **How does `sendAsync` avoid thread blocking?** It uses selector threads and completes a `CompletableFuture` on response.
53. **How does JFR achieve low overhead?** Thread-local buffers, sampling, and disabled events by default.
54. **How do you add a custom JFR event?** Extend `jdk.jfr.Event`, annotate with `@Name`, `@Label`, and call `begin`, `commit`.
55. **What is the cost of `Recording.dump`?** It writes buffered data to disk; schedule it off the request path.
56. **How does ZGC achieve pauses under 10 ms?** Marking, relocation and reference processing run concurrently with application threads.
57. **Why is ZGC Linux x64 only in Java 11?** It depends on platform-specific memory mapping features; other platforms came later.
58. **How does Epsilon affect JIT?** It has no barriers, so the JIT code is simpler.
59. **What is the risk of combining Epsilon with `-Xmx` unset?** The default heap may be large; memory can grow until the host runs out.
60. **How do nestmates interact with JPMS?** Nest membership is within a module; cross-module private access is still forbidden.
61. **Why does `String.strip` avoid copies?** It returns `this` when nothing needs stripping.
62. **How does `Files.writeString` handle partial writes?** It writes through a channel and throws on failure; use atomic move for safety.
63. **How do you make a file replacement atomic?** Write to a temp file in the same directory, then `Files.move` with `ATOMIC_MOVE`.
64. **How do you safely handle `HttpClient` retries?** Retry only idempotent requests with backoff and a bounded attempt count.
65. **How does `Predicate.not` interact with method references?** It enables `Predicate.not(String::isBlank)` without an explicit lambda.
66. **What is the performance implication of `lines()`?** It is lazy and avoids building a list unless collected.
67. **What is JFR's effect on safepoints?** Sampling uses asynchronous signals so it avoids safepoint bias for most events.
68. **Why use ZGC with `-Xlog:gc*`?** To validate pause times and collection behaviour.
69. **How do you detect Epsilon exhaustion early?** Monitor `MemoryMXBean` usage and set alerts before the limit.
70. **Why is the Flow API important for interop?** It standardises reactive back-pressure across libraries.

## Architect Level

71. **How would you standardise HTTP clients across services on Java 11?** Provide a shared factory with timeouts, TLS 1.3, metrics, and retry policy.
72. **How do you roll out ZGC safely?** Canary a subset of instances, compare pause and throughput with JFR and GC logs, then expand.
73. **How would you use JFR continuously in a fleet?** Configure default recording with bounded disk, ship recordings to object storage, and index by incident.
74. **Design a latency SLO monitoring pipeline using JFR.** Collect GC pause and allocation events, export to a time-series store, and alert on p99 deviation.
75. **How do you choose between G1 and ZGC for a service?** Compare p99 latency, throughput, memory overhead and operational maturity; pilot on production-like load.
76. **How would you use Epsilon in CI?** Run allocation-sensitive benchmarks with a fixed heap, failing the build when allocation exceeds a budget.
77. **How do you migrate a library from HttpURLConnection to HttpClient without breaking users?** Keep the public API, add an internal HttpClient adapter, and deprecate the old path.
78. **What is your strategy for removed Java EE modules?** Inventory dependencies, add explicit Maven or Gradle artifacts, and test on the target JDK.
79. **How do you govern experimental JVM flags?** Maintain an approved list, test in staging, and require measured evidence before production use.
80. **What is the security posture benefit of TLS 1.3?** Removes weak algorithms and reduces downgrade risks; enforce minimum versions in configuration.
81. **How do you design for back-pressure across HttpClient and Flow?** Bound concurrency with semaphores and use Flow subscriptions' request(n) to pace producers.
82. **How do you keep JFR data sensitive-safe?** Avoid logging PII in event fields and restrict access to recordings.
83. **How would you evaluate nestmates' impact on a codebase?** Compare class counts and stack traces before and after, and verify no reflection regressions.
84. **How do you decide whether to adopt single-file launch for internal tooling?** Use it for small scripts; keep production in a build tool with reproducible artifacts.
85. **What is the risk of relying on experimental features in an LTS platform?** Behaviour may change; document the risk and plan an exit to stable features in later releases.
86. **How do you plan the path from Java 11 to Java 17 or 21?** Test with the new LTS in CI, update build tools, address removed APIs, and adopt language features incrementally.
87. **How do you measure allocation regressions across releases?** Use JFR allocation events and JMH with `-prof gc`.
88. **How would you size a heap for ZGC on a container?** Set memory limits, leave headroom for relocation, and validate with GC logs.
89. **How do you handle HTTP/2 incompatibilities with legacy proxies?** Fall back to HTTP/1.1 via `HttpClient.Version.HTTP_1_1` for affected routes.
90. **How would you test a library for Java 11 compatibility?** Run the test suite with `--release 11`, check module descriptors, and run integration tests on a Java 11 runtime.
91. **How do you handle removed `Nashorn` usage?** Replace with a supported engine, a separate service, or a rule language.
92. **What is the cost of `Recording` with many enabled events?** Higher CPU and disk; enable only needed events with thresholds.
93. **How do you safely expose a `.jfr` file in an incident?** Copy to a secure store with access control and retention policy.
94. **Why keep the Flow API in mind when designing messaging adapters?** It is a common interop contract for back-pressured publishing.
95. **How do you evaluate `HttpClient` against a service mesh?** Check TLS termination, retries, and timeouts at both layers to avoid duplicate policies.
96. **What is your plan for `String.lines` in large inputs?** Stream rather than collect, and bound the input size.
97. **How do you choose between `Files.readString` and streaming for configuration?** Use `readString` for small, bounded config; stream for logs or data files.
98. **What metrics would you export from ZGC-enabled services?** Pause times, heap usage, allocation rate, and GC CPU share.
99. **How would you prove a performance change is real?** Use JMH with multiple forks, statistical comparison, and production-like load.
100. **How do you decide when to retire an LTS platform?** Track vendor support dates, library compatibility, and security advisories; plan migration with buffer time.
101. **What is the architectural impact of nestmates on tooling?** Debuggers and profilers see simpler stacks, improving diagnostics across the stack.
