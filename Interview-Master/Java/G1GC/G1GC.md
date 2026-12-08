# G1 Garbage Collector — Deep Dive

> Default collector since JDK 9 (server-class machines). Companion code: [`examples/G1GCLoadDemo.java`](examples/G1GCLoadDemo.java).
> Related: [JVM Deep Dive](../JVM/JVM-Deep-Dive.md), [ZGC](../ZGC/ZGC.md).

---

## 1. Goals

G1 (Garbage-First) is a **generational, region-based, mostly concurrent, compacting** collector. It aims to meet a **pause-time goal** (`-XX:MaxGCPauseMillis`, default 200 ms) while keeping throughput high. It prioritizes regions with the most garbage ("garbage first") so each pause reclaims the most memory per unit of pause time.

## 2. Heap layout: regions

The heap is split into equal-sized **regions** (1 MB to 32 MB, power of two). Each region is assigned a role dynamically: Eden, Survivor, Old, Humongous, or Free.

```mermaid
flowchart LR
    subgraph Heap [G1 heap: equal-sized regions]
        direction LR
        E1[E]:::eden --- E2[E]:::eden --- S1[S]:::surv --- O1[O]:::old --- O2[O]:::old --- H1[H]:::hum --- H2[H]:::hum --- F1[ ]:::free --- E3[E]:::eden
    end
    classDef eden fill:#cfe8ff,stroke:#333
    classDef surv fill:#d6f5d6,stroke:#333
    classDef old fill:#ffe0b3,stroke:#333
    classDef hum fill:#f5c6c6,stroke:#333
    classDef free fill:#eeeeee,stroke:#333
```

Legend: **E** = Eden, **S** = Survivor, **O** = Old, **H** = Humongous (start + continuation), blank = Free.

### Region size

- Default `-XX:G1HeapRegionSize` is ergonomic: the heap is divided into roughly 2048 regions, rounded to a power of two between 1 MB and 32 MB. Example: 512 MB heap → 1 MB regions; 16 GB → 8 MB.
- Set explicitly only if you have a measured reason (e.g., very large objects).

### Humongous objects

An object whose size is **≥ 50% of a region** is *humongous*. It is allocated directly into one or more contiguous regions starting at a region boundary, and is treated as old from the start.

Consequences:
- Allocation is slower (needs contiguous free regions; can trigger a GC if fragmented).
- Humongous objects are only reclaimed during marking/cleanup, not in young GCs, so they can cause premature heap growth and "to-space exhausted" / full GCs.
- Mitigation: increase region size, split large arrays into chunks, reuse buffers.

## 3. Remembered sets and card tables

For a region to be collected independently, G1 must know which references from other regions point into it. Each region has a **remembered set (RSet)**: a set of cards (512-byte slices of heap) in other regions that contain references into this region.

- **Card table**: one byte per card, dirtied by the **post-write barrier** when a reference field is stored.
- **Dirty card queues**: refinement threads process dirty cards and update the RSets.
- RSets allow a young collection to scan only the roots and the RSets of Eden/Survivor regions, not the whole old generation.

Cost: write barrier and refinement CPU; memory for RSets (typically 1–20% of heap, depending on cross-region references). Watch `Remembered set` lines in logs.

```mermaid
flowchart LR
    Store[obj.field = ref] --> WB[Post-write barrier:<br/>mark card dirty]
    WB --> DQ[Dirty card queue]
    DQ --> RF[Refinement threads]
    RF --> RS[Update remembered set<br/>of target region]
```

## 4. Write barriers (summary)

- **Pre-write (SATB)** barrier: records the old value when concurrent marking is active, to preserve the snapshot-at-the-beginning invariant.
- **Post-write** barrier: records cross-region references in the card table for RSets.

## 5. Concurrent marking (SATB)

G1 uses **Snapshot-At-The-Beginning (SATB)** marking. The marking cycle is triggered when old-generation occupancy passes the IHOP threshold.

