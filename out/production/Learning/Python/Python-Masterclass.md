# Python Masterclass for Senior Engineer Interviews

> Target: **Python 3.12 / 3.13** (CPython). Examples use only the standard library unless noted. Performance numbers are **indicative** (see each benchmark section for methodology).

## Table of Contents

1. [Python Architecture](#python-architecture)
2. [Memory Model](#memory-model)
3. [GIL](#gil)
4. [Decorators](#decorators)
5. [Generators](#generators)
6. [Iterators](#iterators)
7. [Context Managers](#context-managers)
8. [AsyncIO](#asyncio)
9. [Multithreading](#multithreading)
10. [Multiprocessing](#multiprocessing)
11. [Dataclasses](#dataclasses)
12. [Type Hints](#type-hints)
13. [Protocols](#protocols)
14. [Metaclasses](#metaclasses)
15. [Descriptors](#descriptors)
16. [Garbage Collection](#garbage-collection)
17. [Performance Optimization](#performance-optimization)
18. [FastAPI](#fastapi)
19. [Django](#django)
20. [Flask](#flask)
21. [Production Examples](#production-examples)
22. [Design Patterns in Python](#design-patterns-in-python)
23. [Best Practices](#best-practices)
24. [Anti-Patterns](#anti-patterns)
25. [FAQ](#faq)
26. [References](#references)
27. [Interview Questions](#interview-questions)

---

# Python Architecture

## Overview

CPython, the reference implementation, compiles source code to **bytecode** and executes it on a **stack-based virtual machine** written in C. Understanding this pipeline explains the GIL, performance characteristics, and import behaviour.

```mermaid
flowchart LR
    A[Source .py] --> B[Tokenizer]
    B --> C[Parser / PEG]
    C --> D[AST]
    D --> E[Compiler]
    E --> F[Code object + bytecode]
    F --> G[Eval loop<br/>_PyEval_EvalFrameDefault]
    G --> H[Result / side effects]
    F -. cached .-> I[__pycache__/*.pyc]
```

## Compilation pipeline

| Stage | Output | Notes |
|---|---|---|
| Tokenizer | tokens | Handles indentation via INDENT/DEDENT tokens |
| PEG parser | AST | Python 3.9+ uses PEG parser |
| Compiler | code object | Constants, names, bytecode, line table |
| Eval loop | execution | Frame-by-frame, stack-based |
| `.pyc` cache | bytecode on disk | Keyed by source mtime/size or hash (PEP 552) |

Inspect bytecode:

```python
import dis


def add(a: int, b: int) -> int:
    return a + b


dis.dis(add)  # prints LOAD_FAST, BINARY_OP, RETURN_VALUE (names vary by version)
```

## Code objects and frames

- A **code object** (`func.__code__`) is immutable: bytecode, constants, names, `co_varnames`, flags.
- A **frame** is created per call and holds locals, the value stack, and a pointer to the code object.
- Since 3.11, frames are lazily materialised and the interpreter uses specialised ("adaptive") bytecode for speed.

```python
def sample(x: int) -> int:
    y = x * 2
    return y


code = sample.__code__
print(code.co_varnames)  # ('x', 'y')
print(code.co_consts)    # includes None and the literal 2
```

## Module import system

Import is a multi-step protocol driven by `importlib`:

1. Check `sys.modules` (cache). Return if present.
2. Walk `sys.meta_path` finders (builtin, frozen, path-based).
3. Path finder searches `sys.path` entries for a loader.
4. Loader creates the module object, executes its code once, stores it in `sys.modules`.

```python
import importlib.util
import sys


def load_module_from_path(name: str, path: str):
    spec = importlib.util.spec_from_file_location(name, path)
    if spec is None or spec.loader is None:
        raise ImportError(f"cannot load {name} from {path}")
    module = importlib.util.module_from_spec(spec)
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module
```

Key interview facts:
- Modules execute **once**; circular imports work only if names are accessed after load (or via `import x` rather than `from x import y`).
- `if TYPE_CHECKING:` avoids runtime circular imports for type hints.

---

# Memory Model

## Object model

Every object starts with a header. In CPython the C struct `PyObject` contains:

- `ob_refcnt`: reference count
- `ob_type`: pointer to the type object

Variable-sized objects (`PyVarObject`) add `ob_size`. Python-level instances also carry a `__dict__` (unless `__slots__` is used).

```python
import sys

x = 10**6
print(sys.getrefcount(x))  # includes the temporary argument reference
print(sys.getsizeof(x))    # bytes for the object itself
```

## Reference counting

- Each reference increments `ob_refcnt`; decrements happen on scope exit or reassignment.
- When the count reaches **zero**, the object is deallocated immediately (deterministic, enables RAII-like patterns with `with`).
- Reference counting **cannot** reclaim reference cycles, which is why CPython also runs a cyclic GC ([see below](#garbage-collection)).

```python
import weakref


class Resource:
    def __del__(self) -> None:
        print("released")


r = Resource()
del r  # refcount hits zero -> __del__ runs immediately
```

## Small integer caching and interning

- CPython caches integers in **[-5, 256]**. Identity (`is`) holds for them but is an implementation detail; never rely on it.
- Some strings are **interned** (identifiers, literals that look like identifiers). `sys.intern(s)` forces interning for large volumes of repeated keys.

```python
import sys

a = int("256")
b = int("256")
c = int("257")
d = int("257")
print(a is b)  # True: cached small int
print(c is d)  # False: new object each time (CPython)

k1 = sys.intern("".join(["user", "_id"]))
k2 = sys.intern("user_id")
print(k1 is k2)  # True
```

## Memory allocation

- Small objects (<= 512 bytes) use **pymalloc**, CPython's arena/pool allocator, which reduces `malloc` overhead.
- Lists over-allocate capacity so `append` is amortised O(1).
- Freed memory is often returned to pymalloc pools, not the OS, so RSS may not drop after deleting data.

```mermaid
flowchart TD
    A[Object created] --> B{Size <= 512 B?}
    B -- yes --> C[pymalloc pool]
    B -- no --> D[system malloc]
    C --> E[Refcount tracked]
    D --> E
    E -->|refcount 0| F[dealloc]
    E -->|cycle only| G[Cyclic GC]
```

---

# GIL

## What it is

The **Global Interpreter Lock** is a mutex in CPython that allows only one thread to execute Python bytecode at a time within a single interpreter process.

## Why it exists

- Reference counting is not thread-safe without synchronisation. A global lock is simpler and faster for single-threaded code than per-object locks.
- It made C extension integration simpler.

## Impact

| Workload | Threads help? | Use instead |
|---|---|---|
| CPU-bound pure Python | No | `multiprocessing`, `ProcessPoolExecutor`, or native extensions |
| I/O-bound (network, disk) | Yes | `threading` or `asyncio` |
| CPU-bound in C (NumPy, hashlib, zlib release GIL) | Yes | Threads are fine |
| Mixed | Partially | Process pool for CPU, async for I/O |

## How the GIL is released

The interpreter periodically drops the GIL (switch interval, default 5 ms via `sys.getswitchinterval()`), and it is released around blocking system calls and by many C extensions.

```mermaid
sequenceDiagram
    participant T1 as Thread 1
    participant GIL as GIL
    participant T2 as Thread 2
    T1->>GIL: acquire
    Note over T1: runs bytecode
    T2->>GIL: wait
    T1->>GIL: release (switch interval or I/O)
    GIL->>T2: acquire
    Note over T2: runs bytecode
    T2->>GIL: release (blocking I/O)
    T1->>GIL: acquire
```

## Python 3.12 and 3.13 changes

- **PEP 684 (3.12):** each sub-interpreter can have its own GIL, so isolated interpreters in one process can run Python in parallel. The 3.12 API is private (`_xxsubinterpreters`); a public `concurrent.interpreters` module arrived in 3.14.
- **PEP 703 (3.13):** free-threaded build (`python3.13t`) that removes the GIL. It is **experimental** in 3.13, built with a separate ABI flag. Most default builds still have the GIL.
- **PEP 779 (3.14):** free-threaded build is officially supported but remains optional; the default build keeps the GIL.

Check at runtime:

```python
import sys
import sysconfig

print("free-threaded build:", bool(sysconfig.get_config_var("Py_GIL_DISABLED")))
if hasattr(sys, "_is_gil_enabled"):
    print("GIL enabled now:", sys._is_gil_enabled())  # 3.13+
```

## Workarounds

1. **Multiprocessing** for CPU-bound parallelism.
2. **Native extensions** (NumPy, Cython `nogil`, Rust via PyO3) that release the GIL.
3. **Asynchronous I/O** to avoid thread overhead for many connections.
4. **Vectorisation** to push loops into C.
5. **Sub-interpreters** (3.12+) for isolation with separate GILs.

---

# Decorators

A decorator is a callable that takes a function (or class) and returns a replacement. `@d` above `def f` is sugar for `f = d(f)`.

## Basic decorator with `functools.wraps`

`functools.wraps` copies `__name__`, `__doc__`, `__module__`, `__qualname__`, and `__wrapped__`, which keeps introspection, debugging, and documentation intact.

```python
import functools
import time
from collections.abc import Callable
from typing import ParamSpec, TypeVar

P = ParamSpec("P")
R = TypeVar("R")


def timing(func: Callable[P, R]) -> Callable[P, R]:
    @functools.wraps(func)
    def wrapper(*args: P.args, **kwargs: P.kwargs) -> R:
        start = time.perf_counter()
        try:
            return func(*args, **kwargs)
        finally:
            elapsed = time.perf_counter() - start
            print(f"{func.__qualname__} took {elapsed:.6f}s")

    return wrapper


@timing
def compute(n: int) -> int:
    """Sum of squares."""
    return sum(i * i for i in range(n))


print(compute.__name__)  # compute (thanks to wraps)
print(compute(100_000))
```

## Parametrised decorator (retry)

A decorator factory returns a decorator. Three levels of nesting: factory -> decorator -> wrapper.

```python
import functools
import random
import time
from collections.abc import Callable
from typing import ParamSpec, TypeVar

P = ParamSpec("P")
R = TypeVar("R")


def retry(
    attempts: int = 3,
    backoff: float = 0.1,
    exceptions: tuple[type[BaseException], ...] = (Exception,),
) -> Callable[[Callable[P, R]], Callable[P, R]]:
    if attempts < 1:
        raise ValueError("attempts must be >= 1")

    def decorator(func: Callable[P, R]) -> Callable[P, R]:
        @functools.wraps(func)
        def wrapper(*args: P.args, **kwargs: P.kwargs) -> R:
            for attempt in range(1, attempts + 1):
                try:
                    return func(*args, **kwargs)
                except exceptions:
                    if attempt == attempts:
                        raise
                    delay = backoff * 2 ** (attempt - 1) + random.uniform(0, backoff)
                    time.sleep(delay)
            raise RuntimeError("unreachable")

        return wrapper

    return decorator


_calls = {"n": 0}


@retry(attempts=4, backoff=0.01, exceptions=(ConnectionError,))
def flaky() -> str:
    _calls["n"] += 1
    if _calls["n"] < 3:
        raise ConnectionError("try again")
    return "ok"


print(flaky(), "after", _calls["n"], "calls")
```

## Caching decorator

Prefer `functools.lru_cache` / `functools.cache` in production. Manual version for understanding:

```python
import functools
from collections.abc import Callable
from typing import Any


def memoize(func: Callable[..., Any]) -> Callable[..., Any]:
    store: dict[tuple, Any] = {}

    @functools.wraps(func)
    def wrapper(*args: Any) -> Any:
        if args not in store:
            store[args] = func(*args)
        return store[args]

    return wrapper


@memoize
def fib(n: int) -> int:
    return n if n < 2 else fib(n - 1) + fib(n - 2)


print(fib(80))
```

Caveat: unbounded caches leak memory. Use `lru_cache(maxsize=...)` and never cache methods keyed on `self` without thinking about lifetime.

## Class decorators

```python
from dataclasses import dataclass


def register(cls: type) -> type:
    registry: dict[str, type] = globals().setdefault("_REGISTRY", {})
    registry[cls.__name__] = cls
    return cls


@register
@dataclass
class Invoice:
    amount: int


print(_REGISTRY)  # {'Invoice': <class '__main__.Invoice'>}
```

## Method and property decorators

- `@staticmethod`, `@classmethod`, `@property` are descriptors implemented in C.
- Order matters: `@classmethod` must wrap a function, and `@property` must be outermost when combined with `@abstractmethod` (use `@property` then `@abstractmethod`).

## Stacking order

Decorators apply bottom-up: `@a @b def f` means `f = a(b(f))`.

| Concern | Where to put it |
|---|---|
| Authentication | Outermost (rejects early) |
| Caching | Inside auth, outside business logic |
| Retry | Around the I/O call only |
| Timing | Usually outermost to include everything |

---

# Generators

A generator function contains `yield`; calling it returns a **generator object** that produces values lazily.

```python
from collections.abc import Iterator


def read_numbers(limit: int) -> Iterator[int]:
    n = 0
    while n < limit:
        yield n
        n += 1


gen = read_numbers(3)
print(next(gen), next(gen), next(gen))  # 0 1 2
```

## Memory benefit

```python
import sys

big_list = [i for i in range(1_000_000)]
big_gen = (i for i in range(1_000_000))
print(sys.getsizeof(big_list) > 1_000_000)  # True: ~8 MB of pointers
print(sys.getsizeof(big_gen))               # small constant, ~200 bytes
```

## `send`, `throw`, `close`

Generators are two-way coroutines.

```python
from collections.abc import Generator


def running_average() -> Generator[float, float, None]:
    total = 0.0
    count = 0
    average = 0.0
    while True:
        value = yield average
        total += value
        count += 1
        average = total / count


avg = running_average()
next(avg)            # prime the generator
print(avg.send(10))  # 10.0
print(avg.send(20))  # 15.0
avg.close()
```

## `yield from`

Delegates to a sub-iterator and forwards `send`/`throw`/return value.

```python
from collections.abc import Iterable, Iterator


def flatten(items: Iterable[Iterable[int]]) -> Iterator[int]:
    for group in items:
        yield from group


print(list(flatten([[1, 2], [3], [4, 5]])))  # [1, 2, 3, 4, 5]
```

## Generator pipelines

Each stage pulls one item at a time, so the whole pipeline uses constant memory.

```python
import csv
import io
from collections.abc import Iterator


def lines(text: str) -> Iterator[str]:
    yield from text.splitlines()


def parse(rows: Iterator[str]) -> Iterator[dict[str, str]]:
    reader = csv.DictReader(io.StringIO("\n".join(rows)))
    yield from reader


def only_paid(records: Iterator[dict[str, str]]) -> Iterator[dict[str, str]]:
    for r in records:
        if r["status"] == "paid":
            yield r


data = "id,status\n1,paid\n2,due\n3,paid"
paid = list(only_paid(parse(lines(data))))
print(paid)
```

```mermaid
flowchart LR
    S[Source: file lines] --> P[Parse stage]
    P --> F[Filter stage]
    F --> A[Aggregate / sink]
    style S fill:#eef
    style A fill:#efe
```

---

# Iterators

## Iterator protocol

- **Iterable**: defines `__iter__` returning an iterator.
- **Iterator**: defines `__next__` and `__iter__` (returns self). Raises `StopIteration` when exhausted.

```python
class Countdown:
    def __init__(self, start: int) -> None:
        self.current = start

    def __iter__(self) -> "Countdown":
        return self

    def __next__(self) -> int:
        if self.current <= 0:
            raise StopIteration
        self.current -= 1
        return self.current + 1


print(list(Countdown(3)))  # [3, 2, 1]
```

Generators are the easiest way to write iterators. A class iterator is useful when you need explicit state, reset, or extra methods.

## `itertools` essentials

```python
import itertools
import operator

print(list(itertools.islice(itertools.count(10, 5), 4)))       # [10, 15, 20, 25]
print(list(itertools.chain.from_iterable([[1], [2, 3]])))      # [1, 2, 3]
print(list(itertools.accumulate([1, 2, 3, 4], operator.mul)))  # [1, 2, 6, 24]
print(list(itertools.pairwise([1, 2, 3])))                     # [(1, 2), (2, 3)]
print(list(itertools.batched(range(5), 2)))                    # [(0, 1), (2, 3), (4,)]  (3.12+)
for key, group in itertools.groupby(sorted("aabbbc")):
    print(key, len(list(group)))
```

| Function | Purpose | Example |
|---|---|---|
| `islice` | lazy slicing | `islice(gen, 10)` |
| `chain` | concatenate iterables | `chain(a, b)` |
| `groupby` | group **consecutive** keys (sort first) | `groupby(sorted(x))` |
| `pairwise` | sliding pairs (3.10+) | diffs of timestamps |
| `batched` | fixed-size chunks (3.12+) | bulk DB inserts |
| `product`, `permutations`, `combinations` | combinatorics | test matrices |
| `tee` | duplicate an iterator (memory cost) | use sparingly |

---

# Context Managers

A context manager guarantees setup and teardown through `__enter__` and `__exit__`.

```python
from types import TracebackType


class ManagedFile:
    def __init__(self, path: str) -> None:
        self.path = path
        self.handle = None

    def __enter__(self):
        self.handle = open(self.path, "w", encoding="utf-8")
        return self.handle

    def __exit__(
        self,
        exc_type: type[BaseException] | None,
        exc: BaseException | None,
        tb: TracebackType | None,
    ) -> bool:
        if self.handle is not None:
            self.handle.close()
        return False  # do not suppress exceptions
```

## `contextlib.contextmanager`

```python
from collections.abc import Iterator
from contextlib import contextmanager
import time


@contextmanager
def stopwatch(label: str) -> Iterator[None]:
    start = time.perf_counter()
    try:
        yield
    finally:
        print(f"{label}: {time.perf_counter() - start:.4f}s")


with stopwatch("sum"):
    sum(range(1_000_000))
```

Always use `try/finally` around `yield` so cleanup runs when the body raises.

## `ExitStack` for dynamic resources

```python
from contextlib import ExitStack
from pathlib import Path


def concat_files(paths: list[Path], out: Path) -> None:
    with ExitStack() as stack:
        sink = stack.enter_context(out.open("w", encoding="utf-8"))
        for p in paths:
            src = stack.enter_context(p.open(encoding="utf-8"))
            sink.write(src.read())
```

`ExitStack` closes all entered resources in LIFO order, even if one fails midway.

---

# AsyncIO

## Event loop internals

- `asyncio.run()` creates a loop, runs a coroutine to completion, then closes the loop.
- The loop keeps a **ready queue** of callbacks and a **selector** (epoll/kqueue/IOCP) for I/O readiness and a heap of **timers**.
- A coroutine runs until it `await`s something that is not yet ready; then it yields control to the loop.
- Everything runs on **one thread**. Blocking the loop blocks every task.

```mermaid
flowchart TD
    L[Event loop] --> R[Ready queue]
    L --> T[Timer heap]
    L --> S[Selector: epoll / kqueue / IOCP]
    R --> K[Run task step until next await]
    K -->|awaits I/O| S
    K -->|sleep| T
    S -->|socket ready| R
    T -->|deadline reached| R
```

## Coroutines, tasks, futures

| Object | What it is | Created by |
|---|---|---|
| Coroutine | `async def` call result; does nothing until awaited | calling `async def` |
| Task | Coroutine scheduled on the loop | `asyncio.create_task(coro)` |
| Future | Low-level placeholder for a result | `loop.create_future()` |

```python
import asyncio


async def work(n: int) -> int:
    await asyncio.sleep(0.01)
    return n * 2


async def main() -> None:
    coro = work(1)            # coroutine object, not yet running
    task = asyncio.create_task(work(2))  # scheduled now
    print(await coro, await task)


asyncio.run(main())
```

## Structured concurrency: TaskGroup (3.11+)

Prefer `TaskGroup` over bare `create_task` + `gather`: if one child fails, siblings are cancelled and errors are raised as an `ExceptionGroup`.

```python
import asyncio


async def fetch(name: str, delay: float) -> str:
    await asyncio.sleep(delay)
    return name


async def main() -> None:
    async with asyncio.TaskGroup() as tg:
        a = tg.create_task(fetch("users", 0.02))
        b = tg.create_task(fetch("orders", 0.01))
    print(a.result(), b.result())


asyncio.run(main())
```

## `gather` vs `TaskGroup`

| Feature | `gather` | `TaskGroup` |
|---|---|---|
| Error propagation | first exception (others keep running unless `return_exceptions`) | cancels siblings, raises `ExceptionGroup` |
| Scope | returns future | context-managed lifetime |
| Use when | fan-out + collect results with optional error values | default for structured work |

## Timeouts (3.11+)

```python
import asyncio


async def slow() -> str:
    await asyncio.sleep(5)
    return "late"


async def main() -> None:
    try:
        async with asyncio.timeout(0.1):
            print(await slow())
    except TimeoutError:
        print("timed out")


asyncio.run(main())
```

## Cancellation

- `task.cancel()` raises `CancelledError` at the current `await`.
- **Always re-raise** `CancelledError` after cleanup. Swallowing it breaks cancellation.
- Use `asyncio.shield()` only to protect an inner awaitable from outer cancellation; the inner task keeps running.

```python
import asyncio


async def cleanup_worker() -> None:
    try:
        await asyncio.sleep(10)
    except asyncio.CancelledError:
        print("closing connection")
        raise


async def main() -> None:
    task = asyncio.create_task(cleanup_worker())
    await asyncio.sleep(0.01)
    task.cancel()
    try:
        await task
    except asyncio.CancelledError:
        print("cancelled")


asyncio.run(main())
```

## Backpressure with bounded queues

```python
import asyncio


async def producer(q: asyncio.Queue[int], n: int) -> None:
    for i in range(n):
        await q.put(i)          # suspends when full: backpressure
    await q.put(-1)             # sentinel


async def consumer(q: asyncio.Queue[int], out: list[int]) -> None:
    while (item := await q.get()) != -1:
        out.append(item * 10)
        q.task_done()
    q.task_done()


async def main() -> None:
    q: asyncio.Queue[int] = asyncio.Queue(maxsize=4)
    out: list[int] = []
    async with asyncio.TaskGroup() as tg:
        tg.create_task(producer(q, 10))
        tg.create_task(consumer(q, out))
    print(out)


asyncio.run(main())
```

## Concurrency limits with semaphores

```python
import asyncio


async def fetch(i: int, sem: asyncio.Semaphore) -> int:
    async with sem:
        await asyncio.sleep(0.01)
        return i


async def main() -> None:
    sem = asyncio.Semaphore(5)
    results = await asyncio.gather(*(fetch(i, sem) for i in range(20)))
    print(len(results))


asyncio.run(main())
```

## HTTP concurrency pattern (httpx)

```python
import asyncio

import httpx  # pip install httpx


async def fetch_status(client: httpx.AsyncClient, url: str, sem: asyncio.Semaphore) -> int:
    async with sem:
        resp = await client.get(url, timeout=5.0)
        return resp.status_code


async def main(urls: list[str]) -> list[int]:
    sem = asyncio.Semaphore(10)
    limits = httpx.Limits(max_connections=20, max_keepalive_connections=10)
    async with httpx.AsyncClient(limits=limits) as client:
        async with asyncio.TaskGroup() as tg:
            tasks = [tg.create_task(fetch_status(client, u, sem)) for u in urls]
        return [t.result() for t in tasks]
```

Reuse one `AsyncClient` per process: it pools connections. Creating a client per request defeats keep-alive.

## Pitfalls

- **Blocking calls** (`time.sleep`, `requests.get`, CPU loops) freeze the loop. Use `asyncio.to_thread` or a process pool.
- **Fire-and-forget tasks** can be garbage collected; keep references.
- **Unawaited coroutines** produce `RuntimeWarning` and do nothing.
- **Shared mutable state** is safe between awaits on one thread, but any `await` is a switch point.

```python
import asyncio


def cpu_task(n: int) -> int:
    return sum(i for i in range(n))


async def main() -> None:
    result = await asyncio.to_thread(cpu_task, 1_000_000)
    print(result)


asyncio.run(main())
```

Note: `to_thread` still holds the GIL for pure-Python CPU work. For real CPU parallelism use `loop.run_in_executor` with a `ProcessPoolExecutor`.

```mermaid
sequenceDiagram
    participant C as Client code
    participant L as Event loop
    participant T as Task A
    participant U as Task B
    C->>L: asyncio.run(main)
    L->>T: step
    T->>L: await db query (yields)
    L->>U: step
    U->>L: await http call (yields)
    L-->>T: db result ready
    T->>L: finishes
    L-->>U: http result ready
    U->>L: finishes
```

---

# Multithreading

## `threading` basics

```python
import threading
import time


def worker(name: str, delay: float) -> None:
    time.sleep(delay)  # I/O-like wait releases the GIL
    print(f"{name} finished")


threads = [threading.Thread(target=worker, args=(f"t{i}", 0.1)) for i in range(3)]
for t in threads:
    t.start()
for t in threads:
    t.join()
```

## Locks and race conditions

`counter += 1` is **not atomic** (load, add, store). Protect shared state.

```python
import threading

counter = 0
lock = threading.Lock()


def increment(times: int) -> None:
    global counter
    for _ in range(times):
        with lock:
            counter += 1


threads = [threading.Thread(target=increment, args=(10_000,)) for _ in range(4)]
for t in threads:
    t.start()
for t in threads:
    t.join()
print(counter)  # 40000
```

Other primitives: `RLock` (re-entrant), `Condition`, `Semaphore`, `Event`, `Barrier`.

## Thread-safe queues

```python
import queue
import threading


def producer(q: queue.Queue[int | None]) -> None:
    for i in range(5):
        q.put(i)
    q.put(None)


def consumer(q: queue.Queue[int | None], out: list[int]) -> None:
    while (item := q.get()) is not None:
        out.append(item)


q: queue.Queue[int | None] = queue.Queue(maxsize=2)
results: list[int] = []
t1 = threading.Thread(target=producer, args=(q,))
t2 = threading.Thread(target=consumer, args=(q, results))
t1.start(); t2.start(); t1.join(); t2.join()
print(results)
```

## GIL implications

- Threads are great for blocking I/O and for C extensions that release the GIL.
- For pure-Python CPU work, threads add contention without speedup.
- Free-threaded builds (3.13t+) change this, but must still be tested for thread safety because data races become possible.

## Thread pool

```python
from concurrent.futures import ThreadPoolExecutor
from urllib.request import urlopen


def check(url: str) -> int:
    with urlopen(url, timeout=5) as resp:  # I/O releases GIL
        return resp.status


with ThreadPoolExecutor(max_workers=8) as pool:
    futures = [pool.submit(check, "https://example.com") for _ in range(2)]
    print([f.result() for f in futures])
```

---

# Multiprocessing

## Why processes

Each process has its own interpreter and GIL, giving true CPU parallelism at the cost of startup time, memory, and serialisation.

## ProcessPoolExecutor

```python
from concurrent.futures import ProcessPoolExecutor


def is_prime(n: int) -> bool:
    if n < 2:
        return False
    for d in range(2, int(n**0.5) + 1):
        if n % d == 0:
            return False
    return True


if __name__ == "__main__":  # required on Windows/macOS (spawn start method)
    numbers = range(100_000, 100_200)
    with ProcessPoolExecutor() as pool:
        count = sum(pool.map(is_prime, numbers, chunksize=16))
    print("primes:", count)
```

## Pickling costs

Arguments and results are pickled and sent over pipes. Costs grow with data size.

- Send **small** arguments (IDs, paths) and load data inside the worker.
- Use `chunksize` in `map` to amortise IPC overhead.
- Avoid returning huge objects; write to disk or shared memory.

## Shared memory (3.8+)

```python
from multiprocessing import Pool
from multiprocessing.shared_memory import SharedMemory

import numpy as np  # pip install numpy


def scale(args: tuple[str, int]) -> None:
    name, length = args
    shm = SharedMemory(name=name)
    arr = np.ndarray((length,), dtype=np.float64, buffer=shm.buf)
    arr *= 2.0
    shm.close()


if __name__ == "__main__":
    data = np.arange(8, dtype=np.float64)
    shm = SharedMemory(create=True, size=data.nbytes)
    shared = np.ndarray(data.shape, dtype=data.dtype, buffer=shm.buf)
    shared[:] = data
    with Pool(2) as pool:
        pool.map(scale, [(shm.name, data.size)])
    print(shared)
    del shared          # drop the numpy view before closing the buffer
    shm.close()
    shm.unlink()
```

Always `unlink()` once, in the owner process, to avoid leaked segments.

## Start methods

| Method | Platform | Notes |
|---|---|---|
| `spawn` | all (default on Windows and macOS) | safe, slower startup |
| `fork` | Linux default (changing in newer versions) | fast but unsafe with threads |
| `forkserver` | Unix | compromise |

---

# Dataclasses

```python
from dataclasses import dataclass, field


@dataclass(frozen=True, slots=True, kw_only=True)
class Address:
    street: str
    city: str
    tags: tuple[str, ...] = ()


@dataclass(slots=True)
class Customer:
    name: str
    email: str
    addresses: list[Address] = field(default_factory=list)
    _score: int = field(default=0, repr=False, compare=False)

    def __post_init__(self) -> None:
        if "@" not in self.email:
            raise ValueError(f"invalid email: {self.email!r}")


c = Customer("Ada", "ada@example.com")
print(c)
```

## Key options

| Option | Effect |
|---|---|
| `frozen=True` | immutable; generates `__hash__`; assignment raises `FrozenInstanceError` |
| `slots=True` (3.10+) | `__slots__` for memory and attribute safety |
| `kw_only=True` (3.10+) | fields must be passed by keyword |
| `order=True` | generates `<`, `<=`, `>`, `>=` |
| `field(default_factory=...)` | mutable defaults |
| `__post_init__` | validation / derived fields |
| `InitVar` | init-only parameter not stored |

## Comparison

| Feature | `dataclass` | `NamedTuple` | `TypedDict` | Pydantic `BaseModel` |
|---|---|---|---|---|
| Runtime validation | no (only `__post_init__`) | no | no | **yes** (coercion + errors) |
| Mutability | optional (`frozen`) | immutable | dict (mutable) | mutable by default |
| Tuple behaviour | no | yes | no | no |
| Memory | low with `slots` | low | dict | higher |
| JSON (de)serialisation | manual / `asdict` | manual | native dict | built-in, fast in v2 (Rust core) |
| Best for | internal domain objects | fixed records | JSON-shaped dicts | API boundaries and config |

---

# Type Hints

## Modern syntax

- **PEP 604** (3.10): `int | None` instead of `Optional[int]`.
- **PEP 585** (3.9): `list[int]`, `dict[str, int]` builtin generics.
- **PEP 695** (3.12): native generic syntax.

```python
from collections.abc import Callable, Iterable


class Stack[T]:
    def __init__(self) -> None:
        self._items: list[T] = []

    def push(self, item: T) -> None:
        self._items.append(item)

    def pop(self) -> T:
        return self._items.pop()


type Handler[T] = Callable[[T], None]


def apply_all[T](items: Iterable[T], fn: Handler[T]) -> None:
    for item in items:
        fn(item)


s = Stack[int]()
s.push(1)
apply_all([1, 2], print)
```

## TypeVar and ParamSpec

- `TypeVar` ties input and output types together.
- `ParamSpec` preserves the full signature of a callable (used in decorators).

```python
from collections.abc import Callable
from typing import ParamSpec, TypeVar

P = ParamSpec("P")
R = TypeVar("R")


def logged(fn: Callable[P, R]) -> Callable[P, R]:
    def inner(*args: P.args, **kwargs: P.kwargs) -> R:
        print("calling", fn.__name__)
        return fn(*args, **kwargs)

    return inner


@logged
def add(a: int, b: int) -> int:
    return a + b


print(add(1, 2))
```

## TypedDict and Literal

```python
from typing import Literal, NotRequired, TypedDict


class Event(TypedDict):
    kind: Literal["click", "view"]
    user_id: int
    meta: NotRequired[dict[str, str]]


def track(e: Event) -> None:
    print(e["kind"], e["user_id"])


track({"kind": "click", "user_id": 7})
```

## Protocol, Self, Never

```python
from typing import Never, Protocol, Self


class Builder:
    def __init__(self) -> None:
        self.parts: list[str] = []

    def add(self, part: str) -> Self:
        self.parts.append(part)
        return self


def fail(msg: str) -> Never:
    raise RuntimeError(msg)


print(Builder().add("a").add("b").parts)
```

## Running checkers

```bash
pip install mypy pyright
mypy --strict src/
pyright src/
```

| Tool | Strengths |
|---|---|
| mypy | mature, plugins (Django, pydantic), `--strict` |
| pyright | fast, IDE-aligned (Pylance), good inference |

Type hints are not enforced at runtime. Use Pydantic or explicit validation at I/O boundaries.

---

# Protocols

Structural typing: any object with the right methods satisfies the protocol, without inheritance.

```python
from typing import Protocol, runtime_checkable


class SupportsWrite(Protocol):
    def write(self, data: str) -> int: ...


@runtime_checkable
class Sized(Protocol):
    def __len__(self) -> int: ...


def emit(sink: SupportsWrite, msg: str) -> None:
    sink.write(msg + "\n")


import io

buf = io.StringIO()
emit(buf, "hello")
print(buf.getvalue(), isinstance([], Sized))
```

Notes:
- `@runtime_checkable` enables `isinstance` but checks **only method presence**, not signatures.
- Prefer protocols for dependency inversion (e.g., a `Clock` or `Repository` protocol).

---

# Metaclasses

A metaclass is the class of a class. `type` is the default metaclass.

```python
Point = type("Point", (object,), {"x": 0, "y": 0})
p = Point()
print(type(Point), type(p))  # <class 'type'> <class '__main__.Point'>
```

## Customising class creation with `__new__`

```python
class Registry(type):
    classes: dict[str, type] = {}

    def __new__(mcls, name: str, bases: tuple, ns: dict):
        cls = super().__new__(mcls, name, bases, ns)
        if bases:  # skip the base class itself
            mcls.classes[name] = cls
        return cls


class Base(metaclass=Registry):
    pass


class Plugin(Base):
    pass


print(Registry.classes)  # {'Plugin': <class '__main__.Plugin'>}
```

## `__init_subclass__` (preferred for most cases)

Simpler than a metaclass and composes better with multiple inheritance.

```python
class Plugin:
    registry: dict[str, type] = {}

    def __init_subclass__(cls, /, key: str | None = None, **kwargs) -> None:
        super().__init_subclass__(**kwargs)
        Plugin.registry[key or cls.__name__.lower()] = cls


class Pdf(Plugin, key="pdf"):
    pass


print(Plugin.registry)  # {'pdf': <class '__main__.Pdf'>}
```

Use a metaclass when you must control `__call__` (singletons, ORMs) or instance creation before `__init__`. Rule of thumb: start with `__init_subclass__`.

---

# Descriptors

A descriptor is an object with `__get__`, `__set__`, or `__delete__` assigned as a class attribute.

- **Data descriptor**: defines `__set__` or `__delete__`; takes precedence over instance `__dict__`.
- **Non-data descriptor**: only `__get__`; instance `__dict__` wins.

```python
class Typed:
    def __set_name__(self, owner: type, name: str) -> None:
        self._name = f"_{name}"

    def __init__(self, expected: type) -> None:
        self.expected = expected

    def __get__(self, obj, objtype=None):
        if obj is None:
            return self
        return getattr(obj, self._name)

    def __set__(self, obj, value) -> None:
        if not isinstance(value, self.expected):
            raise TypeError(f"expected {self.expected.__name__}")
        setattr(obj, self._name, value)


class User:
    age = Typed(int)

    def __init__(self, age: int) -> None:
        self.age = age


print(User(30).age)
```

## How `property` works

`property` is a data descriptor implemented in C that calls your getter/setter functions.

```python
class Temperature:
    def __init__(self, celsius: float) -> None:
        self._c = celsius

    @property
    def fahrenheit(self) -> float:
        return self._c * 9 / 5 + 32

    @fahrenheit.setter
    def fahrenheit(self, value: float) -> None:
        self._c = (value - 32) * 5 / 9


t = Temperature(100)
print(t.fahrenheit)  # 212.0
```

Descriptors power `property`, `classmethod`, `staticmethod`, `functools.cached_property`, `__slots__` member descriptors, and ORM fields.

---

# Garbage Collection

## Two mechanisms

1. **Reference counting**: immediate, deterministic, cannot free cycles.
2. **Generational cyclic GC**: finds unreachable cycles among container objects.

Generations 0, 1, 2 hold objects by age. A gen-0 collection triggers when allocations minus deallocations exceed the threshold (default 700). Surviving objects are promoted.

```python
import gc

print(gc.get_threshold())  # (700, 10, 10)
print(gc.get_count())      # allocations per generation so far
```

## Cycles and weak references

```python
import gc
import weakref


class Node:
    def __init__(self, name: str) -> None:
        self.name = name
        self.peer: "Node | None" = None


a, b = Node("a"), Node("b")
a.peer, b.peer = b, a      # reference cycle
del a, b
print("collected:", gc.collect())  # > 0 for cyclic garbage


class Cache:
    pass


obj = Cache()
ref = weakref.ref(obj)  # does not increase refcount
print(ref() is obj)
del obj
print(ref() is None)    # True: object was freed
```

Use `weakref.WeakValueDictionary` for caches that should not keep objects alive.

## Tuning and debugging

```python
import gc

gc.freeze()              # move current objects to a permanent generation (e.g., after app startup)
gc.set_debug(gc.DEBUG_STATS)
```

Practical guidance:
- Long-lived services with many objects: call `gc.freeze()` after startup so startup-time objects are skipped by later collections, reducing pause times.
- Use `__slots__` and avoid unnecessary cycles (parent/child back-references should be weak).
- Do not disable GC globally in production unless you have measured it.

---

# Performance Optimization

## Measure first

```bash
python -m cProfile -s cumtime app.py
python -m timeit -s "data=list(range(10000))" "sum(data)"
pip install py-spy line_profiler
py-spy top --pid 12345        # sampling profiler, attaches without code changes
kernprof -l -v script.py      # line_profiler with @profile decorator
```

```python
import cProfile
import pstats


def workload() -> int:
    return sum(i * i for i in range(500_000))


profiler = cProfile.Profile()
profiler.enable()
workload()
profiler.disable()
pstats.Stats(profiler).sort_stats("cumulative").print_stats(3)
```

## Common optimisations

### Avoid quadratic string concatenation

```python
def join_bad(parts: list[str]) -> str:
    s = ""
    for p in parts:
        s += p          # may copy each time
    return s


def join_good(parts: list[str]) -> str:
    return "".join(parts)
```

### `__slots__`

Reduces per-instance memory by removing `__dict__` (see the Dataclasses section for `slots=True`).

### Membership tests

```python
allowed_list = list(range(10_000))
allowed_set = set(allowed_list)
print(9_999 in allowed_list)  # O(n)
print(9_999 in allowed_set)   # O(1) average
```

### `bisect` for sorted data

```python
import bisect

prices = [10, 20, 30, 40]
idx = bisect.bisect_left(prices, 25)
print(idx, prices[idx])  # 2 30
```

### `lru_cache`

```python
from functools import lru_cache


@lru_cache(maxsize=1024)
def tax_rate(region: str) -> float:
    return 0.2 if region == "EU" else 0.07


print(tax_rate("EU"), tax_rate.cache_info())
```

### NumPy vectorisation

```python
import numpy as np

values = np.random.default_rng(0).random(1_000_000)
total_python = sum(float(v) for v in values[:100_000])   # Python loop
total_numpy = float(values.sum())                         # C loop, SIMD where available
```

### Other tools

| Tool | Use case |
|---|---|
| Cython | compile annotated Python to C extension; `nogil` support |
| PyPy | JIT; great for long-running pure Python, weaker C-extension compatibility |
| Numba | JIT for numeric functions with NumPy |
| Rust + PyO3 | safe native extensions |
| `orjson` | faster JSON |

## Indicative benchmark

> **Indicative only.** Not measured on a reference machine. Relative ratios are typical for CPython 3.12 on a modern laptop. Reproduce with the methodology below before quoting.

| Task (n = 1,000,000) | Approx. relative time |
|---|---|
| Python `for` loop summing squares | 1.0x (baseline) |
| `sum(i*i for i in ...)` | ~0.8x |
| NumPy vectorised `(a*a).sum()` | ~0.02x-0.05x |
| `in` on list of 10k items (per lookup) | ~50x slower than set |

**Methodology:** `python -m timeit` with identical inputs, `number` auto-selected, report the best of 5 repeats (`timeit.repeat`), warm caches, same machine and power state, Python 3.12.x.

---

# FastAPI

## Async endpoints and Pydantic v2

```python
from fastapi import Depends, FastAPI, HTTPException, status
from pydantic import BaseModel, Field

app = FastAPI(title="orders")


class OrderIn(BaseModel):
    sku: str = Field(min_length=3)
    quantity: int = Field(gt=0, le=100)


class OrderOut(BaseModel):
    id: int
    sku: str
    quantity: int


_db: dict[int, OrderOut] = {}


def get_db() -> dict[int, OrderOut]:
    return _db


@app.post("/orders", response_model=OrderOut, status_code=status.HTTP_201_CREATED)
async def create_order(payload: OrderIn, db: dict[int, OrderOut] = Depends(get_db)) -> OrderOut:
    order_id = len(db) + 1
    order = OrderOut(id=order_id, sku=payload.sku, quantity=payload.quantity)
    db[order_id] = order
    return order


@app.get("/orders/{order_id}", response_model=OrderOut)
async def read_order(order_id: int, db: dict[int, OrderOut] = Depends(get_db)) -> OrderOut:
    if order_id not in db:
        raise HTTPException(status_code=404, detail="not found")
    return db[order_id]
```

Rules:
- Use `async def` only when the body awaits async I/O. Plain `def` endpoints run in a threadpool automatically.
- Never call blocking code inside `async def`.

## Dependency injection

Dependencies are functions or classes resolved per request, can be nested, cached per request, and overridden in tests.

```python
from collections.abc import AsyncIterator

from fastapi import Depends, FastAPI

app = FastAPI()


class Session:
    async def execute(self, query: str) -> list[str]:
        return [query]


async def get_session() -> AsyncIterator[Session]:
    session = Session()
    try:
        yield session          # cleanup runs after the response
    finally:
        pass                   # close connection here


@app.get("/items")
async def items(session: Session = Depends(get_session)) -> list[str]:
    return await session.execute("SELECT 1")


# Test override:
# app.dependency_overrides[get_session] = lambda: FakeSession()
```

## Background tasks

```python
from fastapi import BackgroundTasks, FastAPI

app = FastAPI()


def send_welcome_email(address: str) -> None:
    print("sending email to", address)


@app.post("/signup")
async def signup(email: str, background: BackgroundTasks) -> dict[str, str]:
    background.add_task(send_welcome_email, email)
    return {"status": "accepted"}
```

`BackgroundTasks` runs in the same process after the response. It is lost on crash. For durable work use a queue (Celery, RQ, SQS, or Arq).

## Production deployment

```bash
uvicorn app.main:app --host 0.0.0.0 --port 8000 --workers 4
# or gunicorn with uvicorn workers
gunicorn app.main:app -k uvicorn.workers.UvicornWorker -w 4 -b 0.0.0.0:8000
```

Checklist: run behind a reverse proxy (nginx/ALB), health endpoints, structured logs, graceful shutdown (`--timeout-graceful-shutdown`), async DB pool sized to workers, no in-memory state across workers.

```mermaid
flowchart LR
    C[Client] --> N[Load balancer / nginx]
    N --> G[Gunicorn master]
    G --> W1[Uvicorn worker 1]
    G --> W2[Uvicorn worker 2]
    W1 --> DB[(Database pool)]
    W2 --> DB
    W1 --> R[(Redis)]
    W2 --> R
```

---

# Django

## ORM and the N+1 problem

```python
# models.py (sketch)
from django.db import models


class Author(models.Model):
    name = models.CharField(max_length=100)


class Book(models.Model):
    title = models.CharField(max_length=200)
    author = models.ForeignKey(Author, on_delete=models.CASCADE, related_name="books")
```

```python
# BAD: 1 query for books + 1 query per book for author -> N+1
for book in Book.objects.all():
    print(book.title, book.author.name)

# GOOD: one JOIN
for book in Book.objects.select_related("author"):
    print(book.title, book.author.name)

# GOOD for reverse FK / M2M: second query with IN clause
for author in Author.objects.prefetch_related("books"):
    print(author.name, [b.title for b in author.books.all()])
```

| Method | SQL strategy | Use for |
|---|---|---|
| `select_related` | JOIN | ForeignKey, OneToOne (forward) |
| `prefetch_related` | separate query + Python join | ManyToMany, reverse FK |
| `Prefetch(...)` | custom queryset in prefetch | filtered prefetch |

Use `django-debug-toolbar` or `assertNumQueries` in tests to catch regressions.

## Migrations

```bash
python manage.py makemigrations
python manage.py migrate
python manage.py sqlmigrate app 0002    # inspect SQL before applying
```

Zero-downtime guidance: add nullable columns first, backfill in batches, then add constraints; avoid long locks on large tables.

## Middleware

```python
class RequestTimingMiddleware:
    def __init__(self, get_response):
        self.get_response = get_response

    def __call__(self, request):
        import time

        start = time.perf_counter()
        response = self.get_response(request)
        response["X-Duration-ms"] = f"{(time.perf_counter() - start) * 1000:.1f}"
        return response
```

Register in `MIDDLEWARE` in settings. Order matters: outer middleware sees the request first.

## Transactions

```python
from django.db import transaction


def transfer(src_id: int, dst_id: int, amount: int) -> None:
    from myapp.models import Account

    with transaction.atomic():
        src = Account.objects.select_for_update().get(pk=src_id)
        dst = Account.objects.select_for_update().get(pk=dst_id)
        if src.balance < amount:
            raise ValueError("insufficient funds")
        src.balance -= amount
        dst.balance += amount
        src.save(update_fields=["balance"])
        dst.save(update_fields=["balance"])
```

Use `ATOMIC_REQUESTS` cautiously; prefer explicit `atomic` blocks. Do not perform external HTTP calls inside a transaction.

## Caching

```python
from django.core.cache import cache


def get_product(product_id: int) -> dict:
    key = f"product:{product_id}"
    data = cache.get(key)
    if data is None:
        data = {"id": product_id, "name": "widget"}  # fetch from DB here
        cache.set(key, data, timeout=300)
    return data
```

Options: per-view `cache_page`, low-level cache API (Redis backend), template fragment caching. Invalidate on writes via signals.

## Django REST Framework note

DRF builds serializers, viewsets, and permissions on top of Django views. Interview points: serializers validate and transform; use `select_related` in `get_queryset`; use pagination; avoid putting business logic in serializers.

---

# Flask

## Application factory and blueprints

```python
from flask import Blueprint, Flask, jsonify

orders_bp = Blueprint("orders", __name__, url_prefix="/orders")


@orders_bp.get("/<int:order_id>")
def get_order(order_id: int):
    return jsonify({"id": order_id, "status": "shipped"})


def create_app(config: dict | None = None) -> Flask:
    app = Flask(__name__)
    app.config.update(config or {})
    app.register_blueprint(orders_bp)
    return app


if __name__ == "__main__":
    create_app().run(debug=False)
```

Why a factory: different configs for tests and production, no import-time side effects, multiple app instances.

## WSGI

Flask is a WSGI application (synchronous). Serve with gunicorn:

```bash
gunicorn "myapp:create_app()" -w 4 -b 0.0.0.0:8000
```

Each worker handles one request at a time (use threads or gevent for concurrency). Flask 2.x+ supports `async def` views, but they run on a per-request event loop and do not make the app ASGI.

## Extensions

Typical extensions: Flask-SQLAlchemy (`db = SQLAlchemy()` initialised with `db.init_app(app)` inside the factory), Flask-Migrate, Flask-Login, Flask-Limiter. Initialise extensions without an app and bind later.

---

# Production Examples

## Example 1: Rate-limited API client with retries

Features: token-bucket rate limit, exponential backoff with jitter, honours `Retry-After`, timeouts, structured logging, connection reuse. Uses `httpx` (install with `pip install httpx`).

```python
from __future__ import annotations

import logging
import random
import threading
import time
from dataclasses import dataclass

import httpx

log = logging.getLogger("api_client")


class TokenBucket:
    """Thread-safe token bucket: `rate` tokens per second, burst up to `capacity`."""

    def __init__(self, rate: float, capacity: int) -> None:
        self.rate = rate
        self.capacity = capacity
        self.tokens = float(capacity)
        self.updated = time.monotonic()
        self._lock = threading.Lock()

    def acquire(self) -> None:
        while True:
            with self._lock:
                now = time.monotonic()
                self.tokens = min(self.capacity, self.tokens + (now - self.updated) * self.rate)
                self.updated = now
                if self.tokens >= 1:
                    self.tokens -= 1
                    return
                wait = (1 - self.tokens) / self.rate
            time.sleep(wait)


@dataclass(frozen=True)
class RetryPolicy:
    attempts: int = 5
    base_delay: float = 0.5
    max_delay: float = 10.0
    retry_statuses: frozenset[int] = frozenset({429, 500, 502, 503, 504})


class RateLimitedClient:
    def __init__(self, base_url: str, rate: float = 5.0, burst: int = 10,
                 policy: RetryPolicy | None = None) -> None:
        self._bucket = TokenBucket(rate, burst)
        self._policy = policy or RetryPolicy()
        self._client = httpx.Client(base_url=base_url, timeout=httpx.Timeout(10.0))

    def get_json(self, path: str, params: dict[str, str] | None = None) -> dict:
        p = self._policy
        for attempt in range(1, p.attempts + 1):
            self._bucket.acquire()
            try:
                resp = self._client.get(path, params=params)
            except httpx.TransportError as exc:
                if attempt == p.attempts:
                    raise
                self._sleep(attempt, None, reason=repr(exc))
                continue

            if resp.status_code < 400:
                return resp.json()
            if resp.status_code not in p.retry_statuses or attempt == p.attempts:
                resp.raise_for_status()
            self._sleep(attempt, resp.headers.get("Retry-After"), reason=str(resp.status_code))
        raise RuntimeError("unreachable")

    def _sleep(self, attempt: int, retry_after: str | None, reason: str) -> None:
        p = self._policy
        if retry_after and retry_after.isdigit():
            delay = float(retry_after)
        else:
            delay = min(p.max_delay, p.base_delay * 2 ** (attempt - 1))
            delay += random.uniform(0, p.base_delay)  # jitter avoids thundering herd
        log.warning("retrying attempt=%d reason=%s delay=%.2fs", attempt, reason, delay)
        time.sleep(delay)

    def close(self) -> None:
        self._client.close()

    def __enter__(self) -> "RateLimitedClient":
        return self

    def __exit__(self, *exc_info) -> None:
        self.close()
```

Usage (assumes the module above is in scope, with `import logging`):

```python
import logging

logging.basicConfig(level=logging.INFO)
with RateLimitedClient("https://api.example.com", rate=2, burst=4) as client:
    data = client.get_json("/v1/items", params={"page": "1"})
```

## Example 2: Async job processor

Features: bounded queue (backpressure), fixed worker pool, per-job timeout, graceful shutdown on cancellation, failures isolated per job.

```python
from __future__ import annotations

import asyncio
import logging
import random
from dataclasses import dataclass

log = logging.getLogger("jobs")


@dataclass(frozen=True)
class Job:
    job_id: int
    payload: str


async def handle(job: Job) -> str:
    await asyncio.sleep(random.uniform(0.01, 0.05))  # simulated I/O
    if job.job_id % 7 == 0:
        raise ValueError(f"bad payload in job {job.job_id}")
    return job.payload.upper()


async def worker(name: str, queue: asyncio.Queue[Job | None], results: list[str],
                 timeout: float) -> None:
    while True:
        job = await queue.get()
        try:
            if job is None:
                return
            async with asyncio.timeout(timeout):
                results.append(await handle(job))
        except TimeoutError:
            log.error("worker=%s job=%d timed out", name, job.job_id)
        except ValueError as exc:
            log.error("worker=%s failed: %s", name, exc)
        finally:
            queue.task_done()


async def run_jobs(jobs: list[Job], workers: int = 4, timeout: float = 1.0) -> list[str]:
    queue: asyncio.Queue[Job | None] = asyncio.Queue(maxsize=workers * 2)
    results: list[str] = []
    async with asyncio.TaskGroup() as tg:
        for i in range(workers):
            tg.create_task(worker(f"w{i}", queue, results, timeout))
        for job in jobs:
            await queue.put(job)            # blocks when full: backpressure
        for _ in range(workers):
            await queue.put(None)
    return results


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(levelname)s %(message)s")
    out = asyncio.run(run_jobs([Job(i, f"task-{i}") for i in range(1, 21)]))
    print(len(out), "succeeded")
```

Note on the `TaskGroup`: a worker that raises an unexpected exception cancels the rest; handled exceptions do not.

## Example 3: ETL pipeline with logging

Features: streaming extract (generator), transform with validation, batched load, structured logging, idempotent upsert simulation, failure counts.

```python
from __future__ import annotations

import csv
import io
import logging
from collections.abc import Iterable, Iterator
from dataclasses import dataclass
from itertools import batched

log = logging.getLogger("etl")


@dataclass(frozen=True, slots=True)
class Order:
    order_id: int
    amount_cents: int
    country: str


def extract(source: io.TextIOBase) -> Iterator[dict[str, str]]:
    reader = csv.DictReader(source)
    yield from reader


def transform(rows: Iterable[dict[str, str]], stats: dict[str, int]) -> Iterator[Order]:
    for row in rows:
        try:
            yield Order(
                order_id=int(row["order_id"]),
                amount_cents=round(float(row["amount"]) * 100),
                country=row["country"].strip().upper(),
            )
        except (KeyError, ValueError) as exc:
            stats["rejected"] += 1
            log.warning("rejected row=%s error=%s", row, exc)
        else:
            stats["accepted"] += 1


def load(orders: Iterable[Order], store: dict[int, Order], batch_size: int = 2) -> int:
    loaded = 0
    for batch in batched(orders, batch_size):
        for order in batch:
            store[order.order_id] = order  # upsert: idempotent on re-run
        loaded += len(batch)
        log.info("loaded batch size=%d total=%d", len(batch), loaded)
    return loaded


def run_etl(source: io.TextIOBase, store: dict[int, Order]) -> dict[str, int]:
    stats = {"accepted": 0, "rejected": 0}
    loaded = load(transform(extract(source), stats), store)
    stats["loaded"] = loaded
    log.info("etl finished %s", stats)
    return stats


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    raw = io.StringIO(
        "order_id,amount,country\n"
        "1,10.50, us \n"
        "2,abc,de\n"
        "3,7.25,in\n"
        "4,3.00,fr\n"
    )
    db: dict[int, Order] = {}
    print(run_etl(raw, db))
```

Interview talking points: streaming avoids loading the file into memory; batching amortises DB round trips; upserts make reruns idempotent; rejected rows go to a dead-letter store in production.

## Example 4 (bonus): Config loading with Pydantic-style validation boundary

Use Pydantic `BaseModel` or `dataclass` at the boundary; convert to internal types; fail fast at startup. Keep the example in the FastAPI section for details.

---

# Design Patterns in Python

| Pattern | Pythonic approach | Notes |
|---|---|---|
| Strategy | pass a callable | no class hierarchy needed |
| Decorator | `@decorator` syntax | built into the language |
| Observer | callbacks / `asyncio.Event` / signals | Django signals, blinker |
| Factory | `dict[str, type]` registry + `__init_subclass__` | see Metaclasses |
| Singleton | module-level instance (usually) | avoid metaclass unless needed |
| Template method | ABC with `@abstractmethod` | `abc.ABC` |
| Adapter | wrap object to match Protocol | structural typing |
| Iterator | generators | |
| Context manager | `with` + `contextlib` | |
| Dependency injection | constructor args, FastAPI `Depends` | prefer over global state |

```python
from collections.abc import Callable

PRICING: dict[str, Callable[[float], float]] = {
    "regular": lambda p: p,
    "member": lambda p: p * 0.9,
}


def price(kind: str, base: float) -> float:
    return PRICING[kind](base)


print(price("member", 100.0))  # 90.0
```

---

# Best Practices

1. Target the latest stable Python; use `from __future__ import annotations` for forward references on older versions.
2. Enable `ruff` (lint and format) and `mypy --strict` or `pyright` in CI.
3. Prefer `pathlib`, `dataclasses`/Pydantic, `logging` over `print`, and `enum` over magic strings.
4. Use `with` for every resource; never rely on `__del__` for cleanup.
5. Use `logging` with lazy formatting: `log.info("x=%s", x)`.
6. Catch specific exceptions; use `raise ... from exc` to keep the cause.
7. Keep functions pure where possible; inject dependencies (clock, HTTP client, repository).
8. Use virtual environments and lock files (`uv`, `pip-tools`, `poetry`).
9. Measure before optimising (`cProfile`, `py-spy`).
10. Write tests with `pytest`; use fixtures and parametrisation.
11. Set timeouts on every network call.
12. Use `asyncio.TaskGroup` for structured concurrency.

---

# Anti-Patterns

| Anti-pattern | Why it hurts | Fix |
|---|---|---|
| Mutable default arguments (`def f(x=[])`) | shared state across calls | `None` sentinel |
| Bare `except:` | swallows `KeyboardInterrupt`, `SystemExit` | `except Exception` or specific |
| Blocking calls in `async def` | freezes event loop | `to_thread`, async client |
| Swallowing `CancelledError` | breaks cancellation | re-raise |
| String concatenation in loops | quadratic | `"".join` |
| `from module import *` | namespace pollution | explicit imports |
| Global mutable state | hidden coupling, test pain | dependency injection |
| `time.sleep` in tests | slow, flaky | fake clock |
| Catching and logging then continuing silently | hides failures | propagate or handle explicitly |
| Creating `requests.Session` / `httpx.Client` per call | no connection pooling | share client |
| Using `is` for value comparison | identity vs equality | `==` (use `is` for `None`) |
| Circular imports fixed with inline imports everywhere | design smell | restructure modules |

---

# FAQ

**Q: Is Python slow?**
A: Pure-Python loops are slow compared to C, but the ecosystem pushes heavy work into C/Rust (NumPy, Polars, Pydantic core). Choose the right library and architecture.

**Q: Should I use threads, processes, or asyncio?**
A: I/O-bound with many connections: asyncio. Blocking I/O with few tasks or library without async: threads. CPU-bound: processes or native code.

**Q: `dataclass` or Pydantic?**
A: Pydantic at trust boundaries (API input, config, files). `dataclass` for internal domain objects.

**Q: Is `gc.disable()` a good optimisation?**
A: Rarely. Cycles would leak. Prefer `gc.freeze()` after startup and fixing cycles.

**Q: Why does my `is` comparison work for small numbers but not large?**
A: Small-int caching is a CPython implementation detail. Use `==`.

**Q: How do I stop a long-running thread?**
A: Threads cannot be killed safely. Use a `threading.Event` flag checked in the loop, or run in a process and terminate it.

**Q: Which Python version should I target?**
A: 3.12 or 3.13 for new services (better error messages, performance, typing syntax). Check your platform and library support first.

---

# References

- Python Language Reference: https://docs.python.org/3/reference/
- What's New in Python 3.12: https://docs.python.org/3/whatsnew/3.12.html
- What's New in Python 3.13: https://docs.python.org/3/whatsnew/3.13.html
- PEP 484 (Type Hints), PEP 604 (Union syntax), PEP 695 (Type parameter syntax): https://peps.python.org/
- PEP 684 (Per-interpreter GIL), PEP 703 (Making the GIL optional), PEP 779 (Free-threaded Python support): https://peps.python.org/
- asyncio documentation: https://docs.python.org/3/library/asyncio.html
- FastAPI documentation: https://fastapi.tiangolo.com/
- Pydantic v2 documentation: https://docs.pydantic.dev/
- Django ORM optimisation: https://docs.djangoproject.com/en/stable/topics/db/optimization/
- Flask documentation: https://flask.palletsprojects.com/
- Raymond Hettinger, "Python's Class Development Toolkit" and talks on descriptors
- David Beazley, "Python Concurrency From the Ground Up"

---

# Interview Questions

## Basic (25)

1. **What is CPython?** The reference implementation of Python, written in C, which compiles source to bytecode and runs it on a stack-based VM.
2. **What is the difference between a list and a tuple?** Lists are mutable and tuples are immutable. Tuples are hashable when their items are.
3. **What does `is` check?** Object identity. `==` checks value equality. Use `is` for singletons like `None`.
4. **What are mutable default arguments and why are they dangerous?** Default values are evaluated once at definition, so mutations persist across calls. Use `None` and create inside the function.
5. **What is a list comprehension?** A concise expression that builds a list from an iterable, optionally filtered, e.g. `[x*x for x in data if x > 0]`.
6. **What is the difference between `return` and `yield`?** `return` ends the function; `yield` produces a value and suspends, making the function a generator.
7. **What does `*args` and `**kwargs` mean?** Variable positional and keyword arguments collected into a tuple and dict.
8. **Explain LEGB.** Name resolution order: Local, Enclosing, Global, Built-in.
9. **What is a decorator?** A callable that wraps a function or class and returns a replacement, applied with `@`.
10. **What does `functools.wraps` do?** Copies metadata (name, doc, module) from the wrapped function to the wrapper.
11. **What is `None`?** The singleton null object; the sole instance of `NoneType`.
12. **What is the difference between shallow and deep copy?** Shallow copies the outer container; deep copies recursively.
13. **What are f-strings?** Formatted string literals evaluated at runtime, e.g. `f"{x:.2f}"`.
14. **What is indentation used for?** Defining code blocks. Mixing tabs and spaces is an error in Python 3.
15. **What is PEP 8?** The style guide for Python code.
16. **What does `with` do?** Invokes `__enter__` and `__exit__` to manage resources, guaranteeing cleanup.
17. **What is a dictionary?** A hash map with key-value pairs; insertion-ordered since 3.7.
18. **What is a set?** An unordered collection of unique hashable items with O(1) average membership.
19. **What are `*` and `**` used for in function calls?** Unpacking iterables and mappings into arguments.
20. **What is the difference between `break`, `continue`, and `pass`?** `break` exits the loop, `continue` skips to the next iteration, `pass` is a no-op.
21. **What is a module vs a package?** A module is a single `.py` file; a package is a directory of modules with an `__init__.py` (or namespace package).
22. **How do you handle exceptions?** `try`, `except`, `else`, `finally`.
23. **What is `__init__`?** The initializer called after object creation; `__new__` creates the instance.
24. **What is `self`?** The explicit reference to the instance in methods; a convention, not a keyword.
25. **What is a lambda?** An anonymous single-expression function.

## Intermediate (35)

26. **Explain reference counting.** Each object tracks references; when the count reaches zero, the memory is freed immediately.
27. **Why does reference counting need a cyclic GC?** Cycles keep each other's counts above zero, so the cyclic collector finds unreachable groups.
28. **What is the GIL and why does it exist?** A mutex allowing one thread to execute bytecode at a time; it simplifies refcounting and C extension safety.
29. **When do threads help in Python?** For I/O-bound work and when C code releases the GIL.
30. **When should you use multiprocessing?** For CPU-bound pure Python work needing parallelism.
31. **What is a generator and why use one?** A lazy iterator that uses constant memory for streams.
32. **Explain `yield from`.** Delegates iteration to a sub-iterator and forwards `send`, `throw`, and return value.
33. **What is the iterator protocol?** `__iter__` returns an iterator; `__next__` returns the next value or raises `StopIteration`.
34. **How do you write a context manager with `contextlib`?** Use `@contextmanager` on a generator with `try/finally` around `yield`.
35. **What is `ExitStack` for?** Managing a dynamic number of context managers, closing them in LIFO order.
36. **Difference between `asyncio.gather` and `TaskGroup`?** `TaskGroup` cancels siblings on failure and scopes task lifetimes; `gather` returns a future and does not cancel by default.
37. **What happens when you call an `async def` function without await?** It returns a coroutine object that never runs; a `RuntimeWarning` is emitted.
38. **How does cancellation work in asyncio?** `task.cancel()` raises `CancelledError` at the current await; code should clean up and re-raise.
39. **What is backpressure and how do you get it in asyncio?** Bounding producer speed; use `asyncio.Queue(maxsize=n)` so `put` suspends when full.
40. **What is a data descriptor?** An object defining `__set__` or `__delete__`; it overrides instance `__dict__` lookups.
41. **How does `property` work?** It is a data descriptor that calls the getter and setter functions.
42. **What is `__slots__`?** A declaration that replaces the per-instance `__dict__` with fixed attribute storage, reducing memory.
43. **What does `dataclass(frozen=True)` give you?** Immutable instances, a generated `__hash__`, and `FrozenInstanceError` on assignment.
44. **Dataclass vs NamedTuple?** Dataclasses are mutable by default, support methods and inheritance; NamedTuples are immutable tuples.
45. **What is `__post_init__` for?** Validation and computed fields after the generated `__init__`.
46. **What is structural typing?** Compatibility based on shape (methods), as implemented by `typing.Protocol`.
47. **What is `runtime_checkable` and what are its limits?** It enables `isinstance` on protocols but checks only method presence, not signatures.
48. **What is a TypeVar?** A placeholder type for generic functions and classes, linking input and output types.
49. **What is ParamSpec for?** Preserving the parameter signature of a callable, essential for typed decorators.
50. **What is `TypedDict`?** A dict type with specific keys and value types, checked statically.
51. **mypy vs pyright?** Both static checkers; pyright is faster and aligned with Pylance; mypy has a long plugin history.
52. **What does `__init_subclass__` do?** A hook called when a subclass is created, a simpler alternative to metaclasses for registries.
53. **What is a metaclass?** The class of a class; it controls class creation through `__new__`, `__init__`, and `__call__`.
54. **How do you make a class a singleton?** A metaclass overriding `__call__`, a decorator, or a module-level instance.
55. **How does Python resolve method names in multiple inheritance?** C3 linearization, exposed via `Class.__mro__`.
56. **What is `super()` for?** Delegating to the next class in the MRO, enabling cooperative multiple inheritance.
57. **What is the difference between `copy`, `deepcopy`, and pickling?** `copy` and `deepcopy` duplicate in memory; pickling serializes to bytes.
58. **Why is pickle unsafe for untrusted data?** Unpickling can execute arbitrary code via `__reduce__`.
59. **What is a memory-efficient way to process a large file?** Iterate lines lazily (`for line in f`) or use generators.
60. **How do `itertools.groupby` and `sorted` interact?** `groupby` groups consecutive equal keys, so sort first.
61. **How do you profile a Python program?** `cProfile` for deterministic profiles, `py-spy` for sampling without code changes.
62. **Why is `"".join(parts)` faster than repeated `+=`?** It allocates once; repeated concatenation can copy the string each time.
63. **What is `lru_cache` and its pitfall?** Memoization decorator; unbounded or keyed on mutable/unhashable arguments causes issues or leaks.
64. **What is the difference between `asyncio.sleep` and `time.sleep`?** The former yields to the loop; the latter blocks the thread.
65. **How do you run blocking code from async code?** `asyncio.to_thread` or `loop.run_in_executor`.

## Advanced (30)

66. **Describe CPython's compilation pipeline.** Tokenizer, PEG parser to AST, compiler to code objects with bytecode, and execution in the eval loop with frames.
67. **What is a frame and what does it contain?** An activation record holding locals, the value stack, instruction pointer, and a reference to the code object.
68. **What is the import system's lookup order?** `sys.modules` cache, then `sys.meta_path` finders, path finders over `sys.path`, loader executes module once.
69. **How can you avoid circular import failures?** Import modules rather than names, move imports into functions, use `TYPE_CHECKING`, or restructure dependencies.
70. **Explain pymalloc.** CPython's allocator for small objects using pools and arenas, reducing system malloc overhead; memory may not return to the OS.
71. **What are interned strings and when do they matter?** Shared string objects for identifiers; `sys.intern` helps for many repeated keys and speeds dict lookups.
72. **What changed with per-interpreter GIL (PEP 684)?** Sub-interpreters can have independent GILs, enabling parallelism within one process with isolation.
73. **What is PEP 703 and its status?** Making the GIL optional via a free-threaded build; experimental in 3.13, officially supported but optional in 3.14.
74. **What are the risks of free-threaded Python?** Data races become possible in code that relied on the GIL; need explicit locks or thread-safe structures and C extensions must be audited.
75. **How do generational GC thresholds work?** Gen-0 collects after threshold allocations; survivors promote to older generations collected less often.
76. **How do you reduce GC pause times in a long-running server?** `gc.freeze()` after warmup, reduce cycles, tune thresholds with measurement.
77. **What is a weak reference and when do you use it?** A reference that does not keep the object alive; used in caches and observer registries.
78. **Explain the descriptor lookup order for `obj.attr`.** Data descriptors on the type first, then instance `__dict__`, then non-data descriptors or class attributes.
79. **How does `__set_name__` help?** It tells a descriptor its attribute name at class creation, allowing private storage names.
80. **How do `classmethod` and `staticmethod` differ?** `classmethod` receives the class as first arg; `staticmethod` receives nothing special.
81. **Why might `functools.cached_property` be unsafe with `__slots__`?** It needs an instance `__dict__` to store the cached value unless the class includes `__dict__` in slots.
82. **How would you design a plugin system?** `__init_subclass__` or entry points (`importlib.metadata`), a registry dict, and a Protocol for the interface.
83. **How does `async with` differ from `with`?** It calls `__aenter__` and `__aexit__`, both awaitable, allowing async resource management.
84. **Explain how an async generator works.** `async def` with `yield`, consumed with `async for`; enables streaming I/O.
85. **How do you limit concurrency in asyncio?** `asyncio.Semaphore` around the operation, or a fixed number of worker tasks reading a queue.
86. **What are the pitfalls of `asyncio.shield`?** The inner task continues after outer cancellation, which can leak work if not tracked.
87. **Why does `ProcessPoolExecutor` need `if __name__ == "__main__"`?** Under spawn, child processes re-import the main module; without the guard, they would recursively spawn.
88. **What is the cost of pickling in multiprocessing?** Serialization and copying across processes; large arguments dominate time, so share memory or load data in workers.
89. **How do you share large NumPy arrays across processes?** `multiprocessing.shared_memory` with `np.ndarray(buffer=shm.buf)`.
90. **Why is `Pydantic v2` faster than v1?** Validation core rewritten in Rust (pydantic-core).
91. **How does FastAPI's dependency injection cache work?** Dependencies with the same callable are resolved once per request unless `use_cache=False`.
92. **What happens if you do blocking I/O in a FastAPI `async def` endpoint?** It blocks the event loop, stalling all requests on that worker.
93. **How do you fix the N+1 problem in Django?** `select_related` for forward FKs, `prefetch_related` for reverse/M2M, and verify with query counts.
94. **When would you use `prefetch_related` instead of `select_related`?** For many-valued relations, which would explode rows with a JOIN.
95. **How do you handle a race condition in Django writes?** `transaction.atomic` with `select_for_update`, or optimistic locking with version fields.
96. **Why should you not make external HTTP calls inside a DB transaction?** It holds locks and connections for the duration of the network call, increasing contention and timeouts.
97. **How do you run Flask in production?** Behind gunicorn or uWSGI with multiple workers, reverse proxy, and an application factory.
98. **What is the difference between WSGI and ASGI?** WSGI is synchronous request/response; ASGI supports async, WebSockets, and long-lived connections.
99. **Explain `__reduce__` and its role in pickling.** It tells pickle how to reconstruct an object; customising it controls serialization.
100. **How do `__enter__` exceptions propagate?** Returning a truthy value from `__exit__` suppresses the exception; returning falsy re-raises.

## Architect (15)

101. **How would you design a high-throughput I/O service in Python?** Async server (ASGI), connection pooling, bounded queues for backpressure, timeouts on every call, horizontal scaling, and observability.
102. **How would you scale CPU-bound work?** Process pool or distributed workers (Celery, Ray, Dask), batching, native extensions for hot paths, and measured profiling.
103. **Design a rate-limited client for a third-party API.** Token bucket, retries with jittered backoff, `Retry-After` support, circuit breaker, idempotency keys, and metrics.
104. **How would you migrate a large Django app with zero downtime?** Expand-contract migrations, backward-compatible code deploys, batched backfills, feature flags.
105. **How would you decide between microservices and a modular monolith in Python?** Based on team boundaries, deployment independence, and data ownership; default to a modular monolith and extract along seams.
106. **How do you guarantee exactly-once processing?** You generally cannot; design for at-least-once delivery with idempotent consumers and deduplication keys.
107. **What would you monitor in a Python service?** Request latency percentiles, error rates, event loop lag, GC pauses, memory RSS, DB pool saturation, queue depth.
108. **How do you approach memory leaks in production?** Track with `tracemalloc` or `objgraph`, look for growing caches, unbounded lists, reference cycles with `__del__`, and global registries.
109. **How do you structure a large Python codebase?** Layered packages (domain, services, adapters), dependency inversion with Protocols, explicit composition root, and strict typing.
110. **What is your strategy for testing async code?** `pytest-asyncio`, injected clocks, deterministic task scheduling, and contract tests at boundaries.
111. **How do you choose between FastAPI, Django, and Flask?** FastAPI for async APIs with typing; Django for full-stack apps with ORM and admin; Flask for small or flexible services.
112. **How do you secure a Python web service?** Input validation (Pydantic), parameterized queries, dependency scanning, secrets from a vault, least-privilege IAM, and no pickle from untrusted sources.
113. **What is your plan when the GIL becomes a bottleneck?** Profile first; move CPU hot paths to processes or native code; evaluate free-threaded builds with thorough concurrency testing.
114. **How do you handle schema evolution for serialized data?** Versioned schemas, additive changes, default values, and tolerant readers.
115. **How would you design graceful shutdown for an async worker?** Stop accepting new work, drain the queue with a deadline, cancel remaining tasks, close pools, and log outcomes.

