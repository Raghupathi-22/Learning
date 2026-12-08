# ZGC — The Z Garbage Collector Deep Dive

> Scope: HotSpot ZGC from JDK 15 (production) through JDK 21+ (generational mode) and later defaults.
> Companion code: [`examples/ZgcPauseDemo.java`](examples/ZgcPauseDemo.java).
> Related: [JVM Deep Dive](../JVM/JVM-Deep-Dive.md) (GC overview), [G1GC](../G1GC/G1GC.md), Shenandoah (summarized in the JVM doc).

---

## 1. Goals and design

ZGC is a scalable, low-latency, concurrent, region-based (ZPages), non-generational (originally) collector. Its design goals:

- **Pause times under 1 ms** (target; not a hard guarantee) regardless of heap size, from 8 MB to multi-TB.
- Almost all work concurrent: marking, relocation, reference processing.
- Pauses do **not** scale with live set or heap size.
- Compaction is always done (no fragmentation build-up), done concurrently.

Trade-offs: higher throughput cost than G1 for many workloads, more memory overhead (multi-mapped address space), and fewer tuning knobs.

## 2. Colored pointers

ZGC uses 64-bit references and stores metadata in the upper bits (the "color"):

```
 63        47 46 45 44 43 42 41 ... 0
+------------+--+--+--+--+--+-------------------+
| unused     |F |R |M1|M0|  |   object address  |
+------------+--+--+--+--+--+-------------------+
```

| Bit | Meaning |
|---|---|
| Finalizable | Object reachable only through a finalizer / weak path |
| Remapped | Pointer refers to the current generation of the object (post-relocation) |
| Marked1 / Marked0 | Mark-bit parity, alternated each cycle so the next cycle can start without clearing |

Because the address bits are separate, the same physical memory is mapped at multiple virtual addresses (**multi-mapping**), which consumes virtual address space rather than physical RAM.

Consequence: ZGC needs a 64-bit JVM with compressed oops disabled (references are not 32-bit compressed).

## 3. Load barriers

Every reference load in compiled code is instrumented with a **load barrier**. If the reference's color indicates a stale address (its object was relocated or needs marking), the barrier fixes it up (self-healing) before the application uses it.

```mermaid
flowchart LR
    L[Load reference from heap field] --> C{Color bits OK<br/>for current phase?}
    C -- yes --> U[Use reference as-is<br/>fast path]
    C -- no --> S[Slow path: mark / relocate<br/>or look up forwarding table]
    S --> H[Heal: write corrected reference back]
    H --> U
```

- Fast path: a test and branch on the loaded value (a few instructions).
- Slow path: rare; runs in application threads only when a reference is stale.
- This is why ZGC does not need stop-the-world pauses to move objects: the barrier makes moves safe for concurrent threads.

## 4. Phases and pauses

```mermaid
sequenceDiagram
    participant App as Application threads
    participant GC as GC threads
    Note over GC: Pause Mark Start (STW, tiny: root scan setup)
    GC->>App: resume
    GC->>GC: Concurrent Mark / Remap (marking via load barriers)
    Note over GC: Pause Mark End (STW, tiny: finish marking)
    GC->>GC: Concurrent Process Non-Strong References
    GC->>GC: Concurrent Relocation Set Selection
    Note over GC: Pause Relocate Start (STW, tiny: roots)
    GC->>GC: Concurrent Relocate (copying objects; barriers forward)
    GC->>GC: Concurrent Remap (fix references to new addresses)
```

Pauses are: Mark Start, Mark End, Relocate Start. Each is typically well below 1 ms because they only handle roots and small sets; the work is concurrent. Use `-Xlog:gc*` to see them.

### Relocation

- Regions with high garbage ratio are selected (relocation set).
- Live objects are copied to new pages concurrently. Forwarding tables map old to new addresses.
- Application threads that touch a moved object via a load barrier are redirected (and heal the reference).
- The "Remap" step lazily updates references; ZGC completes remapping in the next cycle's mark, so no pause is needed.

