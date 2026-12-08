# Python Interview Questions

A continuously numbered set of 150+ Python interview questions with concise answers. Questions are grouped into four tiers (Basic, Intermediate, Advanced, Architect) and cover language core, OOP, concurrency, memory, performance, web frameworks (Django, Flask, FastAPI), testing (pytest and mocks), and packaging.

Answers target CPython 3.12 to 3.14 unless noted.

## How to use this guide

```mermaid
flowchart LR
    A[Basic: syntax and core types] --> B[Intermediate: OOP, iterators, concurrency basics]
    B --> C[Advanced: memory, GIL, async internals, performance]
    C --> D[Architect: system design, trade-offs, operations]
```

| Tier | Expected depth | Typical roles |
|---|---|---|
| Basic | Explain what and why | Junior developer |
| Intermediate | Choose and compare | Mid-level developer |
| Advanced | Explain internals and debug | Senior engineer |
| Architect | Design and trade-off reasoning | Staff engineer, architect |

## Best practices for answering

- Lead with a one-sentence definition, then give a short example or trade-off.
- Mention the failure mode or anti-pattern when relevant.
- For performance questions, say how you would measure (`timeit`, `cProfile`, `tracemalloc`) before optimizing.

---

## Basic

### Language core

1. What is Python, and how does CPython differ from PyPy and Jython?
   CPython is the reference implementation in C. PyPy uses a JIT compiler and is often faster on long-running code. Jython runs on the JVM.
2. What is the difference between a list and a tuple?
   Lists are mutable and tuples are immutable. Tuples can be hashed if their items are hashable, so they can be dict keys.
3. What is the difference between `is` and `==`?
   `==` compares values. `is` compares identity (same object). Use `is` for `None` and sentinels.
4. What are mutable and immutable types in Python?
   Mutable: list, dict, set, bytearray. Immutable: int, float, str, tuple, frozenset, bytes.
5. What does `None` represent?
   The singleton null-like value returned by functions with no explicit return.
6. How does Python handle variable scope? Explain LEGB.
   Name lookup goes Local, Enclosing, Global, Built-in. `global` and `nonlocal` change where assignments bind.
7. What is a list comprehension, and how does it differ from a generator expression?
   A list comprehension builds the whole list. A generator expression is lazy and yields one item at a time.
8. What are `*args` and `**kwargs`?
   `*args` collects extra positional arguments into a tuple. `**kwargs` collects extra keyword arguments into a dict.
9. What is the difference between shallow and deep copy?
   `copy.copy` duplicates the outer container. `copy.deepcopy` recursively duplicates nested objects.
10. What does `pass` do?
    It is a no-op statement that fills a syntactic block.
11. What is truthiness in Python?
    Empty containers, zero numbers, `None`, and `False` are falsy. Most other objects are truthy. Objects can customize this with `__bool__` or `__len__`.
12. How do `for ... else` and `while ... else` work?
    The `else` block runs when the loop finishes without `break`.
13. What is string formatting? Compare f-strings, `str.format`, and `%`.
    F-strings (3.6+) are fastest and most readable. `str.format` is explicit. `%` is legacy.
14. What is the difference between `range` and a list?
    `range` is a lazy sequence with constant memory. A list stores every element.
15. What does `enumerate` return?
    Pairs of `(index, item)`. Use `start=` to change the starting index.
16. What does `zip` do, and what happens with unequal lengths?
    It pairs items from iterables. It stops at the shortest unless you use `itertools.zip_longest`.
17. What is the difference between `del`, `remove`, and `pop` on lists?
    `del` removes by index or slice. `remove` removes the first matching value. `pop` removes and returns by index.
18. How do you swap two variables in Python?
    `a, b = b, a`. It uses tuple packing and unpacking.
19. What is a docstring?
    A string literal as the first statement in a module, class, or function. It is stored in `__doc__` and used by `help()`.
20. What is PEP 8?
    The style guide for Python code: naming, indentation, line length, and whitespace.

### Data types and built-ins

21. How are dictionaries ordered?
    Since Python 3.7, dicts preserve insertion order as a language guarantee.
22. What are the requirements for a dict key?
    Keys must be hashable, meaning they have a `__hash__` that stays constant and an equality method consistent with it.
23. What is the difference between `dict.get` and `dict[key]`?
    `get` returns a default (or None) when the key is missing. `[]` raises `KeyError`.
24. What is a set, and what are typical uses?
    An unordered collection of unique hashable items. Used for membership tests and deduplication.
25. What is `frozenset`?
    An immutable set that can be used as a dict key or set member.
26. What are `int` and `float` precision limits?
    `int` has arbitrary precision. `float` is an IEEE 754 double, so `0.1 + 0.2 != 0.3`. Use `decimal` for exact decimal money arithmetic.
