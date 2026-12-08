# Python Multithreading — Interview Guide

> Companion code: [`examples/threading_examples.py`](examples/threading_examples.py) (standard library only, run with `python threading_examples.py`).

## 1. Mental model

```mermaid
flowchart LR
    P[Python process] --> M[Main thread]
    P --> T1[Thread 1]
    P --> T2[Thread 2]
    P --> T3[Thread N]
    T1 & T2 & T3 --> GIL{{GIL: one thread runs<br/>Python bytecode at a time<br/>on CPython 3.12 and earlier default}}
    GIL --> CPU[(CPU core)]
```

- Threads share memory within one process; this is cheap to communicate but requires synchronization.
- On default CPython builds the **GIL** serializes execution of Python bytecode. Threads still help for **I/O-bound** work because blocking calls release the GIL.
- For **CPU-bound** pure-Python work, use processes (see the multiprocessing guide) or a free-threaded build.

## 2. Synchronization primitives

```mermaid
flowchart TD
    subgraph Mutual exclusion
        L[Lock] --> RL[RLock re-entrant]
    end
    subgraph Signalling
        E[Event: one-to-many flag]
        C[Condition: wait for predicate]
    end
    subgraph Limiting
        S[Semaphore: N permits]
        B[Barrier: N parties meet]
    end
    subgraph Data handoff
        Q[queue.Queue: thread-safe FIFO]
    end
```

| Primitive | Use when | Key methods | Gotcha |
|---|---|---|---|
| `Lock` | Protect shared mutable state | `acquire`, `release`, `with` | Non-reentrant: same thread re-acquiring deadlocks |
| `RLock` | Same thread may re-enter (recursive methods) | `acquire`, `release` | Slightly slower than `Lock` |
| `Condition` | Wait until a state predicate becomes true | `wait`, `notify`, `notify_all`, `wait_for` | Always re-check predicate in a `while` loop (spurious/competing wakeups) |
| `Semaphore` | Cap concurrency (e.g., 5 DB connections) | `acquire`, `release` | `BoundedSemaphore` catches over-release |
| `Event` | One thread signals many | `set`, `clear`, `wait` | Not a counter; use `Condition`/`Semaphore` for counts |
| `Barrier` | Phase-based parallel algorithms | `wait` | A broken barrier raises in all waiters; always handle `BrokenBarrierError` |
| `queue.Queue` | Producer/consumer hand-off | `put`, `get`, `task_done`, `join` | Use sentinel or `task_done` to shut down cleanly |

## 3. Thread lifecycle and pools

```mermaid
sequenceDiagram
    participant Main
    participant Pool as ThreadPoolExecutor
    participant W as Worker thread
    Main->>Pool: submit(fn, args)
    Pool->>W: schedule task (reuse idle worker)
    W-->>Pool: result / exception stored in Future
    Main->>Pool: future.result() (blocks, re-raises)
    Main->>Pool: __exit__ -> shutdown(wait=True)
```

- Prefer `concurrent.futures.ThreadPoolExecutor` over raw `threading.Thread` for task-style work: it reuses threads, returns `Future`s and propagates exceptions.
- Raw threads swallow exceptions (they print to stderr and die); exceptions only surface via `Future.result()` or explicit capture.

## 4. Decision flow: threads vs processes vs asyncio

```mermaid
flowchart TD
    A[Work to parallelize] --> B{CPU-bound<br/>pure Python?}
    B -- Yes --> C[multiprocessing / ProcessPoolExecutor]
    B -- No --> D{Many concurrent<br/>network connections?}
    D -- Yes, thousands --> E[asyncio]
    D -- No, blocking libs --> F[ThreadPoolExecutor]
    A --> G{C extension releases GIL<br/>e.g. numpy, hashlib}
    G -- Yes --> F
```

## 5. Best practices

1. Use `with lock:` — it guarantees release even on exceptions.
2. Keep critical sections small; never do I/O while holding a lock.
3. Acquire multiple locks in a **global order** (see deadlock avoidance in the examples).
4. Prefer `queue.Queue` and immutable messages over shared mutable state ("share by communicating").
5. Use `ThreadPoolExecutor` as a context manager; use `as_completed` or `map` to collect results.
6. Set `daemon=True` only for truly disposable background work; otherwise join threads explicitly.
7. Use `timeout` on `join()`, `Queue.get()`, and `Lock.acquire()` in production to detect hangs.
8. Name threads (`name=`) to make logs and thread dumps readable.
9. Use `threading.local()` for per-thread state (e.g., DB sessions) instead of passing globals.
10. Make workers idempotent and handle cancellation via `threading.Event` flags.

## 6. Anti-patterns