## 5. Generational ZGC (JDK 21+)

JEP 439 (JDK 21) added an opt-in generational mode: `-XX:+UseZGC -XX:+ZGenerational`. JEP 474 (JDK 23) made generational the default; JEP 490 (JDK 24) removed the non-generational mode.

Why generations help: most objects die young. Young collections reclaim short-lived garbage quickly, so the full heap does not need to be marked every cycle. This reduces CPU cost and allocation stalls for high allocation-rate workloads.

```mermaid
flowchart LR
    A[Allocation] --> Y[Young generation<br/>frequent, cheap cycles]
    Y -- survivors promoted --> O[Old generation<br/>less frequent cycles]
    O -- cycle --> R[Reclaim + relocate]
    Y -- cycle --> R
```

Trade-off: a generational mode needs remembered-set-like tracking for cross-generation references (a store barrier), adding slightly more barrier overhead, but usually yields better throughput with the same latency.

## 6. Tuning

| Flag | Default | Purpose |
|---|---|---|
| `-XX:+UseZGC` | off | Enable ZGC |
| `-XX:+ZGenerational` | off (JDK 21/22); on (JDK 23+) | Generational mode (JDK 21–23 flag) |
| `-Xmx` / `-Xms` | JVM ergonomic | Heap bounds; set `-Xms` = `-Xmx` in latency-critical services |
| `-XX:SoftMaxHeapSize=<size>` | = Xmx | Soft target; ZGC tries to stay under it, reducing memory use |
| `-XX:ConcGCThreads=<n>` | ergonomic | Concurrent GC threads; raise if GC cannot keep pace |
| `-XX:ZAllocationSpikeTolerance` | 2.0 | Headroom factor for allocation spikes (GC starts earlier) |
| `-XX:ZCollectionInterval=<s>` | 0 (off) | Force periodic cycles (useful in idle-heavy apps) |
| `-XX:ZUncommitDelay=<s>` | 300 | Delay before returning memory to the OS |
| `-XX:+UseLargePages` | off | Large pages improve TLB behaviour; OS-dependent |
| `-Xlog:gc*:file=gc.log:time,uptime,level,tags` | — | GC logging (JDK 9+ unified logging) |

Examples:

```bash
# Non-generational ZGC, JDK 17-21 default mode
java -XX:+UseZGC -Xms4g -Xmx4g -Xlog:gc*:file=zgc.log:time,uptime,level,tags -jar app.jar

# Generational ZGC, JDK 21
java -XX:+UseZGC -XX:+ZGenerational -Xms4g -Xmx8g -XX:SoftMaxHeapSize=6g -jar app.jar

# Demo (bounded allocation, reports pauses and hiccups)
java -XX:+UseZGC -Xmx1g -cp out ZgcPauseDemo
```

Key guidance: `SoftMaxHeapSize` lets ZGC use less memory while retaining the hard `-Xmx` as a safety net, and avoids paying memory cost when it is not needed.

## 7. Choosing ZGC vs G1 vs Shenandoah

| Criterion | G1 | ZGC | Shenandoah |
|---|---|---|---|
| Default since | JDK 9 | Opt-in (JDK 11), production JDK 15 | Opt-in; in OpenJDK builds |
| Typical pause target | 10–200 ms (goal via `MaxGCPauseMillis`) | Sub-millisecond target, independent of heap | Sub-millisecond to few ms, heap-independent |
| Heap size sweet spot | 4 GB to ~100 GB | 8 MB to multi-TB | Similar to ZGC |
| Throughput | Good, mature | Generational ZGC close to G1 for many workloads | Good |
| Memory overhead | Moderate | Higher virtual address overhead, multi-mapping | Moderate |
| Tuning complexity | Medium (many flags) | Low (few flags) | Low |
| Compressed oops | Yes (heap < 32 GB) | No | Yes |
| Best for | General server apps | Latency-sensitive, large heaps, trading, real-time UX | Latency-sensitive, OpenJDK distributions |

Decision guide:

