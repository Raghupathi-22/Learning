# Java 11 vs Java 17

> **Benchmark disclaimer.** All performance and memory numbers in this document are **INDICATIVE ONLY**. They are rough ranges from general experience and published claims, and were **not measured in this repository**. Methodology for reproducing them: fixed hardware, fixed `-Xms`/`-Xmx`, identical workload, at least 5 minutes of warm-up, median of 5 runs, JMH for microbenchmarks, GC logs enabled.

## Feature comparison

| Area | Java 11 (LTS) | Java 17 (LTS) |
|---|---|---|
| Records | Not available | Final (JEP 395) |
| Sealed classes | Not available | Final (JEP 409) |
| Text blocks | Not available | Final (JEP 378), preview in 13/14 |
| Switch expressions | Not available | Final (JEP 361) |
| Pattern matching for `instanceof` | Not available | Final (JEP 394) |
| Strong encapsulation of JDK internals | Warnings | Enforced by default (JEP 403) |
| Helpful NullPointerExceptions | Not available | Default (JEP 358) |
| ZGC / Shenandoah | Experimental (ZGC) | Production-ready (ZGC since 15) |
| Random generators | Basic | `RandomGenerator` interface (JEP 356) |
| Foreign Function & Memory API | Not available | Incubator (JEP 412) |
| Default GC | G1 | G1 |

## Performance comparison (INDICATIVE)

| Metric | Java 11 | Java 17 | Notes |
|---|---|---|---|
| Throughput (typical web service) | Baseline | ~5-15% higher | JIT and library improvements |
| Startup | Baseline | Similar | CDS defaults help both |
| GC pause (ZGC, large heap) | Experimental | Sub-ms to low-ms target | Production-grade in 17 |
| Record allocation | Hand-written POJO | Similar | Records are not faster, just shorter |

## Memory comparison

- Records and sealed types do not change memory layout by themselves.
- ZGC in 17 keeps heap usage close to the live set with multi-mapped memory; cost is extra virtual address space.
- Strong encapsulation can reduce risky reflection patterns that bloat memory by caching internal objects.
- Helpful NPE messages add small per-exception cost only when thrown.

## Concurrency comparison

| Aspect | Java 11 | Java 17 |
|---|---|---|
| Thread model | Platform threads | Platform threads (virtual threads arrive in 21) |
| Low-latency GC impact on threads | Pause times from G1 | ZGC and Shenandoah reduce pause impact |
| Concurrency APIs | `CompletableFuture`, `Flow` | Same; no new concurrency primitives in 17 |

## Use cases

- **Java 11:** older microservices, Spring Boot 2.x, libraries still supporting 11.
- **Java 17:** modern domain models with records and sealed types, Spring Boot 3 (requires 17), new LTS target for most enterprises.

## Migration checklist (11 to 17)

- [ ] Move to Spring Boot 3 / Jakarta EE 9+ if the framework requires it (`javax.*` to `jakarta.*` namespace change).
- [ ] Replace `--illegal-access` workarounds; use `--add-opens` only as a temporary measure.
- [ ] Run `jdeps --jdk-internals --multi-release 17` and fix reported internal APIs.
- [ ] Update Lombok, Mockito, ByteBuddy, and JaCoCo to versions supporting 17.
- [ ] Adopt records for DTOs and value objects incrementally.
- [ ] Re-run GC benchmarks; consider ZGC for latency-sensitive services.
- [ ] Verify serialization of records and sealed classes in your frameworks.

## Code diff examples

**Value class to record**

```java
// Java 11
public final class Point {
    private final int x, y;
    public Point(int x, int y) { this.x = x; this.y = y; }
    public int x() { return x; }
    public int y() { return y; }
    @Override public boolean equals(Object o) { /* ... */ return false; }
    @Override public int hashCode() { return 0; }
    @Override public String toString() { return "Point[x=" + x + ", y=" + y + "]"; }
}

// Java 17
public record Point(int x, int y) {}
```

**instanceof with pattern**

```java
// Java 11
if (obj instanceof String) {
    String s = (String) obj;
    System.out.println(s.length());
}

// Java 17
if (obj instanceof String s) {
    System.out.println(s.length());
}
```

**Switch expression**

