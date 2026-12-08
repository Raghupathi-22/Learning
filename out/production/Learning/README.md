# Interview-Master

A complete, self-study and interview-ready preparation repository for **senior / staff / architect level Java and Python engineers** (10+ years of experience) targeting companies such as Microsoft, Google, Amazon, Uber, Walmart, Salesforce, Oracle, JPMorgan, Goldman Sachs, Optum and Adobe.

```mermaid
flowchart LR
    A[Start] --> B{Role target}
    B -->|Java backend / Architect| C[Java/]
    B -->|Python / Data / Platform| D[Python/]
    B -->|Any| E[Comparisons/ + SystemDesign]
    C --> F[Version tracks Java8 -> Java26]
    C --> G[JVM, GC, Concurrency]
    C --> H[Design Patterns, System Design]
    D --> I[Python-Masterclass.md]
    D --> J[Concurrency, DS & Algo, Interview Q]
```

## Repository Structure

```text
Interview-Master/
├── Java/
│   ├── Java8/            Java8.md + examples/        (Lambdas, Streams, Optional, CompletableFuture ...)
│   ├── Java11/           Java11.md + examples/       (var in lambda, HttpClient, Files, JFR, ZGC intro ...)
│   ├── Java17/           Java17.md + examples/       (Records, Sealed, Pattern matching, Text blocks ...)
│   ├── Java21/           Java21.md + examples/       (Virtual threads, Scoped values, Sequenced collections ...)
│   ├── Java26/           Java26.md + examples/       (Finalized / Preview / Incubator features)
│   ├── Coding/           Java-Coding-Interview.md + examples/
│   ├── Multithreading/   Multithreading-Masterclass.md + examples/
│   ├── JVM/              JVM-Deep-Dive.md + examples/
│   ├── G1GC/             G1GC.md + examples/
│   ├── ZGC/              ZGC.md + examples/
│   ├── VirtualThreads/   VirtualThreads.md + examples/
│   ├── DesignPatterns/   DesignPatterns-Masterclass.md + examples/
│   ├── SystemDesign/     System-Design-Masterclass.md + examples/
│   └── InterviewQuestions/ Java-Interview-Questions.md
├── Python/
│   ├── Python-Masterclass.md
│   ├── CorePython/       CorePython.md + examples/
│   ├── AdvancedPython/   AdvancedPython.md + examples/
│   ├── AsyncIO/          AsyncIO.md + examples/
│   ├── Multithreading/   Multithreading.md + examples/
│   ├── Multiprocessing/  Multiprocessing.md + examples/
│   ├── DesignPatterns/   DesignPatterns.md + examples/
│   ├── DataStructures/   DataStructures.md + examples/
│   ├── Algorithms/       Algorithms.md + examples/
│   └── InterviewQuestions/ Python-Interview-Questions.md
├── Comparisons/
│   ├── Java8-vs11.md
│   ├── Java11-vs17.md
│   ├── Java17-vs21.md
│   ├── Java21-vs26.md
│   └── Java-vs-Python.md
├── Diagrams/             Mermaid sources and image placeholders (see Diagrams/README.md)
└── README.md
```

## How to Use This Repository

| You have | Start with |
|---|---|
| 2 weeks, need quick wins | Interview Strategy + Most Asked Questions below |
| 30 days | 30-day plan |
| 60 days | 60-day plan |
| 90 days (recommended for architect roles) | 90-day plan |

Every topic folder follows the same convention: a main markdown document plus an `examples/` folder of runnable code. Java examples are compilable with the Java version stated in their header comment; Python examples use the standard library only.

## Study Plan: 30 Days (Intensive Refresh)