```mermaid
flowchart TD
    S[Start] --> Q1{Need pauses < 1-2 ms<br/>or tail latency SLO?}
    Q1 -- no --> G1[G1GC: default, mature, tune MaxGCPauseMillis]
    Q1 -- yes --> Q2{Heap large / unpredictable<br/>or allocation heavy?}
    Q2 -- yes --> Z[ZGC, generational on JDK 21+]
    Q2 -- no --> Q3{Distribution includes Shenandoah<br/>and team prefers it?}
    Q3 -- yes --> SH[Shenandoah]
    Q3 -- no --> Z
```

## 8. Pauses: what to measure

- GC pause time (from `-Xlog:gc*`): Mark Start, Mark End, Relocate Start.
- Application-visible hiccups: `ZgcPauseDemo` measures gaps in a spinning probe thread. This captures OS scheduling jitter too, so treat its numbers as upper bounds on GC effect.
- Allocation stalls: long "Allocation Stall" lines mean the heap is too small or GC threads are too few.
- Throughput: JMH with realistic allocation rates.

## 9. Benchmarks (indicative)

> Numbers are **indicative**, from a 12-logical-CPU Windows developer machine, JDK 21, heap 1 GB, `ZgcPauseDemo` (about 1,500 MB allocated over 5 s with a 1 KB-object churn). They are not a substitute for measuring your own workload.

| Metric (`ZgcPauseDemo`, JDK 21, ZGC) | Observed | Notes |
|---|---|---|
| Probe gap p99 | ~1.0 ms | Includes OS scheduling jitter |
| Probe gap p99.9 | ~2.0 ms | Approximate, 10 µs buckets |
| Max probe gap | ~2.5 ms | Single run |
| ZGC cycles / pauses (5 s run) | 199 cycles, 597 pauses totalling ~6 ms | From GC MXBean counters |

To compare with G1, run the same demo with `-XX:+UseG1GC` (see the demo header) on your own machine; G1 pause behaviour depends strongly on young-generation size and `MaxGCPauseMillis`.

Expect: ZGC maximum GC pause in the sub-millisecond range for most heaps on modern hardware. Larger heaps shift cost into concurrent threads (CPU), not pauses.

## 10. Best practices

1. Set `-Xms` equal to `-Xmx` for latency-sensitive services to avoid heap growth pauses (ZGC still uncommits memory after `ZUncommitDelay`).
2. Use generational ZGC (default in JDK 23+) for high allocation-rate services.
3. Set `SoftMaxHeapSize` when you want lower RSS without reducing the hard cap.
4. Provide enough CPU: ZGC uses concurrent threads; starve it and allocation stalls appear.
5. Log GC with `-Xlog:gc*` and monitor allocation stalls.
6. Avoid very small heaps (< 1 GB) where G1 might be simpler and cheaper.
7. Benchmark before choosing: ZGC can use more CPU and memory overhead.
8. Keep `ConcGCThreads` ergonomic unless logs show concurrent phases lagging.
9. Use JFR (`jdk.GarbageCollection`, `jdk.ZPageAllocation`) for deep analysis.
10. Check native memory (`NMT`), as ZGC address space reservations are large and visible in virtual memory.

## 11. Anti-patterns

| Anti-pattern | Why | Fix |
|---|---|---|
| Choosing ZGC for small heaps by default | Overhead without latency benefit | Use G1 unless SLO needs it |
| Running ZGC with too few CPUs | Concurrent work starves; allocation stalls | Give at least 2 cores; measure |
| Setting `-Xmx` tiny with huge allocation rate | Frequent cycles, stalls | Size heap for headroom |
| Trusting "sub-ms" without measurement | Pauses are a target, not a guarantee | Measure p99/p99.9 on real traffic |
| Using `-XX:+UseZGC` with JDK 11–14 experimental flags in production | Old ZGC lacked features | Use JDK 17+ or 21+ LTS |
| Ignoring allocation rate | Non-generational ZGC cycles often | Enable generational mode |

## 12. Diagnostics