| Anti-pattern | Why it hurts | Fix |
|---|---|---|
| Unlocked `counter += 1` from many threads | Read-modify-write race | Guard with `Lock` or use per-thread counters then merge |
| Calling `lock.acquire()` without `release()` in `finally` | Lock leaks on exception | `with lock:` |
| `Thread` per request with no limit | Memory/context-switch explosion | `ThreadPoolExecutor(max_workers=...)` |
| Holding lock during network call | Serializes all threads | Copy data under lock, do I/O outside |
| Busy-wait `while not flag: pass` | Burns CPU, holds GIL | `Event.wait()` or `Condition` |
| Ignoring exceptions from `Thread` | Silent failures | Use futures or wrap target in try/except and record errors |
| CPU-heavy pure Python in threads expecting speed-up | GIL serializes bytecode | Use processes |
| Mutating a list while another thread iterates | Undefined ordering / `RuntimeError` | Iterate over a snapshot `list(items)` or lock both |

## 7. Indicative benchmark

**Methodology**
- Script: `gil_demo()` in `threading_examples.py`, using `time.perf_counter()`.
- Workload: CPU-bound = sum of squares over 2,000,000 integers, run 4 times sequentially vs 4 threads. I/O-bound = `time.sleep(0.2)` run 4 times sequentially vs 4 threads.
- Environment: Windows, CPython 3.14.4 (default GIL build), single run, no warm-up averaging. Numbers vary by machine; treat as directional only.
- Run it yourself: `python examples/threading_examples.py` prints the timings.

| Workload | Sequential (4 tasks) | 4 threads | Speed-up | Interpretation |
|---|---|---|---|---|
| CPU-bound (pure Python) | ~1.11 s | ~1.00 s | ~1.1x | GIL serializes bytecode; no real parallelism |
| I/O-bound (sleep 0.2 s) | ~0.80 s | ~0.20 s | ~4x | Blocking calls release the GIL and overlap |

Expected with `ProcessPoolExecutor` on a 4-core machine for the CPU case: roughly 3–4x faster (minus process start-up and pickling overhead).

## 8. Free-threaded Python (3.13t+)

- Python 3.13 introduced an experimental **free-threaded** build (`python3.13t`) that can run without the GIL; 3.14 continues to improve it (PEP 703).
- Detect at runtime: `sys._is_gil_enabled()` (returns `False` on a free-threaded build with GIL disabled). The examples print this status.
- Implications: C extensions must declare support; code that relied on the GIL for implicit atomicity (e.g., `dict` ops assumed thread-safe) now needs explicit locks. Do not rely on GIL-based atomicity even on the default build — it is an implementation detail.

## 9. Frequently asked questions

**Q: Is `list.append` thread-safe?**
A: It is atomic under the default GIL, but that is an implementation detail. Compound operations (check-then-append) are not safe without a lock.

**Q: Does the GIL block I/O?**
A: No. Blocking system calls release the GIL, so other threads run.

**Q: When is `daemon=True` dangerous?**
A: Daemon threads are killed abruptly at interpreter exit, so files may be left half-written.

**Q: How many threads should I use?**
A: For I/O-bound work, typically tens; measure. `ThreadPoolExecutor` default is `min(32, os.cpu_count() + 4)`.

**Q: `Lock` vs `RLock`?**
A: Use `RLock` only when the same thread legitimately re-enters; it hides design problems otherwise.

## 10. References