```mermaid
sequenceDiagram
    participant App as Mutator
    participant GC as GC threads
    Note over GC: Initial Mark (piggy-backed on a young GC, STW)
    GC->>App: resume
    GC->>GC: Root Region Scan (concurrent, survivor regions)
    GC->>GC: Concurrent Mark (trace live graph)
    Note over App,GC: SATB pre-write barrier records overwritten refs
    GC->>GC: Remark (STW, drain SATB buffers)
    GC->>GC: Cleanup (STW small; reclaim empty regions, sort by garbage)
    Note over GC: Mixed GCs follow (reclaim old regions incrementally)
```

- **Initial Mark** is combined with a young pause, so it adds little.
- **Remark** is STW and processes SATB buffers; it is usually short.
- **Cleanup** identifies fully empty regions and ranks regions by reclaimable garbage.

## 6. Mixed collections

After marking, G1 runs **mixed collections**: each pause collects all young regions plus a selected subset of old regions with the most garbage, up to a limit per pause. The number of mixed GCs is spread across `G1MixedGCCountTarget` (default 8) to meet pause goals.

```mermaid
flowchart TD
    M[Marking done] --> MX1[Mixed GC 1: young + ~1/8 of candidate old regions]
    MX1 --> MX2[Mixed GC 2 ...]
    MX2 --> MXN[... until candidates below threshold]
    MXN --> Y[Back to young-only GCs]
```

If reclamation is insufficient and the heap fills up, G1 falls back to a **full GC** (single-threaded in JDK 9–9 and then parallel in JDK 10+). Full GCs are the main source of long pauses; avoid them.

## 7. Pause-time goal and adaptive sizing

`-XX:MaxGCPauseMillis=<ms>` (default **200**) is a **goal**, not a guarantee. G1 adapts:

- **Young generation size**: between `G1NewSizePercent` (default 5%) and `G1MaxNewSizePercent` (default 60%) of the heap. It grows or shrinks to meet the goal.
- **Number of old regions per mixed GC**: chosen to keep pause time within the goal.
- **Refinement and marking threads**: scaled automatically.

A smaller goal (e.g., 50 ms) means smaller young generation and more frequent GCs, which may reduce throughput. A larger goal increases throughput at the expense of tail latency.

## 8. IHOP — Initiating Heap Occupancy Percent

`-XX:InitiatingHeapOccupancyPercent` (IHOP, default **45%**) is the old-generation occupancy that starts concurrent marking. With **adaptive IHOP** (`-XX:+G1UseAdaptiveIHOP`, default on), G1 learns the allocation rate and marking duration to start marking early enough that mixed GCs finish before the heap fills.

Symptoms of bad IHOP:
- Marking starts too late → "to-space exhausted" or full GCs.
- Marking starts too early → excessive mixed collections and wasted CPU.

Mitigation: keep adaptive IHOP on, and check `Pause Young (Concurrent Start)` and `Concurrent Mark` times in logs.

## 9. Tuning flags

| Flag | Default | Purpose | Guidance |
|---|---|---|---|
| `-XX:+UseG1GC` | on (JDK 9+ on server class) | Select G1 | Explicit is clearer |
| `-Xms` / `-Xmx` | ergonomic (1/64 and 1/4 of RAM) | Heap size | Set equal for predictable behaviour |
| `-XX:MaxGCPauseMillis` | 200 | Pause goal | Set to your SLO budget |
| `-XX:G1HeapRegionSize` | ergonomic | Region size (1–32 MB) | Only for humongous-heavy workloads |
| `-XX:InitiatingHeapOccupancyPercent` | 45 | Start marking threshold | Usually leave adaptive |
| `-XX:+G1UseAdaptiveIHOP` | on | Learn IHOP | Keep on |
| `-XX:G1MixedGCCountTarget` | 8 | Spread mixed GCs | Increase if mixed pauses are too long |
| `-XX:G1MixedGCLiveThresholdPercent` | 85 | Old regions above this live% are skipped | Rarely changed |
| `-XX:G1ReservePercent` | 10 | Free reserve for promotion | Increase if to-space exhaustion |
| `-XX:G1NewSizePercent` / `G1MaxNewSizePercent` | 5 / 60 | Young size bounds | Adjust for allocation patterns |
| `-XX:ConcGCThreads` | ergonomic | Concurrent marking threads | Increase if marking lags |
| `-XX:ParallelGCThreads` | ergonomic | STW GC threads | Based on CPU count |
| `-XX:+UseStringDeduplication` | off | Dedup strings | Helps string-heavy heaps (costs CPU) |
| `-XX:+ParallelRefProcEnabled` | off | Parallel reference processing | Useful with many references |
| `-XX:+AlwaysPreTouch` | off | Touch heap at startup | Reduces first-use latency |
| `-Xlog:gc*:file=gc.log:time,uptime,level,tags` | — | Unified GC logging | Always enable in production |