```java
// Java 11
String label;
switch (day) {
    case MONDAY: case FRIDAY: label = "work-ish"; break;
    default: label = "other";
}

// Java 17
String label = switch (day) {
    case MONDAY, FRIDAY -> "work-ish";
    default -> "other";
};
```

**Text block**

```java
// Java 11
String json = "{\n  \"name\": \"alice\"\n}";

// Java 17
String json = """
        {
          "name": "alice"
        }
        """;
```

## Architecture diagram

```mermaid
flowchart LR
    J11["Java 11 LTS<br/>var, HttpClient, G1"] --> J12["Java 12-16<br/>switch expr, records preview,<br/>instanceof pattern, ZGC prod in 15"]
    J12 --> J17["Java 17 LTS<br/>records, sealed, text blocks,<br/>strong encapsulation default"]
    J17 --> S["Spring Boot 3 requires 17"]
```

## Interview questions (30+)

**Basic**

1. What is a record? - A transparent data carrier with generated constructor, accessors, `equals`, `hashCode`, and `toString` (JEP 395).
2. What is a sealed class? - A class that restricts which classes may extend it, using `permits` (JEP 409).
3. What is a text block? - A multi-line string literal delimited by `"""`.
4. What does `instanceof` pattern matching add? - A binding variable in the same expression, avoiding an explicit cast.
5. What is a switch expression? - A `switch` that yields a value using `->` or `yield`.
6. What is strong encapsulation? - By default, code cannot reflectively access JDK internals without `--add-opens`.
7. What is a helpful NPE? - A `NullPointerException` message that names the null variable or field.
8. Which GC is the default in 17? - G1.
9. Is `record` a keyword? - It is a restricted identifier, not a reserved keyword.
10. Can a record extend another class? - No; records implicitly extend `java.lang.Record`.

**Intermediate**

11. Why are records not automatically thread-safe? - Their components can still be mutable objects; keep components immutable.
12. How do sealed classes help with exhaustive `switch`? - The compiler knows all permitted subtypes, so the switch can be exhaustive without `default`.
13. Can you make a record compact-constructor validate fields? - Yes, with a compact canonical constructor.
14. What is the difference between `yield` and `return` in a switch expression? - `yield` produces the value of the switch expression block.
15. How do text blocks handle trailing whitespace? - Trailing spaces are stripped; use `\s` to keep one.
16. Why did strong encapsulation break some libraries? - They used reflection into `java.base` internals such as `sun.misc`.
17. What is the `permits` clause requirement? - Permitted subclasses must be in the same module or package and must declare `final`, `sealed`, or `non-sealed`.
18. How would you migrate a Lombok `@Value` class? - Replace with a record where it fits; check serialization and framework support.
19. What does `RandomGenerator` improve? - A common interface and algorithm choice for random number generators.
20. What is the risk of `--illegal-access=permit` in 17? - It was removed; code relying on it must be fixed.

**Advanced**

21. How do records interact with Jackson or JPA? - Jackson supports records from 2.12; JPA entities usually should not be records because they need no-arg constructors and mutability.
22. Why might ZGC be better than G1 for a 100 GB heap? - Pauses stay low regardless of heap size, which suits latency-sensitive services.
23. What does ZGC's multi-mapping cost? - Virtual address space and some native overhead.
24. How do sealed hierarchies affect binary compatibility? - Adding a permitted subtype breaks exhaustive switches in consumers.
25. Why is `equals` on records based on components? - The compiler generates it from the record components, not identity.
26. What does helpful NPE do to performance? - Negligible in the normal path; cost only when an exception is thrown.
27. How do you choose between a record and a class with Builder? - Use records for simple immutable data; use classes for complex construction or invariants beyond compact constructors.

**Architect**

28. How would you stage a 17 migration for a large org? - Pick a pilot service, align frameworks, provide a platform image, and enforce via CI gates.
29. What is the risk of mixed JDK versions in a monorepo? - Build tool differences and shared libraries built for 17 may not run on 11.
30. Should new libraries target 11 or 17? - 17 for new work; keep 11 compatibility only where customers require it.
31. How do you measure ZGC vs G1 fairly? - Same heap, same workload, compare p99 latency and throughput over long runs.
32. What is the long-term support trade-off? - Both are LTS, but 17 has more features and wider framework support.