27. How do slices work?
    `seq[start:stop:step]` returns a new sequence. Negative indices count from the end. Slices copy lists.
28. What does `sorted` return compared to `list.sort`?
    `sorted` returns a new list. `list.sort` sorts in place and returns `None`.
29. What is the `key` argument in `sorted`?
    A function applied to each element to compute the sort key, for example `key=len` or `key=str.lower`.
30. What does `any` and `all` do?
    They return True if any or all elements are truthy. Both short-circuit.

### Functions and modules

31. What is a lambda?
    An anonymous single-expression function. Use named functions when the logic needs a name or more than one statement.
32. What is a default mutable argument trap?
    `def f(x=[])` shares one list across calls. Use `x=None` and create the list inside.
33. What is a module and what is a package?
    A module is a single `.py` file. A package is a directory of modules, usually with `__init__.py` (regular packages) or namespace packages without it.
34. What does `if __name__ == "__main__":` do?
    It runs code only when the file is executed directly, not when imported.
35. What is the difference between `import x` and `from x import y`?
    `import x` binds the module name. `from x import y` binds the names directly into the current namespace.
36. Where does Python look for modules?
    `sys.path`, which starts with the script directory, then `PYTHONPATH`, then the standard library and site-packages.
37. What is a virtual environment?
    An isolated Python environment with its own site-packages. Create one with `python -m venv .venv`.
38. What does `pip install -e .` do?
    It installs the project in editable mode so source changes take effect without reinstalling.
39. What are type hints, and do they enforce types at runtime?
    They are annotations for tools like mypy and pyright. CPython does not enforce them at runtime.
40. What is `*` in a function signature?
    A marker that makes following parameters keyword-only.

---

## Intermediate

### Language features

41. Explain decorators and show a simple example.
    A decorator is a callable that takes a function and returns a wrapper. `@decorator` is sugar for `f = decorator(f)`. Use `functools.wraps` to preserve metadata.
42. What is a closure?
    A nested function that captures variables from its enclosing scope. The captured variables remain alive as long as the closure does.
43. How do generators work?
    A function with `yield` returns a generator object. Each `next` resumes execution until the next `yield`. State is kept in the frame.
44. What is `yield from`?
    It delegates iteration to a sub-iterator and forwards `send` and `throw`. It flattens nested generators.
45. What is the iterator protocol?
    An object with `__iter__` returning itself and `__next__` returning the next item or raising `StopIteration`.
46. What is the difference between an iterable and an iterator?
    An iterable can produce an iterator through `__iter__`. An iterator is consumed once and is itself iterable.
47. What is a context manager?
    An object with `__enter__` and `__exit__`, used by `with`. It guarantees cleanup. You can also write one with `contextlib.contextmanager`.
48. What does `contextlib.suppress` do?
    It suppresses specified exceptions inside a `with` block.
49. How do `try`, `except`, `else`, and `finally` interact?
    `else` runs when no exception occurs. `finally` always runs, which is where cleanup goes.
50. What is exception chaining?
    `raise NewError from original` sets `__cause__`. Implicit chaining sets `__context__` when raising inside an except block.
51. What is the difference between `Exception` and `BaseException`?
    `BaseException` is the root. Things like `KeyboardInterrupt` and `SystemExit` derive from it directly. Catch `Exception` for normal errors.
52. How should you define custom exceptions?
    Subclass `Exception` (or a more specific base) and keep the hierarchy shallow and meaningful.
53. What are `functools.lru_cache` and `functools.cache`?
    Memoization decorators. `cache` is unbounded. `lru_cache(maxsize=...)` evicts least recently used entries. Arguments must be hashable.
54. What is `functools.partial`?
    It fixes some arguments of a callable and returns a new callable.
55. What does `itertools.groupby` require?
    Input sorted by the same key. It groups consecutive equal keys only.
56. What is `collections.defaultdict` used for?
    A dict that creates default values for missing keys, for example `defaultdict(list)` for grouping.
57. What is `collections.Counter`?
    A dict subclass for counting hashables. Supports `most_common`.
58. What is `dataclasses.dataclass`?
    A decorator that generates `__init__`, `__repr__`, and `__eq__` from annotated class attributes. Use `frozen=True` for immutability and `slots=True` (3.10+) for memory savings.
59. What is the difference between `@staticmethod`, `@classmethod`, and instance methods?
    Instance methods get `self`. Class methods get `cls` and are often used as alternate constructors. Static methods get neither.
60. What is `enum.Enum`?
    A set of named constants. Use `IntEnum` or `StrEnum` when values must behave like ints or strings.

### OOP

