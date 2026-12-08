# Java 26 - Latest Features (GA 17 March 2026)

> **Verification status.** The feature list was checked against the individual JEP pages on openjdk.org (status and "Release 26" header). The JDK 26 *project page* feature list rendered empty in the fetch tool, so the JEP pages are the source of truth. Items marked **(unverified)** could not be confirmed from a primary source and must be checked against the JDK 26 javadoc or release notes before use.
>
> **Compilation status.** The local machine has JDK 8 and JDK 21 only. None of the examples in `examples/` were compiled or run against JDK 26. Treat them as reviewed-but-unexecuted until verified on a JDK 26 build.

## Feature summary

| JEP | Title | Status in JDK 26 | Group |
|---|---|---|---|
| 500 | Prepare to Make Final Mean Final | Final | Finalized |
| 504 | Remove the Applet API | Final | Finalized |
| 516 | Ahead-of-Time Object Caching with Any GC | Final | Finalized |
| 517 | HTTP/3 for the HTTP Client API | Final | Finalized |
| 522 | G1 GC: Improve Throughput by Reducing Synchronization | Final | Finalized |
| 524 | PEM Encodings of Cryptographic Objects (Second Preview) | Preview | Preview |
| 525 | Structured Concurrency (Sixth Preview) | Preview | Preview |
| 526 | Lazy Constants (Second Preview) | Preview | Preview |
| 530 | Primitive Types in Patterns, instanceof, and switch (Fourth Preview) | Preview | Preview |
| 529 | Vector API (Eleventh Incubator) | Incubator | Incubator |

## Architecture overview

```mermaid
flowchart TB
    subgraph JDK26["JDK 26 (GA 17 Mar 2026)"]
        direction TB
        subgraph FIN["Finalized"]
            J500["JEP 500 final-field warnings"]
            J504["JEP 504 Applet API removed"]
            J516["JEP 516 AOT cache with any GC"]
            J517["JEP 517 HTTP/3 client"]
            J522["JEP 522 G1 throughput"]
        end
        subgraph PRE["Preview (needs --enable-preview)"]
            J524["JEP 524 PEM encodings"]
            J525["JEP 525 Structured concurrency"]
            J526["JEP 526 Lazy constants"]
            J530["JEP 530 Primitive patterns"]
        end
        subgraph INC["Incubator (needs --add-modules jdk.incubator.vector)"]
            J529["JEP 529 Vector API"]
        end
    end
    J516 --> AOT[(AOT cache, JEP 483/514 lineage)]
    J522 --> G1[G1 card table / sync path]
    J525 --> VT[Virtual threads, JEP 444]
    J530 --> PM[Pattern matching, JEP 455/507 lineage]
    J526 --> CDS[Startup-time immutability]
```

---

# Finalized Features

## JEP 500 - Prepare to Make Final Mean Final

- **Status:** Final in JDK 26 (JEP page header: Release 26).
- **Motivation:** `final` fields are supposed to be immutable after construction, which lets the JIT fold them as constants and lets the reader rely on thread-safety guarantees. Deep reflection (`Field.setAccessible(true)` followed by `Field.set`) can mutate them, which breaks those guarantees silently. JEP 500 starts the path to making such mutation a hard error by first warning about it.
- **Architecture:** Reflective writes to final instance fields of ordinary classes, and to static final fields, are checked at runtime. Records and hidden classes are excluded because they are already final by design. The default behaviour in JDK 26 is to print a warning. A JVM option controls the mode (`--illegal-final-field-mutation=allow|warn|debug|deny`; the exact option name and default should be checked against the JDK 26 release notes **(unverified)**).
- **Enterprise use case:** Frameworks and serialization libraries that use reflection (dependency injection containers, ORMs, Jackson-style mappers) can be audited. Teams can run tests with `deny` to find code that will break in a future release.
- **Interview questions:** see the consolidated list below (Q1-Q6 cover JEP 500).
- **Migration strategy:**
  1. Run the test suite on JDK 26 and grep the logs for the "illegal final field mutation" warning.
  2. Replace reflective mutation with constructors, builders, or `MethodHandles.privateLookupIn` with explicit opens.
  3. Use `--illegal-final-field-mutation=deny` in CI once warnings are clean.

