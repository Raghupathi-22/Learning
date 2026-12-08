# JVM Deep Dive — Class Loading, Memory, JIT, GC, Diagnostics

> Scope: HotSpot JVM, JDK 17 and JDK 21 LTS focus (notes where behaviour differs).
> Companion code (all compile with `javac --release 17`):
> [`ClassLoaderDemo`](examples/ClassLoaderDemo.java) · [`MemoryLeakDemo`](examples/MemoryLeakDemo.java) · [`OomDemo`](examples/OomDemo.java) · [`EscapeAnalysisDemo`](examples/EscapeAnalysisDemo.java) · [`HeapDumpDemo`](examples/HeapDumpDemo.java)
>
> Deep dives: [G1GC](../G1GC/G1GC.md) · [ZGC](../ZGC/ZGC.md) · [Multithreading](../Multithreading/Multithreading-Masterclass.md) · [Virtual Threads](../VirtualThreads/VirtualThreads.md)

---

## 1. Big picture

```mermaid
flowchart TB
    subgraph Source
        J[.java] --> JC[javac]
        JC --> CF[.class bytecode]
    end
    subgraph JVM
        CF --> CL[ClassLoader subsystem]
        CL --> MA[(Method Area / Metaspace)]
        CL --> RT[Runtime data areas]
        RT --> HP[(Heap: Young / Old)]
        RT --> TS[Thread stacks + frames]
        RT --> PC[PC registers]
        RT --> NM[Native method stacks]
        EE[Execution engine] --> INT[Interpreter]
        EE --> JIT[JIT: C1 / C2]
        EE --> GC[Garbage collector]
        JIT --> CC[(Code cache)]
    end
    GC --> HP
```

## 2. ClassLoader hierarchy

| Loader | Implementation | Loads | JDK 9+ |
|---|---|---|---|
| Bootstrap | Native (`null` in Java) | `java.base` and core JDK modules | Part of the runtime image |
| Platform | `jdk.internal.loader.ClassLoaders$PlatformClassLoader` | Platform modules such as `java.sql`, `java.xml.crypto` | Parent of app loader; its parent is `null` (bootstrap) |
| Application (system) | `ClassLoaders$AppClassLoader` | Classpath / module path | Parent is platform loader |
| Custom | Subclasses of `ClassLoader` | Anything you define (plugins, containers, hot reload) | Parent defaults to app loader |

**Delegation (parent-first):** `loadClass` first asks the parent; only if the parent cannot find the class does the child define it. This guarantees core classes (`java.lang.String`) cannot be replaced by application code, and gives each class one canonical definition per loader.

```mermaid
sequenceDiagram
    participant C as Custom loader
    participant A as App loader
    participant P as Platform loader
    participant B as Bootstrap
    C->>A: loadClass("com.acme.Foo")
    A->>P: loadClass
    P->>B: loadClass
    B-->>P: not found
    P-->>A: not found
    A-->>C: found on classpath -> define
```

**Identity:** a class is identified by `(name, defining loader)`. The same bytes defined by two loaders produce two distinct `Class` objects; `instanceof` and casts fail across them (`ClassCastException` with the same name). Common cause in app servers and plugin systems.

**Custom loaders** override `findClass` (keeps parent-first) or `loadClass` (for child-first, as in servlet containers). `ClassLoaderDemo` shows both.

## 3. Class loading process

```mermaid
flowchart LR
    L[Loading<br/>find bytes, create Class] --> V[Verification<br/>bytecode safety]
    V --> P[Preparation<br/>allocate static fields, defaults]
    P --> R[Resolution<br/>symbolic refs -> direct refs<br/>lazy, may be deferred]
    R --> I[Initialization<br/>run static init / clinit]
```

| Phase | What happens | Notes |
|---|---|---|
| Loading | Locate bytes, parse, create `Class` | Delegated per loader rules |
| Linking: Verification | Checks type safety, stack maps, access | `-Xverify:none` deprecated; `-XX:-BytecodeVerificationRemote` for legacy |
| Linking: Preparation | Static fields set to default (0, null) | Not the initializer values yet |
| Linking: Resolution | Symbolic references resolved to direct references | Can be lazy until first use |
| Initialization | `<clinit>` runs once: static initializers, static field assignments | Triggered by first active use (new, static method, static field non-constant) |