```bash
# Unified GC logs
java -XX:+UseZGC -Xlog:gc*:file=gc.log:time,uptime,level,tags -jar app.jar

# Runtime heap summary and GC counts
jcmd <pid> GC.heap_info
jstat -gc <pid> 1000

# JFR recording
java -XX:StartFlightRecording=duration=60s,filename=zgc.jfr -XX:+UseZGC -jar app.jar
jfr print --events jdk.GarbageCollection zgc.jfr
```

Look for: `Pause Mark Start`, `Pause Mark End`, `Pause Relocate Start` durations; `Allocation Stall` counts; `Concurrent` phase durations growing with heap size.

## 13. Diagrams usage

Use Mermaid for the phase timeline, barrier flow, and selection guide above. When adding a new diagram, keep it to one concept and label pause phases explicitly.

## 14. FAQ

1. **Why is ZGC pause independent of heap size?** Pauses only handle roots and small sets; marking and copying are concurrent.
2. **What is the difference between colored pointers and compressed oops?** Colored pointers use upper bits for GC metadata; compressed oops shrink references to 32 bits, which ZGC does not use.
3. **Does ZGC compact?** Yes, concurrently via relocation.
4. **What is `SoftMaxHeapSize`?** A soft target that lets ZGC reclaim memory earlier, without changing `-Xmx`.
5. **Is generational ZGC the default?** Yes from JDK 23; in JDK 21–22 it is opt-in.
6. **Does generational ZGC always beat non-generational?** Usually for high allocation rates; always benchmark.
7. **What causes allocation stalls?** Allocation outpacing reclamation; increase heap or CPU.
8. **What is ZAllocationSpikeTolerance?** A factor that makes ZGC start cycles earlier to absorb spikes.
9. **Why do I see large RSS with ZGC?** Uncommit is delayed (ZUncommitDelay) and multi-mapping; tune SoftMaxHeapSize.
10. **Does ZGC need many threads?** It uses concurrent threads; too few delay cycles.
11. **Is ZGC good for small heaps?** Usually G1 is better there.
12. **Can ZGC run on 32-bit?** No.
13. **Does ZGC use card tables?** No; generational ZGC uses different remembered tracking.
14. **What is a load barrier?** A check on each reference load that heals stale pointers.
15. **What is a store barrier in ZGC?** Used in generational mode for cross-generation tracking.
16. **What are ZPages?** ZGC's region units (small, medium, large).
17. **What is a large page?** An object larger than the medium threshold; allocated in its own page.
18. **How does ZGC handle finalizers?** Via the Finalizable color bit and weak processing.
19. **What is relocation?** Copying live objects to new pages to compact the heap.
20. **What is the relocation set?** Pages with the most garbage selected for compaction.
21. **Does ZGC need `-XX:+UnlockExperimentalVMOptions`?** Not in modern JDKs for `UseZGC`.
22. **Is Windows supported?** Yes on 64-bit.
23. **What is "Remap" in ZGC?** Updating references to relocated objects, done lazily.
24. **What is the forwarding table?** Maps old addresses to new addresses during relocation.
25. **How do I get ZGC stats?** `-Xlog:gc*`, JFR, `jcmd GC.heap_info`.
26. **Does ZGC help throughput?** Not usually; it targets latency.
27. **How does ZGC compare with Shenandoah?** Similar goals; Shenandoah uses Brooks pointers and load-reference barriers, ZGC uses colored pointers.
28. **Why are stop-the-world pauses still present?** Short root-processing steps must be atomic.
29. **What is a "hiccup"?** A latency blip observed by an application thread, possibly from GC or the OS.
30. **Can I disable ZGC uncommit?** Set `ZUncommitDelay` high or `-XX:-ZUncommit` on supported JDKs.
31. **What is ZGC's memory overhead?** Virtual address reservation (multi-mapping) plus per-page metadata.
32. **Does ZGC support class unloading?** Yes, concurrently.
33. **What happens at OOM?** An `OutOfMemoryError` is thrown when the heap cannot satisfy allocation after GC.
34. **What is `ZCollectionInterval`?** Forces periodic GC cycles even without allocation pressure.
35. **What is a "Pause Relocate Start"?** A short STW step that starts relocation for the relocation set's roots.
36. **Does ZGC need `-Xmn`?** Non-generational: no; generational: heap sizing matters but it is auto.
37. **Does ZGC scale to many cores?** Yes; GC threads scale with CPU count.
38. **How do I reduce pauses further?** Ensure roots are small (fewer threads with deep stacks), reduce allocation.
39. **What is a "Concurrent Process Non-Strong References" phase?** Concurrent processing of soft/weak/phantom references.
40. **Why does ZGC not use card marking?** Non-generational ZGC does not need it; generational uses its own scheme.
41. **What is the effect of `-Xms` on ZGC?** Reserving and committing up front avoids growth pauses.
42. **Can ZGC run in containers?** Yes; ensure CPU and memory limits are set, and that `availableProcessors` is correct.
43. **What is "Mark Start" pause?** Pause that sets up marking; root scanning is concurrent in many cases.
44. **What is `ZFragmentationLimit`?** Historical flag controlling when pages are relocated for fragmentation.
45. **Does ZGC need JFR for logs?** No, unified logging is enough.
46. **How does ZGC handle huge arrays?** As large pages; relocation of large objects is avoided.
47. **Why might ZGC throughput be lower than G1?** Barrier overhead and concurrent threads.
48. **Is ZGC production ready?** Yes since JDK 15.
49. **What is the sweet spot for ZGC?** Latency-sensitive, large heaps (multi-GB).
50. **How do I verify ZGC is active?** `jcmd <pid> VM.flags` or `-Xlog:gc+init`.