61. What is the difference between `__init__` and `__new__`?
    `__new__` creates the instance and `__init__` initializes it. `__new__` is used for immutable types or singletons.
62. What is method resolution order (MRO)?
    The order Python searches base classes, computed with C3 linearization. Inspect it with `Class.__mro__`.
63. What is `super()` and why use it?
    It delegates to the next class in the MRO. Use it instead of hard-coded base class calls for cooperative multiple inheritance.
64. What is the difference between `__str__` and `__repr__`?
    `__repr__` is unambiguous and for developers. `__str__` is readable and for end users. `print` uses `__str__`, and falls back to `__repr__`.
65. What are dunder (magic) methods? Name a few.
    Special methods like `__len__`, `__getitem__`, `__eq__`, `__hash__`, `__enter__`, `__call__`.
66. What are properties?
    Methods accessed like attributes using `@property`. Add a setter with `@x.setter`. Use them to add validation or computed attributes.
67. What is encapsulation in Python, and how is it enforced?
    Python uses conventions: `_name` for internal and `__name` for name mangling. It is not strictly enforced.
68. What is name mangling?
    `__attr` inside a class body becomes `_ClassName__attr`. It avoids accidental collisions in subclasses.
69. What is duck typing?
    Behavior matters more than type. If an object has the needed methods, it can be used.
70. What is an abstract base class?
    A class that cannot be instantiated and defines required methods via `abc.ABC` and `@abstractmethod`.
71. What is the difference between `isinstance` and `type(x) is`?
    `isinstance` respects inheritance and virtual subclasses through ABCs. `type(x) is` checks the exact type.
72. What is a `Protocol` in `typing`?
    A structural interface. Any class with matching methods satisfies it without inheritance.
73. What does `__slots__` do?
    It fixes the attributes an instance can have and removes the per-instance `__dict__`, saving memory.
74. What is composition over inheritance?
    Build behavior by holding other objects rather than subclassing. It reduces coupling and fragile base class problems.
75. What is monkey patching?
    Changing a module or class at runtime. Useful in tests but risky in production code.
76. What are descriptors?
    Objects defining `__get__`, `__set__`, or `__delete__`. Properties, methods, and `classmethod` are built on them.
77. What is `__call__`?
    It makes instances callable like functions.
78. What is `__eq__` without `__hash__`?
    Defining `__eq__` sets `__hash__` to None unless you define it, which makes instances unhashable.
79. What is the difference between a class attribute and an instance attribute?
    Class attributes are shared across instances. Instance attributes live in each instance's `__dict__`. Assigning through an instance creates a shadowing instance attribute.
80. What is `functools.total_ordering`?
    A class decorator that fills in comparison methods from `__eq__` and one ordering method.

### Iteration, comprehensions, and typing

81. What is `itertools.chain`?
    It concatenates several iterables lazily.
82. What is `itertools.islice`?
    A lazy slice of an iterator that does not support negative indices.
83. What is `itertools.product` versus `combinations`?
    `product` gives the Cartesian product with repetition allowed by option. `combinations` gives unordered subsets without repetition.
84. How do you flatten a nested list?
    Use `itertools.chain.from_iterable` or a nested comprehension.
85. What is `typing.Optional` and how is it written in modern Python?
    `Optional[X]` means `X | None`. Modern code uses `X | None` (3.10+).
86. What are generics in typing?
    Parameterized types such as `list[int]`, `dict[str, int]`. PEP 585 allows built-in generics from 3.9.
87. What is `TypeVar`?
    A placeholder for a type used in generic functions and classes.
88. What does `typing.TYPE_CHECKING` do?
    It is `False` at runtime and `True` for type checkers. Use it for imports needed only for annotations.
89. Why use `from __future__ import annotations`?
    It defers annotation evaluation, allowing forward references and reducing import-time cost.
90. What is `pathlib` and why prefer it over `os.path`?
    Object-oriented filesystem paths with operators like `/`. Cross-platform and readable.

### Concurrency basics

91. What is the Global Interpreter Lock (GIL)?
    A mutex in CPython that allows only one thread to execute Python bytecode at a time. It simplifies memory management but limits CPU-bound thread parallelism.
92. Do threads help with I/O-bound work in Python?
    Yes. The GIL is released during blocking I/O, so threads overlap waiting.
93. Do threads help with CPU-bound work?
    Not in the default build. Use multiprocessing or native extensions. Free-threaded builds (3.13t and later) can run threads in parallel.
94. What is `threading.Lock`?
    A mutual exclusion primitive. Use `with lock:` to acquire and release safely.
95. What is `threading.RLock`?
    A reentrant lock that the same thread can acquire multiple times.