Gotchas: `static final` compile-time constants are inlined and do not trigger class initialization. Class initialization is thread-safe and happens once; a failed initialization leaves an `ExceptionInInitializerError` and later `NoClassDefFoundError`.

## 4. Runtime data areas

| Area | Shared? | Holds | Errors |
|---|---|---|---|
| Heap | Shared | Objects, arrays | `OutOfMemoryError: Java heap space` / `GC overhead limit exceeded` |
| Method area (Metaspace in HotSpot) | Shared | Class metadata, method bytecode, constant pools | `OutOfMemoryError: Metaspace` |
| Thread stack | Per thread | Frames: locals, operand stack, return address | `StackOverflowError`; `OutOfMemoryError: unable to create native thread` when the OS refuses the thread |
| PC register | Per thread | Current bytecode address | — |
| Native method stack | Per thread | JNI / native frames | Same as stack |
| Code cache | Shared | JIT-compiled native code | "CodeCache is full" warnings; compilation stops |

## 5. Method Area and Metaspace

Since JDK 8 the method area is **Metaspace**: native memory, not the Java heap.

- Classes and metadata are allocated in chunks; the class space is compressed (`CompressedClassSpaceSize`, default 1 GB).
- Unbounded by default (`MaxMetaspaceSize` unlimited). Set it to bound classloader leaks, so the failure is fast and visible.
- Class unloading happens when a loader and all its classes are unreachable. Leaks usually come from custom loaders kept alive by a static reference, a thread, or a `ThreadLocal`.

Useful flags: `-XX:MetaspaceSize` (GC threshold, not a cap), `-XX:MaxMetaspaceSize=256m`, `-XX:CompressedClassSpaceSize`, `jcmd <pid> VM.metaspace`.

## 6. Heap: generations, TLAB, allocation

```mermaid
flowchart LR
    NEW[new Object] --> TLAB[TLAB<br/>thread-local bump pointer]
    TLAB -->|full| EDEN[Eden]
    EDEN -- minor GC --> S0[Survivor S0]
    S0 -- minor GC, aged --> S1[Survivor S1]
    S1 -- tenured --> OLD[Old generation]
    OLD -- major / mixed GC --> FREE[(reclaimed)]
```

**Generational hypothesis:** most objects die young. The young generation is collected often and cheaply (copying survivors); the old generation is collected rarely.

**TLAB (Thread-Local Allocation Buffer):** each thread gets a private chunk of Eden and allocates with a pointer bump, no locks. When full, the thread asks for a new TLAB. `-XX:TLABSize`, `-XX:+ResizeTLAB` (adaptive). Large objects bypass TLAB and go straight to Eden (or humongous regions in G1).

**Object layout:** 12-byte header (16 with alignment on 64-bit with compressed class pointers) + fields; objects are aligned to 8 bytes. Compressed oops (references as 32-bit) are used for heaps up to ~32 GB.

**Tenuring:** objects are promoted after reaching `MaxTenuringThreshold` (default 15) or when survivors overflow. Adaptive in G1.

## 7. Stack and frames

Each thread has a stack of **frames**, one per method invocation. A frame holds:

- Local variable array (`this`, parameters, locals)
- Operand stack (intermediate values for bytecodes)
- Reference to the runtime constant pool of the method's class
- Return address and exception table

Stack depth is limited by `-Xss` (default 1 MB on 64-bit Linux, 1 MB on Windows, configurable per thread). Deep recursion throws `StackOverflowError`. Frames of compiled code are smaller than interpreter frames.

```bash
java -Xss512k -cp out App       # smaller stacks for many threads
```

## 8. Execution: interpreter, C1, C2, tiered compilation

```mermaid
flowchart LR
    I[Interpreter<br/>tier 0] -->|warm: invocation + back-edge counters| C1P[C1 with profiling<br/>tier 3]
    C1P -->|hot| C2[C2 optimizing<br/>tier 4]
    I -->|very hot, trivial| C1[C1 no profiling<br/>tier 1]
    C2 -->|deopt on failed speculation| I
```

| Compiler | Goal | Speed | Profiling |
|---|---|---|---|
| Interpreter | Start fast | Slow | Counters |
| C1 (client) | Fast compile, moderate code | Medium | Light (tier 2/3) |
| C2 (server) | Aggressive optimization | Best steady state | Heavy use of profiles |
| Graal | Alternative optimizing compiler | Varies | Experimental / JDK-specific |