### JDK 9+ defaults

- G1 is the default collector on server-class machines (≥ 2 CPUs and ≥ 2 GB RAM).
- `MaxGCPauseMillis=200`, adaptive IHOP, adaptive young sizing, and string deduplication remains off by default.
- Full GC in JDK 10+ is parallel (JDK-8046099 / JEP 307 for G1).
- Unified logging (`-Xlog`) replaced `-XX:+PrintGCDetails` (deprecated in JDK 9; the old flags should not be used on modern JDKs).

## 10. Example run commands

```bash
# Typical latency-oriented service, 4 GB heap, 50 ms goal
java -XX:+UseG1GC -Xms4g -Xmx4g -XX:MaxGCPauseMillis=50 \
     -Xlog:gc*:file=gc.log:time,uptime,level,tags -jar app.jar

# Demo with bounded allocation (see G1GCLoadDemo header)
java -XX:+UseG1GC -Xmx512m -Xlog:gc*:file=g1.log:time,uptime,level,tags -cp out G1GCLoadDemo
```

## 11. Reading G1 logs

Typical lines (JDK 17+ format, simplified):

```
[2.345s][info][gc] GC(12) Pause Young (Normal) (G1 Evacuation Pause) 512M->128M(1024M) 8.123ms
[5.001s][info][gc] GC(20) Pause Young (Concurrent Start) (G1 Evacuation Pause) ...
[5.010s][info][gc] GC(21) Concurrent Mark Cycle
[5.950s][info][gc] GC(22) Pause Remark 220M->200M(1024M) 2.120ms
[6.020s][info][gc] GC(23) Pause Cleanup 200M->200M(1024M) 0.120ms
[6.100s][info][gc] GC(24) Pause Young (Mixed) (G1 Evacuation Pause) 400M->180M(1024M) 15.0ms
[7.400s][info][gc] GC(90) Pause Full (G1 Compaction Pause) 1000M->600M(1024M) 850.0ms   <-- problem
```

What to check:

| Log marker | Meaning | Action if problematic |
|---|---|---|
| `Pause Young (Normal)` | Regular young evacuation | Check duration vs goal |
| `Pause Young (Concurrent Start)` | Initial mark piggy-backed | Usually fine |
| `Pause Young (Mixed)` | Young + old regions | Tune `G1MixedGCCountTarget` |
| `Pause Full` | Full GC, STW and compacting | Investigate allocation, humongous, to-space |
| `to-space exhausted` | Evacuation failed; no free regions | Increase heap, `G1ReservePercent`, lower IHOP |
| `Humongous allocation` | Large object allocation | Enlarge region or split objects |
| `Evacuation Failure` | Survivor/old can't hold survivors | Heap too small or pause goal too strict |
| `Remembered sets` size | RSet memory | Too many cross-region refs |

## 12. Pitfalls

1. **Full GCs**: usually from humongous allocations, to-space exhaustion, or a heap that is too small.
2. **Pause goal too low**: causes small young gens and more GCs; throughput drops.
3. **Humongous churn**: many 1 MB+ byte arrays (e.g., I/O buffers) at a region size of 1 MB.
4. **Huge RSets**: heavy cross-region pointers (caches, graphs) slow refinement.
5. **Small heap with high allocation**: GC cannot keep up.
6. **Forcing `System.gc()`**: triggers a full GC; disable with `-XX:+DisableExplicitGC` if RMI or libraries call it.
7. **Setting `-Xmn` fixed**: overrides adaptive young sizing; prevents G1 from meeting goals.
8. **Assuming pause goal is a guarantee**: G1 is best-effort.
9. **Ignoring `-Xlog`**: without logs, tuning is guesswork.
10. **Using `ParallelGC` flags with G1**: conflicting configuration.