## 15. JVM interview questions (ZGC)

1. **What is ZGC?** A scalable, low-latency, mostly concurrent collector using colored pointers and load barriers.
2. **What are colored pointers?** Metadata bits stored in the upper part of 64-bit references (Marked0/1, Remapped, Finalizable).
3. **What is a load barrier?** A check on every reference load that handles stale references.
4. **Why does ZGC need 64-bit references?** To store color bits in addition to the address.
5. **Why are compressed oops not used?** They cannot hold the color bits.
6. **Explain multi-mapping.** The same memory mapped at multiple virtual addresses, one per color view.
7. **What is relocation?** Concurrent copying of live objects to compact the heap.
8. **What are the STW pauses in ZGC?** Mark Start, Mark End, Relocate Start.
9. **Why are pauses independent of heap size?** Work is concurrent and pauses only handle roots.
10. **What is a forwarding table?** Maps relocated objects' old addresses to new ones.
11. **How are stale references fixed?** The load barrier heals them on access.
12. **What is generational ZGC?** A mode with young and old generations, reducing marking work.
13. **When did generational ZGC arrive?** Opt-in JDK 21 (JEP 439); default JDK 23 (JEP 474); non-generational removed in JDK 24 (JEP 490).
14. **What does `SoftMaxHeapSize` do?** Sets a soft heap target so ZGC returns memory earlier.
15. **What is `ZAllocationSpikeTolerance`?** Headroom multiplier for allocation spikes.
16. **How do you enable generational ZGC on JDK 21?** `-XX:+UseZGC -XX:+ZGenerational`.
17. **What is an allocation stall?** A thread waits because the heap cannot satisfy an allocation until GC frees memory.
18. **How does ZGC differ from G1 for large heaps?** ZGC pause does not scale with heap; G1 pauses scale with young/mixed collections.
19. **Why is ZGC more CPU-hungry?** Concurrent marking and relocation consume CPU continuously.
20. **What is the relocation set?** The regions with the most reclaimable garbage.
21. **What is "Self-healing" in ZGC?** Load barriers update references to new addresses.
22. **What is a remembered set in ZGC?** Not used in non-generational; generational tracks cross-generation pointers differently.
23. **Does ZGC use card tables?** No.
24. **What is a ZPage?** The region unit: small, medium, or large.
25. **What is the "Remapped" bit used for?** Marks references as pointing to the current address.
26. **How does ZGC support class unloading?** Concurrently, with metadata tracking.
27. **What GC log phases to look at?** Pause Mark Start/End, Pause Relocate Start, Concurrent phases.
28. **How would you tune ZGC for latency?** Fix heap size, provide CPU, use generational mode, monitor allocation stalls.
29. **How would you tune for memory footprint?** Set SoftMaxHeapSize; tune ZUncommitDelay.
30. **What is `ZCollectionInterval` used for?** Forcing cycles in idle apps to keep memory small.
31. **When would ZGC be a bad choice?** Small heaps, CPU-limited containers, throughput-only batch jobs.
32. **Does ZGC support Java agents?** Yes; behaviour is unchanged.
33. **Is ZGC compacting?** Yes, concurrently.
34. **What is a "hiccup" test?** A probe thread measuring gaps; includes OS jitter.
35. **How does ZGC compare with Shenandoah?** Similar goals; Shenandoah uses Brooks pointers (earlier) and a load-reference barrier.
36. **Why do colored pointers need address space?** Multi-mapping consumes virtual address space, not physical RAM.
37. **How does ZGC handle NUMA?** Supports NUMA-aware allocation (`-XX:+UseNUMA`).
38. **What is the impact of Transparent Huge Pages?** Can help TLB use; test with the OS setting.
39. **What is `-Xlog:gc+init`?** Logs GC initialization, useful to confirm ZGC is active.
40. **Can ZGC run with `-Xmx` below 8 MB?** Practically, no; minimum heap sizes apply.
41. **How does ZGC handle weak references?** Processed concurrently.
42. **What is an OOM with ZGC?** Same as other collectors: heap exhausted after GC.
43. **What is the role of GC threads (`ConcGCThreads`)?** Run concurrent marking and relocation.
44. **Why would `Allocation Stall` appear with plenty of heap?** Too few concurrent threads or sudden allocation spikes.
45. **What JFR events relate to ZGC?** `jdk.GarbageCollection`, `jdk.ZPageAllocation`, `jdk.GCPhasePause`.
46. **Can ZGC uncommit memory?** Yes, after the delay.
47. **How does heap size affect marking?** Marking is proportional to live set, but concurrent.
48. **Does ZGC require special kernel settings?** Not usually; large pages optional.
49. **What is "stale mark" detection?** Mark bits parity lets the next cycle start without clearing.
50. **How do you choose between ZGC and G1 for a trading app?** ZGC for sub-ms tail latency; benchmark throughput.