- Python docs: [threading](https://docs.python.org/3/library/threading.html), [concurrent.futures](https://docs.python.org/3/library/concurrent.futures.html), [queue](https://docs.python.org/3/library/queue.html)
- [PEP 703 — Making the GIL optional](https://peps.python.org/pep-0703/)
- David Beazley, *Understanding the Python GIL* (PyCon 2010)
- Brian Goetz et al., *Java Concurrency in Practice* (concepts transfer directly)

## 11. Interview questions

### Basic

1. **What is a thread?**
   A lightweight unit of execution inside a process that shares the process's memory.
2. **How do you create and start a thread in Python?**
   `t = threading.Thread(target=fn, args=(...)); t.start(); t.join()`.
3. **What does `join()` do?**
   Blocks the caller until the thread finishes.
4. **What is a race condition?**
   Outcome depends on the timing of threads accessing shared state without synchronization.
5. **What is a `Lock`?**
   A mutual-exclusion primitive; only one thread holds it at a time.
6. **Why use `with lock:`?**
   It acquires and releases automatically, even on exceptions.
7. **What is the GIL?**
   A mutex in CPython that allows only one thread to execute Python bytecode at a time.
8. **Do threads speed up CPU-bound Python code?**
   Generally no on standard CPython, because of the GIL. They do help I/O-bound code.
9. **What is a daemon thread?**
   A thread that does not prevent interpreter exit; it is abruptly terminated when the main program ends.
10. **What is `threading.current_thread().name` used for?**
    Identifying threads in logs and debugging.
11. **What is a `Semaphore`?**
    A counter-based primitive that limits how many threads can enter a section simultaneously.
12. **What is an `Event`?**
    A boolean flag threads can wait on; `set()` wakes all waiters.

### Intermediate

13. **What is the difference between `Lock` and `RLock`?**
    `RLock` can be acquired repeatedly by the owning thread; `Lock` deadlocks if re-acquired by the same thread.
14. **Explain `Condition` and why `wait()` must be in a `while` loop.**
    `wait()` releases the lock and blocks until notified. Wakeups can be spurious or the predicate may be false again by the time the thread runs, so the predicate must be re-checked.
15. **How does `queue.Queue` achieve thread safety?**
    It internally uses locks and conditions; `put` blocks when full and `get` blocks when empty.
16. **How do you shut down a producer/consumer pipeline cleanly?**
    Send one sentinel per consumer, or use `task_done()` with `queue.join()`, then join threads.
17. **What is a deadlock and how do you avoid it?**
    Threads wait on each other's locks forever. Avoid by acquiring locks in a consistent global order, using timeouts, or minimizing nested locks.
18. **What is a livelock?**
    Threads keep changing state in response to each other without making progress, e.g., repeatedly backing off in lockstep.
19. **What is starvation?**
    A thread never gets the resource because others keep acquiring it. Fair locks or queues mitigate it.
20. **Why is `ThreadPoolExecutor` preferred over creating threads manually?**
    It bounds concurrency, reuses threads, and returns futures that propagate exceptions.
21. **How do exceptions in threads surface?**
    Raw threads print a traceback and die silently for the caller; with futures, `result()` re-raises them.
22. **What does `executor.map` guarantee about ordering?**
    Results are returned in input order even if tasks finish out of order; `as_completed` yields by completion time.
23. **What is `threading.local()`?**
    Storage where each thread has its own independent attribute values.
24. **What is a `Barrier`?**
    A synchronization point where N parties wait until all have arrived, then all proceed together.
25. **How does `time.sleep` interact with the GIL?**
    It releases the GIL, so other threads can run during the sleep.

### Advanced

26. **Explain how the GIL is released and reacquired around blocking I/O.**
    CPython wraps blocking system calls in `Py_BEGIN_ALLOW_THREADS`/`Py_END_ALLOW_THREADS`, releasing the GIL before the call and reacquiring after.
27. **What is the switch interval?**
    `sys.getswitchinterval()` (default 5 ms) is how often a running thread is asked to drop the GIL so others can run.
28. **Why are simple `dict` operations thread-safe under the GIL but still not a good design basis?**
    Each bytecode-level operation is effectively atomic under the GIL, but compound operations are not, and the guarantee disappears on free-threaded builds. Explicit locking is the portable contract.
29. **How would you implement a read-write lock in Python?**
    Use a `Condition` tracking active reader and writer counts; writers wait until readers are zero, readers wait while a writer is active. Mention writer preference to avoid starvation.
30. **What is priority inversion and does it matter in Python?**
    A high-priority thread waits on a lock held by a low-priority one. Python offers no thread priorities, so it is mostly a concern for OS-level or real-time designs.
31. **How do you detect a deadlock in production?**
    Take thread dumps (`faulthandler.dump_traceback`, `py-spy dump`), use lock acquire timeouts with logging, and enforce lock ordering in code review.
32. **Compare `Event.wait(timeout)` polling with `Condition`.**
    `Event` is simpler for one-shot signals; `Condition` carries a predicate and supports notify-one, which is needed for complex state transitions.
33. **Why can `threading.Timer` or `Thread.join` misbehave with KeyboardInterrupt?**
    Signals are delivered only to the main thread, and blocking `join()` calls without timeouts can delay Ctrl+C handling; use timeouts or event-based shutdown.
34. **How does free-threaded Python change library design?**
    Libraries must not assume GIL atomicity, C extensions must be thread-safe and declare support, and reference counting uses different mechanisms, so per-object locks may be used internally.
35. **When would you use `concurrent.futures.wait` with `FIRST_EXCEPTION`?**
    To fail fast when one task errors while others continue, cancelling pending work.

### Architect

36. **Design a bounded, back-pressured ingestion pipeline with threads.**
    Use a bounded `queue.Queue` between stages, a `ThreadPoolExecutor` per stage sized to the I/O latency, sentinel-based shutdown, per-stage metrics, and dead-letter queue for failed items.
37. **How would you choose thread pool size for a service calling a rate-limited API?**
    Size by Little's Law (concurrency = throughput × latency), then cap with a `Semaphore` matching the rate limit, and add retry with jittered backoff.
38. **A service intermittently hangs under load. Walk through your diagnosis.**
    Capture thread dumps, look for threads blocked on the same lock, check for I/O under lock, verify lock ordering, add acquire timeouts and metrics on wait times, and reproduce with a stress test.
39. **Threads vs processes vs asyncio for a web crawler fetching 50k pages with parsing.**
    Use asyncio (or threads) for fetching since it is I/O-bound, and a process pool for CPU-heavy parsing; connect them with a bounded queue to control memory.
40. **How would you make a shared in-memory cache thread-safe with minimal contention?**
    Shard the cache into N segments each with its own lock (lock striping), keep critical sections tiny, and consider `functools.lru_cache`-style read-mostly designs with copy-on-write snapshots.
41. **Describe how you would migrate a threaded codebase to run on the free-threaded build.**
    Audit shared state and implicit atomicity assumptions, add explicit locks, check C-extension compatibility, run stress and ThreadSanitizer-style tests, and benchmark before/after.
42. **What observability would you add to a multithreaded service?**
    Thread-pool queue depth, task latency histograms, lock wait time, active worker count, exception counters, and periodic thread-dump sampling in debug builds.
