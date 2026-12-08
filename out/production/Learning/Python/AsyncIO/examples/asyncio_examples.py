"""asyncio examples for interview preparation (no network required).

Run: python asyncio_examples.py
Target: Python 3.12+ (uses asyncio.TaskGroup and asyncio.timeout).
"""

from __future__ import annotations

import asyncio
import random
import time
from collections.abc import Awaitable, Callable


# ---------------------------------------------------------------------------
# 1. Coroutines vs tasks: concurrency with gather vs sequential awaits
# ---------------------------------------------------------------------------
async def fake_io(name: str, delay: float) -> str:
    """Stands in for a network call. asyncio.sleep yields control to the loop."""
    await asyncio.sleep(delay)
    return f"{name} done"


async def demo_sequential_vs_gather() -> None:
    print("\n== Sequential vs gather ==")
    start = time.perf_counter()
    await fake_io("a", 0.2)
    await fake_io("b", 0.2)
    seq = time.perf_counter() - start

    start = time.perf_counter()
    results = await asyncio.gather(fake_io("a", 0.2), fake_io("b", 0.2))
    par = time.perf_counter() - start
    print("results:", results)
    print(f"sequential ~{seq:.2f}s, gather ~{par:.2f}s")


# ---------------------------------------------------------------------------
# 2. TaskGroup (structured concurrency, Python 3.11+)
# ---------------------------------------------------------------------------
async def demo_taskgroup() -> None:
    print("\n== TaskGroup ==")
    async with asyncio.TaskGroup() as tg:
        t1 = tg.create_task(fake_io("fast", 0.05))
        t2 = tg.create_task(fake_io("slow", 0.1))
    # All tasks are finished when the block exits.
    print(t1.result(), "|", t2.result())


async def demo_taskgroup_failure() -> None:
    async def boom() -> None:
        await asyncio.sleep(0.01)
        raise ValueError("upstream failed")

    async def long_running() -> None:
        try:
            await asyncio.sleep(10)
        except asyncio.CancelledError:
            print("sibling task cancelled by TaskGroup")
            raise

    try:
        async with asyncio.TaskGroup() as tg:
            tg.create_task(long_running())
            tg.create_task(boom())
    except* ValueError as eg:  # ExceptionGroup handling (PEP 654)
        print("caught group:", [str(e) for e in eg.exceptions])


# ---------------------------------------------------------------------------
# 3. Timeouts (asyncio.timeout context manager, 3.11+)
# ---------------------------------------------------------------------------
async def demo_timeout() -> None:
    print("\n== Timeout ==")
    try:
        async with asyncio.timeout(0.05):
            await asyncio.sleep(1)
    except TimeoutError:
        print("operation timed out cleanly")


# ---------------------------------------------------------------------------
# 4. Cancellation and cleanup
# ---------------------------------------------------------------------------
async def demo_cancellation() -> None:
    print("\n== Cancellation ==")

    async def worker() -> None:
        try:
            while True:
                await asyncio.sleep(0.01)
        except asyncio.CancelledError:
            print("worker cleanup executed")
            raise  # always re-raise CancelledError

    task = asyncio.create_task(worker())
    await asyncio.sleep(0.03)
    task.cancel()
    try:
        await task
    except asyncio.CancelledError:
        print("task is cancelled:", task.cancelled())


# ---------------------------------------------------------------------------
# 5. Producer-consumer with bounded asyncio.Queue (backpressure)
# ---------------------------------------------------------------------------
NUM_CONSUMERS = 3


async def producer(queue: asyncio.Queue[int | None], count: int) -> None:
    for i in range(count):
        await queue.put(i)  # blocks when the queue is full -> backpressure
    for _ in range(NUM_CONSUMERS):
        await queue.put(None)  # sentinel per consumer


async def consumer(name: str, queue: asyncio.Queue[int | None], results: list[int]) -> None:
    while True:
        item = await queue.get()
        try:
            if item is None:
                return
            await asyncio.sleep(random.uniform(0.001, 0.003))
            results.append(item * item)
        finally:
            queue.task_done()


async def demo_producer_consumer() -> None:
    print("\n== Producer-consumer ==")
    queue: asyncio.Queue[int | None] = asyncio.Queue(maxsize=5)
    results: list[int] = []
    async with asyncio.TaskGroup() as tg:
        tg.create_task(producer(queue, 20))
        for n in range(NUM_CONSUMERS):
            tg.create_task(consumer(f"c{n}", queue, results))
    print("processed:", len(results), "| sum of squares:", sum(results))


# ---------------------------------------------------------------------------
# 6. Semaphore to bound concurrency
# ---------------------------------------------------------------------------
async def demo_semaphore() -> None:
    print("\n== Semaphore ==")
    limit = asyncio.Semaphore(2)
    active = 0
    peak = 0

    async def limited(i: int) -> int:
        nonlocal active, peak
        async with limit:
            active += 1
            peak = max(peak, active)
            await asyncio.sleep(0.01)
            active -= 1
        return i

    done = await asyncio.gather(*(limited(i) for i in range(8)))
    print("completed:", len(done), "| peak concurrency:", peak)


# ---------------------------------------------------------------------------
# 7. Retry with exponential backoff and jitter
# ---------------------------------------------------------------------------
async def retry_async(
    fn: Callable[[], Awaitable[str]],
    attempts: int = 4,
    base_delay: float = 0.01,
) -> str:
    for attempt in range(attempts):
        try:
            return await fn()
        except ConnectionError:
            if attempt == attempts - 1:
                raise
            delay = base_delay * (2**attempt) + random.uniform(0, base_delay)
            await asyncio.sleep(delay)
    raise RuntimeError("unreachable")


async def demo_retry() -> None:
    print("\n== Retry with backoff ==")
    calls = 0

    async def flaky() -> str:
        nonlocal calls
        calls += 1
        if calls < 3:
            raise ConnectionError("transient")
        return "ok"

    print("result:", await retry_async(flaky), "| calls:", calls)


# ---------------------------------------------------------------------------
# 8. Blocking work offloaded to a thread (avoid blocking the event loop)
# ---------------------------------------------------------------------------
def cpu_or_blocking(n: int) -> int:
    return sum(i * i for i in range(n))


async def demo_to_thread() -> None:
    print("\n== asyncio.to_thread ==")
    results = await asyncio.gather(
        asyncio.to_thread(cpu_or_blocking, 100_000),
        asyncio.to_thread(cpu_or_blocking, 200_000),
    )
    print("blocking results:", results)


# ---------------------------------------------------------------------------
# 9. Ticker vs. event loop responsiveness
# ---------------------------------------------------------------------------
async def demo_loop_responsiveness() -> None:
    print("\n== Event loop responsiveness ==")

    async def ticker() -> int:
        ticks = 0
        for _ in range(5):
            await asyncio.sleep(0.01)
            ticks += 1
        return ticks

    ticks, _ = await asyncio.gather(ticker(), fake_io("io", 0.05))
    print("ticks while waiting on IO:", ticks)


async def main() -> None:
    await demo_sequential_vs_gather()
    await demo_taskgroup()
    await demo_taskgroup_failure()
    await demo_timeout()
    await demo_cancellation()
    await demo_producer_consumer()
    await demo_semaphore()
    await demo_retry()
    await demo_to_thread()
    await demo_loop_responsiveness()


if __name__ == "__main__":
    asyncio.run(main())
