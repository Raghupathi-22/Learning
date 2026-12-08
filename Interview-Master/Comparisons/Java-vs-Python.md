# Java vs Python

> **Benchmark disclaimer.** All performance and memory numbers in this document are **INDICATIVE ONLY**. They are order-of-magnitude ranges from general experience, not measurements from this repository. Methodology for reproducing them: same algorithm in both languages, same hardware, warm-up runs discarded, median of 5 runs, Java with JIT warm and fixed `-Xms`/`-Xmx`, CPython 3.12/3.13 default build, and `perf`/`tracemalloc` for memory. Results vary widely by workload.

## Overview

| Dimension | Java (JDK 21/26) | Python (CPython 3.12/3.13) |
|---|---|---|
| Typing | Static, checked at compile time | Dynamic; optional type hints checked by external tools (mypy, pyright) |
| Execution | Bytecode on JVM with JIT (C1/C2, Graal optional) | Bytecode interpreted by CPython; C extensions for hot code |
| Threads | Native OS threads plus virtual threads | OS threads gated by the GIL (free-threaded build is experimental) |
| Concurrency model | Threads, virtual threads, structured concurrency | Threads, `asyncio` event loop, multiprocessing |
| Memory | Generational GC (G1, ZGC) | Reference counting plus cyclic GC |

## Performance comparison (INDICATIVE)

| Workload | Java | Python | Typical ratio (Python/Java) |
|---|---|---|---|
| Tight numeric loop | JIT-compiled, near-C | Interpreted | 30x to 100x slower |
| JSON parse, large payload | Jackson, SIMD-friendly | `json` stdlib (C) | 1x to 3x slower |
| Web request handling (I/O bound) | Virtual threads or Netty | asyncio or gunicorn workers | Similar when I/O bound |
| Startup time | 0.2-2 s (JVM) | 20-100 ms | Python starts faster |
| Data science (NumPy/pandas) | JVM libs less mature | C-backed libraries | Python wins by ecosystem |

Methodology note: JVM numbers exclude warm-up; Python numbers use CPython without JIT. Startup numbers include the full process.

## Memory model

| Aspect | Java | Python |
|---|---|---|
| Object header | Typically 12-16 bytes (compressed oops) | Typically 28-56 bytes per object |
| Primitive storage | `int` in arrays is 4 bytes unboxed | Every int is an object; use `array` or NumPy for compact storage |
| Garbage collection | Tracing, generational, concurrent | Reference counting, with cyclic GC for cycles |
| Heap control | `-Xms`, `-Xmx`, container-aware | Process-level; no heap cap by default |
| Memory overhead for small objects | Lower | Higher |

Indicative: a list of one million small integers uses several times more memory in CPython than an `int[]` in Java.

## Concurrency: GIL vs JVM threads

- **CPython GIL:** only one thread executes Python bytecode at a time. Threads help I/O waiting and C extensions that release the GIL, but not CPU-bound pure Python.
- **JVM threads:** true parallelism for CPU-bound work across cores.
- **Free-threaded CPython (PEP 703):** optional build in 3.13, experimental; behaviour and library support still evolving.

## Virtual threads vs asyncio

| Aspect | Java virtual threads (JEP 444, Java 21) | Python asyncio |
|---|---|---|
| Programming model | Blocking-style code | `async`/`await` with an event loop |
| Scheduling | JVM scheduler over carrier threads | Single-threaded event loop |
| CPU parallelism | Yes, across carriers | No (GIL); use processes |
| Colour of functions | None | `async` colours the call chain |
| Typical use | Blocking I/O at scale | Non-blocking I/O at scale |

## Use cases

- **Java:** large enterprise backends, high-throughput services, long-running JVM workloads, low-latency systems with ZGC.
- **Python:** data science, ML prototyping, automation, scripting, web APIs with FastAPI/Django, glue code.

## Type systems

| Aspect | Java | Python |
|---|---|---|
| Checking | Compile time, enforced | Runtime; hints are advisory |
| Generics | Erased at runtime | Hints only; not enforced |
| Null safety | Nullable by default; `Optional` idiom | `None` checks by convention; `Optional` in hints |
| Data types | Records, sealed types, pattern matching | `dataclasses`, `TypedDict`, `Literal`, `match` statement |
| Refactoring safety | Strong | Depends on tests and type checker |

## Ecosystem: Spring vs FastAPI, Django, Flask

| Concern | Spring (Boot) | FastAPI | Django | Flask |
|---|---|---|---|---|
| Style | Full framework, DI container | Async-first API framework | Full-stack batteries | Micro-framework |
| Typing | Java generics and annotations | Pydantic and type hints | Model-based | Optional |
| ORM | JPA/Hibernate, JDBC | SQLAlchemy | Django ORM | SQLAlchemy |
| Ops maturity | Very high | High | High | High |
| Typical enterprise use | Very common | Growing | Common for CRUD | Small services |