- **Tiered compilation** is default since JDK 8: tiers 0 (interpreter), 1 (C1 full optimization, no profiling), 2–3 (C1 with profiling), 4 (C2).
- **Inlining:** the JIT replaces a call with the callee body (`-XX:MaxInlineSize=35` bytecodes for cold, `FreqInlineSize=325` for hot). Enables further optimizations.
- **OSR (On-Stack Replacement):** a long-running loop in an interpreted method can switch to compiled code mid-execution, without returning from the method.
- **Deoptimization:** when a speculation (e.g., a class hierarchy assumption) breaks, the frame is converted back to interpreter frames.
- **Code cache:** compiled code, default size scales with tiers (`ReservedCodeCacheSize`).

Flags: `-XX:TieredStopAtLevel=1` (fast startup, C1 only), `-XX:CICompilerCount`, `-XX:+PrintCompilation`, `-XX:+UnlockDiagnosticVMOptions -XX:+PrintInlining`.

## 9. Escape analysis and scalar replacement

C2 analyses whether an object **escapes** the method (returned, stored in a field, passed to an unknown method, or captured by a thread). Non-escaping objects can be:

- **Scalar-replaced:** fields are held in registers; the object is never allocated.
- **Lock-eliminated:** `synchronized` on a non-escaping object is removed.

```java
double dist(double x, double y) {
    Point p = new Point(x, y);      // does not escape: scalar replaced
    return Math.sqrt(p.x * p.x + p.y * p.y);
}
```

```mermaid
flowchart TD
    O[Object allocated] --> E{Escapes method?}
    E -- no --> SR[Scalar replacement:<br/>fields in registers]
    E -- no --> LE[Lock elimination]
    E -- yes --> H[Heap allocation]
```

Limitations: depends on inlining (escape across non-inlined calls is conservative); not in C1; `-XX:-DoEscapeAnalysis` disables it. Run `EscapeAnalysisDemo` with and without `-XX:-DoEscapeAnalysis` to see the difference.

## 10. Garbage collection overview

### 10.1 Collector selection

| Collector | Flag | Character | Typical use |
|---|---|---|---|
| Serial | `-XX:+UseSerialGC` | Single-threaded, STW | Small heaps, containers with 1 CPU |
| Parallel | `-XX:+UseParallelGC` | Throughput, STW | Batch jobs |
| G1 | `-XX:+UseG1GC` (default) | Region-based, pause goal | General server |
| ZGC | `-XX:+UseZGC` | Sub-ms pauses, concurrent | Large heaps, latency SLO |
| Shenandoah | `-XX:+UseShenandoahGC` | Concurrent compaction, low pauses | OpenJDK builds with latency goals |

Shenandoah summary: concurrent evacuation with **Brooks forwarding pointers** (JDK 13 changed to load-reference barriers), pauses independent of heap size, similar goals to ZGC. Not included in all distributions (e.g., Oracle JDK). See [G1GC](../G1GC/G1GC.md) and [ZGC](../ZGC/ZGC.md) for the two most common options.

### 10.2 Generational hypothesis in practice

Young collections copy survivors (Eden + S0 → S1 / old). Old collections mark and compact. The cost of a young GC scales with **live** young objects, not dead ones, which is why short-lived garbage is cheap.

### 10.3 Card tables and write barriers

- The **card table** (in HotSpot, 512-byte cards) tracks old-to-young references so a young GC does not scan the whole old generation.
- **Post-write barrier:** after `obj.field = ref`, dirty the card for `obj`. Cost: a store and a byte write per reference store.
- **Pre-write barrier:** used by G1 for SATB; records overwritten references during marking.
- **Load barrier:** used by ZGC and Shenandoah; checks loaded references and heals them.

```mermaid
flowchart LR
    S[store old.field = young] --> B[post-write barrier]
    B --> CT[card table: dirty card for old]
    CT --> YGC[young GC scans dirty cards as roots]
```

### 10.4 GC overview table

| Phase | G1 | ZGC | Shenandoah |
|---|---|---|---|
| Marking | Concurrent, SATB | Concurrent, colored pointers | Concurrent |
| Evacuation/copy | STW (young) and mixed | Concurrent | Concurrent |
| Pause size | Depends on live young/mixed set | Sub-ms target | Sub-ms target |
| Reference barrier | Pre + post | Load | Load reference + SATB-like |

## 11. G1GC (summary; full detail in the dedicated doc)