## JEP 504 - Remove the Applet API

- **Status:** Final in JDK 26 (JEP page header: Release 26). The Applet API and the `appletviewer` tool were removed.
- **Motivation:** The Applet API has been deprecated for removal since JDK 9 and browsers stopped running Java plugins years ago. Keeping dead API adds maintenance and attack surface.
- **Architecture:** The `java.applet` package is removed from the `java.desktop` module. `javax.swing.JApplet` is also removed. The `AudioClip.getContent()` method is removed as part of the same change **(the exact list of removed members should be confirmed against the JEP text)**.
- **Enterprise use case:** Legacy desktop products that still reference applets must be refactored before upgrading. Mostly relevant for old internal tools; it is a compile-time break for these applications.
- **Interview questions:** see Q7-Q12.
- **Migration strategy:**
  1. Run `jdeps --jdk-internals` and `jdeps -s` against the classpath to find `java.applet` references.
  2. Replace applets with a Swing/JavaFX desktop app, or with a web application.
  3. If the class must still be loaded reflectively, handle `ClassNotFoundException`.

## JEP 516 - Ahead-of-Time Object Caching with Any GC

- **Status:** Final in JDK 26 (JEP page header: Release 26).
- **Motivation:** The AOT cache (Project Leyden lineage, JEP 483 and JEP 514) previously worked only with specific collectors. Teams that chose ZGC or Shenandoah for latency lost the startup benefit.
- **Architecture:** The AOT cache stores pre-parsed and pre-linked class and heap-object state. JEP 516 removes the GC restriction, so the cache can be created and used regardless of the collector. Cache creation uses the `-XX:AOTCacheOutput` option and runtime use uses `-XX:AOTCache` **(flag names follow JEP 483/514; confirm exact names for JDK 26)**.
- **Enterprise use case:** Microservices that run ZGC for low pause times can now also get faster startup and warm-up, which matters for autoscaling and serverless-style containers.
- **Interview questions:** see Q13-Q18.
- **Migration strategy:**
  1. Build the training run in CI with the same JVM options as production (except the GC is now free to match).
  2. Store the `.aot` file as a build artifact tied to the exact JDK build.
  3. Measure startup with and without the cache (`time` to first request) before rollout.

## JEP 517 - HTTP/3 for the HTTP Client API

- **Status:** Final in JDK 26 (JEP page header: Release 26).
- **Motivation:** HTTP/3 runs over QUIC (UDP). It removes TCP head-of-line blocking and speeds up connection establishment on lossy mobile networks. `java.net.http.HttpClient` had HTTP/1.1 and HTTP/2 only.
- **Architecture:** HTTP/3 is opt-in through `HttpClient.Builder.version(HttpClient.Version.HTTP_3)`. The client negotiates the protocol. Where HTTP/3 is unavailable the request falls back to earlier versions, following the existing HTTP Client API rules **(fallback order to be confirmed in the javadoc)**.
- **Enterprise use case:** Mobile-facing APIs and CDN-fronted services where connection latency is the bottleneck. Internal data-centre traffic usually gains little.
- **Interview questions:** see Q19-Q24.
- **Migration strategy:**
  1. Keep HTTP/2 as the default; enable HTTP/3 per client for targeted endpoints.
  2. Verify that firewalls and load balancers allow UDP 443.
  3. Log the negotiated version (`HttpResponse.version()`) to confirm the protocol in use.

## JEP 522 - G1 GC: Improve Throughput by Reducing Synchronization

