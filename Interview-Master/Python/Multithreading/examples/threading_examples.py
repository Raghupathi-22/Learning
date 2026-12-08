"""Threading examples for interview preparation (standard library only).

Covers: Thread, Lock, RLock, Condition, Semaphore, Event, Barrier,
queue.Queue producer-consumer, ThreadPoolExecutor, GIL demo,
thread-safe counter, deadlock avoidance via lock ordering, and
free-threaded (3.13t+) detection.

Run:  python threading_examples.py
"""
import queue
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor, as_completed
from typing import List


def gil_status() -> str:
    """Report whether the GIL is active (sys._is_gil_enabled exists on 3.13+)."""
    checker = getattr(sys, "_is_gil_enabled", None)
    if checker is None:
        return "GIL: always enabled (Python < 3.13)"
    return "GIL enabled" if checker() else "GIL DISABLED (free-threaded build, e.g. 3.13t)"


# 1. Basic threads -----------------------------------------------------------
def basic_threads() -> List[int]:
    results = [0] * 4

    def worker(idx: int) -> None:
        results[idx] = idx * idx  # each thread writes its own slot

    threads = [threading.Thread(target=worker, args=(i,), name=f"worker-{i}") for i in range(4)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    return results


# 2. Thread-safe counter with Lock -------------------------------------------
class ThreadSafeCounter:
    def __init__(self) -> None:
        self._value = 0
        self._lock = threading.Lock()

    def increment(self, n: int = 1) -> None:
        # `self._value += n` is read-modify-write, not atomic; the lock makes it so.
        with self._lock:
            self._value += n

    @property
    def value(self) -> int:
        with self._lock:
            return self._value


def counter_demo(threads: int = 8, per_thread: int = 10_000) -> int:
    counter = ThreadSafeCounter()

    def work() -> None:
        for _ in range(per_thread):
            counter.increment()

    ts = [threading.Thread(target=work) for _ in range(threads)]
    for t in ts:
        t.start()
    for t in ts:
        t.join()
    return counter.value


# 3. RLock: re-entrant locking by the same thread -----------------------------
class Tree:
    def __init__(self) -> None:
        self._lock = threading.RLock()
        self._items: List[int] = []

    def add(self, item: int) -> None:
        with self._lock:
            self._items.append(item)

    def add_many(self, items: List[int]) -> None:
        with self._lock:          # outer acquisition
            for item in items:
                self.add(item)    # inner acquisition by same thread: OK with RLock


# 4. Condition: wait until a predicate holds ----------------------------------
class BoundedBuffer:
    def __init__(self, capacity: int) -> None:
        self._items: List[int] = []
        self._capacity = capacity
        self._cond = threading.Condition()

    def put(self, item: int) -> None:
        with self._cond:
            while len(self._items) >= self._capacity:
                self._cond.wait()          # releases lock while waiting
            self._items.append(item)
            self._cond.notify_all()

    def get(self) -> int:
        with self._cond:
            while not self._items:
                self._cond.wait()
            item = self._items.pop(0)
            self._cond.notify_all()
            return item


def condition_demo(n: int = 50) -> int:
    buf = BoundedBuffer(capacity=3)
    total = 0

    def producer() -> None:
        for i in range(n):
            buf.put(i)

    def consumer() -> None:
        nonlocal total
        for _ in range(n):
            total += buf.get()  # only consumer thread touches total

    p = threading.Thread(target=producer)
    c = threading.Thread(target=consumer)
    p.start(); c.start()
    p.join(); c.join()
    return total


# 5. Semaphore: cap concurrency ----------------------------------------------
def semaphore_demo(limit: int = 2, tasks: int = 6) -> int:
    sem = threading.Semaphore(limit)
    lock = threading.Lock()
    active = 0
    peak = 0

    def task() -> None:
        nonlocal active, peak
        with sem:
            with lock:
                active += 1
                peak = max(peak, active)
            time.sleep(0.05)
            with lock:
                active -= 1

    ts = [threading.Thread(target=task) for _ in range(tasks)]
    for t in ts:
        t.start()
    for t in ts:
        t.join()
    return peak  # never exceeds `limit`


# 6. Event: one-to-many start signal -----------------------------------------
def event_demo(workers: int = 3) -> int:
    start = threading.Event()
    ready_count = 0
    lock = threading.Lock()

    def worker() -> None:
        nonlocal ready_count
        start.wait()  # block until main sets the event
        with lock:
            ready_count += 1

    ts = [threading.Thread(target=worker) for _ in range(workers)]
    for t in ts:
        t.start()
    time.sleep(0.05)
    assert ready_count == 0, "workers must wait for the event"
    start.set()
    for t in ts:
        t.join()
    return ready_count


# 7. Barrier: phase synchronisation ------------------------------------------
def barrier_demo(parties: int = 3) -> List[str]:
    barrier = threading.Barrier(parties)
    log: List[str] = []
    lock = threading.Lock()

    def worker(i: int) -> None:
        with lock:
            log.append(f"phase1-{i}")
        barrier.wait()  # nobody proceeds until all reach here
        with lock:
            log.append(f"phase2-{i}")

    ts = [threading.Thread(target=worker, args=(i,)) for i in range(parties)]
    for t in ts:
        t.start()
    for t in ts:
        t.join()
    return log


# 8. queue.Queue producer-consumer with sentinel -----------------------------
def queue_producer_consumer(items: int = 100, consumers: int = 3) -> int:
    q: "queue.Queue[object]" = queue.Queue(maxsize=10)
    sentinel = object()
    total = 0
    total_lock = threading.Lock()

    def producer() -> None:
        for i in range(items):
            q.put(i)            # blocks when full (back-pressure)
        for _ in range(consumers):
            q.put(sentinel)     # one stop signal per consumer

    def consumer() -> None:
        nonlocal total
        while True:
            item = q.get()
            if item is sentinel:
                q.task_done()
                break
            with total_lock:
                total += item   # type: ignore[operator]
            q.task_done()

    threads = [threading.Thread(target=producer)]
    threads += [threading.Thread(target=consumer) for _ in range(consumers)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    q.join()
    return total


# 9. ThreadPoolExecutor for I/O-bound work -----------------------------------
def fake_io(task_id: int) -> int:
    time.sleep(0.1)  # stands in for a network call
    return task_id * 2


def thread_pool_demo(tasks: int = 8, workers: int = 4) -> List[int]:
    with ThreadPoolExecutor(max_workers=workers) as pool:
        # map preserves input order
        ordered = list(pool.map(fake_io, range(tasks)))
    return ordered


def thread_pool_exceptions_demo() -> str:
    def boom(x: int) -> int:
        if x == 2:
            raise ValueError("bad input 2")
        return x

    with ThreadPoolExecutor(max_workers=2) as pool:
        futures = {pool.submit(boom, i): i for i in range(4)}
        for fut in as_completed(futures):
            if futures[fut] == 2:
                try:
                    fut.result()  # re-raises the worker's exception here
                except ValueError as exc:
                    return str(exc)
    return "no error"


# 10. GIL demo: CPU-bound vs I/O-bound ---------------------------------------
def cpu_bound(n: int = 2_000_000) -> int:
    total = 0
    for i in range(n):
        total += i * i
    return total


def io_bound(delay: float = 0.2) -> None:
    time.sleep(delay)  # releases the GIL while waiting


def timed(fn, *args, repeat: int = 1) -> float:
    start = time.perf_counter()
    for _ in range(repeat):
        fn(*args)
    return time.perf_counter() - start


def run_in_threads(fn, count: int, *args) -> float:
    start = time.perf_counter()
    ts = [threading.Thread(target=fn, args=args) for _ in range(count)]
    for t in ts:
        t.start()
    for t in ts:
        t.join()
    return time.perf_counter() - start


def gil_demo(count: int = 4) -> dict:
    cpu_seq = timed(cpu_bound, repeat=count)
    cpu_par = run_in_threads(cpu_bound, count)
    io_seq = timed(io_bound, repeat=count)
    io_par = run_in_threads(io_bound, count)
    return {
        "cpu_sequential_s": round(cpu_seq, 3),
        "cpu_threads_s": round(cpu_par, 3),
        "io_sequential_s": round(io_seq, 3),
        "io_threads_s": round(io_par, 3),
    }


# 11. Deadlock avoidance via consistent lock ordering ------------------------
class Account:
    def __init__(self, balance: int) -> None:
        self.balance = balance
        self.lock = threading.Lock()


def transfer(src: Account, dst: Account, amount: int) -> bool:
    if src is dst:
        return False
    # Always acquire locks in a global order (here: id()) so two opposite
    # transfers (A->B and B->A) can never each hold one lock and wait forever.
    first, second = sorted((src, dst), key=id)
    with first.lock:
        with second.lock:
            if src.balance >= amount:
                src.balance -= amount
                dst.balance += amount
                return True
            return False


def deadlock_avoidance_demo(rounds: int = 2_000) -> int:
    a, b = Account(1_000), Account(1_000)

    def ab() -> None:
        for _ in range(rounds):
            transfer(a, b, 1)

    def ba() -> None:
        for _ in range(rounds):
            transfer(b, a, 1)

    ts = [threading.Thread(target=ab), threading.Thread(target=ba)]
    for t in ts:
        t.start()
    for t in ts:
        t.join(timeout=10)
        assert not t.is_alive(), "deadlock detected"
    return a.balance + b.balance  # invariant: total money is conserved


def main() -> None:
    print(gil_status())

    assert basic_threads() == [0, 1, 4, 9]
    print("basic threads: ok")

    assert counter_demo(threads=8, per_thread=10_000) == 80_000
    print("thread-safe counter: ok")

    tree = Tree()
    tree.add_many([1, 2, 3])
    assert tree._items == [1, 2, 3]
    print("RLock re-entrancy: ok")

    assert condition_demo(n=50) == sum(range(50))
    print("Condition bounded buffer: ok")

    assert semaphore_demo(limit=2, tasks=6) <= 2
    print("Semaphore cap: ok")

    assert event_demo(workers=3) == 3
    print("Event start signal: ok")

    log = barrier_demo(parties=3)
    phase1_done = [i for i, entry in enumerate(log) if entry.startswith("phase1")]
    first_phase2 = min(i for i, entry in enumerate(log) if entry.startswith("phase2"))
    assert max(phase1_done) < first_phase2, "barrier violated"
    print("Barrier phases: ok")

    assert queue_producer_consumer(items=100, consumers=3) == sum(range(100))
    print("queue.Queue producer-consumer: ok")

    assert thread_pool_demo(tasks=8, workers=4) == [i * 2 for i in range(8)]
    print("ThreadPoolExecutor map order: ok")

    assert thread_pool_exceptions_demo() == "bad input 2"
    print("ThreadPoolExecutor exception propagation: ok")

    timings = gil_demo(count=4)
    print("GIL timings (informational, machine-dependent):", timings)
    assert timings["io_threads_s"] < timings["io_sequential_s"], "I/O threads should overlap"

    expected_total = 2 * 1_000
    assert deadlock_avoidance_demo(rounds=2_000) == expected_total
    print("Deadlock avoidance via lock ordering: ok")

    print("All threading examples passed.")


if __name__ == "__main__":
    main()
