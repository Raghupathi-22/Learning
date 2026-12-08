# Design Patterns in Python — Interview Guide

> Companion code: [`examples/design_patterns_examples.py`](examples/design_patterns_examples.py) (standard library only, run with `python design_patterns_examples.py`).

## 1. Principles first

Python's dynamic typing, first-class functions, modules, and generators remove the need for many classic GoF class hierarchies. Good answers say **"this pattern is often a function, a module, or a protocol in Python"**.

```mermaid
flowchart LR
    subgraph Classic GoF
        A[Abstract class] --> B[Concrete classes]
        C[Visitor / Strategy objects]
    end
    subgraph Pythonic equivalent
        D[Protocol / duck typing]
        E[First-class functions]
        F[Modules as singletons]
        G[Generators as iterators]
        H[Decorators / __getattr__]
    end
    A -. replaced by .-> D
    C -. replaced by .-> E
```

## 2. Pattern catalogue

| Pattern | Category | Pythonic form | Typical use |
|---|---|---|---|
| Singleton | Creational | Module-level instance; metaclass for lazy | Config, connection pool |
| Factory Method / Registry | Creational | Dict of callables | Plugin selection |
| Builder | Creational | Fluent class or keyword args / dataclass | Complex request objects |
| Strategy | Behavioral | Pass a function | Pricing, sorting keys, retry policy |
| Observer | Behavioral | Callback list / event bus | UI events, domain events |
| Decorator | Structural | `@decorator` or wrapper object | Logging, caching, auth |
| Adapter | Structural | Wrapper class | Integrating legacy APIs |
| Command | Behavioral | Callable object or `functools.partial` | Undo/redo, task queues |
| Iterator | Behavioral | Generator function / `__iter__` | Streaming data |
| State | Behavioral | Objects per state, or dict of transitions | Order lifecycle, TCP-like flows |
| Template Method | Behavioral | Base class with hook methods | Report generation, pipelines |
| Proxy | Structural | `__getattr__`, descriptors | Lazy loading, access control, logging |
| Repository | Architectural | Protocol + in-memory/SQL classes | Persistence abstraction |
| Unit of Work | Architectural | Context manager | Atomic multi-entity changes |
| Dependency Injection | Architectural | Constructor parameters | Testability, swapping implementations |
| Circuit Breaker | Resilience | Class with states and clock | Calls to flaky remote services |

## 3. Diagrams for key patterns

### Strategy and Template Method
```mermaid
classDiagram
    class Checkout {
        +pay(amount, strategy)
    }
    class PricingStrategy {
        <<callable>>
        +__call__(amount) float
    }
    Checkout ..> PricingStrategy : uses
    class DataReport {
        +generate() str
        +header() str
        +body()* str
        +footer() str
    }
    DataReport <|-- SalesReport
```

### Observer
```mermaid
sequenceDiagram
    participant Pub as Publisher (EventBus)
    participant A as Handler A
    participant B as Handler B
    A->>Pub: subscribe("order", handlerA)
    B->>Pub: subscribe("order", handlerB)
    Pub->>A: publish("order", payload)
    Pub->>B: publish("order", payload)
```

### State machine (Order)
```mermaid
stateDiagram-v2
    [*] --> Pending
    Pending --> Shipped: advance()
    Shipped --> Delivered: advance()
    Delivered --> [*]
```

### Proxy with lazy loading
```mermaid
sequenceDiagram
    participant Client
    participant Proxy
    participant Real as ExpensiveService
    Client->>Proxy: compute(4)
    Note over Proxy: __getattr__ fires (attribute not on proxy)
    Proxy->>Real: create on first use
    Proxy->>Real: compute(4)
    Real-->>Client: 40
```

### Circuit Breaker
```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> OPEN: failures >= threshold
    OPEN --> HALF_OPEN: reset timeout elapsed
    HALF_OPEN --> CLOSED: trial call succeeds
    HALF_OPEN --> OPEN: trial call fails
```

### Unit of Work + Repository
```mermaid
flowchart LR
    S[Service] --> UoW[UnitOfWork]
    UoW -- register_new --> Pending[(pending list)]
    UoW -- commit --> R[Repository]
    UoW -- exception --> RB[rollback: discard pending]
    R --> Store[(Storage)]
```

## 4. SOLID in Python

| Principle | Python expression | Example in file |
|---|---|---|
| **S**ingle responsibility | Small classes/functions with one reason to change | `ReportService` only orchestrates |
| **O**pen/closed | Add behavior via new registry entries or functions | `_NOTIFIERS` dict, Strategy callables |
| **L**iskov substitution | Subtypes honor the protocol's contract | Any `Notifier` works, incl. `UppercaseNotifier` |
| **I**nterface segregation | Narrow `Protocol`s | `ReportStore` has only `save`/`load` |
| **D**ependency inversion | Depend on Protocols; inject concrete objects | `ReportService(store)` |

## 5. Best practices