- **Status:** Final in JDK 26 (JEP page header: Release 26).
- **Motivation:** G1 uses a card table to track cross-region references. Concurrent refinement threads and mutator threads synchronise on this data, and the cost shows up as lower throughput for reference-heavy workloads.
- **Architecture:** JEP 522 adds a second card table, which reduces synchronization between mutators and refinement threads. The JEP reports a throughput gain in the range of 5-15% on reference-heavy benchmarks **(indicative figure from the JEP; measure on your own workload)**. No code change is needed. G1 is still the default collector.
- **Enterprise use case:** Batch and reference-heavy services (large in-memory caches, graph structures, ORMs with many entity relationships) get throughput gains by upgrading.
- **Interview questions:** see Q25-Q30.
- **Migration strategy:**
  1. Upgrade in a staging environment and compare throughput, GC pause, and heap footprint.
  2. Check the extra memory cost of the second card table against heap size.
  3. No source changes are required.

---

# Preview Features

> Preview features are compiled and run with `--enable-preview` and `--release 26`. Preview APIs can change or be removed in a future release. Do not ship them to production code paths without a fallback plan.

## JEP 524 - PEM Encodings of Cryptographic Objects (Second Preview)

- **Status:** Preview in JDK 26 (JEP page header: Second Preview, Release 26).
- **Motivation:** Java has no standard API to read or write PEM text (the Base64 format used by OpenSSL, Kubernetes secrets, and most certificate tooling). Developers wrote ad-hoc parsers that were easy to get wrong.
- **Architecture:** New types in `java.security`: `PEMEncoder`, `PEMDecoder`, the `PEM` record, and the interface `DEREncodable`. Encoding turns a key or certificate into a PEM string; decoding parses PEM text back into a `DEREncodable` object.
- **Enterprise use case:** Loading TLS keys and certificates mounted as Kubernetes secrets, and exporting public keys for JWKS-style publishing.
- **Interview questions:** see Q31-Q36.
- **Migration strategy:**
  1. Keep existing parsers until the API is final; wrap PEM handling in one class so the switch is local.
  2. Test with the exact PEM headers your certificates use (`PRIVATE KEY`, `PUBLIC KEY`, `CERTIFICATE`).
  3. Verify method names against the JDK 26 javadoc **(the examples use the API as described in JEP 524; confirm signatures)**.

## JEP 525 - Structured Concurrency (Sixth Preview)

- **Status:** Preview in JDK 26 (JEP page header: Sixth Preview, Release 26).
- **Motivation:** Unstructured `ExecutorService` fan-out leaks threads and loses cancellation and error context. Structured concurrency treats a group of related subtasks as one unit of work with a clear lifetime.
- **Architecture:** `StructuredTaskScope` is opened with a `Joiner` policy. Changes in JDK 26 (per the JEP): a `Joiner.onTimeout()` hook is added so a scope can react to a deadline; `Joiner.allSuccessfulOrThrow()` returns a `List` of results. The rest of the JEP 525 change list could not be fully verified **(unverified beyond these items)**.
- **Enterprise use case:** Aggregating several downstream calls (profile, orders, pricing) with one deadline and one failure policy, and no leaked threads.
- **Interview questions:** see Q37-Q42.
- **Migration strategy:**
  1. Use it in a leaf service first, behind a feature flag.
  2. Expect API changes between preview rounds; isolate calls in one adapter class.
  3. Plan to move to the final API when JEP 525 is finalized.

## JEP 526 - Lazy Constants (Second Preview)

- **Status:** Preview in JDK 26 (JEP page header: Second Preview, Release 26).
- **Motivation:** Application code often wants a `static final` field that is initialised on first use, but a `static final` field is initialised at class load time, and the lazy idiom (double-checked locking, holder classes) is verbose. The JVM can trust a constant more than a lazy field, so the JIT can optimise it.
- **Architecture:** The first preview was `StableValue`. In JDK 26 it is renamed to `LazyConstant`. The methods `orElseSet`, `setOrThrow`, `trySet`, `function`, and `intFunction` are removed. Lazy list and map factories move to `List` and `Map`. Computed values may not be `null`. A `LazyConstant` is set once, and the value is then read as a constant by the JIT.
- **Enterprise use case:** Expensive configuration objects, compiled regex patterns, and lookup tables that should be built once and then read on hot paths.
- **Interview questions:** see Q43-Q48.
- **Migration strategy:**
  1. If you used the JDK 25 `StableValue` API, rename usages and remove calls to the deleted methods.
  2. Do not return `null` from the supplier. Wrap "absent" in `Optional`.
  3. Confirm the factory method names against javadoc **(unverified exact signatures; see JEP 526)**.