## 13. Benchmarks (indicative)

> Indicative values from `G1GCLoadDemo` on a 12-logical-CPU Windows developer machine, JDK 21, `-Xmx512m`: 828 young GCs in about 5 s with the bounded allocation pattern. Pauses in these runs are typically single-digit ms for young collections at this small heap. Your results will depend on heap size, object graph and hardware. Use JMH and production-like load for decisions.

| Scenario | Typical young pause | Notes |
|---|---|---|
| Small heap (512 MB), high allocation | 1–10 ms | Frequent young GCs |
| 4 GB heap, 50 ms goal | 10–50 ms | Goal-driven young sizing |
| Humongous-heavy workload with 1 MB regions | Spikes, possible full GC | Fix with region size or object reuse |

## 14. Best practices

1. Set `-Xms`=`-Xmx` for predictable sizing.
2. Start with the default `MaxGCPauseMillis`, then tune to the SLO.
3. Keep adaptive IHOP and adaptive young sizing on.
4. Always log GC (`-Xlog:gc*`), with rotation for long runs (`filecount`, `filesize`).
5. Reduce humongous allocations: reuse buffers, chunk large arrays.
6. Avoid `System.gc()`; use `-XX:+DisableExplicitGC` when libraries call it.
7. Monitor allocation rates; fix allocation hotspots before tuning GC.
8. Use JFR (`jdk.GarbageCollection`, `jdk.G1GarbageCollection`, `jdk.GCPhasePause`) for analysis.
9. Enable `-XX:+AlwaysPreTouch` for latency-critical services with stable heaps.
10. Test on the same container CPU/memory limits used in production.

## 15. Anti-patterns

| Anti-pattern | Symptom | Fix |
|---|---|---|
| `-Xmn` fixed in G1 | Goals missed | Remove `-Xmn` |
| Tiny heap with big working set | Frequent mixed GCs, full GCs | Increase heap |
| Pause goal of 5 ms on a 32 GB heap | Constant young GCs, throughput collapse | Relax goal |
| Caches holding millions of small objects with cross-refs | RSet explosion | Bound cache, reduce refs |
| Large `byte[]` per request | Humongous churn | Pool buffers |
| `System.gc()` in code | Full GCs | Remove calls |

## 16. Diagrams usage

Mermaid diagrams above show the region layout, SATB cycle, mixed collection progression and barrier flow. Add more diagrams (e.g., logs-to-action decision tree) using the same fenced `mermaid` blocks.

```mermaid
flowchart TD
    A[Pause too long?] -->|yes| B{Full GC in log?}
    B -- yes --> C[Fix humongous / to-space / heap size]
    B -- no --> D[Lower young size: relax or tighten goal]
    A -->|no| E[Check throughput and IHOP]
```

## 17. FAQ

