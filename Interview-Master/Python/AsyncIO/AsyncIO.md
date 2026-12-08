# AsyncIO: Interview Guide

Target: Python 3.12+. Runnable companion: [`examples/asyncio_examples.py`](examples/asyncio_examples.py) (no network; uses `asyncio.sleep`).

## Contents
1. Event loop internals
2. Coroutines, tasks, futures
3. `gather` vs `TaskGroup`
4. Timeouts and cancellation
5. Queues and producer-consumer
6. Semaphores and backpressure
7. HTTP concurrency (httpx / aiohttp)
8. Pitfalls
9. Diagrams
10. Tables
11. Best practices, anti-patterns, FAQ
12. Performance benchmark (indicative)
13. References
14. Interview questions (40+)

---

## 1. Event loop internals

The event loop runs callbacks and resumes coroutines when awaited I/O is ready. It is single-threaded: one coroutine runs at a time, and control changes only at `await`.

- I/O readiness is polled via `selectors` (epoll on Linux, kqueue on macOS, IOCP on Windows via Proactor).
- Timers live in a heap ordered by deadline.
- `loop.call_soon` enqueues ready callbacks; `await` yields control back to the loop.

```python
import asyncio

async def main() -> None:
    loop = asyncio.get_running_loop()
    print(type(loop).__name__)

asyncio.run(main())
```

`asyncio.run` creates a loop, runs the coroutine, cancels leftover tasks, and closes the loop.

## 2. Coroutines, tasks, futures

| Concept | What it is | Created by |
|---|---|---|
| Coroutine | A function `async def`; calling it returns an object, does not run it | `async def f(): ...` |
| Task | A coroutine scheduled on the loop; runs concurrently | `asyncio.create_task(coro)` |
| Future | A low-level placeholder for a result | `loop.create_future()` |

A `Task` is a `Future` subclass. Awaiting a coroutine runs it inline; awaiting a task waits for it to finish.

```python
import asyncio

async def square(n: int) -> int:
    await asyncio.sleep(0.01)
    return n * n

async def main() -> None:
    task = asyncio.create_task(square(3))   # starts running soon
    print(await task)                       # 9

asyncio.run(main())
```

## 3. `gather` vs `TaskGroup`

`asyncio.gather` runs awaitables concurrently and returns results in order. By default, one failure propagates but other tasks keep running (use `return_exceptions=True` to collect errors).

`asyncio.TaskGroup` (3.11+) is structured concurrency: if any task fails, the others are cancelled and errors are raised as an `ExceptionGroup`.

```python
import asyncio

async def fetch(name: str, delay: float) -> str:
    await asyncio.sleep(delay)
    return name

async def main() -> None:
    async with asyncio.TaskGroup() as tg:
        a = tg.create_task(fetch("a", 0.05))
        b = tg.create_task(fetch("b", 0.01))
    print(a.result(), b.result())

asyncio.run(main())
```

Use `gather` for simple fan-out with ordered results; prefer `TaskGroup` for new code that needs clean failure semantics.

## 4. Timeouts and cancellation

Cancellation is delivered as `asyncio.CancelledError` at the current `await`. Never swallow it; re-raise after cleanup.

```python
import asyncio

async def slow() -> str:
    await asyncio.sleep(10)
    return "done"

async def main() -> None:
    try:
        async with asyncio.timeout(0.1):
            print(await slow())
    except TimeoutError:
        print("timed out")

asyncio.run(main())
```

`asyncio.timeout` (3.11+) is preferred over `wait_for` for scoped deadlines.

Cleanup on cancellation:

```python
async def worker() -> None:
    try:
        await asyncio.sleep(3600)
    except asyncio.CancelledError:
        print("cleaning up")
        raise
```

## 5. Queues and producer-consumer

`asyncio.Queue(maxsize=N)` provides backpressure: `put` waits when full.

```python
import asyncio

async def producer(q: asyncio.Queue[int], n: int) -> None:
    for i in range(n):
        await q.put(i)
    for _ in range(2):
        await q.put(None)          # one sentinel per consumer

async def consumer(q: asyncio.Queue[int | None], results: list[int]) -> None:
    while (item := await q.get()) is not None:
        results.append(item * 2)
        q.task_done()
    q.task_done()

async def main() -> None:
    q: asyncio.Queue[int | None] = asyncio.Queue(maxsize=4)
    results: list[int] = []
    async with asyncio.TaskGroup() as tg:
        tg.create_task(producer(q, 10))
        tg.create_task(consumer(q, results))
        tg.create_task(consumer(q, results))
    print(sorted(results))

asyncio.run(main())
```