## JEP 530 - Primitive Types in Patterns, instanceof, and switch (Fourth Preview)

- **Status:** Preview in JDK 26 (JEP page header: Fourth Preview, Release 26).
- **Motivation:** Pattern matching works for reference types but not for primitives. Developers had to box values or use separate `if` chains. Record deconstruction of primitive components needed workarounds.
- **Architecture:** Primitive type patterns are allowed in `instanceof`, in `switch` selector cases, and in nested record patterns. A primitive pattern must match a record component of the exact same primitive type when it is nested; a lossless widening is not enough (for example `int` pattern against a `double` component is not allowed).
- **Enterprise use case:** Parsers and protocol decoders that work on `int`, `long`, and `double` fields without boxing on the hot path.
- **Interview questions:** see Q49-Q54.
- **Migration strategy:**
  1. Replace `instanceof Integer i` chains where the source is a primitive wrapper only if the type is genuinely primitive at the call site.
  2. Keep the record component type and the pattern type identical.
  3. Compile with `--release 26 --enable-preview`.

---

# Incubator Features

## JEP 529 - Vector API (Eleventh Incubator)

- **Status:** Incubator in JDK 26 (JEP page header: Eleventh Incubator, Release 26). Module: `jdk.incubator.vector`.
- **Motivation:** Auto-vectorisation by C2 is limited. An explicit API lets code express SIMD operations portably and fall back to scalar code when the hardware does not support them.
- **Architecture:** `VectorSpecies` describes the lane count and element type (`FloatVector.SPECIES_PREFERRED` picks the widest supported size). Operations such as `fromArray`, `mul`, `add`, and `intoArray` compile to SIMD instructions when the JIT can do so. Masks and `loopBound` handle tail elements.
- **Enterprise use case:** Numeric kernels in analytics, codecs, image and signal processing, and ML inference preprocessing.
- **Interview questions:** see Q55-Q60.
- **Migration strategy:**
  1. Add `--add-modules jdk.incubator.vector` at compile and run time.
  2. Benchmark against the scalar version with JMH; the gain is not guaranteed.
  3. Keep a scalar fallback for platforms where the vector shape is poor.

---

# Removed / Deprecated in JDK 26

| Item | Change | Verified? |
|---|---|---|
| Applet API (`java.applet`, `JApplet`, `appletviewer`) | Removed (JEP 504) | Yes (JEP page) |
| `AudioClip.getContent()` | Removed as part of JEP 504 | Partly; confirm in release notes |
| Final-field deep mutation | Now warns (JEP 500) | Yes |
| `StableValue` API (JDK 25 preview) | Renamed to `LazyConstant`; several methods removed (JEP 526) | Yes |
| Other removals or deprecations in JDK 26 | Not verified in this document | **No** - check the JDK 26 release notes |

---

# Interview Questions (consolidated, 60+)

Answers are brief. Basic = B, Intermediate = I, Advanced = A, Architect = Ar.

**JEP 500 - final mean final**

1. (B) What does `final` guarantee on an instance field? - It is assigned once in the constructor; the JIT may treat it as a constant and the memory model gives safe publication.
2. (B) What is "deep reflection"? - Using `setAccessible(true)` on a member of a class not opened to your module, to read or write it.
3. (I) Why does JDK 26 warn instead of failing? - Breaking old frameworks in one step is unsafe, so the JDK first warns, then moves to deny.
4. (I) How do you find code that will break? - Run tests with the warning enabled and collect the stack traces it prints.
5. (A) Why can mutating a final field break JIT optimisations? - The JIT folds the value as a constant, so a later write may not be seen by compiled code.
6. (Ar) How would you roll out `deny` across 200 services? - Set `warn` in all environments, aggregate warnings to a dashboard, fix by owner, then flip to `deny` per service.