1. **Why is G1 the default?** Balanced throughput and pause predictability for most server workloads.
2. **What is a region?** A fixed-size heap chunk (1–32 MB) with a dynamic role.
3. **What is a humongous object?** An object at least half a region in size, allocated into contiguous regions.
4. **Why are humongous objects a problem?** They need contiguous space and are reclaimed late.
5. **What is a remembered set?** Per-region record of incoming cross-region references.
6. **What is a card?** A 512-byte slice of the heap tracked by the card table.
7. **What is SATB?** Snapshot-at-the-beginning: concurrent marking preserves the object graph as of marking start via pre-write barriers.
8. **Why is Remark STW?** It must drain SATB buffers and finalize marking.
9. **What is a mixed GC?** Young plus selected old regions collected together.
10. **What is `MaxGCPauseMillis` default?** 200 ms.
11. **Is MaxGCPauseMillis a guarantee?** No, a goal.
12. **What is IHOP?** Old occupancy threshold that starts concurrent marking (default 45%).
13. **What does adaptive IHOP do?** Learns allocation and marking time to start marking at the right point.
14. **What is "to-space exhausted"?** Evacuation had no free region to copy into; leads to fallback.
15. **What triggers a full GC in G1?** Failed evacuation, humongous allocation failure, or explicit `System.gc()`.
16. **What is `G1ReservePercent`?** Reserved space for promotion failures.
17. **How do I reduce humongous allocations?** Larger region size, pooling, chunking.
18. **What does `G1MixedGCCountTarget` control?** How many mixed collections are used to clean old regions.
19. **What is string deduplication?** Shares identical `char`/`byte` arrays of strings; off by default.
20. **Why does `DisableExplicitGC` matter?** Prevents `System.gc()` from triggering full collections.
21. **How does G1 handle the young generation size?** Adaptively, within percent bounds.
22. **What are the STW phases in G1?** Young evacuation, initial mark (piggyback), remark, cleanup, mixed, full GC.
23. **What is concurrent refinement?** Threads that process dirty cards into RSets.
24. **What is "Evacuation Failure"?** Objects could not be copied; G1 keeps them in place and continues.
25. **How does G1 compare with ZGC for pauses?** G1 pauses scale with young and mixed collection size; ZGC pauses are heap-independent.
26. **Can G1 compact?** Yes, evacuation compacts young and selected old regions.
27. **What is a "Pause Cleanup"?** A short STW step to reclaim empty regions and rank old regions.
28. **Why might throughput drop with a low pause goal?** Smaller young gen → more GCs.
29. **What does `G1NewSizePercent` do?** Lower bound on young gen size as a percent of heap.
30. **What is `-XX:+G1UseAdaptiveIHOP`?** Adaptive IHOP (default on).
31. **Why does G1 need write barriers?** To track cross-region references and SATB.
32. **What is `ParallelRefProcEnabled`?** Parallel reference processing; can help with many weak references.
33. **Does G1 support class unloading?** Yes, during concurrent cycles.
34. **What is `AlwaysPreTouch`?** Touches all heap pages at startup, trading start time for stable latency.
35. **What is a "Concurrent Start" young pause?** A young GC that also starts a marking cycle.
36. **How do I find where humongous allocations come from?** JFR, heap histogram, allocation profiling.
37. **What is `G1HeapRegionSize` constraint?** Power of two, 1–32 MB.
38. **Why are RSets memory overhead significant?** They store per-region sets of cards.
39. **What causes "Remembered sets" growth?** Many cross-region references, e.g., big object graphs.
40. **How is marking triggered?** When old occupancy crosses IHOP, adaptively.
41. **Is G1 generational?** Yes, young and old regions; collects young always.
42. **What happens to survivors?** Copied between survivor regions, promoted to old after tenuring threshold.
43. **What is tenuring threshold?** Age at which survivors promote; adaptive by default.
44. **What is `-XX:+UseStringDeduplication` cost?** Background CPU for dedup.
45. **Why is `Pause Young (Mixed)` slower than normal?** It evacuates old regions too.
46. **How do I know if G1 is under-provisioned?** Frequent mixed/full GCs and to-space exhaustion.
47. **What is the effect of many threads?** More GC threads; can increase contention.
48. **What are "Evacuation Pause" logs?** Lines describing STW copy phases.
49. **Does G1 need `-XX:+UseCompressedOops`?** Compressed oops are used under 32 GB heaps by default.
50. **What JFR events cover G1?** `jdk.G1GarbageCollection`, `jdk.GCPhasePause`, `jdk.GarbageCollection`.
51. **Why does allocation fail with G1 even with free memory?** Fragmentation of contiguous regions (humongous).
52. **How do I size the heap?** Based on live set and allocation rate; leave headroom (2–3x live set).
53. **What is the live set?** Objects reachable after a full mark.
54. **What is `G1OldCSetRegionThresholdPercent`?** Limits old regions per collection set (rarely tuned).
55. **Why does G1 use multiple phases?** To reduce pause times by doing work concurrently.
56. **How do you measure real pauses?** GC logs, JFR, application latency histograms.
57. **Does G1 suit small heaps (< 512 MB)?** Works, but Serial or Parallel may be simpler.
58. **What about container limits?** G1 reads cgroup limits; set heap explicitly.
59. **Can I change G1 at runtime?** No; flags are fixed at startup (except manageable flags).
60. **What is a "Pause Young (Prepare Mixed)" phase?** Preparation before mixed GCs begin.
61. **How do I reduce pause for large heaps?** Reduce live set, lower allocation rate, adjust goal.
62. **What is `-XX:+ExplicitGCInvokesConcurrent`?** Makes `System.gc()` run concurrent cycle instead of full STW.
63. **Why do old-to-young references matter?** They are roots for young collections via RSets and cards.
64. **How does G1 treat weak references?** Processed during marking/evacuation.
65. **What is `-XX:G1SummarizeRSetStatsPeriod`?** Diagnostic for RSet statistics.
66. **What is the minimum G1 heap?** Limited by region count; very small heaps are inefficient.
67. **What is the difference between G1 and CMS?** G1 is compacting and region-based with pause goals; CMS was non-compacting (removed in JDK 14).
68. **Does G1 use TLAB?** Yes, per-thread allocation buffers.
69. **Why might `Pause Young` time spike after a deploy?** Cache warm-up or class loading creates surge allocation.
70. **What is the safest first tuning step?** Set heap size and enable logs; fix allocation patterns before flags.