## 6. Semaphores and backpressure

`asyncio.Semaphore` bounds concurrency; combine with `TaskGroup` to limit outbound calls.

```python
import asyncio

async def limited(sem: asyncio.Semaphore, i: int) -> int:
    async with sem:
        await asyncio.sleep(0.01)
        return i

async def main() -> None:
    sem = asyncio.Semaphore(5)
    results = await asyncio.gather(*(limited(sem, i) for i in range(20)))
    print(len(results))

asyncio.run(main())
```

## 7. HTTP concurrency (httpx / aiohttp)

Pattern: one shared async client (connection pooling), bounded concurrency, per-request timeouts, retries on transient errors.

```python
import asyncio
import httpx

async def fetch_all(urls: list[str], limit: int = 10) -> list[str]:
    sem = asyncio.Semaphore(limit)
    timeout = httpx.Timeout(5.0)

    async with httpx.AsyncClient(timeout=timeout) as client:
        async def get(url: str) -> str:
            async with sem:
                response = await client.get(url)
                response.raise_for_status()
                return response.text

        async with asyncio.TaskGroup() as tg:
            tasks = [tg.create_task(get(u)) for u in urls]
    return [t.result() for t in tasks]
```

Create one client per application lifetime, not per request.

## 8. Pitfalls

- **Blocking calls** (`time.sleep`, `requests`, CPU-heavy loops) freeze the whole loop. Use `await asyncio.sleep`, async clients, or `asyncio.to_thread`.
- **Fire-and-forget tasks** may be garbage-collected; keep references (e.g., in a set) or use `TaskGroup`.
- **Swallowing `CancelledError`** breaks shutdown.
- **Unbounded concurrency** overwhelms downstream services; use semaphores and bounded queues.
- **Mixing threads and loops**: call `loop.call_soon_threadsafe` or `asyncio.run_coroutine_threadsafe` from other threads.

```python
import asyncio
import time

async def bad() -> None:
    time.sleep(1)           # blocks the loop; use asyncio.sleep

async def good() -> None:
    await asyncio.to_thread(time.sleep, 1)  # runs in a worker thread
```

## 9. Diagrams

### Event loop cycle

```mermaid
flowchart TD
    A[Run ready callbacks] --> B[Poll I/O selectors with timeout]
    B --> C[Move expired timers to ready queue]
    C --> A
```

### Sequence for asyncio concurrency

```mermaid
sequenceDiagram
    participant M as main()
    participant L as Event loop
    participant T1 as Task A
    participant T2 as Task B
    M->>L: create_task(A), create_task(B)
    L->>T1: resume
    T1->>L: await sleep (yield)
    L->>T2: resume
    T2->>L: await I/O (yield)
    L-->>T1: timer fires
    T1-->>M: result
    L-->>T2: I/O ready
    T2-->>M: result
```

### Cancellation flow

```mermaid
flowchart LR
    X[Timeout or failure] --> C[Cancel task]
    C --> E[CancelledError raised at await]
    E --> F[finally / except cleanup]
    F --> R[Re-raise]
    R --> G[TaskGroup cancels siblings]
```

## 10. Tables

### Concurrency primitives

| Primitive | Purpose |
|---|---|
| `create_task` | Run coroutine concurrently |
| `gather` | Fan-out, ordered results |
| `TaskGroup` | Structured concurrency, cancels on failure |
| `timeout` | Deadline for a block |
| `Queue(maxsize)` | Bounded producer-consumer, backpressure |
| `Semaphore` | Limit concurrency |
| `Event` / `Condition` | Signaling between tasks |
| `to_thread` | Offload blocking I/O or CPU work |

### asyncio vs threads vs processes

| Model | Best for | Limit |
|---|---|---|
| asyncio | Many concurrent I/O waits | Any blocking call stalls everything |
| threads | Blocking I/O, legacy libraries | GIL for CPU; race conditions |
| processes | CPU-bound parallelism | IPC and pickling overhead |

## 11. Best practices, anti-patterns, FAQ

### Best practices
- Use `asyncio.run` as the single entry point.
- Prefer `TaskGroup` and `asyncio.timeout` (3.11+).
- Share one HTTP client; set timeouts explicitly.
- Bound all queues and concurrency.
- Propagate cancellation; clean up in `finally`.
- Use `asyncio.to_thread` for unavoidable blocking calls.

### Anti-patterns
- `time.sleep` or sync HTTP inside coroutines.
- Creating a new client per request.
- Catching `BaseException` or swallowing `CancelledError`.
- Unawaited coroutines (`RuntimeWarning: coroutine was never awaited`).
- Unbounded `create_task` loops over huge inputs.
- Calling `asyncio.run` inside a running loop.