| Day | Focus | Material |
|---|---|---|
| 1–3 | Java 8 features: lambdas, streams, Optional | `Java/Java8/Java8.md`, `Java8/examples` |
| 4–5 | CompletableFuture, date/time, parallel streams | `Java8.md`, `Comparisons/Java8-vs11.md` |
| 6–7 | Java 11 & 17: HttpClient, records, sealed, pattern matching | `Java11.md`, `Java17.md` |
| 8–9 | Java 21: virtual threads, sequenced collections, pattern switch | `Java21.md`, `VirtualThreads/VirtualThreads.md` |
| 10–12 | Multithreading masterclass and concurrency bugs | `Java/Multithreading/Multithreading-Masterclass.md` |
| 13–15 | JVM internals, GC (G1, ZGC), OOM analysis | `Java/JVM/JVM-Deep-Dive.md`, `G1GC.md`, `ZGC.md` |
| 16–18 | Design patterns and SOLID | `Java/DesignPatterns/DesignPatterns-Masterclass.md` |
| 19–21 | Coding: arrays, trees, graphs, DP | `Java/Coding/Java-Coding-Interview.md` |
| 22–24 | Python core + advanced (GIL, descriptors, metaclasses) | `Python/Python-Masterclass.md`, `CorePython`, `AdvancedPython` |
| 25–26 | AsyncIO, multiprocessing | `Python/AsyncIO`, `Python/Multiprocessing` |
| 27–28 | System design: rate limiter, Kafka, payments | `Java/SystemDesign/System-Design-Masterclass.md` |
| 29 | Question bank drill | `Java/InterviewQuestions`, `Python/InterviewQuestions` |
| 30 | Mock interview and review of weak areas | Revision Strategy below |

## Study Plan: 60 Days

| Week | Focus |
|---|---|
| 1 | Java 8 and 11 deep dive, code every example in `examples/` |
| 2 | Java 17 and 21, Comparisons files |
| 3 | Java 26 (finalized vs preview vs incubator), migration strategy |
| 4 | Multithreading, virtual threads, structured concurrency |
| 5 | JVM, G1GC, ZGC, Shenandoah, memory leaks, heap dumps |
| 6 | Design patterns (GoF, microservice, resilience) |
| 7 | System design part 1: URL shortener, rate limiter, cache, Kafka |
| 8 | System design part 2: WhatsApp, Uber, Netflix, YouTube, payments, inventory, search |
| 9 | Python masterclass: internals, GIL, descriptors, metaclasses |
| 10 | Python concurrency: asyncio, threading, multiprocessing |
| 11 | Python frameworks (FastAPI, Django, Flask) and DS/Algo in Python |
| 12 | Coding practice (Java and Python), mock interviews |
| 13–15 | Question banks, weak-area drilling, behavioral stories |
| 16 | Final review and mock loops |

## Study Plan: 90 Days (Recommended)

| Phase | Days | Outcome |
|---|---|---|
| Foundations | 1–20 | Java 8 → 26 fluency; Python core and advanced |
| Runtime depth | 21–35 | JVM, GC selection, virtual threads, concurrency bugs, heap dump analysis |
| Coding | 36–50 | 40+ Java problems and 30+ Python algorithm problems written from memory |
| Architecture | 51–70 | Design patterns, microservice patterns (Saga, Outbox, CQRS), all system design topics with written designs |
| Production | 71–80 | Build one service end-to-end (Java + Python) using patterns from this repo |
| Interview loop | 81–90 | Timed mock interviews, 500-question drill, behavioral (STAR) preparation |

## Senior Engineer Roadmap

1. **Language mastery**: Java 8–21 idioms (streams, records, sealed types, pattern matching); Python generators, descriptors, typing.
2. **Runtime literacy**: class loading, JIT, escape analysis, GC selection (G1 default, ZGC for latency, Shenandoah), virtual threads.
3. **Concurrency**: happens-before, `java.util.concurrent`, structured concurrency, asyncio vs threads vs processes.
4. **Data and performance**: complexities, cache-friendly design, profiling (JFR, async-profiler, py-spy).
5. **Distributed systems**: consistency, idempotency, retries, sagas, outbox, partitioning, replication.
6. **Delivery**: CI/CD, observability (metrics, logs, traces), incident response, on-call practices.