**JEP 504 - Applet API removal**

7. (B) What was the Applet API? - A browser plugin API in `java.applet` for embedding Java GUI in web pages.
8. (B) Why was it removed? - Browsers dropped plugin support and the API was deprecated since JDK 9.
9. (I) How do you find applet usage? - `jdeps` and a source search for `java.applet` and `JApplet`.
10. (I) What happens at runtime if a removed class is loaded? - `ClassNotFoundException` for reflective loads; a `NoClassDefFoundError` for linked code.
11. (A) How do you keep a legacy app running on JDK 26? - Stay on JDK 25 for it, or move the UI to Swing/JavaFX; this is a source-level change.
12. (Ar) How do you decide the migration order across a portfolio? - Rank by usage (jdeps reports), then by business criticality.

**JEP 516 - AOT cache with any GC**

13. (B) What is the AOT cache? - A file of pre-processed class and heap state that reduces startup time.
14. (I) Why did the GC restriction matter? - Teams using ZGC for latency could not use the startup benefit.
15. (I) Is the cache portable across JDK builds? - No; it is tied to the exact JVM build.
16. (A) How do you produce the cache in CI? - Run a training workload with the same classpath, then write the cache with the `AOTCacheOutput` option.
17. (A) How do you measure the benefit? - Time to first successful request and JIT warm-up, not just JVM start.
18. (Ar) When would you not use it? - When builds are not reproducible or the classpath changes per deployment.

**JEP 517 - HTTP/3**

19. (B) What is HTTP/3? - HTTP over QUIC, which runs on UDP.
20. (B) How do you enable it in `HttpClient`? - `Builder.version(HttpClient.Version.HTTP_3)`.
21. (I) What problem does it solve? - TCP head-of-line blocking and slow handshakes on lossy networks.
22. (I) How do you confirm the protocol used? - Check `HttpResponse.version()`.
23. (A) What network change is needed? - Allow UDP 443 through firewalls and load balancers.
24. (Ar) Would you make it the default for an internal API? - Usually no; internal traffic gains little and the UDP path adds operational cost.

**JEP 522 - G1 throughput**

25. (B) What does G1 do with a card table? - It records cross-region references so young collections know which regions to scan.
26. (I) What synchronization problem does JEP 522 reduce? - Contention between mutators and refinement threads on the card table.
27. (I) Is a code change needed? - No.
28. (A) What is the cost of the second card table? - Extra memory proportional to heap size.
29. (A) How would you benchmark this? - Same heap, same workload, compare throughput, pause times, and RSS across JDK 25 and 26.
30. (Ar) Where would you expect the biggest gain? - Reference-heavy workloads such as object graphs and large caches.

**JEP 524 - PEM encodings**

31. (B) What is PEM? - Base64 text with `-----BEGIN ...-----` headers used for keys and certificates.
32. (B) What are the new types? - `PEMEncoder`, `PEMDecoder`, `PEM`, and `DEREncodable`.
33. (I) Why was this needed? - Developers wrote fragile custom parsers.
34. (I) Why is the API still preview? - It is the second preview; signatures may change.
35. (A) How would you structure a dependency on it? - Wrap it in a single adapter class.
36. (Ar) What is the risk of shipping a preview API? - Future signature changes force code changes on every upgrade.

**JEP 525 - Structured concurrency**

37. (B) What problem does it solve? - Thread leaks and lost errors from unstructured `ExecutorService` fan-out.
38. (I) What is a `Joiner`? - A policy that decides when a scope completes and how results are collected.
39. (I) What does `allSuccessfulOrThrow()` return in JDK 26? - A list of results (per JEP 525 JDK 26 changes).
40. (A) How do deadlines fit in? - A scope timeout and `Joiner.onTimeout()` allow a reaction when the deadline expires.
41. (A) How does this interact with virtual threads? - Each subtask runs on a virtual thread, so blocking calls are cheap.
42. (Ar) Where would you draw the boundary of a scope? - One request, one scope; never store scopes beyond the request.