96. What is a race condition?
    A bug where the outcome depends on thread timing, usually from unsynchronized shared state.
97. What is `queue.Queue` used for?
    Thread-safe FIFO for producer-consumer patterns.
98. What is `concurrent.futures.ThreadPoolExecutor`?
    A pool of worker threads that runs callables and returns `Future` objects.
99. What is `multiprocessing.Pool`?
    A pool of worker processes for parallel map-style work, bypassing the GIL.
100. What is `asyncio`?
    A library for cooperative concurrency using an event loop, coroutines (`async def`), and `await`. Suited to many concurrent I/O tasks.

---

## Advanced

### Memory and internals

101. How does CPython manage memory?
    Reference counting plus a cyclic garbage collector for reference cycles. Small objects use pymalloc arenas.
102. What is reference counting?
    Each object tracks how many references point to it. When the count hits zero, it is freed immediately.
103. How does the cyclic garbage collector work?
    It finds unreachable reference cycles by traversing container objects in generations. Tune it with the `gc` module.
104. What are weak references?
    References that do not increase reference count. `weakref` is useful for caches and observer registries.
105. How do `id()`, `hash()`, and identity relate?
    `id` is the memory address in CPython. `hash` is used by dicts and sets. Equal objects should have equal hashes.
106. How are dicts implemented?
    Open addressing hash tables with a compact index array and insertion-ordered entries array. They resize when about two-thirds full.
107. How do sets differ from dicts internally?
    Sets store keys only and use similar hashing. Membership is average O(1).
108. What is interning?
    CPython caches some strings and small integers (roughly -5 to 256) so identical values share one object. Do not rely on it for identity checks.
109. What is copy-on-write and does CPython use it?
    CPython does not generally use copy-on-write for Python objects. `fork` on Linux relies on the OS's copy-on-write for pages, but refcount updates still touch pages.
110. Why can `sys.getsizeof` be misleading?
    It reports only the object's own size, not the objects it references.
111. What is `tracemalloc` used for?
    Tracing memory allocations to find leaks and hotspots.
112. What causes memory leaks in Python?
    Global caches that grow unbounded, reference cycles with `__del__` in older versions, unclosed resources, and lingering references in closures or callbacks.
113. How does `__del__` interact with cycles?
    Since Python 3.4 (PEP 442), objects with `__del__` in cycles can be collected. Relying on `__del__` for cleanup is still discouraged; use context managers.
114. What is the difference between `copy`, `deepcopy`, and pickling for cloning?
    `deepcopy` handles cycles through a memo. Pickling serializes and can be used for cross-process transfer but has security risks when loading untrusted data.

### GIL and concurrency internals

115. What exactly does the GIL protect?
    Access to Python object state and reference counts in the default build. It is released during blocking system calls and some C extension work.
116. What is the difference between a free-threaded build and the default build?
    Free-threaded (PEP 703, 3.13t and later) disables the GIL, uses per-object locks and biased reference counting, and needs thread-safe extensions.
117. How does `sys.setswitchinterval` affect threads?
    It sets how often the interpreter considers switching threads. It does not allow parallel bytecode execution with the GIL enabled.
118. What is the difference between `multiprocessing` start methods `fork`, `spawn`, and `forkserver`?
    `fork` copies the parent process (Unix default before 3.14). `spawn` starts a fresh interpreter and is the default on Windows and macOS. `forkserver` starts a server that forks workers.
119. Why must `multiprocessing` code guard entry with `if __name__ == "__main__":`?
    With `spawn`, the module is imported in each child. Without the guard, child processes would recursively start more processes.
120. What is pickling and what can go wrong?
    Serialization of Python objects. It can fail for lambdas, locally defined functions, and open resources. Unpickling untrusted data executes code.
121. How do `asyncio` tasks differ from threads?
    Tasks are cooperative and run on one thread. They switch only at `await` points, so no preemptive race on Python state within a single event loop.
122. What is the event loop?
    A scheduler that runs callbacks and resumes coroutines when their awaited I/O is ready.
123. What is the danger of blocking calls inside `async def`?
    They block the entire event loop. Use `asyncio.to_thread` or an async library.
124. What is `asyncio.gather` and how does it handle exceptions?
    It runs awaitables concurrently and returns results in order. By default the first exception propagates. Use `return_exceptions=True` to collect exceptions instead.
125. What is `asyncio.TaskGroup` (3.11+)?
    A structured concurrency context manager that cancels remaining tasks if one fails and raises an `ExceptionGroup`.
126. What is backpressure in async pipelines?
    Limiting in-flight work, for example with `asyncio.Semaphore` or bounded queues, to avoid unbounded memory growth.
