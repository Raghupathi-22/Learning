# Python Multiprocessing — Interview Guide

> Companion code: [`examples/multiprocessing_examples.py`](examples/multiprocessing_examples.py) (standard library only, run with `python multiprocessing_examples.py`).

## 1. Mental model

```mermaid
flowchart LR
    subgraph Parent process
        P[Main]
    end
    subgraph Child processes
        C1[Worker 1<br/>own interpreter + own GIL]
        C2[Worker 2<br/>own interpreter + own GIL]
        C3[Worker N]
    end
    P -- pickled args via pipe --> C1
    P -- pickled args via pipe --> C2
    P -- pickled args via pipe --> C3
    C1 -- pickled results --> P
    C2 -- pickled results --> P
    C1 <-. shared memory .-> C2
```

- Each process has its own interpreter and GIL, so pure-Python CPU work truly runs in parallel.
- Data is **not shared by default**: arguments and results are **pickled** and sent over OS pipes. This is the dominant cost for small tasks.
- Shared state requires explicit mechanisms: `shared_memory`, `Manager`, `Value`/`Array`, or message queues.

## 2. Tool selection

| Need | Tool | Notes |
|---|---|---|
| One background job with explicit lifecycle | `multiprocessing.Process` | Manual `start`/`join`; check `exitcode` |
| Parallel map over many items | `Pool.map` / `imap_unordered` | Tune `chunksize` |
| Modern future-based API | `ProcessPoolExecutor` | Same pickling rules; exceptions via `Future.result()` |
| Share large arrays without copying | `shared_memory.SharedMemory` | Manual lifecycle: `close()` everywhere, `unlink()` once |
| Shared dict/list with simple API | `Manager` | Each access is an IPC round-trip; slow, but flexible |
| Stream messages between processes | `Queue` / `Pipe` | `Queue` is multi-producer; `Pipe` is a two-endpoint channel |

## 3. Start methods

```mermaid
flowchart TD
    S[Start method] --> F[fork<br/>Unix default before 3.14<br/>copies parent memory, fast<br/>unsafe with threads]
    S --> SP[spawn<br/>fresh interpreter, re-imports main<br/>Windows and macOS default, safe]
    S --> FS[forkserver<br/>clean server process forks children<br/>Unix option]
```

| Method | Platforms | Start cost | Inherits state | Gotchas |
|---|---|---|---|---|
| `fork` | Unix | Very low (copy-on-write) | Yes: all globals, open locks | Fork with threads can deadlock; macOS default changed away from fork |
| `spawn` | All (default Windows/macOS) | High (new interpreter + imports) | No: must re-import module | Requires `if __name__ == "__main__":` guard and picklable top-level functions |
| `forkserver` | Unix | Medium | No | Good compromise on Unix |

Python 3.14 changes the default on Linux from `fork` to `forkserver`. The example output on this Windows machine reports only `spawn` available.

## 4. Lifecycle of a pooled task

```mermaid
sequenceDiagram
    participant Parent
    participant Pool
    participant Worker
    Parent->>Pool: map(fn, items, chunksize=500)
    Pool->>Pool: split items into chunks of 500
    Pool->>Worker: pickle(fn) + pickle(chunk)
    Worker->>Worker: run fn over each item
    Worker->>Pool: pickle(results)
    Pool->>Parent: ordered results
```

- `fn` is pickled **by reference** (module + qualified name), so it must be a top-level function, not a lambda or closure.
- Each task dispatch has fixed overhead (pickling, pipe write, wake-up). Small tasks drown in overhead, hence chunking.

## 5. Chunksize tuning

Measured in `pool_chunksize_demo` (20,000 items, `square`, 4 workers):

| chunksize | Time | Observation |
|---|---|---|
| 1 | ~5.0 s | One IPC round-trip per item dominates |
| 500 | ~0.03 s | Overhead amortized across chunks |