## Architect Roadmap

1. Architecture styles: monolith, modular monolith, microservices, event-driven, serverless; when each fits.
2. Non-functional requirements: availability targets, latency budgets, RPO/RTO, cost modelling.
3. Data architecture: OLTP vs OLAP, polyglot persistence, CDC, event sourcing trade-offs.
4. Platform: service mesh, API gateway, feature flags, multi-region deployment.
5. Governance: ADRs (Architecture Decision Records), security by design, threat modelling.
6. Leadership: influencing without authority, technical roadmaps, mentoring, migration programmes (Java 8 → 21 and Python 2 → 3 style).

Recommended reading: *Designing Data-Intensive Applications* (Kleppmann), *Release It!* (Nygard), *Java Concurrency in Practice* (Goetz), *Effective Java* (Bloch), *Fluent Python* (Ramalho), *Building Microservices* (Newman).

## Interview Strategy

1. **Clarify before coding or designing**: restate requirements, ask about scale, latency, consistency and failure expectations.
2. **Think out loud**: state trade-offs and alternatives; senior interviewers grade reasoning more than syntax.
3. **Estimate**: use back-of-envelope math (QPS, storage, bandwidth) in every system design round.
4. **Know the failure modes**: for every component, name how it fails and how you detect and recover.
5. **Use STAR for behavioral rounds**: Situation, Task, Action, Result, with measurable outcomes.
6. **Close with a summary**: summarize the design, its risks, and what you would do next with more time.

### Company-Specific Emphasis

| Company | Emphasis |
|---|---|
| Google / Microsoft | Algorithms, system design depth, scalability trade-offs |
| Amazon | Leadership principles (behavioral), distributed systems, operational excellence |
| Uber / Netflix | Real-time systems, geo indexing, streaming, resilience |
| Goldman Sachs / JPMorgan | Concurrency, low latency, correctness, JVM tuning |
| Walmart / Optum / Salesforce | Enterprise Java, Spring, integration patterns, data consistency |
| Oracle / Adobe | Core Java internals, JVM, database design |

## Revision Strategy

- **Spaced repetition**: revisit each topic at day 1, 3, 7, 14 and 30.
- **Teach-back**: explain each design pattern and each GC in two minutes without notes.
- **Code from memory**: rewrite one example from every `examples/` folder without looking.
- **One-page cheat sheets**: keep a personal page per topic built from the tables in each document.
- **Mistake log**: record every question you missed and re-answer it after 3 days.

## Most Asked Questions

1. Explain the Java memory model and happens-before. (`Java/Multithreading`)
2. How does G1 differ from ZGC and Shenandoah? When would you choose each? (`Java/JVM`, `Java/G1GC`, `Java/ZGC`)
3. What are virtual threads and when should you not use them? (`Java/VirtualThreads`)
4. How do you diagnose a memory leak in production? (`Java/JVM` — OOM analysis)
5. What is the difference between `CompletableFuture` and structured concurrency? (`Java/Multithreading`)
6. Explain the Python GIL and how you work around it. (`Python/Python-Masterclass.md`)
7. asyncio vs threads vs processes: which and why? (`Python/AsyncIO`, `Python/Multiprocessing`)
8. Design a rate limiter. (`Java/SystemDesign`)
9. Design a distributed cache. (`Java/SystemDesign`)
10. How do you guarantee exactly-once processing with Kafka? (`Java/SystemDesign`)
11. Explain the Saga and Transactional Outbox patterns. (`Java/DesignPatterns`)
12. Explain the Circuit Breaker state machine and its parameters. (`Java/DesignPatterns`)
13. What changed between Java 8 and Java 21 that affects your code daily? (`Comparisons/Java8-vs11.md` ... `Java21-vs26.md`)
14. How do `HashMap` and `ConcurrentHashMap` work internally? (`Java/Multithreading`, `Python/DataStructures`)
15. What is escape analysis and when does it help? (`Java/JVM`)