127. What is a deadlock and how do you avoid it?
    Threads waiting on each other's locks forever. Avoid by acquiring locks in a consistent global order, using timeouts, and minimizing lock scope.
128. What is `threading.Condition`?
    A lock plus wait and notify for threads waiting until a predicate becomes true.
129. What is `threading.Event`?
    A flag threads can wait on until another thread sets it.
130. What is `threading.Barrier`?
    A synchronization point where N threads wait until all arrive.

### Performance

131. How do you find performance hotspots in Python?
    Use `cProfile` and `pstats` to find costly functions, then `line_profiler` for lines. Measure before optimizing.
132. What is the difference between `timeit` and `time.perf_counter`?
    `timeit` runs code many times and reduces noise. `perf_counter` is a high-resolution clock for manual timing.
133. Why are list `in` checks slow for large lists?
    They are O(n). Use a set or dict for O(1) average membership.
134. What is string concatenation cost in loops?
    Repeated `+=` can be quadratic in older code. Use `"".join(parts)`. CPython has an optimization for some cases, but join is the reliable choice.
135. What is the cost of attribute lookup and how can you reduce it in hot loops?
    Each lookup goes through the MRO and dict lookups. Cache bound methods or local variables in tight loops.
136. Why is NumPy faster than pure Python loops?
    Vectorized operations run in compiled C over contiguous memory, avoiding per-element interpreter overhead.
137. What is `functools.lru_cache` overhead and when does it help?
    It adds hashing and bookkeeping per call. It helps when calls are expensive and repeated with the same arguments.
138. What is the difference between `map`, list comprehension, and loops for speed?
    Comprehensions are usually faster than explicit loops with `append`. `map` with a built-in is often fast. Choose by readability first.
139. How do generators help performance?
    They avoid materializing large intermediate lists, which reduces memory and allocation time.
140. What does `__slots__` gain in performance?
    Faster attribute access and smaller memory footprint for many instances.
141. What is Cython, and when would you use it?
    A compiler that translates a Python-like language into C extension modules. Use it for hot numeric loops that cannot be vectorized.
142. What is the cost of `pickle` versus JSON?
    Pickle is usually faster and supports more types but is Python-specific and unsafe for untrusted input. JSON is portable and safe to parse.
143. How do you choose a chunk size for `Pool.map`?
    Larger chunks reduce inter-process overhead but reduce load balancing. Measure with a range of sizes.
144. What is the cost of starting a process versus a thread?
    Processes are heavier, with more memory and start-up time. Threads are cheaper but share the GIL in CPython.
145. What is a memory view and why use it?
    `memoryview` gives zero-copy access to buffer-protocol objects like bytes and arrays.

---

## Advanced (continued: web frameworks, testing, packaging)

### Django

146. What is the MTV (Model-Template-View) architecture in Django?
    Models define data, templates render HTML, and views handle request logic. It is Django's variant of MVC.
147. What is the difference between `select_related` and `prefetch_related`?
    `select_related` uses SQL joins for foreign keys and one-to-one. `prefetch_related` runs separate queries and joins in Python for many-to-many and reverse foreign keys.
148. What is the N+1 query problem and how do you fix it in Django?
    Looping over objects and accessing related rows triggers one query per row. Fix with `select_related` or `prefetch_related`.
149. What are Django migrations?
    Versioned schema changes generated from model changes. Apply with `manage.py migrate`.
150. How does Django middleware work?
    Callables wrap the request-response cycle. Each middleware can process requests before the view and responses after.
151. What is a Django signal?
    A publish-subscribe hook that notifies receivers of model or request events. Use sparingly because it hides control flow.
152. What is `select_for_update` used for?
    It locks selected rows for the duration of a transaction, preventing concurrent updates. Use inside `transaction.atomic`.
153. What is the difference between `ModelForm` and `Form`?
    `ModelForm` builds fields from a model and can save instances. `Form` is a plain validated form.
154. How do you secure Django against CSRF?
    Enable `CsrfViewMiddleware` and include the CSRF token in unsafe requests from templates or AJAX headers.
155. What is `QuerySet` laziness?
    Querysets are not evaluated until iterated, sliced with a step, or cast. Chaining builds SQL without executing it.

### Flask

156. What is Flask and how is it different from Django?
    Flask is a micro-framework with minimal built-in components. Django is batteries-included with an ORM, admin, and auth.
157. What is the application context versus the request context?
    The request context holds request data. The application context holds app-level state like config and extensions. Both are proxied through `flask.g` and similar globals.
158. How do blueprints help in Flask?
    They modularize routes, templates, and static files into reusable components.
159. How does Flask handle configuration?
    Through `app.config`, loaded from objects, environment variables, or files. Keep secrets out of source control.
