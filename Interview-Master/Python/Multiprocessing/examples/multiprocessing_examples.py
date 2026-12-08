"""Multiprocessing examples for interview preparation (standard library only).

Covers: Process, Pool (chunksize tuning), ProcessPoolExecutor, shared memory,
Manager, Queue/Pipe, pickling cost, and fork vs spawn start methods.

Run:  python multiprocessing_examples.py
NOTE: worker functions live at module level so they can be pickled on
Windows/macOS (spawn start method). Always guard entry with __main__.
"""
import multiprocessing as mp
import pickle
import sys
import time
from concurrent.futures import ProcessPoolExecutor
from multiprocessing import shared_memory
from typing import List, Tuple


def cpu_task(n: int) -> int:
    """Pure-Python CPU work: sum of squares. Not limited by the GIL across processes."""
    total = 0
    for i in range(n):
        total += i * i
    return total


def square(x: int) -> int:
    return x * x


# 1. Process: explicit child process with a return channel via Queue ----------
def _child_compute(n: int, out: "mp.Queue") -> None:
    out.put(cpu_task(n))


def process_demo(n: int = 10_000) -> int:
    ctx = mp.get_context()  # default start method for this platform
    out: "mp.Queue" = ctx.Queue()
    p = ctx.Process(target=_child_compute, args=(n, out), name="cpu-child")
    p.start()
    result = out.get(timeout=30)  # read before join to avoid pipe-buffer deadlock
    p.join(timeout=30)
    assert p.exitcode == 0
    return result


# 2. Pool.imap with chunksize -------------------------------------------------
def pool_chunksize_demo(items: int = 20_000, workers: int = 4) -> Tuple[int, float, float]:
    data = list(range(items))
    with mp.Pool(processes=workers) as pool:
        t0 = time.perf_counter()
        small = sum(pool.map(square, data, chunksize=1))
        t_small = time.perf_counter() - t0

        t0 = time.perf_counter()
        large = sum(pool.map(square, data, chunksize=500))
        t_large = time.perf_counter() - t0
    assert small == large == sum(x * x for x in data)
    return small, t_small, t_large  # larger chunks amortize IPC overhead


# 3. ProcessPoolExecutor (higher-level API) -----------------------------------
def process_pool_executor_demo(workers: int = 3) -> List[int]:
    with ProcessPoolExecutor(max_workers=workers) as ex:
        return list(ex.map(square, range(10), chunksize=2))


# 4. Shared memory: zero-copy buffer shared between processes -----------------
def _shm_writer(name: str, size: int) -> None:
    shm = shared_memory.SharedMemory(name=name)  # attach by name
    try:
        for i in range(size):
            shm.buf[i] = (i * 3) % 256
    finally:
        shm.close()  # detach; the creator unlinks


def shared_memory_demo(size: int = 1024) -> bool:
    shm = shared_memory.SharedMemory(create=True, size=size)
    try:
        ctx = mp.get_context()
        p = ctx.Process(target=_shm_writer, args=(shm.name, size))
        p.start()
        p.join(timeout=30)
        assert p.exitcode == 0
        return all(shm.buf[i] == (i * 3) % 256 for i in range(size))
    finally:
        shm.close()
        shm.unlink()  # free the OS-level segment exactly once


# 5. Manager: proxy objects shared across processes (slower, flexible) --------
def _manager_worker(shared_dict, key: int) -> None:
    shared_dict[key] = key * key


def manager_demo(n: int = 5) -> dict:
    with mp.Manager() as manager:
        shared = manager.dict()
        ctx = mp.get_context()
        procs = [ctx.Process(target=_manager_worker, args=(shared, i)) for i in range(n)]
        for p in procs:
            p.start()
        for p in procs:
            p.join(timeout=30)
        return dict(shared)


# 6. Pipe: two-way channel between two processes ------------------------------
def _pipe_echo(conn) -> None:
    msg = conn.recv()
    conn.send(f"echo:{msg}")
    conn.close()


def pipe_demo() -> str:
    parent_conn, child_conn = mp.Pipe()
    p = mp.get_context().Process(target=_pipe_echo, args=(child_conn,))
    p.start()
    parent_conn.send("hello")
    reply = parent_conn.recv()
    p.join(timeout=30)
    return reply


# 7. Pickling cost: why passing big objects to workers is expensive -----------
def pickling_cost_demo(n: int = 1_000_000) -> Tuple[int, float]:
    big = list(range(n))
    t0 = time.perf_counter()
    payload = pickle.dumps(big, protocol=pickle.HIGHEST_PROTOCOL)
    elapsed = time.perf_counter() - t0
    return len(payload), elapsed


# 8. Start methods ------------------------------------------------------------
def start_methods_info() -> dict:
    available = mp.get_all_start_methods()
    default = mp.get_start_method(allow_none=True) or mp.get_context().get_start_method()
    return {"available": available, "default": default, "platform": sys.platform}


def spawn_context_demo() -> int:
    """Explicitly use 'spawn', which is safe everywhere and the default on Windows/macOS."""
    ctx = mp.get_context("spawn")
    with ctx.Pool(processes=2) as pool:
        return sum(pool.map(square, range(5)))


def main() -> None:
    print("start methods:", start_methods_info())

    assert process_demo(10_000) == cpu_task(10_000)
    print("Process + Queue: ok")

    small, t_small, t_large = pool_chunksize_demo(items=20_000, workers=4)
    print(f"Pool.map chunksize=1: {t_small:.3f}s, chunksize=500: {t_large:.3f}s (informational)")

    assert process_pool_executor_demo(3) == [i * i for i in range(10)]
    print("ProcessPoolExecutor map: ok")

    assert shared_memory_demo(1024) is True
    print("shared_memory zero-copy write from child: ok")

    assert manager_demo(5) == {i: i * i for i in range(5)}
    print("Manager dict shared state: ok")

    assert pipe_demo() == "echo:hello"
    print("Pipe round trip: ok")

    size, secs = pickling_cost_demo(1_000_000)
    print(f"pickling 1M ints: {size / 1e6:.2f} MB in {secs:.3f}s (informational)")

    assert spawn_context_demo() == sum(i * i for i in range(5))
    print("spawn start method pool: ok")

    print("All multiprocessing examples passed.")


if __name__ == "__main__":
    mp.freeze_support()  # needed only for frozen Windows executables
    main()