Rule of thumb: target chunks that take roughly 10–100 ms of work, or `len(items) / (workers * 4)` as a starting point. Too large a chunk hurts load balancing at the tail.

## 6. Pickling cost

- Pickling 1,000,000 Python ints produced ~4.9 MB and took ~0.03 s in the example run; objects with many references or custom classes cost more.
- Mitigations: send **IDs or file paths** and load inside the worker; use `shared_memory` or `numpy.memmap` for large arrays; use compact types (`array`, `bytes`).
- Avoid sending open file handles, locks, sockets, and DB connections; create them inside the worker.

## 7. Best practices

1. Always guard with `if __name__ == "__main__":`, especially under `spawn`.
2. Use top-level functions for worker targets; keep arguments small and picklable.
3. Use `with Pool(...)` / `with ProcessPoolExecutor(...)` so workers are cleaned up.
4. Prefer `imap_unordered` or `as_completed` when order does not matter and you want streaming results.
5. Set `timeout` on `join()` and `get()`; drain queues before joining to avoid pipe-buffer deadlocks.
6. Initialize expensive resources once per worker with `initializer=` / `initargs=`.
7. For shared memory: create in parent, pass the name, close in every process, `unlink` exactly once in the creator.
8. Cap workers at `os.cpu_count()` for CPU-bound work; leave headroom for the OS.
9. Handle `KeyboardInterrupt` and call `pool.terminate()` on abort paths.
10. Seed random generators per worker explicitly; forked children inherit identical RNG state.

## 8. Anti-patterns

| Anti-pattern | Consequence | Fix |
|---|---|---|
| Lambda or nested function as worker | `PicklingError` | Module-level function |
| Pool with `chunksize=1` for millions of tiny tasks | Extreme overhead | Increase chunksize |
| Using `Manager` for hot-path counters | Each op is an IPC call | Use `Value` with lock or `shared_memory` or batch results |
| Sending a 1 GB DataFrame per task | Pickling dominates | Load in worker from path, or shared memory |
| Missing `__main__` guard on Windows | Recursive process spawn / crash | Add guard |
| Not closing/unlinking `SharedMemory` | Leaked OS segments | `try/finally` close + unlink |
| Joining before draining a `Queue` | Child blocks writing to pipe, deadlock | `get()` first, then `join()` |
| Using `fork` after starting threads | Child inherits locked mutexes | Use `spawn`/`forkserver` |

## 9. Indicative benchmark

**Methodology**
- Script: `pool_chunksize_demo()` and `pickling_cost_demo()` in `multiprocessing_examples.py`, timed with `time.perf_counter()`.
- Pool workload: `square(x)` over 20,000 integers with 4 workers, run once per chunksize (1 vs 500).
- Pickling workload: `pickle.dumps` of a list of 1,000,000 ints (protocol HIGHEST).
- Environment: Windows 10/11, CPython 3.14.4, start method `spawn`, single run. Process start-up is included in the pool timings. Results are indicative only.

| Measurement | Result | Interpretation |
|---|---|---|
| `Pool.map` chunksize=1 | ~5.04 s | Per-item IPC overhead dominates |
| `Pool.map` chunksize=500 | ~0.03 s | ~170x faster for the same work |
| Pickle 1M ints | ~4.9 MB, ~0.03 s | Serialization cost is real but small for ints |

To compare processes vs threads for CPU-bound work, run `cpu_task` via `ProcessPoolExecutor` against the threading benchmark in the threading guide; expect near-linear scaling up to the physical core count, minus start-up overhead.

## 10. Frequently asked questions

**Q: Why does my script re-run itself on Windows?**
A: `spawn` re-imports the main module in each child. Without the `__main__` guard, each child tries to create more processes.

**Q: How do processes communicate?**
A: Pipes, queues (which use pipes plus a feeder thread), shared memory, and manager proxies over sockets.

**Q: Are `multiprocessing.Queue` items delivered in order?**
A: Within one producer, yes. Across producers, ordering is not guaranteed.