160. What is the purpose of `app.test_client()`?
    It sends simulated requests to the app in tests without starting a server.
161. How do you run Flask in production?
    Use a WSGI server such as Gunicorn or uWSGI behind a reverse proxy like Nginx. Do not use the built-in development server.
162. What are Flask extensions commonly used for?
    Database (Flask-SQLAlchemy), auth (Flask-Login), migrations (Flask-Migrate), and forms (Flask-WTF).
163. Is Flask WSGI or ASGI?
    WSGI. For async ASGI use FastAPI or Quart.

### FastAPI

164. What makes FastAPI fast to develop with?
    Type hints drive request parsing, validation, and OpenAPI docs automatically through Pydantic.
165. What is Pydantic's role?
    Data validation and serialization using type annotations. FastAPI uses models for request and response bodies.
166. What is dependency injection in FastAPI?
    `Depends()` declares dependencies such as database sessions or auth that FastAPI resolves per request.
167. How does FastAPI support async?
    Path operations can be `async def`. Blocking code should use `def` so FastAPI runs it in a threadpool, or use `run_in_threadpool`.
168. What is the difference between `def` and `async def` path operations in FastAPI?
    `async def` runs on the event loop and must not block. `def` runs in a threadpool, which suits blocking libraries.
169. How do you handle background work in FastAPI?
    `BackgroundTasks` for short tasks after the response. For long or reliable jobs, use a task queue such as Celery or RQ.
170. How do you return custom HTTP status codes?
    Set `status_code` in the decorator or raise `HTTPException` with the desired status.
171. What is ASGI and why does it matter?
    The asynchronous successor to WSGI. It supports WebSockets and long-lived connections. Uvicorn and Hypercorn are common servers.
172. How do you handle lifespan events (startup and shutdown)?
    Use the `lifespan` async context manager to open and close resources like connection pools.
173. How would you test a FastAPI endpoint?
    Use `TestClient` from `fastapi.testclient` or `httpx.AsyncClient` with `ASGITransport`.

### Testing

174. What is the difference between unit, integration, and end-to-end tests?
    Unit tests check one unit in isolation. Integration tests check interactions with real components. End-to-end tests run the whole system.
175. Why use pytest over unittest?
    Less boilerplate, plain `assert`, powerful fixtures, parametrization, and a rich plugin ecosystem. `unittest` tests still run under pytest.
176. What is a pytest fixture?
    A function that provides setup and teardown and is injected into tests by name. Scopes include function, class, module, and session.
177. How does `pytest.mark.parametrize` help?
    It runs one test body with multiple input sets, reducing duplication.
178. What is `conftest.py`?
    A file that defines fixtures available to tests in its directory and below, without importing.
179. What is a mock, a stub, and a fake?
    A mock records calls and verifies interactions. A stub returns canned values. A fake is a working simplified implementation, such as an in-memory database.
180. How does `unittest.mock.patch` work?
    It temporarily replaces an object in a namespace for the duration of a test. Patch where the name is looked up, not where it is defined.
181. What is the difference between `MagicMock` and `Mock`?
    `MagicMock` also supports magic methods like `__len__` and `__iter__` with defaults.
182. What is `autospec=True` in mock patching?
    It creates a mock with the same signature as the original, catching calls with wrong arguments.
183. How do you test async code with pytest?
    Use `pytest-asyncio` or `anyio` plugin, or run coroutines with `asyncio.run` in a sync test.
184. What is code coverage, and what are its limits?
    The fraction of lines or branches executed by tests. High coverage does not imply good assertions.
185. What is property-based testing?
    Generating many random inputs from strategies and checking invariants. The library Hypothesis is the standard in Python.
186. What is `tmp_path` in pytest?
    A fixture providing a temporary directory unique to each test.
187. How do you avoid flaky tests?
    Control time and randomness, isolate state, avoid sleeps, and use deterministic test data.
188. What is `monkeypatch` in pytest?
    A fixture to safely set or delete attributes, environment variables, and dict entries for the duration of a test.

### Packaging and tooling

189. What is `pyproject.toml`?
    The standard configuration file (PEP 518, 621) for build systems, metadata, and tool settings.
190. What is the difference between a wheel and an sdist?
    A wheel is a prebuilt binary-ready distribution that installs quickly. An sdist is a source archive that must be built.
191. What is a build backend?
    The tool that builds distributions from `pyproject.toml`, such as setuptools, hatchling, flit, or poetry-core.
192. What is a lock file, and why use one?
    A file pinning exact transitive dependency versions for reproducible installs. Examples: `uv.lock`, `poetry.lock`, `requirements.txt` generated with pip-tools.
193. What is the difference between `install_requires` and `requirements.txt`?
    `install_requires` declares a library's loose dependencies. `requirements.txt` pins an application's environment.