1. Reach for a function before a class; use a class when state or multiple methods are needed.
2. Use `typing.Protocol` for structural interfaces instead of heavy ABC hierarchies.
3. Prefer dependency injection over module-level globals for testability.
4. Use `functools.wraps` in every decorator to preserve metadata.
5. Keep singletons explicit and testable; a module instance can be reset or injected.
6. Put retries, timeouts, and circuit breakers at the boundary of remote calls.
7. Use context managers for Unit of Work and resource-like patterns.
8. Inject clocks (`clock=time.monotonic`) so time-dependent logic is deterministic in tests.

## 6. Anti-patterns

| Anti-pattern | Why it is a problem in Python | Pythonic alternative |
|---|---|---|
| Java-style `AbstractStrategyFactoryBuilder` hierarchies | Ceremony without benefit | Functions, dicts, dataclasses |
| Singleton via global mutable state with no reset | Hidden coupling, flaky tests | Module instance + DI |
| Overusing metaclasses for simple cases | Hard to read and debug | Module-level instance or `functools.cache` factory |
| Decorators without `functools.wraps` | Breaks introspection and docs | Always wrap |
| `__getattr__` proxy that swallows typos | Silent `None`/errors | Raise `AttributeError` for unknown names, log access |
| Repository exposing ORM query objects | Leaks persistence details | Return domain objects |
| Retrying every failure forever | Cascading outages | Circuit breaker + bounded retries |

## 7. Indicative benchmark

Design patterns are about structure, not raw speed, so the relevant measurement is **call overhead of wrapper-based patterns**. A microbenchmark is not included in the example file; to measure yourself:

**Methodology (suggested)**
- Use `timeit.repeat(stmt, number=1_000_000, repeat=5)` and take the minimum.
- Compare: direct function call vs `@logged`-style decorator vs `UppercaseNotifier` object wrapper vs `CircuitBreaker.call` (closed state) vs `LazyLoggingProxy` attribute access.
- Report per-call nanoseconds and the ratio to the direct call. Run on the same machine with the same interpreter; avoid laptop power-saving modes.

**Expected shape (indicative, not measured here)**
- A plain function-level decorator adds one extra Python frame: typically a small constant overhead (tens of ns on modern CPython).
- `__getattr__` proxies cost more than direct attribute access because normal lookup fails first, then Python calls the hook.
- Circuit breaker adds a time read and a few attribute checks per call.

## 8. Frequently asked questions

**Q: Is Singleton an anti-pattern?**
A: The pattern is often overused. Prefer a module-level instance injected where needed; use a metaclass only when lazy, controlled construction is required.

**Q: Why no "abstract factory" in Python?**
A: A dict of callables or a function returning objects does the same job with less code.

**Q: `@decorator` vs wrapper object: which is the Decorator pattern?**
A: Both implement the idea of adding behavior transparently. Function decorators wrap callables; object decorators wrap instances that share an interface.

**Q: Does Python have `Observer` built in?**
A: Not as a class, but `weakref` callbacks, `signal` libraries, and `asyncio.Event` cover similar needs.

**Q: How does `Protocol` differ from `ABC`?**
A: `Protocol` is structural (static duck typing) and needs no inheritance; `ABC` is nominal and enforces subclassing at runtime.

## 9. References