## Migration and interop checklist (Python to Java)

- [ ] Identify CPU-bound hot paths; those usually gain the most from Java.
- [ ] Map types: dataclass to record, `TypedDict` to record or Map, `Protocol` to interface.
- [ ] Replace `asyncio` gather with structured concurrency or virtual-thread executors.
- [ ] Decide on the ML/data stack; keep Python for model work and call it over gRPC or HTTP.
- [ ] Benchmark both versions with the same input data.

## Code diff examples

**Concurrent I/O**

```python
# Python: asyncio
async def load(ids):
    return await asyncio.gather(*(fetch(i) for i in ids))
```

```java
// Java 21: virtual threads
try (var ex = Executors.newVirtualThreadPerTaskExecutor()) {
    List<Future<String>> fs = ids.stream().map(i -> ex.submit(() -> fetch(i))).toList();
    // collect results
}
```

**Data class**

```python
@dataclass(frozen=True)
class Point:
    x: int
    y: int
```

```java
public record Point(int x, int y) {}
```

**Pattern matching**

```python
match shape:
    case Circle(radius=r):
        ...
```

```java
switch (shape) {
    case Circle(double r) -> ...;
    default -> ...;
}
```

## Architecture diagram

```mermaid
flowchart LR
    subgraph Py["Python service"]
        A1["asyncio loop"] --> A2["FastAPI"]
        A2 --> A3["C-extension libs"]
    end
    subgraph Jv["Java service"]
        B1["Virtual thread per request"] --> B2["Spring Boot"]
        B2 --> B3["JIT-compiled hot path"]
    end
    Client --> Py
    Client --> Jv
```

## Interview questions (30+)

**Basic**

1. What is the GIL? - A lock in CPython that lets only one thread run Python bytecode at a time.
2. Does Java have a GIL? - No; JVM threads run in parallel on multiple cores.
3. Is Python statically typed? - No; it is dynamically typed, with optional type hints.
4. What is `asyncio`? - A single-threaded event loop library for `async`/`await` I/O concurrency.
5. What is a virtual thread? - A lightweight JVM thread scheduled on carrier threads (JEP 444).
6. What is Spring Boot? - A Java framework that auto-configures a Spring application.
7. What is FastAPI? - A Python web framework that uses type hints and Pydantic for validation.
8. What does Django provide? - A full-stack framework with ORM, admin, and auth.
9. What is Flask? - A lightweight Python micro-framework.
10. Which language starts faster? - Usually Python for small apps; the JVM takes longer to start.

**Intermediate**

11. Why are CPU-bound Python threads slow? - The GIL serialises bytecode execution.
12. How do you get CPU parallelism in Python? - Use `multiprocessing`, C extensions that release the GIL, or the free-threaded build.
13. What is the Java equivalent of `dataclass(frozen=True)`? - A `record`.
14. How does Java generics erasure differ from Python hints? - Java erases generics at runtime but enforces them at compile time; Python hints are not enforced.
15. What is reference counting? - Each object tracks references and is freed when the count reaches zero.
16. Why does CPython need a cyclic GC? - Reference counting cannot free cycles on its own.
17. What is the cost of a Python `int`? - An object with a header, far heavier than a Java `int`.
18. How does the JIT help Java? - It compiles hot bytecode to native code.
19. Why is asyncio not a fit for CPU-bound code? - The event loop runs on one thread; CPU work blocks everything.
20. How does Pydantic compare with Bean Validation? - Pydantic validates at runtime from type hints; Bean Validation uses annotations.

**Advanced**

21. When would you choose asyncio over virtual threads? - When the ecosystem is async-native and the team is Python-first.
22. What is the risk of mixing blocking calls into asyncio? - It stalls the event loop for all requests.
23. How does JVM GC differ from reference counting for latency? - Tracing GC can pause; reference counting has predictable deallocation but cycle collection costs.
24. Why are NumPy operations fast in Python? - The heavy work happens in C, outside the interpreter loop.
25. How do you profile Python vs Java? - `py-spy`/`cProfile` for Python; JFR and async-profiler for Java.
26. What is the trade-off of free-threaded CPython? - Possible single-thread slowdown and library compatibility work.
27. How does memory per request compare? - Java virtual threads are small; Python objects carry larger per-object overhead.

**Architect**

28. How would you split a system between Python and Java? - Python for data and ML, Java for transactional services, connected by well-defined APIs.
29. How do you handle contracts across languages? - Use OpenAPI or protobuf schemas generated for both.
30. When do you pick Spring over FastAPI? - Large teams, strict DI, long-lived enterprise services, existing JVM ops.
31. When do you pick FastAPI over Spring? - Python-first teams, API services with ML integration, fast iteration.
32. How do you decide on a benchmark before choosing a language? - Use a representative workload and measure latency, throughput, and cost, not microbenchmarks alone.