194. What are semantic version specifiers?
    Constraints like `>=1.2,<2.0` or `~=1.2` (compatible release) that express allowed ranges.
195. What does `uv` do and why is it popular?
    A fast Python package and project manager that handles installs, virtual environments, and lock files.
196. What are linters and formatters in Python?
    Ruff and flake8 for linting, Black or Ruff format for formatting, mypy or pyright for type checking.
197. What is `python -m build`?
    A command that builds sdist and wheel artifacts using the configured backend.
198. What is a namespace package?
    A package without `__init__.py` that spans multiple directories or distributions.
199. How do you publish a package?
    Build artifacts, then upload with `twine` or a trusted publisher workflow to PyPI.
200. What is `importlib.metadata` used for?
    Reading installed package version and metadata at runtime.

---

## Architect

### System design and trade-offs

201. When would you choose Python over a compiled language for a service?
    When developer velocity, ecosystem, and I/O-bound workloads dominate. Use native extensions or a different service for hot CPU paths.
202. How do you design a Python service for horizontal scaling?
    Keep processes stateless, externalize sessions and caches, use queues for background work, and run multiple workers behind a load balancer.
203. How do you choose between threads, processes, and asyncio?
    Threads or asyncio for I/O-bound work (asyncio for high connection counts). Processes for CPU-bound work. Consider library support and debuggability.
204. How do you structure a large Python codebase?
    Use a src layout, clear package boundaries, dependency direction from interfaces to implementations, and enforce with import-linter or similar tools.
205. What is a layered architecture in Python services?
    Presentation (HTTP), application services (use cases), domain (entities and rules), and infrastructure (databases, external APIs). Dependencies point inward.
206. How do you handle configuration across environments?
    Use environment variables for deployment-specific values, validated at startup with a settings object (for example Pydantic settings). Never commit secrets.
207. What is the repository pattern and when is it overkill?
    It abstracts persistence behind an interface. It is overkill for tiny scripts but helpful for testable domain logic.
208. How do you make a Python API backward compatible?
    Version endpoints, add optional fields only, deprecate before removing, and use consumer-driven contract tests.
209. How do you choose a task queue for background jobs?
    Consider broker reliability, retries, scheduling, observability, and team familiarity. Celery, RQ, Dramatiq, and cloud queues are common choices.
210. What is idempotency and why does it matter for workers?
    Repeating a job yields the same outcome. Retries are safe only when operations are idempotent or deduplicated with keys.

### Reliability and operations

211. What is a circuit breaker and how does it work?
    It stops calling a failing dependency after a failure threshold, then retries after a cooldown in a half-open state.
212. How do you implement retries safely?
    Use exponential backoff with jitter, limit attempts, retry only transient errors, and respect idempotency.
213. What are timeouts and why must every network call have one?
    Without timeouts, threads or tasks hang and exhaust resources during partial outages.
214. How do you observe a Python service?
    Structured logging, metrics (Prometheus client), distributed tracing (OpenTelemetry), and health endpoints.
215. How do you handle graceful shutdown in Python workers?
    Catch SIGTERM, stop accepting new work, finish in-flight tasks within a deadline, and close resources.
216. What is the risk of pickle in a distributed system?
    Untrusted payloads can execute arbitrary code. Prefer JSON or protobuf for network messages.
217. How would you diagnose a memory leak in production?
    Track RSS over time, take heap snapshots with `tracemalloc` or a sampling profiler, check for growing caches and unclosed resources.
218. How do you avoid database connection exhaustion?
    Use connection pooling, bounded pool sizes, short transactions, and timeouts.
219. What is eventual consistency and where does it show up in Python services?
    Replicas or async consumers may lag behind writes. Design user-facing flows and retries accordingly.
220. How would you design a rate limiter in Python?
    Token bucket or sliding window, stored in Redis for shared state across workers, with atomic operations.

### Design patterns and architecture

221. What is Dependency Injection in Python and how do you implement it without a framework?
    Pass dependencies through constructors or function parameters. Use protocols for interfaces, and wire objects at the composition root.
222. What is the Unit of Work pattern?
    It groups changes into a transaction and commits or rolls back together.
223. When would you use a metaclass?
    Rarely. For framework-level class customization such as registries or validation at class creation. Prefer decorators or `__init_subclass__` first.
224. What is `__init_subclass__`?
    A hook called when a subclass is created, a simpler alternative to many metaclass use cases.
225. How do you design a plugin system in Python?
    Use entry points via `importlib.metadata`, a registry pattern, and protocols for plugin interfaces.
226. What is the Strategy pattern in Python?
    Pass interchangeable functions or callables. Often simpler than class hierarchies.
