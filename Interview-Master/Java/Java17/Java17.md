# Java 17 (LTS) — Interview Preparation Guide

> Java 17 is a Long-Term Support (LTS) release (September 2021). It finalises several language features that began as previews in Java 14–16 and is the baseline most enterprises run in 2024–2025.

Companion code: [`examples\`](examples/) — every example compiles with `javac --release 17`.

---

# Introduction

## Why was Java 17 released?
Java 17 is the LTS successor to Java 11. Oracle's six-month release cadence means that only LTS releases (8, 11, 17, 21) are used for long-lived production systems. Java 17 collected the language features that were stabilised across the 14–16 cycle (JEP 395 Records, JEP 409 Sealed Classes, JEP 394 Pattern Matching for `instanceof`, JEP 361 Switch Expressions) and made strong encapsulation of JDK internals the default (JEP 403).

## Problems solved
- **Boilerplate**: data carriers needed 40+ lines of getters, `equals`, `hashCode`, `toString`. Records reduce this to one line.
- **Uncontrolled inheritance**: `final` was all-or-nothing. Sealed classes let a library declare an exhaustive, closed hierarchy.
- **Unsafe casting**: `if (o instanceof X) { X x = (X) o; ... }` duplicated work and risked `ClassCastException`. Pattern matching for `instanceof` removes the cast.
- **Verbose and error-prone switch**: fall-through bugs and statement-only switch. Switch expressions yield values and are checked for exhaustiveness.
- **Multiline strings**: HTML, JSON and SQL were concatenated with `\n` escapes. Text blocks fix this.
- **Security by accident**: reflective access into JDK internals (e.g., `String.value`) was allowed with only warnings. Strong encapsulation closes it.
- **Random number API fragmentation**: `Random`, `ThreadLocalRandom`, `SplittableRandom` each had different contracts. JEP 356 introduced a unified `RandomGenerator` interface.

## Business benefits
- **LTS stability** with multi-year vendor support (Oracle, Adoptium, Amazon Corretto, Microsoft, Azul, Red Hat).
- **Less code to maintain**: fewer lines per DTO and fewer casting bugs reduce defect rates.
- **Safer upgrades**: strong encapsulation surfaces illegal reflection before it becomes a runtime break.
- **Performance and footprint**: the JDK 17 G1 defaults, the faster C2 compiler and the removal of deprecated features give better throughput than Java 11 with minimal code changes.
- **Hiring signal**: Java 17 knowledge is expected of senior Java engineers.

## Industry adoption
Java 17 is the most common production baseline for Spring Boot 3.x (which requires Java 17+), Quarkus, Micronaut, Jakarta EE 10 and most cloud-native Java stacks. Large banks, retailers and SaaS vendors migrated from Java 8/11 to 17 during 2022–2024.

---

# Feature-by-Feature Deep Explanation

Each feature below follows the same ten points.

## 1. Records (JEP 395, final)

1. **What is it?** A `record` is a transparent, immutable data carrier. The compiler generates the canonical constructor, accessors, `equals`, `hashCode` and `toString` from the component list.
2. **Why introduced?** To remove boilerplate for DTOs, value objects and tuple-like results and to make "data is data" explicit in the type system.
3. **Problem before feature.** A 3-field value class needed ~40 lines (constructor, three getters, `equals`, `hashCode`, `toString`), and it was easy to forget a field in `equals`.
4. **Internal implementation.** A record extends `java.lang.Record`, is implicitly `final`, and its fields are `private final`. `equals`/`hashCode`/`toString` are generated with `ObjectMethods.bootstrap` via `invokedynamic`, so the behaviour is consistent and efficient.
5. **JVM changes.** The record attribute (`Record` in the class file) lists components so reflection (`Class.getRecordComponents()`) works. No new bytecode instructions are added.
6. **Compiler changes.** `javac` synthesises the canonical constructor, accessors and the `invokedynamic` bootstraps. Compact canonical constructors allow validation before field assignment.
7. **Memory impact.** Same layout as an equivalent final class (fields only, no extra header fields). No hidden per-instance cost.
8. **Performance impact.** Equivalent to hand-written code. `ObjectMethods` bootstraps are linked once per record class, then JIT-inlined.
9. **Production use case.** REST API request/response DTOs, Kafka event payloads, configuration snapshots, and read models in CQRS.
10. **Interview questions.**
    - Can a record extend a class? (No — it implicitly extends `java.lang.Record` and is final.)
    - Are records deeply immutable? (No — a `List` component is still mutable; defensively copy.)
    - What is a compact canonical constructor? (Constructor without parameter list, used to validate or normalise parameters before implicit field assignment.)

## 2. Sealed Classes and Interfaces (JEP 409, final)

1. **What is it?** `sealed` restricts which classes may extend or implement a type using `permits`. Subclasses must be `final`, `sealed` or `non-sealed`.
2. **Why introduced?** To model closed algebraic data types (ADTs) and to let the compiler check exhaustiveness in pattern matching and switch.
3. **Problem before feature.** Either `final` (no extension) or open (anyone can extend). Libraries could not promise a fixed set of subtypes, so `switch` always needed a `default`.
4. **Internal implementation.** The `PermittedSubclasses` attribute is written in the class file. The JVM validates at class-load time that a permitted subclass really extends the sealed type.
5. **JVM changes.** New class-file attribute `PermittedSubclasses`; `Class.getPermittedSubclasses()` exposes it. Loading an illegal subclass throws `IncompatibleClassChangeError`.
6. **Compiler changes.** `javac` checks `permits` clauses, infers `permits` when subclasses are in the same compilation unit, and enforces exhaustiveness for switch on sealed types.
7. **Memory impact.** None at runtime beyond the class metadata attribute.
8. **Performance impact.** None directly. Exhaustive switches can omit the default branch, so no extra dead code path.
9. **Production use case.** Domain results such as `Payment = Authorised | Declined | Pending`, AST nodes in compilers, and command types in event-sourced systems.
10. **Interview questions.**
    - What are the three modifiers permitted subclasses can use? (`final`, `sealed`, `non-sealed`.)
    - Must permitted subclasses be in the same package or module? (Same module when unnamed; same package if no module.)
    - Why use `non-sealed`? (To reopen a branch of the hierarchy deliberately.)

## 3. Pattern Matching for `instanceof` (JEP 394, final)

1. **What is it?** `if (obj instanceof String s)` both tests and binds `s` in one step; `s` is in scope only where the test is true.
2. **Why introduced?** To remove the redundant cast that followed every `instanceof`.
3. **Problem before feature.** `if (o instanceof String) { String s = (String) o; ... }` repeated the type and could drift from the test.
4. **Internal implementation.** The compiler generates the `instanceof` check followed by a `checkcast`-free local assignment; the binding is a compiler-managed local variable.
5. **JVM changes.** None. Uses the existing `instanceof` bytecode.
6. **Compiler changes.** Flow-scoping rules determine where the binding is definitely assigned, including with `&&`, `!` and early `return`.
7. **Memory impact.** Negligible; one local slot.
8. **Performance impact.** Same as the explicit cast version (one type check, no extra cast).
9. **Production use case.** `equals` implementations, visitors over heterogeneous message types, and validation code.
10. **Interview questions.**
    - Is `s` in scope after `if (!(o instanceof String s)) return;`? (Yes — flow scoping.)
    - Does this add a new JVM instruction? (No.)
    - Can you bind when the test is `||`? (Only where definitely matched; the compiler rejects ambiguous bindings.)

## 4. Switch Expressions (JEP 361, final)

1. **What is it?** `switch` can be an expression that yields a value, using `->` arrow labels (no fall-through) or `yield` in blocks.
2. **Why introduced?** To write concise, safe multi-way selection and to avoid fall-through bugs and missing `break`.
3. **Problem before feature.** Switch was a statement: values were assigned into a mutable variable in each case, and a forgotten `break` silently fell through.
4. **Internal implementation.** Compiled to `tableswitch`/`lookupswitch` for constants and to `invokedynamic`-free bytecode for strings and enums (hash-based or ordinal-based dispatch).
5. **JVM changes.** None new; uses existing switch opcodes.
6. **Compiler changes.** Exhaustiveness checking for enums and sealed types; `yield` keyword; arrow-form labels.
7. **Memory impact.** None.
8. **Performance impact.** Equivalent to the classic switch. Enum switches still create a synthetic `$SwitchMap` in some cases.
9. **Production use case.** Mapping status codes to HTTP responses, tax rule tables, command dispatchers.
10. **Interview questions.**
    - What does `yield` do? (Returns a value from a block arm of a switch expression.)
    - Does a switch expression need a `default`? (For enums it must be exhaustive or have `default`; with all constants covered and no `default`, a compile error occurs only if a case is missing.)
    - Is fall-through possible with `->`? (No.)

## 5. Text Blocks (JEP 378, final)

1. **What is it?** Multi-line string literals delimited by `"""`, with incidental-indentation stripping and escape sequences `\` (line continuation) and `\s` (preserved space).
2. **Why introduced?** Embedded HTML, JSON, SQL and XML were unreadable when written with `\n` and `"`.
3. **Problem before feature.** Strings like `"<html>\n  <body>\n"` were error-prone and hard to diff.
4. **Internal implementation.** The compiler normalises line endings to `\n`, removes common leading whitespace (the closing delimiter position matters), and strips trailing spaces on each line.
5. **JVM changes.** None; text blocks are ordinary `String` constants in the constant pool.
6. **Compiler changes.** Lexer rules for `"""`, indentation algorithm, escape processing.
7. **Memory impact.** Same as an equivalent `String`; interned if a compile-time constant.
8. **Performance impact.** None at runtime.
9. **Production use case.** SQL queries in repository classes, JSON fixtures in tests, email/HTML templates (with caution — prefer a template engine).
10. **Interview questions.**
    - What does `\s` do? (Preserves a trailing space that would otherwise be stripped.)
    - Where does the closing `"""` affect output? (It sets the indentation baseline; placing it at column 0 keeps trailing newline semantics.)
    - Are text blocks safe against SQL injection? (They are only literals; parameters must still be bound with `PreparedStatement`.)

## 6. Strong Encapsulation of JDK Internals (JEP 403, final)

1. **What is it?** By default, deep reflection into non-exported and non-opened JDK packages is denied (`InaccessibleObjectException`). The `--illegal-access` flag was removed.
2. **Why introduced?** To improve security and integrity and let the JDK evolve internals without breaking applications silently.
3. **Problem before feature.** Libraries used `setAccessible(true)` on `java.lang.String.value` or `sun.misc.Unsafe` fields; these broke when JDK internals changed.
4. **Internal implementation.** The module system's `opens`/`exports` checks are enforced by `AccessibleObject.checkCanSetAccessible`. JEP 403 removed the `--illegal-access=permit` escape hatch.
5. **JVM changes.** Module-graph enforcement is stricter; `--add-opens` remains the explicit escape hatch.
6. **Compiler changes.** None.
7. **Memory impact.** None.
8. **Performance impact.** None.
9. **Production use case.** Upgrading an app from Java 11 to 17: you must identify `--add-opens` needs (e.g., for Lombok, Hibernate proxies, older Spring) and fix or pin them.
10. **Interview questions.**
    - What is the difference between `exports` and `opens`? (`exports` = public API at compile and run time; `opens` = deep reflection at runtime.)
    - How do you temporarily allow reflection on `java.util`? (`--add-opens java.base/java.util=ALL-UNNAMED`.)
    - Does `setAccessible` on a public member of an exported package fail? (No.)

## 7. Enhanced Pseudo-Random Number Generators (JEP 356, final)

1. **What is it?** A new `java.util.random.RandomGenerator` interface, plus several new algorithms: `L32X64MixRandom`, `L64X128MixRandom`, `L128X256MixRandom`, `Xoshiro256PlusPlus`, and others, all reachable via `RandomGeneratorFactory`.
2. **Why introduced?** To unify `Random`, `SplittableRandom`, `ThreadLocalRandom` under one API and to offer modern, high-quality, splittable generators.
3. **Problem before feature.** Each class had different methods, no common interface, and the older `Random` was not thread-friendly or statistically strong.
4. **Internal implementation.** Algorithms are pure Java; `RandomGeneratorFactory.all()` uses the service loader to enumerate them.
5. **JVM changes.** None.
6. **Compiler changes.** None.
7. **Memory impact.** Each generator keeps small state (typically 16–256 bytes).
8. **Performance impact.** Mix generators are competitive with `SplittableRandom`; `Random` remains fine for non-critical use.
9. **Production use case.** Simulation, load generation, shuffling in tests (with a seed for reproducibility), and parallel streams that need splittable randomness.
10. **Interview questions.**
    - Is `java.util.Random` cryptographically secure? (No. Use `SecureRandom`.)
    - What does "splittable" mean? (A generator can produce independent child generators via `split()` for parallel tasks.)
    - How do you choose an algorithm by name? (`RandomGeneratorFactory.of("L64X128MixRandom")`.)

## 8. Foreign Function & Memory API (JEP 412, incubator in 17)

1. **What is it?** An incubator API in `jdk.incubator.foreign` for calling C functions and managing off-heap memory safely, with `MemorySegment`, `MemoryAddress`, `ResourceScope`, `CLinker`.
2. **Why introduced?** To replace JNI and `sun.misc.Unsafe` for native interop with a safer, more performant model.
3. **Problem before feature.** JNI required C glue code per method; `Unsafe` was unsafe, unstable and unsupported.
4. **Internal implementation.** Uses `MethodHandle`s and `ResourceScope` for lifetime; the linker generates native downcall stubs.
5. **JVM changes.** Adds native-call support via the linker; requires `--add-modules jdk.incubator.foreign` in 17.
6. **Compiler changes.** None.
7. **Memory impact.** Off-heap segments are not GC-managed; freed when the scope closes.
8. **Performance impact.** Downcalls are comparable to JNI, with less glue code.
9. **Production use case.** Calling native libraries (compression, crypto, OS APIs) and memory-mapped file access.
10. **Interview questions.**
    - Why is `jdk.incubator` used? (Feature not yet final; APIs may change between releases.)
    - Which JDK finalised this API? (JDK 22, JEP 454.)
    - What replaces `ResourceScope` in later JDKs? (`Arena`, JEP 442/454.)

---

# Code Examples

Full runnable versions live in [`examples\`](examples/). Snippets below are abbreviated.

## Simple Example

Records and sealed types ([`RecordsExample.java`](examples/RecordsExample.java), [`SealedClassesExample.java`](examples/SealedClassesExample.java)):

```java
public record Point(int x, int y) {
    public Point {
        if (x < 0 || y < 0) throw new IllegalArgumentException("negative");
    }
}

public sealed interface Shape permits Circle, Rectangle {}
public record Circle(double radius) implements Shape {}
public record Rectangle(double width, double height) implements Shape {}
```

## Intermediate Example

Pattern matching and switch expressions ([`PatternMatchingExample.java`](examples/PatternMatchingExample.java), [`SwitchExpressionsExample.java`](examples/SwitchExpressionsExample.java)):

```java
static double area(Shape s) {
    return switch (s) {
        case Circle c -> Math.PI * c.radius() * c.radius();   // Java 17 preview form - see note below
        case Rectangle r -> r.width() * r.height();
    };
}
```

> Note: a type pattern inside `switch` (JEP 406) was a **preview** feature in Java 17. The example file therefore uses `instanceof` patterns and enum/string switch expressions, which are final. The `switch`-on-sealed-type form above is shown for comparison and requires Java 21 (or `--enable-preview` in 17).

Java 17-safe equivalent:

```java
static double area(Shape s) {
    if (s instanceof Circle c) return Math.PI * c.radius() * c.radius();
    if (s instanceof Rectangle r) return r.width() * r.height();
    throw new IllegalStateException("unreachable");
}
```

## Production Example

Validated record plus text block for a SQL query ([`TextBlocksExample.java`](examples/TextBlocksExample.java)):

```java
public record Customer(String id, String name, int tier) {
    public Customer {
        Objects.requireNonNull(id, "id");
        if (tier < 1 || tier > 5) throw new IllegalArgumentException("tier " + tier);
        name = name.strip();
    }
}

static final String FIND_ACTIVE = """
        SELECT id, name, tier
        FROM   customers
        WHERE  active = ?
        ORDER  BY name
        """;
```

## Enterprise Example

Strong encapsulation diagnostics and migration to `--add-opens` ([`StrongEncapsulationExample.java`](examples/StrongEncapsulationExample.java)):

```text
java --add-opens java.base/java.lang=ALL-UNNAMED -jar billing-service.jar
```

Prefer fixing the library to use public API. Use `--add-opens` only as a documented, temporary bridge during a migration.

## Microservice Example

Randomised backoff with the new generator API ([`EnhancedPseudoRandomExample.java`](examples/EnhancedPseudoRandomExample.java)):

```java
RandomGenerator rng = RandomGeneratorFactory.of("L64X128MixRandom").create(seed);
long delayMs = baseMs + rng.nextLong(jitterMs);
```

Native interop sample: [`ForeignFunctionApiExample.java.txt`](examples/ForeignFunctionApiExample.java.txt). It is stored as `.txt` because it uses the JDK 17 incubator API, which IDEs flag as "not visible" by default. To run it, copy it to `ForeignFunctionApiExample.java`.

### Running and compiling the examples

```text
# compile (Java 17 API level)
javac --release 17 -d out examples\*.java

# run
java -cp out RecordsExample

# FFI (incubator in 17; copy the .txt sample to .java first)
copy examples\ForeignFunctionApiExample.java.txt examples\ForeignFunctionApiExample.java
javac --release 17 --add-modules jdk.incubator.foreign -d out examples\ForeignFunctionApiExample.java
java --add-modules jdk.incubator.foreign -cp out ForeignFunctionApiExample
```

---

# Internals

## How the JVM processes these features
- Records, sealed types and pattern-matching `instanceof` are **compile-time** features. The JVM sees ordinary classes plus two new class-file attributes (`Record`, `PermittedSubclasses`).
- Record `equals`/`hashCode`/`toString` are bootstrapped via `invokedynamic` (`ObjectMethods.bootstrap`) on first use.
- Strong encapsulation is enforced by the module system at reflection time.

## Bytecode generated (javap-style snippet)

For `public record Point(int x, int y) {}`, `javap -v -p Point.class` shows roughly:

```text
final class Point extends java.lang.Record {
  private final int x;
  private final int y;
  Point(int, int);
  public final java.lang.String toString();   // invokedynamic ObjectMethods.bootstrap
  public final int hashCode();                // invokedynamic ObjectMethods.bootstrap
  public final boolean equals(java.lang.Object);
  public int x();
  public int y();
}
InnerClasses / Record: x I, y I
```

For a sealed interface: `PermittedSubclasses: Circle, Rectangle`.

## Memory allocation
- A record instance has the same layout as a final class with the same fields. No extra header fields.
- Pattern bindings are local variable slots; no heap allocation.
- Text block literals are interned constants (compile-time constant strings).

## Garbage collection impact
- None specific to Java 17 features. Records and value-like objects still produce short-lived garbage if created in hot loops; escape analysis may eliminate them.
- Off-heap segments (incubator FFI) are freed by `ResourceScope` close, not by GC.

## Performance benchmarks (illustrative)

These numbers are **illustrative**, not measured results. Real results depend on hardware, JDK build and workload.

| Operation (illustrative) | Java 11 style | Java 17 style | Notes |
|---|---|---|---|
| Value object equals+hashCode, 10M ops | ~ same | ~ same | Records are code-equivalent |
| `instanceof` + cast vs pattern | ~ same | ~ same | Single type check either way |
| Switch on enum, 10M ops | ~ same | ~ same | Compiler-generated dispatch |

### Methodology and JMH guidance
- Use JMH (`org.openjdk.jmh`), with `@State`, `@Warmup`, `@Measurement`, and `Blackhole` to prevent dead-code elimination.
- Run with `-prof gc` to capture allocation rate and `-prof perfasm` for hot assembly.
- Compare on the same JDK build; pin CPU frequency and run on an idle machine.
- Report mean and error (99.9% CI), not a single run.

---

# Common Interview Questions

Numbered questions with concise answers.

## Basic

1. **What is LTS?** Long-Term Support release that vendors patch for years. Java 17 is LTS.
2. **Which JEP made records final?** JEP 395.
3. **Are records mutable?** No; components are `private final`.
4. **What does a record generate?** Canonical constructor, accessors, `equals`, `hashCode`, `toString`.
5. **Can a record extend a class?** No; it extends `java.lang.Record` implicitly.
6. **Can a record implement an interface?** Yes.
7. **What is a compact constructor?** A constructor without a parameter list, used for validation/normalisation.
8. **What does `sealed` do?** Restricts which classes may extend a type.
9. **What modifiers can a permitted subclass use?** `final`, `sealed`, `non-sealed`.
10. **What keyword lists permitted subclasses?** `permits`.
11. **Is `sealed` a reserved keyword?** It is a contextual keyword.
12. **What does `instanceof` pattern matching bind?** A new local variable of the tested type.
13. **Does pattern matching add a cast?** The compiler emits the check and an assignment; no extra user cast.
14. **What is a switch expression?** A switch that yields a value.
15. **What keyword returns a value from a switch block?** `yield`.
16. **Does `->` in switch fall through?** No.
17. **What delimits a text block?** `"""`.
18. **What does `\s` do in a text block?** Preserves a space.
19. **What does `\` at line end do in a text block?** Suppresses the newline (line continuation).
20. **What is `RandomGenerator`?** A unified interface in `java.util.random`.
21. **Is `java.util.Random` secure?** No.
22. **What is `SecureRandom` for?** Cryptographic random values.
23. **What is strong encapsulation?** Denying deep reflection into non-open JDK packages by default.
24. **What replaced `--illegal-access`?** Removed in 17; use `--add-opens` for explicit exceptions.
25. **What is `jdk.incubator.foreign`?** Incubator module for the Foreign Function & Memory API.
26. **Which Spring Boot major requires Java 17?** Spring Boot 3.x.
27. **Is `var` new in 17?** No; it was Java 10.
28. **Is `record` a keyword?** It is a contextual keyword.
29. **Can records have static fields?** Yes.
30. **Can records have instance fields beyond components?** No.
31. **What is `Class.isRecord()`?** Returns true for record classes.
32. **What is `Class.getRecordComponents()`?** Returns the components.
33. **What is `Class.getPermittedSubclasses()`?** Returns permitted subclasses of a sealed class.
34. **Does `switch` on enum require a default in a switch expression?** Only if not all constants are covered.
35. **What is a text block's trailing newline behavior?** Closing `"""` on its own line adds a trailing newline.
36. **Are text blocks compile-time constants?** Yes, when they contain only constants.
37. **What is `String.formatted`?** Java 15 method to format a string like `String.format`.
38. **What is `stripIndent`?** Method that performs text block indentation stripping.
39. **Does Java 17 have pattern-matching switch?** It is preview (JEP 406).
40. **What does `Objects.requireNonNull` do?** Throws NPE with message.

## Intermediate

41. **How does `ObjectMethods.bootstrap` help?** It implements record methods once via `invokedynamic`, keeping behaviour consistent.
42. **Why are record fields final?** Enforces immutability at the field level.
43. **Why is a record's `List` component still a risk?** The list reference is final but its contents may be mutable; copy with `List.copyOf`.
44. **How do you defensively copy in a compact constructor?** Assign `components = List.copyOf(components)`.
45. **Can you override a record accessor?** Yes, but the accessor must keep the same return type and be public.
46. **How do sealed classes help exhaustiveness?** The compiler knows all permitted subtypes.
47. **What happens if a non-permitted class extends a sealed type?** Compile error.
48. **Why would you use `non-sealed`?** To allow further extension of one branch.
49. **How is `sealed` checked at runtime?** The JVM validates `PermittedSubclasses` during class loading.
50. **Explain flow scoping for `instanceof`.** A binding is in scope where the compiler proves the test was true, e.g., after `if (!(x instanceof T t)) return;`.
51. **Can `instanceof` pattern appear in `||`?** Only if the binding is not used in an ambiguous way.
52. **Difference between `break` and `yield`?** `break` exits a statement; `yield` produces a value.
53. **Why prefer switch expressions over statements?** Compile-time exhaustiveness and no mutable temporary variable.
54. **Are switch expressions faster?** Usually equivalent bytecode.
55. **How do text blocks handle incidental whitespace?** The minimum indentation of all non-blank lines and the closing delimiter is removed.
56. **How do you embed `"""` inside a text block?** Escape one quote: `\"""`.
57. **What is the risk of string concatenation in SQL?** SQL injection; use parameters.
58. **What is `--add-opens`?** Opens a package for deep reflection at runtime.
59. **What is `--add-exports`?** Exports a package to a module at compile/run time.
60. **How do libraries like Hibernate break with strong encapsulation?** They reflect into internal classes; need `--add-opens` or upgrades.
61. **What is `RandomGeneratorFactory`?** Factory to look up and create generators by name.
62. **What is the benefit of splittable generators?** Independent child streams for parallel work.
63. **Why seed a random generator in tests?** For reproducibility.
64. **Is `ThreadLocalRandom` thread-safe?** Yes, per-thread state.
65. **Why can records help with `hashCode` stability?** Generated from components consistently.
66. **How do records interact with serialization?** Serialization uses canonical constructor; the record component values are used.
67. **Can you have a record with no components?** Yes, a record with zero components.
68. **What is the canonical constructor's default visibility?** Same access as the record class.
69. **Can records be nested?** Yes, as static nested records (implicitly static).
70. **Can a record be local?** Yes, since Java 16.
71. **What is an enum-based switch dispatch?** Uses ordinal or synthetic map; be aware of extra class generation.
72. **What is JEP 378's history?** Preview in 13 and 14, final in 15.
73. **How does JEP 395 differ from Lombok `@Value`?** Records are language-level, no annotation processing needed.
74. **What is `Record` class's role?** Abstract base for records; defines abstract `equals`/`hashCode`/`toString`.
75. **Can you use `sealed` with abstract classes?** Yes.
76. **Explain `permits` inference.** If omitted, subclasses in the same file are inferred.
77. **What happens with `final` vs `sealed` for a record?** Records are implicitly final, so they cannot be sealed parents.
78. **Are pattern variables effectively final?** They may be reassigned in some contexts; check the JLS rules.
79. **What is definite assignment for pattern variables?** Compiler checks where the variable is definitely assigned.
80. **How does FFI in 17 differ from JNI?** No C glue needed; uses method handles.

## Advanced

81. **Describe the class file attributes added by records.** `Record` attribute lists component name, descriptor and optional attributes such as signature.
82. **Describe `PermittedSubclasses` validation.** On load, JVM checks subclass is listed and in the same module/package rules.
83. **Why did JEP 403 remove `--illegal-access`?** To finish the encapsulation plan; default is deny.
84. **How does module `opens` differ from reflection checks?** `opens` grants runtime deep reflection; checks are in `AccessibleObject`.
85. **What is the risk of `--add-opens` in production?** Weakens encapsulation and ties you to internals.
86. **Explain escape analysis interaction with records.** Short-lived record instances can be scalar-replaced by C2.
87. **Why might `hashCode` of records be slower than custom?** `ObjectMethods` is generic; hand-written may be specialised. Usually negligible.
88. **Explain the performance of `invokedynamic` bootstrap.** Linked once per call site, then inlined.
89. **How do you audit reflective access?** Use `--illegal-access` (removed) alternatives: JFR events, `jdeps --jdk-internals`.
90. **What does `jdeps --jdk-internals` report?** Usage of JDK internal APIs in a jar.
91. **How do you migrate a library exporting internal packages?** Move to public API; use `Automatic-Module-Name` for JPMS.
92. **How does `Class.getRecordComponents()` aid frameworks?** Serialisers (Jackson 2.12+) use it to map components.
93. **What is the risk of exposing a sealed hierarchy across versions?** Adding a permitted subtype breaks exhaustive switches in clients (binary/source compatibility).
94. **How would you evolve a sealed interface safely?** Add the new variant in a major version, document, or use `default`.
95. **What is the memory overhead of a sealed class?** Only class metadata.
96. **How does the JIT treat type checks with patterns?** Same as `instanceof` profiles; type profiling works.
97. **Describe `ResourceScope` lifetime rules in 17.** Thread-confined or shared scopes; accessing after close throws `IllegalStateException`.
98. **Why use `MemorySegment` over `ByteBuffer`?** Larger sizes, deterministic release, bounds-checked.
99. **How does `CLinker` generate downcall stubs?** Creates `MethodHandle` via native linker using the platform ABI.
100. **What are the trade-offs of incubator APIs?** Unstable, may change; use only in controlled code.
101. **How would you upgrade an application from Java 11 to 17 safely?** Run `jdeps`, fix illegal access, update dependencies, test with `--add-opens` as needed, then remove flags.
102. **What GC is default in 17?** G1 on server-class machines.
103. **What changed in 17 for GC defaults?** Same as 11 (G1); ZGC/Shenandoah available. Improved G1 barriers.
104. **Why is Java 17 relevant for container memory?** Better container awareness than 8u191+, but still set `-XX:MaxRAMPercentage`.
105. **How do you ensure ABI stability for records?** Adding components changes canonical constructor and `equals`; a binary-breaking change for clients.
106. **How do you design a domain ADT in Java 17?** Sealed interface, records for variants, `instanceof` pattern dispatch, and exhaustive switch in 21.
107. **Explain stack vs heap for records.** Heap-allocated objects; escape analysis may stack-allocate.
108. **Explain why switch on strings uses hashCode.** Compiler generates hash-based lookup then `equals`.
109. **What is a pattern dominance error?** Compile error when an earlier pattern subsumes later ones (applies to 21 pattern switch).
110. **How would you reduce `hashCode` collisions for records?** Components determine hash; choose well-distributed values.

## Architect Level

111. **How would you choose Java 17 vs 21 for a new platform?** Java 17 is mature; 21 adds virtual threads and pattern switch. Pick 21 if you can.
112. **What is your strategy for removing `--add-opens` flags across 40 services?** Inventory via `jdeps`, library upgrades, staged rollouts, automated checks in CI.
113. **How would you govern sealed domain models across teams?** Publish sealed hierarchies as versioned libraries with contracts and compatibility tests.
114. **How do records affect your API contracts?** Records give stable JSON shape via Jackson; adding components is a compatibility decision.
115. **What are risks of strong encapsulation for ISVs?** Vendor products relying on internals must upgrade or they break on 17.
116. **How do you evaluate an incubator API for production?** Pin version, wrap behind an adapter, track JEP status, plan migration.
117. **What is your approach for JVM tuning on 17 containers?** Set heap percentages, GC logging, JFR, measure p99 latency.
118. **How would you measure migration risk?** Static analysis (`jdeps`), test coverage, canary deployments, rollback plan.
119. **How do you structure an ADT-based error model?** Sealed `Result` with `Ok` and `Err` records; exhaustive handling at boundaries.
120. **What is the cost of text blocks in build artefacts?** Constant pool entries; negligible.
121. **How do you enforce no reflection into JDK?** Build rule plus runtime flag verification; JFR and security scanning.
122. **How do you approach sizing for Java 17 services?** Benchmark with JMH and load tests; set heap and GC by SLO.
123. **How do you handle serialization compatibility with records?** Keep component names/types stable; use `serialVersionUID`.
124. **Explain the security impact of JEP 403.** Prevents exploits that rely on mutating JDK internals.
125. **Design a migration path from `instanceof` chains to sealed switch.** Introduce sealed types, move to pattern switch when on 21.
126. **How do you prevent accidental exposure of mutable state in records?** Defensive copies, unmodifiable collections, no mutable component types.
127. **When is `SplittableRandom` vs `L64X128MixRandom` chosen?** Either; the new factory offers algorithm choice.
128. **How do you test code using `RandomGenerator`?** Inject the generator; use seeded implementations.
129. **What is your rollback plan if 17 breaks a dependency?** Keep previous JDK image, use blue/green deploy.
130. **How do you present Java 17 features to stakeholders?** Focus on maintainability, security and LTS support lifecycle.

---

# Best Practices

- Use records for DTOs, events and value objects; add compact constructors for invariants.
- Make sealed hierarchies small and intentional; prefer `final` for leaves unless extension is needed.
- Use `instanceof` patterns instead of cast-after-test.
- Prefer switch expressions with exhaustive coverage over statements with `default`.
- Use text blocks for multi-line SQL/JSON/HTML fixtures; always use parameters for SQL.
- Treat `--add-opens` as a temporary, tracked exception.
- Use `RandomGeneratorFactory` with a documented algorithm; seed for reproducible tests.
- Pin the JDK version and track vendor LTS support dates.

# Anti-Patterns

- Records with mutable collections and no defensive copy.
- Using `sealed` for a type that needs third-party extension.
- Relying on `--illegal-access` or deep reflection into `sun.*` or `java.lang` internals.
- Using `java.util.Random` for security tokens.
- Building SQL or HTML with text-block interpolation without escaping.
- Adding `default` to every switch, which hides new cases after a sealed change.
- Using incubator APIs in libraries that others depend on.

---

# Comparison Tables

| Feature | Before Java 17 | Java 17 | Notes |
|---|---|---|---|
| Data carrier | POJO / Lombok `@Value` | `record` | Records are language-level and implicitly final |
| Type hierarchy | `final` or open | `sealed` + `permits` | Closed hierarchies |
| Type test + cast | `instanceof` + cast | Pattern `instanceof` | Same bytecode, less code |
| Multi-way select | `switch` statement | Switch expression | Exhaustive for enums/sealed |
| Multi-line string | `\n` concatenation | Text block | Indentation stripped |
| Reflection into JDK | Allowed with warning (9–15) | Denied by default | `--add-opens` to override |
| Random | `Random`, `SplittableRandom`, `ThreadLocalRandom` | `RandomGenerator` | Unified API |
| Native interop | JNI | FFM (incubator) | Finalised in 22 |

# Architecture Diagrams

## Flowchart: choosing a Java 17 feature

```mermaid
flowchart TD
    A[Need a data carrier?] -->|Yes| R[Use record]
    A -->|No| B[Need closed set of subtypes?]
    B -->|Yes| S[sealed interface + records]
    B -->|No| C[Need type test + use?]
    C -->|Yes| P[instanceof pattern]
    C -->|No| D[Multi-way selection?]
    D -->|Yes| SW[switch expression]
```

## Sequence diagram: pattern dispatch over a sealed hierarchy

```mermaid
sequenceDiagram
    participant Caller
    participant Shape as Shape (sealed)
    participant Circle
    participant Rect
    Caller->>Shape: area(shape)
    alt shape instanceof Circle c
        Shape->>Circle: c.radius()
        Circle-->>Caller: pi * r^2
    else shape instanceof Rectangle r
        Shape->>Rect: r.width() * r.height()
        Rect-->>Caller: w * h
    end
```

## Screenshot placeholders

![placeholder](../../Diagrams/placeholder.png)

---

# Migration Guide (from Java 11)

1. **Compile** with `--release 17` and fix errors (removed APIs such as `Nashorn`, `javax.xml.bind` must come from dependencies).
2. **Run `jdeps --jdk-internals`** on your jars; list all internal API usages.
3. **Replace reflection hacks**: move to public APIs; add `--add-opens` only as a temporary bridge.
4. **Upgrade libraries** (Lombok, Mockito, Hibernate, Byte Buddy, Spring) to versions that support 17.
5. **Adopt features incrementally**: records for DTOs first, then `instanceof` patterns, then switch expressions and sealed types.
6. **Verify** with the full test suite and a canary deployment; monitor GC and latency.
7. **Clean up** `--illegal-access` flags (removed in 17; they cause startup errors if still present).

---

# FAQ

**Q: Is Java 17 still supported?** Yes, as an LTS release, with vendor-specific end-of-life dates. Check your vendor's schedule.

**Q: Do I need `--enable-preview` for records or sealed classes?** No; both are final in Java 17.

**Q: Why does my code fail with `InaccessibleObjectException`?** Strong encapsulation (JEP 403). Use public API or `--add-opens`.

**Q: Can I use pattern matching in `switch` in Java 17?** Only with `--enable-preview` (JEP 406). It is final in Java 21.

**Q: Is the Foreign Function API usable in 17?** Only as an incubator module (`--add-modules jdk.incubator.foreign`). Use Java 22+ for the final API.

**Q: Are records serializable?** Yes, if they implement `Serializable`; the canonical constructor is used during deserialization.

---

# References

- JEP 395: Records — https://openjdk.org/jeps/395
- JEP 409: Sealed Classes — https://openjdk.org/jeps/409
- JEP 394: Pattern Matching for instanceof — https://openjdk.org/jeps/394
- JEP 361: Switch Expressions — https://openjdk.org/jeps/361
- JEP 378: Text Blocks — https://openjdk.org/jeps/378
- JEP 403: Strongly Encapsulate JDK Internals — https://openjdk.org/jeps/403
- JEP 356: Enhanced Pseudo-Random Number Generators — https://openjdk.org/jeps/356
- JEP 412: Foreign Function & Memory API (Incubator) — https://openjdk.org/jeps/412
- JEP 406: Pattern Matching for switch (Preview) — https://openjdk.org/jeps/406
- Java 17 Javadoc: https://docs.oracle.com/en/java/javase/17/docs/api/
- Java 17 release notes: https://www.oracle.com/java/technologies/javase/17-relnote-issues.html