**JEP 526 - Lazy constants**

43. (B) What is a lazy constant? - A value computed on first access and then treated as constant.
44. (B) What was the JDK 25 name? - `StableValue`.
45. (I) Which methods were removed? - `orElseSet`, `setOrThrow`, `trySet`, `function`, `intFunction`.
46. (I) Can the computed value be null? - No.
47. (A) Why is the JIT interested? - A stable value can be treated as a constant after initialisation.
48. (Ar) When do you prefer a holder class over a lazy constant? - When the initialisation is a one-off class-level concern and no new API dependency is wanted.

**JEP 530 - Primitive patterns**

49. (B) What is a primitive type pattern? - A pattern such as `int i` used in `instanceof` or `switch`.
50. (I) Can a nested `int` pattern match a `double` component? - No; the types must match exactly.
51. (I) Why does this help performance? - It avoids boxing on the hot path.
52. (A) How does it interact with exhaustiveness? - Primitive patterns participate in exhaustiveness checks for record components.
53. (A) Why is it still preview? - The syntax and rules were still being refined across rounds.
54. (Ar) How would you adopt it in a codec library? - Use it internally first, keep public signatures unchanged.

**JEP 529 - Vector API**

55. (B) What is the Vector API? - An incubator API for explicit SIMD operations.
56. (B) Which module must be added? - `jdk.incubator.vector`.
57. (I) What does `SPECIES_PREFERRED` mean? - The widest vector shape the platform supports for that element type.
58. (I) What is a loop bound? - The largest index that is a multiple of the lane count, used to handle tails.
59. (A) Why might vectorised code be slower? - Poor data layout, short arrays, or lack of hardware support.
60. (Ar) How would you justify the dependency in production? - Only with benchmark evidence and a scalar fallback.

**General / JDK 26 release**

61. (B) What is the GA date of JDK 26? - 17 March 2026.
62. (I) What does "Incubator" mean? - The API is in a separate module and may change or be removed.
63. (I) How do you compile a preview feature? - `javac --release 26 --enable-preview`, then run with `java --enable-preview`.
64. (A) What is the JEP process stage order? - Incubator, Preview, Final, with Candidate before final.
65. (A) Why does the JDK put features in preview? - To gather feedback before fixing the API.
66. (Ar) How do you set a team policy for preview features? - Allow in internal tools; forbid in customer-facing paths without a sunset plan.

---

# Examples

| File | Feature | Run mode |
|---|---|---|
| `examples/Jep500_FinalFieldMutationWarnings.java` | JEP 500 | `--release 26` |
| `examples/Jep504_RemoveAppletApi.java` | JEP 504 | `--release 26` |
| `examples/Jep516_AotCacheAnyGc.java` | JEP 516 | `--release 26` |
| `examples/Jep517_Http3Client.java` | JEP 517 | `--release 26` |
| `examples/Jep522_G1Throughput.java` | JEP 522 | `--release 26` |
| `examples/Jep524_PemEncodings.java.txt` | JEP 524 | `--release 26 --enable-preview` (copy to `.java` first) |
| `examples/Jep525_StructuredConcurrency.java.txt` | JEP 525 | `--release 26 --enable-preview` (copy to `.java` first) |
| `examples/Jep526_LazyConstants.java.txt` | JEP 526 | `--release 26 --enable-preview` (copy to `.java` first) |
| `examples/Jep529_VectorApi.java.txt` | JEP 529 | `--release 26 --add-modules jdk.incubator.vector` (copy to `.java` first) |
| `examples/Jep530_PrimitivePatterns.java.txt` | JEP 530 | `--release 26 --enable-preview` (copy to `.java` first) |

Preview and incubator samples are stored as `.java.txt` so IDEs without preview enabled don't report errors. Copy one to `.java` before compiling. Each example's header comment lists the exact compile and run commands.