227. What is the Adapter pattern for legacy integration?
    A wrapper that exposes a new interface over an old API so calling code stays clean.
228. What is the Observer pattern and its risks?
    Subscribers receive events. Risks include memory leaks from strong references, ordering issues, and hidden control flow.
229. How do you design a Python SDK for external users?
    Stable public API, clear exception hierarchy, typed signatures, sensible defaults, timeouts, retries, and versioned releases.
230. What is hexagonal architecture?
    Ports and adapters: the domain defines interfaces (ports), infrastructure implements adapters. Keeps business logic testable.

### Performance and scale

231. How would you speed up a slow Python API endpoint?
    Profile first, fix N+1 queries, add caching, move blocking work off the event loop, and batch external calls.
232. How do you scale CPU-bound Python work?
    Use multiprocessing or a distributed task system, reduce work with better algorithms, or move hot loops into NumPy or Cython.
233. What is the trade-off of caching?
    Faster reads at the cost of staleness, invalidation complexity, and memory. Define TTLs and invalidation rules.
234. How do you approach capacity planning for a Python service?
    Load test with realistic traffic, measure latency percentiles, CPU, memory per worker, and derive worker counts with headroom.
235. What is Amdahl's law and why does it matter?
    Speedup is limited by the serial fraction of work. Parallelizing only part of a job caps the gains.
236. How do you choose the number of Gunicorn workers?
    Commonly 2 times CPU cores plus one for sync workers, adjusted by memory and I/O profile. Measure under load.
237. What is the danger of unbounded concurrency?
    Resource exhaustion and cascading failures. Use semaphores, bounded queues, and rate limits.
238. How does free-threaded Python change architecture decisions?
    It may allow threads to use multiple cores for CPU-bound work. Verify library compatibility and thread safety before relying on it.

### Security and governance

239. How do you handle secrets in Python applications?
    Load from a secret manager or environment at runtime, never commit them, and rotate regularly.
240. What are common Python security pitfalls?
    `eval` on untrusted input, unsafe pickle loading, shell injection via `subprocess` with `shell=True`, SQL string formatting, and YAML `load` without a safe loader.
241. How do you manage dependency vulnerabilities?
    Use lock files, automated scanners such as pip-audit, and regular update cycles.
242. What is the principle of least privilege for Python services?
    Run as a non-root user, limit database grants, and scope cloud IAM roles to required resources.
243. How do you enforce code quality across a large team?
    Pre-commit hooks, CI with linters, type checking, test coverage gates, and code owners.
244. What is a reasonable approach to Python version upgrades?
    Test against new versions in CI, check dependency compatibility, adopt deprecations gradually, and upgrade on a planned schedule.
245. How do you handle deprecations in a shared library?
    Emit `DeprecationWarning` with a replacement hint, document removal timelines, and keep the old API for at least one major version.
246. What should a Python architect document for a service?
    Context and goals, data flow diagrams, failure modes, SLOs, dependency list, runbooks, and decision records.
247. How do you evaluate a third-party Python library before adopting it?
    Check maintenance activity, license, security history, test coverage, typing support, and transitive dependency footprint.
248. How do you structure monorepos with multiple Python packages?
    Use a workspace tool (uv workspaces, Pants, Bazel), shared tooling config, and independent versioning where needed.
249. What is the role of type checking in a large Python codebase?
    It catches interface mismatches early, documents contracts, and supports refactoring. Adopt gradually with strictness increasing over time.
250. How would you migrate a large synchronous Django app toward async?
    Start with async views for I/O-heavy endpoints, use `sync_to_async` for ORM calls, run ASGI servers, and migrate incrementally with tests.

---

## References

- Python documentation: [https://docs.python.org/3/](https://docs.python.org/3/)
- PEP 8 (style), PEP 484 and 563 (typing), PEP 544 (Protocols), PEP 518 and 621 (pyproject.toml), PEP 703 (free-threaded CPython).
- Luciano Ramalho, *Fluent Python* (2nd edition).
- Brett Slatkin, *Effective Python* (3rd edition).
- Django documentation: [https://docs.djangoproject.com/](https://docs.djangoproject.com/)
- Flask documentation: [https://flask.palletsprojects.com/](https://flask.palletsprojects.com/)
- FastAPI documentation: [https://fastapi.tiangolo.com/](https://fastapi.tiangolo.com/)
- pytest documentation: [https://docs.pytest.org/](https://docs.pytest.org/)
- Python Packaging User Guide: [https://packaging.python.org/](https://packaging.python.org/)

## Notes

- Some answers simplify details. Verify version-specific behavior against the release notes for your target Python version.
- Question numbering is continuous from 1 to 250 across all tiers.