## 16. References

- JEP 333: ZGC: A Scalable Low-Latency Garbage Collector (JDK 11, experimental): https://openjdk.org/jeps/333
- JEP 377: ZGC: A Scalable Low-Latency Garbage Collector (JDK 15, production): https://openjdk.org/jeps/377
- JEP 439: Generational ZGC (JDK 21): https://openjdk.org/jeps/439
- JEP 474: ZGC: Generational Mode by Default (JDK 23): https://openjdk.org/jeps/474
- JEP 490: ZGC: Remove the Non-Generational Mode (JDK 24): https://openjdk.org/jeps/490
- OpenJDK ZGC wiki: https://wiki.openjdk.org/display/zgc
- Local: [G1GC deep dive](../G1GC/G1GC.md), [JVM deep dive](../JVM/JVM-Deep-Dive.md).

## 17. Benchmark method (how to measure)

1. Fix heap size (`-Xms`=`-Xmx`).
2. Use a realistic load generator (not a tight loop).
3. Record GC logs and application latency percentiles (p50, p99, p99.9).
4. Compare G1 vs generational ZGC with identical CPU limits.
5. Repeat runs; report medians.

## 18. Summary

ZGC trades some throughput and memory for sub-millisecond, heap-size-independent pauses using colored pointers, load barriers, and concurrent relocation. Use generational mode on JDK 21+ for high allocation rates, and tune with `SoftMaxHeapSize` and measured CPU headroom.