## Top 500 Interview Questions

The 500-question bank is distributed across the question files; each file is numbered continuously so you can track progress.

| Bank | File | Focus |
|---|---|---|
| Java | `Java/InterviewQuestions/Java-Interview-Questions.md` | Core, collections, concurrency, JVM, Spring, Java 8–21 |
| Java versions | `Java/Java8` … `Java/Java26` (each version file has 100+ questions) | Version-specific depth |
| JVM / GC | `Java/JVM/JVM-Deep-Dive.md`, `Java/G1GC`, `Java/ZGC` | Runtime internals |
| Concurrency | `Java/Multithreading`, `Java/VirtualThreads`, `Python/Multithreading`, `Python/AsyncIO` | Concurrency |
| Design | `Java/DesignPatterns`, `Java/SystemDesign` | Architecture |
| Coding | `Java/Coding`, `Python/Algorithms`, `Python/DataStructures` | Algorithms |
| Python | `Python/Python-Masterclass.md`, `Python/InterviewQuestions` | Python internals and frameworks |

## Best Practices (Across Both Languages)

- Prefer immutability and value objects (records, frozen dataclasses).
- Make concurrency explicit: name thread pools, bound queues, set timeouts on every blocking call.
- Log with context (correlation IDs); never log secrets.
- Design for idempotency and retries with backoff and jitter.
- Measure before optimizing: JFR / async-profiler for Java, cProfile / py-spy for Python.

## Anti-Patterns

- Catching and swallowing exceptions; using `Exception` as control flow.
- Unbounded caches, queues and thread pools.
- Sharing mutable state across threads without a clear owner or lock order.
- Blocking calls inside `async def` functions or virtual-thread-unfriendly `synchronized` blocks around I/O.
- Distributed transactions across microservices (prefer saga).
- Premature microservices: splitting before domain boundaries are known.

## Migration Guides (Summary)

| From → To | Key steps |
|---|---|
| Java 8 → 11 | Modularize dependencies, replace `javax.xml.bind` and Nashorn usage, adopt `HttpClient` |
| Java 11 → 17 | Check strong encapsulation (`--add-opens`), adopt records and sealed types incrementally |
| Java 17 → 21 | Switch to virtual threads for blocking I/O services; re-benchmark; watch pinning |
| Java 21 → 26 | Review preview features before enabling; check removed APIs and deprecation warnings |
| Python 3.8 → 3.12+ | Update typing syntax (PEP 604, PEP 695), replace deprecated stdlib modules |

See `Comparisons/` for full tables.

## FAQ

**Q: Do I need to memorize every JEP?**
A: No. Know the motivation and trade-off for each major feature, and be able to show a small example.

**Q: Which language should I prepare first?**
A: For Java-heavy roles, do Java first. For data and platform roles, do Python first and then Java concurrency.

**Q: How accurate are the benchmark numbers?**
A: They are indicative only. Each document states its methodology; always re-measure on your own hardware using JMH (Java) or pyperf (Python).

**Q: Are the code examples production-ready?**
A: They are teaching examples written to be correct and realistic. Adapt error handling, configuration and observability for production use.

## References

- OpenJDK JEP index: https://openjdk.org/jeps/0
- Java SE API docs: https://docs.oracle.com/en/java/javase/
- Python documentation: https://docs.python.org/3/
- Python typing spec: https://typing.python.org/
- Martin Fowler, Microservices and Patterns: https://martinfowler.com/microservices/
- Microservices.io patterns: https://microservices.io/patterns/
- Brendan Gregg, Systems Performance: https://www.brendangregg.com/

## Screenshot Placeholders

Place JFR, heap dump, GC log and Grafana screenshots under `Diagrams/` and reference them from the relevant document. See `Diagrams/README.md`.

## Contributing

Each new topic must include a main markdown file, an `examples/` folder with compilable or runnable code, Mermaid diagrams, interview questions with answers, and references.