### FAQ
**Q: Does asyncio use multiple cores?**
No; one loop per thread. Scale CPU work with processes.

**Q: `gather` or `TaskGroup`?**
`TaskGroup` for clean failure and cancellation; `gather` for simple result lists.

**Q: Is `asyncio.Queue` thread-safe?**
No; it is for use within one event loop. Use `queue.Queue` across threads.

**Q: How do I stop a task?**
Call `task.cancel()` and await it, handling `CancelledError`.

## 12. Performance benchmark (indicative)

Indicative only; results vary with machine, network, and event loop.

**Methodology:** `asyncio.sleep(0.1)` as a stand-in for I/O latency, 100 tasks, measured wall-clock with `time.perf_counter`, best of 3 runs, CPython 3.12, uvloop not used.

| Pattern | Wall clock (indicative) |
|---|---|
| Sequential `await` x 100 | ~10 s |
| `gather` of 100 | ~0.1 s |
| `TaskGroup` of 100 | ~0.1 s |
| `gather` with `Semaphore(10)` | ~1 s |

The point: concurrency turns serial latency into overlapping waits; bounding it trades speed for stability.

## 13. References
- Python docs: `asyncio` (tasks, queues, TaskGroup, timeouts)
- PEP 3156 (asyncio), PEP 492 (async/await), PEP 654 (exception groups)
- Python docs: "Developing with asyncio" (debug mode, pitfalls)
- Caleb Hattingh, *Using Asyncio in Python*

## 14. Interview questions (45)

### Basic
1. **What is `async def`?**
   Defines a coroutine function; calling it returns a coroutine object.
2. **What does `await` do?**
   Suspends the current coroutine until the awaitable completes, letting the loop run others.
3. **What is an event loop?**
   The scheduler that runs coroutines and callbacks and polls I/O.
4. **What does `asyncio.run` do?**
   Creates a loop, runs a coroutine to completion, and cleans up.
5. **What is a Task?**
   A coroutine wrapped for concurrent scheduling on the loop.
6. **What is a Future?**
   A placeholder for a result that will be set later.
7. **Does asyncio run code in parallel threads?**
   No; it is single-threaded cooperative multitasking.
8. **What is `asyncio.sleep`?**
   A non-blocking delay that yields control to the loop.
9. **What is `asyncio.gather`?**
   Runs awaitables concurrently and returns their results in order.
10. **What is `asyncio.Queue`?**
    A FIFO queue for coroutines, with optional `maxsize`.
11. **What is a coroutine that is never awaited?**
    It never runs and triggers a `RuntimeWarning`.
12. **What is `asyncio.create_task`?**
    Schedules a coroutine to run concurrently and returns a Task.
13. **What is `async with`?**
    Uses `__aenter__`/`__aexit__` for asynchronous context management.
14. **What is `async for`?**
    Iterates an async iterable with `__anext__`.
15. **What is an async generator?**
    A function with `async def` and `yield`.
16. **What is `asyncio.Semaphore`?**
    A counter limiting concurrent access.
17. **What is `asyncio.Event`?**
    A flag tasks can wait on until it is set.
18. **What is `asyncio.to_thread`?**
    Runs a blocking function in a worker thread and awaits its result.
19. **Can you call `asyncio.run` inside a running loop?**
    No; it raises `RuntimeError`.
20. **What is `asyncio.wait_for`?**
    Waits for an awaitable with a timeout; cancels it on expiry.
21. **What is the result of `await task` if the task raised?**
    The exception is re-raised at the await site.
22. **What is `asyncio.CancelledError`?**
    The exception raised inside a task when it is cancelled.
23. **What is an `asyncio.Lock`?**
    A mutex for coroutines, used with `async with`.
24. **What does `task.cancel()` do?**
    Requests cancellation; the exception is raised at the next `await`.
25. **Why use `asyncio.run` once at the top?**
    It owns loop lifecycle and cleanup.

### Intermediate
26. **How does the event loop know when I/O is ready?**
    Through selectors (epoll, kqueue) or the Proactor on Windows.
27. **What is the difference between `gather` and `TaskGroup` on error?**
    `gather` lets siblings continue by default; `TaskGroup` cancels siblings and raises an `ExceptionGroup`.
28. **Why must `CancelledError` be re-raised?**
    So that cancellation propagates and the task actually ends.
29. **What is `asyncio.timeout` and how does it differ from `wait_for`?**
    `timeout` is a context manager applying a deadline to a block, with clear cancellation semantics.