- Regions (1–32 MB), humongous objects (≥ 50% of region), remembered sets, card tables.
- Concurrent SATB marking, Remark, Cleanup, mixed collections.
- Pause goal `-XX:MaxGCPauseMillis=200` (default), adaptive IHOP (45% default).
- Full details, flags, logs and pitfalls: [G1GC deep dive](../G1GC/G1GC.md).

## 12. ZGC (summary; full detail in the dedicated doc)

- Colored pointers (Marked0/1, Remapped, Finalizable), load barriers, concurrent relocation, multi-mapping.
- Pauses are root-only and sub-ms in practice; generational mode from JDK 21 (opt-in), default JDK 23.
- Full details, flags and benchmarks: [ZGC deep dive](../ZGC/ZGC.md).

## 13. Virtual threads internals (summary)

- Virtual threads are mounted onto carrier threads from a `ForkJoinPool` (FIFO) and unmounted on blocking.
- Unmounting copies frames into heap stack chunks (continuations).
- Pinning (JDK 21–23): `synchronized` and native frames keep the carrier blocked.
- Full details: [Virtual Threads deep dive](../VirtualThreads/VirtualThreads.md).

## 14. Memory leaks

A Java "leak" is an object graph that remains reachable and grows, so the GC cannot reclaim it. `MemoryLeakDemo` contains runnable versions of each pattern below.

### 14.1 Static collections

```java
// LEAK: static list grows forever
static final List<byte[]> CACHE = new ArrayList<>();
void handle(Request r) { CACHE.add(new byte[1024]); }

// FIX: bounded LRU
static final Map<String, byte[]> LRU =
        Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, byte[]> e) {
                return size() > 1_000;
            }
        });
```

### 14.2 ThreadLocal in pooled threads

```java
// LEAK: value lives as long as the pooled thread; a classloader can be pinned
static final ThreadLocal<byte[]> BUF = ThreadLocal.withInitial(() -> new byte[10 << 20]);

// FIX: remove() in finally
try { BUF.set(data); work(); } finally { BUF.remove(); }
```

### 14.3 Listeners and callbacks

```java
// LEAK: subscribers never unregistered
bus.register(this);          // bus holds strong reference to this

// FIX: unregister on close, or use WeakReference-based listeners
@Override public void close() { bus.unregister(this); }
```

### 14.4 Unclosed resources

Streams, connections, and file handles keep native and heap memory alive and can exhaust descriptors. Use try-with-resources.

```java
try (var conn = dataSource.getConnection();
     var ps = conn.prepareStatement(sql);
     var rs = ps.executeQuery()) {
    // ...
}
```

### 14.5 Lambda and inner-class capture

A lambda or anonymous class captures its enclosing instance, which can keep a large object graph alive if the lambda is stored long-term.

### 14.6 Leak pattern table

| Pattern | Root that holds the leak | Detection | Fix |
|---|---|---|---|
| Static collection | Static field | Heap dump, dominator tree | Bounded cache, remove |
| ThreadLocal in pool | Thread → ThreadLocalMap | Dump threads, MAT "path to GC roots" | `remove()` |
| Listeners | Event source | Dump, "incoming references" | Unregister, weak listeners |
| Unclosed resources | Native handles, pool | Descriptor count, JFR | try-with-resources |
| Classloader leak | Static / thread in loader | Metaspace growth, MAT | Clean up threads, statics |
| Inner class capture | Outer instance | MAT paths | static nested class |

## 15. OutOfMemoryError: diagnosis

`OomDemo` (bounded) reproduces the heap, threads and array-size variants.

| Message | Meaning | First diagnosis steps |
|---|---|---|
| `Java heap space` | Heap exhausted after GC | Heap dump on OOM, check dominator tree; GC log for live set |
| `GC overhead limit exceeded` | > 98% time in GC, < 2% recovered | Same as heap, plus GC log; often a leak with near-full heap |
| `Metaspace` | Class metadata exhausted | `jcmd VM.classloader_stats`, classloader leak, dynamic proxies/generated code |
| `unable to create native thread` | OS refused thread creation | Count threads (jstack), check `ulimit -u` / memory per thread, use virtual threads |
| `Direct buffer memory` | `ByteBuffer.allocateDirect` limit | `-XX:MaxDirectMemorySize`, check NIO buffers |
| `Requested array size exceeds VM limit` | Array too large | Fix code; use chunking |
| `Compressed class space` | Class space exhausted | Increase `CompressedClassSpaceSize` or fix loader leak |