- Gamma, Helm, Johnson, Vlissides, *Design Patterns: Elements of Reusable Object-Oriented Software* (GoF, 1994)
- Robert C. Martin, *Clean Architecture* (SOLID, boundaries)
- Martin Fowler, *Patterns of Enterprise Application Architecture* (Repository, Unit of Work)
- Michael Nygard, *Release It!* (Circuit Breaker)
- Python docs: [typing.Protocol](https://docs.python.org/3/library/typing.html#typing.Protocol), [functools](https://docs.python.org/3/library/functools.html), [abc](https://docs.python.org/3/library/abc.html)
- Brandon Rhodes, "The Composition Over Inheritance" talks; Raymond Hettinger, "Python's Class Development Toolkit"

## 10. Interview questions

### Basic

1. **What is a design pattern?**
   A reusable solution template for a recurring design problem.
2. **Name the three GoF categories.**
   Creational, structural, behavioral.
3. **How is Singleton usually implemented in Python?**
   A module-level instance, or a metaclass that caches the instance.
4. **What is the Factory pattern?**
   A function or method that creates objects without exposing the concrete class to the caller.
5. **What does a Builder solve?**
   Constructing complex objects step by step, avoiding long constructors with many optional parameters.
6. **What is Strategy?**
   Encapsulating interchangeable algorithms behind a common call; in Python, often just passing a function.
7. **What is a decorator in Python and how does it relate to the Decorator pattern?**
   A `@` syntax wrapper that adds behavior to a callable; it implements the Decorator idea of composing behavior.
8. **What is an Adapter?**
   A wrapper that converts one interface into another expected by the client.
9. **What is Observer?**
   Subscribers register with a subject and are notified on state changes.
10. **What is Dependency Injection?**
    Supplying a component's dependencies from outside, usually through constructor parameters.
11. **What does SOLID stand for?**
    Single responsibility, Open/closed, Liskov substitution, Interface segregation, Dependency inversion.
12. **What is a Repository?**
    An abstraction that presents persistence as an in-memory collection of domain objects.

### Intermediate

13. **Why are many GoF patterns "invisible" in Python?**
    First-class functions, modules, generators, and duck typing replace many class hierarchies.
14. **Compare a metaclass-based Singleton with a module-level singleton.**
    Metaclass: controlled lazy creation, works for classes; module: simpler, import-time creation, easier to mock via DI.
15. **Why use `functools.wraps` in decorators?**
    It copies `__name__`, `__doc__`, and other metadata so the wrapped function remains introspectable.
16. **How does `__getattr__` differ from `__getattribute__`?**
    `__getattr__` is called only when normal lookup fails; `__getattribute__` runs for every access and is easier to misuse.
17. **Explain Template Method with an example.**
    A base class defines an algorithm skeleton that calls overridable hooks; subclasses customize steps without changing the flow.
18. **What is the State pattern and how does it differ from Strategy?**
    State objects change the context's behavior as its internal state changes, often transitioning themselves; Strategy is chosen by the client and usually stays fixed.
19. **Describe Unit of Work.**
    Tracks changes to entities during a business operation and commits or rolls them back atomically.
20. **What is a Protocol and why use it?**
    A structural type describing required methods; enables static checking without inheritance coupling.
21. **How would you implement Command with undo?**
    Each command has `execute` and `undo`; a history stack records executed commands.
22. **Why prefer composition over inheritance?**
    It avoids fragile base classes and lets behavior be combined at runtime.
23. **What is the Liskov substitution principle violation most common in Python?**
    Overridden methods that tighten preconditions or change return types, breaking callers that accept the base type.
24. **How does a generator implement the Iterator pattern?**
    The function yields values lazily; Python's iteration protocol calls `__next__` implicitly.

### Advanced

25. **Implement a Circuit Breaker and explain its states.**
    CLOSED passes calls and counts failures; OPEN fails fast; HALF_OPEN allows a trial call after a cool-down. Success closes it; failure reopens.
26. **Why inject a clock into a Circuit Breaker?**
    Tests can advance time deterministically instead of sleeping.
27. **How do you make a Proxy transparent to type checkers?**
    Implement the same Protocol, or use `typing.cast`; `__getattr__` proxies are dynamic and not visible to type checkers.
28. **When is a Decorator stack problematic?**
    Order matters (e.g., caching outside authentication leaks results); decorators hide signatures unless `wraps` and `ParamSpec` typing are used.
29. **Explain how `functools.singledispatch` relates to Visitor.**
    It dispatches on the runtime type of the first argument, offering Visitor-like extensibility without modifying classes.
30. **Describe the Repository vs Active Record trade-off.**
    Repository separates domain from persistence and eases testing; Active Record couples them, reducing ceremony for simple CRUD.
31. **How do you avoid a "God object" when applying Facade?**
    Keep facades thin, delegate to focused services, and split by use case rather than by layer.
32. **What are the risks of a global Singleton in concurrent code?**
    Shared mutable state needs locks; lazy initialization may race without a lock or `functools.cache`-style guard.

### Architect

33. **Design the persistence layer for an order system with Unit of Work and Repository.**
    Repositories per aggregate, a UoW per request that tracks new/dirty entities and flushes in one transaction, events published after commit (outbox pattern), and interfaces injected into services.
34. **How would you add resilience to a payment gateway client?**
    Timeouts, bounded retries with jittered exponential backoff for idempotent calls, a circuit breaker per dependency, bulkheads via separate pools, and idempotency keys.
35. **Compare plugin architectures: Factory registry vs entry points.**
    Registry: simple, explicit, in-process. Entry points (`importlib.metadata`): decoupled third-party plugins discovered at install time; requires versioning and validation.
36. **How would you apply Strategy to a pricing engine with hundreds of rules?**
    Model rules as composable callables or a rule table, order them deterministically, cache compiled rules, and expose a versioned configuration rather than code changes.
37. **Explain how you would evolve a monolith's Observer-based events into reliable integration.**
    Move from in-process callbacks to a durable outbox and message broker, make consumers idempotent, add schema versioning, and monitor lag.
38. **What trade-offs do you consider when choosing between inheritance-based and protocol-based designs for a large library?**
    Protocols allow third-party types to conform without inheritance and ease gradual adoption; inheritance offers shared implementation and runtime checks. Mix both and document contracts.
39. **How would you test code that uses a Singleton-based configuration?**
    Inject the configuration instead, or provide a reset/override fixture; avoid global monkey patching where possible.
40. **How do you decide when a pattern is over-engineering?**
    When the variability it addresses does not exist yet, when it adds indirection without a second implementation, or when a function would suffice. Start simple and refactor when a second use case appears.