30. **How does a bounded queue provide backpressure?**
    `put` suspends when full, slowing producers to consumer speed.
31. **Why call `task_done` on a queue?**
    It lets `queue.join()` know all items are processed.
32. **How do you limit concurrent HTTP requests?**
    A semaphore around requests, plus a shared client with connection limits.
33. **What is the danger of fire-and-forget tasks?**
    Exceptions go unobserved and tasks may be garbage-collected mid-run.
34. **How do you run CPU-bound work from asyncio?**
    `loop.run_in_executor` with a process pool.
35. **What is `loop.call_soon_threadsafe` used for?**
    Scheduling callbacks on the loop from another thread.
36. **Explain `asyncio.Condition`.**
    Lets tasks wait until notified while holding a lock.
37. **What is the difference between `Event` and `Condition`?**
    `Event` is a simple flag; `Condition` supports wait/notify while coordinating with a lock.
38. **How do you handle a slow consumer in a streaming pipeline?**
    Use bounded queues so memory stays constant and producers wait.
39. **How do you shut down cleanly on SIGINT?**
    Handle the signal, cancel outstanding tasks, and await them with `return_exceptions=True` or TaskGroup exit.
40. **What is `asyncio.shield`?**
    Protects an inner awaitable from cancellation of the outer waiter.
41. **What does debug mode do?**
    Enables extra checks, such as slow-callback warnings and unawaited coroutine tracking.
42. **How do async context managers differ from sync ones?**
    They use `__aenter__` and `__aexit__`, which are awaited.
43. **What are async iterators good for?**
    Streaming results like paginated APIs or message queues.
44. **Why avoid `time.sleep` in coroutines?**
    It blocks the entire loop, stalling every other task.
45. **How do you test async code?**
    Use `pytest-asyncio` or `unittest.IsolatedAsyncioTestCase`, and inject fake clients.

### Advanced
46. **Explain how `await` yields control internally.**
    A coroutine's frame suspends; the awaited future registers a callback that reschedules the task when done.
47. **What happens when a Task's coroutine raises before its first await?**
    The exception is stored on the task and surfaces when it is awaited or its result is retrieved.
48. **How does `TaskGroup` handle multiple failures?**
    It collects them into an `ExceptionGroup` and handles them with `except*`.
49. **Why can a cancelled task still run cleanup code that awaits?**
    Cancellation raises at the await point, so `finally` can await; but if cleanup awaits forever, shutdown hangs, so use timeouts.
50. **How would you implement graceful draining of a queue on shutdown?**
    Stop producers, put sentinels or join the queue, then cancel workers after `join`.
51. **What are the trade-offs of `uvloop`?**
    Faster event loop on Unix, but not Windows-native and some edge behavior differs.
52. **Why is asyncio not a replacement for multiprocessing?**
    It cannot use multiple cores for Python code; the GIL limits CPU parallelism.
53. **How would you bound memory in an async fan-out over millions of items?**
    Stream the input, use a bounded queue or windowed batches, and avoid creating a task per item at once.
54. **What is a race in asyncio, if it is single-threaded?**
    Interleaving at `await` points can break invariants; guard shared state with locks or make updates atomic between awaits.
55. **How does `asyncio.Lock` fairness work?**
    Waiters are served in FIFO order, which avoids starvation.
56. **What are `contextvars` in asyncio?**
    Each task gets a copy of the context, so request IDs propagate correctly.
57. **How do you detect blocking code in production?**
    Enable debug slow-callback logging, monitor loop lag, and profile with py-spy.
58. **How would you retry with backoff and jitter in async code?**
    A loop with `asyncio.sleep(base * 2**attempt + random jitter)`, catching only transient errors.
59. **What is the cost of many small tasks?**
    Scheduling overhead and memory per task; batch small units of work.
60. **How do you ensure exceptions from background tasks are not lost?**
    Attach done callbacks or track them in a TaskGroup or supervisor.

### Architect
61. **How would you design an async job processor for reliability?**
    Durable queue, idempotent handlers, bounded workers, retries with dead-letter queue, and graceful shutdown.
62. **When would you choose asyncio over threads or processes?**
    I/O-bound, high-concurrency workloads; threads for blocking libraries; processes for CPU-bound work.
63. **How do you design backpressure across services?**
    Bounded queues, admission control, rate limiting, and propagating load signals upstream.
64. **How do you structure an async service for testability?**
    Inject clients and clocks, keep pure logic synchronous, and test with fake transports.
65. **How would you migrate a sync codebase to asyncio incrementally?**
    Wrap blocking calls with `to_thread`, convert leaf I/O first, and keep a sync facade at boundaries.