### 15.1 Systematic workflow

```mermaid
flowchart TD
    A[OOM in production] --> B{Message?}
    B -- Java heap / GC overhead --> C[Capture heap dump<br/>-XX:+HeapDumpOnOutOfMemoryError]
    B -- Metaspace --> D[jcmd VM.classloader_stats, loader leak]
    B -- native thread --> E[jstack count, thread pools, ulimit]
    C --> F[Eclipse MAT: Leak Suspects, dominator tree]
    F --> G[Fix root holder, re-run load test with GC log]
    D --> G
    E --> G
```

### 15.2 Flags to use in production

```bash
java -Xmx2g -Xms2g \
  -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/var/dumps \
  -XX:+ExitOnOutOfMemoryError \
  -XX:MaxMetaspaceSize=512m \
  -Xlog:gc*:file=gc.log:time,uptime,level,tags:filecount=5,filesize=20m \
  -jar app.jar
```

`-XX:+ExitOnOutOfMemoryError` lets the orchestrator restart the container with a dump already written. Use `-XX:+CrashOnOutOfMemoryError` when you want an hs_err file instead.

## 16. Heap dumps

### 16.1 Capture

```bash
jcmd <pid> GC.heap_dump /path/heap.hprof         # preferred, live objects only with -all false
jmap -dump:live,format=b,file=/path/heap.hprof <pid>
java -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/path/ -jar app.jar
```

From code (see `HeapDumpDemo`): `HotSpotDiagnosticMXBean.dumpHeap(file, true)`.

`live` in `jmap` and `jcmd` forces a full GC first; the dump contains only reachable objects.

### 16.2 Analyse with Eclipse MAT

1. Open the `.hprof` (may need a large `-Xmx` for MAT itself).
2. Run **Leak Suspects Report**: finds big retained sets.
3. Open **Dominator Tree**: sort by retained heap; look at the biggest.
4. Right-click a suspect → **Path To GC Roots → exclude weak/soft references**: shows what holds it.
5. Use **Histogram** for class counts; **Thread Overview** for thread-local leaks.
6. Compare two dumps (**Compare To Another Heap Dump**) to find growth.

## 17. GC tuning and logging

### 17.1 Unified logging

```bash
java -Xlog:gc*:file=gc.log:time,uptime,level,tags:filecount=10,filesize=50m -jar app.jar
java -Xlog:safepoint -jar app.jar          # safepoint times
java -Xlog:gc+heap=debug -jar app.jar      # heap region detail
```

### 17.2 Tuning workflow

1. Set heap explicitly (`-Xms`=`-Xmx`).
2. Enable logs and JFR in a staging run with production-like load.
3. Determine: allocation rate, live set after full GC, pause budget.
4. Pick collector (G1 default; ZGC for latency).
5. Adjust one flag at a time; re-measure p99 latency and throughput.

### 17.3 Common flags

| Flag | Purpose |
|---|---|
| `-Xms`, `-Xmx` | Heap min/max |
| `-Xmn` / `-XX:NewRatio` / `-XX:NewSize` | Young sizing (fixed sizing disables G1 adaptivity) |
| `-XX:SurvivorRatio` | Eden vs survivor |
| `-XX:MaxTenuringThreshold` | Promotion age |
| `-XX:+UseCompressedOops` | On by default under ~32 GB |
| `-XX:MaxMetaspaceSize` | Cap metaspace |
| `-Xss` | Thread stack size |
| `-XX:+UseTLAB` / `-XX:TLABSize` | TLAB behaviour |
| `-XX:+DisableExplicitGC` | Ignore `System.gc()` |
| `-XX:+AlwaysPreTouch` | Touch heap at startup |

## 18. JFR, jcmd, jstat, jstack

### 18.1 Java Flight Recorder

```bash
java -XX:StartFlightRecording=duration=2m,filename=rec.jfr,settings=profile -jar app.jar
jcmd <pid> JFR.start name=diag duration=60s filename=diag.jfr
jfr summary rec.jfr
jfr print --events jdk.GarbageCollection rec.jfr
jfr print --events jdk.ObjectAllocationSample rec.jfr | head
```

Useful events: `jdk.GarbageCollection`, `jdk.GCPhasePause`, `jdk.ObjectAllocationInNewTLAB`, `jdk.ObjectAllocationOutsideTLAB`, `jdk.JavaMonitorEnter`, `jdk.ThreadPark`, `jdk.VirtualThreadPinned`.