**Q: `Pool` vs `ProcessPoolExecutor`?**
A: `ProcessPoolExecutor` has a simpler future-based API and consistent exception handling; `Pool` offers `imap`, `starmap`, and `initializer` options with a long track record.

**Q: Can I share a `numpy` array between processes?**
A: Yes, by backing it with `shared_memory` and constructing the array from `shm.buf`.

## 11. References

- Python docs: [multiprocessing](https://docs.python.org/3/library/multiprocessing.html), [multiprocessing.shared_memory](https://docs.python.org/3/library/multiprocessing.shared_memory.html), [concurrent.futures.ProcessPoolExecutor](https://docs.python.org/3/library/concurrent.futures.html#processpoolexecutor)
- [Guidelines for multiprocessing (programming guidelines section)](https://docs.python.org/3/library/multiprocessing.html#programming-guidelines)
- PEP 3154 — Pickle protocol 4 (shared-memory-friendly serialization background)

## 12. Interview questions

### Basic

1. **What is multiprocessing in Python?**
   Running work in separate OS processes, each with its own interpreter and GIL.
2. **How does multiprocessing differ from threading?**
   Processes do not share memory by default and run CPU-bound Python in parallel; threads share memory and are limited by the GIL for CPU work.
3. **How do you start a process?**
   `p = multiprocessing.Process(target=fn, args=(...)); p.start(); p.join()`.
4. **What is `Pool`?**
   A pool of worker processes that executes tasks via `map`, `imap`, `apply_async`, etc.
5. **Why is the `if __name__ == "__main__":` guard required?**
   Under spawn, children re-import the main module; the guard prevents recursive process creation.
6. **What is pickling?**
   Serializing Python objects to bytes; multiprocessing uses it to move arguments and results between processes.
7. **What does `chunksize` do in `Pool.map`?**
   Groups items into batches sent to workers, reducing IPC overhead.
8. **What is a `Queue` in multiprocessing?**
   A process-safe FIFO for passing messages between processes.
9. **What is `Pipe`?**
   A connection object returning two endpoints for bidirectional messaging between two processes.
10. **Does `multiprocessing` have a GIL problem?**
    Each process has its own GIL, so CPU-bound Python code can run in parallel across processes.
11. **What is `exitcode`?**
    The process exit status, 0 for success, non-zero for errors, negative for signals.
12. **What is `os.cpu_count()` used for here?**
    Choosing a sensible number of worker processes for CPU-bound work.

### Intermediate

13. **Compare `fork`, `spawn`, and `forkserver`.**
    Fork copies the parent (fast, unsafe with threads); spawn starts a fresh interpreter (portable, slower, needs guard); forkserver forks from a clean server process.
14. **Why must worker functions be top-level?**
    Pickle serializes functions by qualified name, so lambdas and nested functions cannot be pickled under spawn.
15. **How does `chunksize` affect performance?**
    Too small: IPC overhead dominates. Too large: poor load balancing and long tail latency.
16. **When is `imap_unordered` preferable to `map`?**
    When results can be processed as they arrive and ordering is irrelevant; it reduces latency and memory.
17. **Explain shared memory and when to use it.**
    `SharedMemory` maps a named OS memory block into multiple processes, avoiding pickling for large data; use for big arrays or buffers.
18. **Who should call `unlink()` on a `SharedMemory`?**
    The creator, once all processes are done. `close()` is called by every process.
19. **What is `Manager` and what are its trade-offs?**
    A server process hosting shared objects (dict, list) accessed via proxies; simple and flexible but each access is an IPC round-trip.
20. **Why can a `Queue` cause a deadlock on join?**
    A child that put a large item blocks until the pipe is drained; if the parent joins first, both wait forever. Drain with `get()` before `join()`.
21. **How do you handle exceptions from workers?**
    With `ProcessPoolExecutor`, call `future.result()`; with `Pool.apply_async`, call `.get()`. Both re-raise in the parent.
22. **What is an `initializer` in `Pool`?**
    A function run once per worker at start-up, used to set up expensive resources such as DB connections or models.
23. **How do you pass a large read-only lookup table to many workers efficiently?**
    Load it in the initializer from a file or shared memory rather than pickling it into every task.
24. **Are `multiprocessing.Queue` operations ordered across producers?**
    No; only per-producer order is preserved.

### Advanced

25. **Why is `fork` plus threads dangerous?**
    Only the calling thread is copied; locks held by other threads at fork time remain locked forever in the child, causing deadlocks.
26. **Explain copy-on-write behavior with fork and why reference counting hurts it.**
    Pages are shared until written; incrementing refcounts writes to object headers, causing page copies and memory growth. Using `gc.freeze()` or immortal objects helps.
27. **How would you implement a worker pool with per-task timeouts?**
    Use `apply_async` with `.get(timeout)` or run each task in a process and terminate on timeout; `concurrent.futures` futures support timeouts on `result()`, but a running task is not killed automatically.
28. **Why might `Pool.map` appear to hang after a worker crashes?**
    A segfault or `os._exit` in a worker kills it; the pool may replace it but the task result is lost. `ProcessPoolExecutor` raises `BrokenProcessPool`, which is more explicit.
29. **How do you ensure deterministic results with randomness across workers?**
    Derive per-task seeds from a root seed and task index, e.g., `random.Random(seed + i)`, rather than relying on inherited RNG state.
30. **Describe the cost model of `SharedMemory` versus `Queue` for transferring a 500 MB buffer.**
    Queue pickles and copies the bytes twice; shared memory writes once and readers map the same pages, so cost is dominated by the single write plus synchronization.
31. **What are the semaphore and lock resources that multiprocessing uses internally, and why do they matter?**
    POSIX semaphores or named Windows objects back locks and queues; leaked semaphores or unclean shutdown can exhaust OS limits, so always close pools.
32. **How does `ProcessPoolExecutor` handle worker crashes?**
    It marks the executor broken and fails pending futures with `BrokenProcessPool`; you must create a new executor to recover.

### Architect

33. **Design a batch image-processing service: 1M images, CPU-heavy resize, results to S3.**
    Use a job queue (e.g., SQS or Redis) feeding a process pool per host, with workers pulling paths, decoding in the worker, writing outputs directly to S3, idempotent retries, and metrics on throughput and failures. Avoid pickling image bytes through the parent.
34. **How do you choose between a process pool and a distributed system like Celery or Ray?**
    Process pools suit single-host CPU parallelism; move to a distributed framework when you need multi-host scale, durability, retries across machines, or isolation of failures.
35. **Explain how you would reduce memory footprint when many workers hold the same large model.**
    Load once in the parent before fork (copy-on-write) or use shared memory-backed arrays; under spawn, load per worker or memory-map weights from disk.
36. **Design a fault-tolerant parallel ETL step with exactly-once semantics for outputs.**
    Make tasks idempotent with deterministic output keys, write via atomic rename or upsert, record task completion in a durable store, and retry with at-least-once delivery plus deduplication.
37. **A service's CPU usage is high but throughput is low when using multiprocessing. What do you check?**
    Pickling overhead and chunksize, oversubscription (workers exceed cores and BLAS threads multiply), large argument transfers, contention on Manager proxies, and whether tasks are too small.
38. **How would you safely roll out a change to a process-pool worker function?**
    Version the task payload, deploy with backward-compatible serialization, drain in-flight tasks, use canary workers, and keep feature flags.
39. **When would you choose `spawn` in production on Linux even though `fork` is faster?**
    When the parent uses threads or native libraries that are not fork-safe, or when a clean memory state and reproducibility matter more than start-up latency.
40. **Compare the operational risks of shared memory versus a Manager-based design.**
    Shared memory risks: leaked segments, manual synchronization, crashes corrupting state. Manager risks: single-server bottleneck, extra process, IPC latency. Choose based on throughput and consistency requirements.