## 18. JVM interview questions (G1)

1. **Describe G1 in one sentence.** A region-based, generational, mostly concurrent compacting collector targeting a pause-time goal.
2. **What is a region?** A fixed-size heap unit with a dynamic role.
3. **What is a humongous object?** One ≥ 50% of region size.
4. **Where are humongous objects allocated?** In contiguous regions starting at a region boundary.
5. **What is a remembered set?** A per-region set of cards containing references into the region.
6. **What is a card table?** A byte map where each byte marks a 512-byte card dirty or clean.
7. **What is the post-write barrier for?** Marking cards dirty for RSet updates.
8. **What is the pre-write barrier for?** SATB recording during concurrent marking.
9. **What is SATB?** Snapshot-at-the-beginning marking.
10. **Why is Remark STW?** To finalize marking using SATB buffers.
11. **What is Cleanup?** Reclaims empty regions and sorts old regions by garbage.
12. **What are mixed collections?** Collections of young regions plus some old regions.
13. **How many mixed GCs are typical?** Spread across `G1MixedGCCountTarget` (default 8).
14. **What is IHOP?** Initiating Heap Occupancy Percent: when concurrent marking starts.
15. **Default IHOP?** 45%, adaptive.
16. **What is the default pause goal?** 200 ms.
17. **How does G1 meet the pause goal?** Adjusts young size and selects old regions per pause.
18. **What is evacuation?** Copying live objects from collection-set regions to new regions.
19. **What is a collection set?** The regions chosen for the next evacuation pause.
20. **What causes to-space exhaustion?** No free regions to evacuate into.
21. **What is G1ReservePercent for?** Reserve space to reduce to-space exhaustion.
22. **What is a full GC in G1?** Whole-heap STW compacting collection; avoid.
23. **Why did JDK 10 change full GC?** Made it parallel (JEP 307).
24. **What is the default GC in JDK 9+?** G1 on server-class machines.
25. **How do you enable G1 explicitly?** `-XX:+UseG1GC`.
26. **What is `-XX:+DisableExplicitGC`?** Ignores `System.gc()` calls.
27. **What is `ExplicitGCInvokesConcurrent`?** Runs a concurrent cycle for `System.gc()`.
28. **How do you read a G1 log?** Identify pause type, before→after heap, duration.
29. **What is "Pause Young (Concurrent Start)"?** Young pause that also starts marking.
30. **What does "Pause Remark" show?** Final marking STW time.
31. **How do you diagnose frequent mixed GCs?** Check IHOP, live set size and region liveness.
32. **Why does a high live set hurt G1?** More marking and evacuation work.
33. **What is adaptive young sizing?** G1 resizes young gen to meet goal.
34. **What is `-Xmn` interaction with G1?** Fixing `-Xmn` disables adaptive sizing.
35. **How does G1 handle very large objects?** Humongous regions.
36. **How can you reduce humongous allocations?** Pooling and chunking.
37. **How do you size G1 region for large arrays?** Increase `G1HeapRegionSize` so the arrays are below half a region.
38. **What is card refinement?** Background processing of dirty cards into RSets.
39. **What is `G1SATBBufferEnqueueingThresholdPercent`?** Tuning for SATB buffer processing (advanced).
40. **What is string deduplication?** Shares backing arrays of equal strings during G1 GC.
41. **How is string dedup enabled?** `-XX:+UseStringDeduplication`.
42. **What affects remembered set size?** Cross-region references and object graph shape.
43. **How do you find expensive RSet updates?** Log detail `gc+remset`.
44. **What is the role of ConcGCThreads?** Concurrent marking threads.
45. **What is ParallelGCThreads?** STW threads for evacuation and parallel phases.
46. **What is "allocation stall" in G1?** Not standard; look for humongous or to-space failure.
47. **Why set Xms equal to Xmx?** Avoid heap resizing pauses and fragmentation of commit decisions.
48. **What is `AlwaysPreTouch`?** Commits and touches memory at startup.
49. **How does G1 interact with containers?** Uses container memory limits for ergonomics.
50. **What is `UseCompressedOops` threshold with G1?** Heap below ~32 GB.
51. **Why might throughput suffer with G1 small heaps?** Frequent GCs and fixed overheads.
52. **How do you measure allocation rate?** JFR `ObjectAllocationSample` or GC log intervals.
53. **What is G1's treatment of survivors?** Survivor regions; objects age and promote.
54. **What is tenuring threshold?** Age limit before promotion, adaptive.
55. **Why use JFR with G1?** Detailed phase timings and allocation sampling.
56. **What is `G1EvacuationFailure` symptom?** Pause includes evacuation failure messages.
57. **How do you choose between G1 and ZGC?** Latency SLO and heap size; benchmark.
58. **Can G1 run with `-XX:MaxGCPauseMillis=1`?** It accepts it but will degrade throughput badly.
59. **What is young gen minimum?** Governed by `G1NewSizePercent`.
60. **How do you limit G1 humongous waste?** Choose region size so common arrays fit well.
61. **Why do old regions with high live% get skipped?** Reclaiming them yields little; threshold `G1MixedGCLiveThresholdPercent`.
62. **What is `G1OldCSetRegionThresholdPercent`?** Caps old regions added to the collection set per pause.
63. **What is `Pause Cleanup` time usually?** Small.
64. **How does G1 handle class metadata?** Metaspace separate from heap; class unloading during concurrent cycles.
65. **What is the purpose of root region scanning?** Scan survivor regions concurrently before marking.
66. **How does G1 cope with allocation bursts?** Adaptive sizing and reserve; may trigger full GC if extreme.
67. **What if marking never completes?** Mixed GCs don't start; old fills; full GC.
68. **What is `-XX:+G1PeriodicGCInterval`?** Periodic GC for idle apps (JDK 12+).
69. **Why use `G1PeriodicGCInterval`?** To shrink heap in idle periods.
70. **How do you reduce old-gen promotion?** Reduce medium-lived objects; fix caches.

## 19. References

- JEP 248: Make G1 the Default Garbage Collector (JDK 9): https://openjdk.org/jeps/248
- JEP 307: Parallel Full GC for G1 (JDK 10): https://openjdk.org/jeps/307
- JEP 158: Unified JVM Logging: https://openjdk.org/jeps/158
- Oracle: Garbage-First GC Tuning Guide (JDK 21): https://docs.oracle.com/en/java/javase/21/gctuning/garbage-first-garbage-collector-tuning.html
- Oracle: JVM Unified Logging reference.
- Monica Beckwith, "Garbage-First Garbage Collector" articles and talks.
- Local: [ZGC](../ZGC/ZGC.md), [JVM Deep Dive](../JVM/JVM-Deep-Dive.md).

## 20. Summary

G1 balances throughput and pauses using regions, RSets, SATB marking and mixed collections. Measure first, keep adaptive settings on, avoid humongous churn and full GCs, and tune `MaxGCPauseMillis` to the SLO.