### 18.2 jcmd

```bash
jcmd                          # list JVMs
jcmd <pid> VM.version
jcmd <pid> VM.flags
jcmd <pid> VM.system_properties
jcmd <pid> GC.heap_info
jcmd <pid> GC.class_histogram
jcmd <pid> Thread.print
jcmd <pid> VM.native_memory summary        # needs -XX:NativeMemoryTracking=summary
jcmd <pid> VM.classloader_stats
```

### 18.3 jstat, jstack, jmap

```bash
jstat -gcutil <pid> 1000         # utilisation %, every second
jstat -gc <pid> 1000             # capacity and usage in KB
jstack <pid>                     # thread dump, lock info, "deadlock" section
jmap -histo:live <pid> | head    # class histogram
```

## 19. Best practices

1. Pin heap size (`-Xms`=`-Xmx`) in production; size from measured live set with 2–3x headroom.
2. Enable `-XX:+HeapDumpOnOutOfMemoryError` and `-XX:+ExitOnOutOfMemoryError`.
3. Always log GC with rotation.
4. Bound metaspace and direct memory in long-running services.
5. Use try-with-resources for every closeable.
6. Bound every cache (size, TTL) and every queue.
7. Remove `ThreadLocal` values in pooled threads.
8. Use JFR continuously in production with the `default` profile.
9. Choose the collector by latency SLO and heap size; benchmark.
10. Avoid finalizers and `Cleaner` misuse; prefer try-with-resources.
11. Use `jcmd` rather than the deprecated `jmap`/`jstack` tooling where possible.
12. Keep dependencies lean; class count drives metaspace and startup time.

## 20. Anti-patterns

| Anti-pattern | Consequence | Fix |
|---|---|---|
| `System.gc()` in code | Full GC pauses | Remove or `-XX:+DisableExplicitGC` |
| Huge `-Xss` for thousands of threads | Native memory exhaustion | Smaller stacks or virtual threads |
| Unbounded caches | Heap growth until OOM | LRU/TTL caches |
| Finalizers | Slow, unpredictable | `Cleaner` or try-with-resources |
| Using `String.intern()` for large volumes | Slow, unbounded table | Use maps |
| Creating classes in a loop (dynamic proxies, bytecode gen) | Metaspace leak | Cache generated classes |
| `-Xmn` fixed under G1 | Breaks adaptivity | Remove |
| Ignoring GC logs | Blind tuning | Enable logs |

## 21. Benchmarks (indicative)

> Indicative numbers from the examples in this folder, JDK 21.0.2, Windows developer machine (12 logical CPUs). They illustrate direction, not guaranteed results.

| Example | Observation |
|---|---|
| `EscapeAnalysisDemo` | `noEscape` loop about 50–60 ms vs `escapes` 180–250 ms for the same iterations |
| `OomDemo heap` under `-Xmx64m` | OOM after roughly 31 MB of retained arrays |
| `OomDemo threads` | 2,000 threads start fine on default settings |
| `HeapDumpDemo` | Dump of about 12 MB for a small allocation set |
| G1 young GC on 512 MB heap | Hundreds of young GCs in 5 s under a churn workload ([G1 doc](../G1GC/G1GC.md)) |
| ZGC probe (1 GB heap) | p99 gap about 1 ms, max about 2.5 ms ([ZGC doc](../ZGC/ZGC.md)) |

## 22. Examples

| File | Shows | Run |
|---|---|---|
| `ClassLoaderDemo.java` | Loader hierarchy, parent-first vs child-first, same class twice | `java -cp out ClassLoaderDemo` |
| `MemoryLeakDemo.java` | Five leak patterns with fixed variants | `java -Xmx256m -cp out MemoryLeakDemo` |
| `OomDemo.java` | Bounded OOM variants: `heap`, `threads`, `array` | `java -Xmx64m -cp out OomDemo heap` |
| `EscapeAnalysisDemo.java` | Scalar replacement effect | `java -cp out EscapeAnalysisDemo`, compare with `-XX:-DoEscapeAnalysis` |
| `HeapDumpDemo.java` | Programmatic heap dump via HotSpot MXBean | `java -cp out HeapDumpDemo` |

Compile all with `javac --release 17 -d out examples\*.java`.

## 23. Diagrams usage

This document uses Mermaid for: overall architecture, class loading delegation, loading phases, runtime areas, TLAB and generations, JIT tiers, escape analysis, GC barriers, OOM triage flow. Add new Mermaid fences (` ```mermaid `) for any new workflow; keep diagrams to one concept each.

## 24. FAQ

1. **Why is Metaspace native memory?** To avoid tuning a shared heap for class metadata and allow growth.
2. **Can I bound Metaspace?** Yes, with `-XX:MaxMetaspaceSize`.
3. **What is the difference between `NoClassDefFoundError` and `ClassNotFoundException`?** The first is a linkage failure after a class was found missing once; the second is a checked exception from `Class.forName` or `loadClass`.
4. **Does `static final` initialize the class?** Compile-time constants do not; other static fields do.
5. **What does `-Xss` set?** The per-thread stack size.
6. **Why does C2 need warm-up?** Profiles drive optimizations; early results are slow.
7. **What is OSR?** On-stack replacement; swap an interpreted loop for compiled code mid-loop.
8. **Why use `-XX:TieredStopAtLevel=1`?** Faster startup for short-lived processes (CLI, serverless).
9. **When does escape analysis fail?** When objects escape through non-inlined calls, fields, or threads.
10. **What is a safepoint?** A point where all threads can be paused for GC or deoptimization.
11. **What is the difference between minor and major GC?** Minor collects young; major collects old (terminology varies per collector).
12. **What is a TLAB?** A per-thread allocation buffer in Eden.
13. **What is "premature promotion"?** Medium-lived objects reaching old gen too soon, increasing old GC.
14. **What is the card table?** A byte array marking heap regions with possible old-to-young references.
15. **What is the post-write barrier?** Code after reference stores that marks cards dirty.
16. **Why does G1 need SATB?** To keep a consistent snapshot during concurrent marking.
17. **What are colored pointers?** ZGC metadata in pointer bits.
18. **What is load barrier vs write barrier?** Load barriers run on reads (ZGC, Shenandoah); write barriers run on writes (G1, card marking).
19. **Which GC is default?** G1 on server-class machines (JDK 9+).
20. **What is humongous allocation?** Large object allocation in G1 directly into old regions.
21. **What is the remembered set?** Per-region incoming references, used so regions can be collected independently.
22. **What is the code cache?** Native memory for JIT-compiled code.
23. **What does "CodeCache is full" mean?** The JIT stopped compiling; performance degrades.
24. **What is `jcmd GC.heap_dump`?** Writes an HPROF dump, with `-all=false` for live objects only.
25. **How is `jmap -dump:live` different?** It forces a full GC before dumping.
26. **What does MAT's dominator tree show?** Objects by retained size.
27. **What is "retained size" vs "shallow size"?** Retained is memory freed if the object were collected.
28. **How do you diagnose "unable to create native thread"?** Count threads, check ulimit/process limits, native memory, and thread pools.
29. **What is `ExitOnOutOfMemoryError`?** Terminates the JVM on OOM so the orchestrator can restart.
30. **What is JFR?** Java Flight Recorder, low-overhead event recording for production.
31. **How do I start JFR at launch?** `-XX:StartFlightRecording=...`.
32. **What does `jstat -gcutil` show?** Percent usage per generation and GC counts/times.
33. **What does `jstack` show?** Thread states, stacks, monitors and deadlocks.
34. **How do you detect deadlocks?** `jstack` (reports them) or `ThreadMXBean.findDeadlockedThreads()`.
35. **What is `Unsafe` used for in the JVM?** Low-level memory operations; many APIs now replaced by VarHandle.
36. **What is `VarHandle`?** Typed, safe access to fields with memory ordering modes.
37. **What is class initialization order?** Superclass first, then the class's static initializers.
38. **What is a bootstrap classpath?** The core runtime classes, loaded by the bootstrap loader.
39. **What is `Class.forName` default behaviour?** Initializes the class.
40. **What is `ServiceLoader`?** Discovers implementations via `META-INF/services` or module `provides`.
41. **What does `-verbose:class` show?** Class load and unload events.
42. **What is `-Xshare` / CDS?** Class Data Sharing: pre-parsed class metadata for faster startup.
43. **What is AppCDS?** Application-specific CDS archives.
44. **What is `-XX:+UseCompressedClassPointers`?** Compressed class pointers in object headers, on by default.
45. **What is the object header size?** 12 bytes with compressed class pointers, plus alignment.
46. **Why does an empty object take 16 bytes?** Header plus alignment to 8 bytes.
47. **What does `-XX:+PrintFlagsFinal` show?** All flag values and whether ergonomic.
48. **How are finalizers replaced?** `Cleaner` and try-with-resources; finalization deprecated for removal.
49. **What is `ReferenceQueue` used for?** Notification when weak/phantom references are cleared.
50. **How do weak references help caches?** They allow reclamation under memory pressure (`WeakHashMap`, `SoftReference` for memory-sensitive caches).
51. **What is `SoftReference` for?** Caches that can be cleared under memory pressure.
52. **What is the ideal heap headroom?** 2–3x live set for G1/ZGC, depending on allocation rate.
53. **What is GC thrashing?** Excessive GC with little reclaimed; leads to GC overhead error.
54. **How do you prevent JIT deoptimization storms?** Avoid frequent class hierarchy changes and megamorphic sites in hot code.
55. **What is megamorphic call site?** A call site seeing many receiver types; inlining fails.
56. **What is `-XX:+PrintCompilation` useful for?** Seeing what the JIT compiles and when.
57. **What is biased locking?** Removed in JDK 18+ (JEP 374 disabled, removed in JDK 21).
58. **What is the effect of `-Xint`?** Interpreter only; useful for debugging, very slow.
59. **How do I see native memory use?** `-XX:NativeMemoryTracking=summary` and `jcmd VM.native_memory`.
60. **What is `Direct buffer memory` limit?** `-XX:MaxDirectMemorySize`, defaults to the heap max.
61. **What is a "stop the world" pause?** Application threads are halted for GC or safepoint operations.
62. **Why does logging at `-Xlog:gc*` matter?** It records pause types and durations to correlate with latency.
63. **What is `ObjectAllocationSample` JFR event?** Sampled allocation sites with stack traces.
64. **How do you reduce allocation rate?** Reuse buffers, avoid boxing, pre-size collections, use primitive streams.
65. **What is boxing overhead?** Extra objects for `Integer`, etc., increasing GC pressure.
66. **Why do `String` concatenations allocate?** Each creates new strings unless optimized (`StringBuilder`).
67. **What is `-XX:+UseStringDeduplication`?** G1 feature to share identical string backing arrays.
68. **What is a "heap histogram"?** A class-level count of live instances (`jmap -histo:live`).
69. **How do you reproduce an OOM safely in tests?** Use small `-Xmx` and bounded allocation, as in `OomDemo`.
70. **What is `OutOfMemoryError: Requested array size exceeds VM limit`?** The array length exceeds the VM maximum (about `Integer.MAX_VALUE - 2`).
71. **Why is `System.identityHashCode` relevant?** It is stable per object and not a memory address.
72. **What happens to `finalize` objects?** Deprecated for removal; avoid.
73. **How do JVM options get applied in containers?** `-XX:MaxRAMPercentage` respects cgroup limits.
74. **What is `-XX:InitialRAMPercentage`?** Initial heap as a percent of container memory.
75. **What is the JVM's default `MaxHeapSize` on a 16 GB machine?** Roughly one quarter of physical RAM (4 GB), ergonomic.

## 25. References

- JVM Specification (SE 21): https://docs.oracle.com/javase/specs/jvms/se21/html/
- HotSpot Virtual Machine Garbage Collection Tuning Guide: https://docs.oracle.com/en/java/javase/21/gctuning/
- JEP 143: Improve Contended Locking; JEP 158: Unified JVM Logging; JEP 167: Event-Based JVM Tracing (JFR)
- JEP 310: Application Class-Data Sharing; JEP 374: Deprecate and Disable Biased Locking
- Oracle: Java Flight Recorder runtime guide: https://docs.oracle.com/en/java/javase/21/jfapi/
- Eclipse MAT: https://eclipse.dev/mat/
- Local: [G1GC](../G1GC/G1GC.md) · [ZGC](../ZGC/ZGC.md) · [Multithreading](../Multithreading/Multithreading-Masterclass.md) · [Virtual Threads](../VirtualThreads/VirtualThreads.md)

## 26. Summary

Understanding the class loader hierarchy, the memory areas, the JIT, and the GC lets you diagnose real problems: use heap dumps, GC logs and JFR as evidence, fix leaks at their roots, and tune the collector only after measuring.
