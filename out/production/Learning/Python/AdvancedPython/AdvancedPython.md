# Advanced Python: Interview Guide

Target: Python 3.12+. Runnable companion: [`examples/advanced_examples.py`](examples/advanced_examples.py).

## Contents
1. Decorators
2. Descriptors
3. Metaclasses
4. Dataclasses
5. Protocols and typing
6. Context managers
7. `__slots__`
8. Pickling
9. Import system
10. Diagrams
11. Tables
12. Best practices, anti-patterns, FAQ
13. Performance benchmark (indicative)
14. References
15. Interview questions (40+)

---

## 1. Decorators

A decorator is a callable that takes a callable and returns a callable. Always use `functools.wraps` to preserve metadata.

```python
import functools
import time

def timed(func):
    @functools.wraps(func)
    def wrapper(*args, **kwargs):
        start = time.perf_counter()
        try:
            return func(*args, **kwargs)
        finally:
            wrapper.last_elapsed = time.perf_counter() - start
    wrapper.last_elapsed = 0.0
    return wrapper

@timed
def add(a, b):
    return a + b

print(add(2, 3), add.__name__)  # 5 add
```

Parametrized decorator (three layers):

```python
def retry(times: int, exceptions=(Exception,)):
    def decorator(func):
        @functools.wraps(func)
        def wrapper(*args, **kwargs):
            for attempt in range(1, times + 1):
                try:
                    return func(*args, **kwargs)
                except exceptions:
                    if attempt == times:
                        raise
            raise AssertionError("unreachable")
        return wrapper
    return decorator
```

Class decorator:

```python
def register(cls):
    REGISTRY[cls.__name__] = cls
    return cls

REGISTRY: dict[str, type] = {}

@register
class CsvExporter:
    pass
```

## 2. Descriptors

- Non-data descriptor: defines `__get__` only. Instance `__dict__` wins.
- Data descriptor: defines `__get__` and `__set__` (or `__delete__`). Descriptor wins.

```python
class Positive:
    def __set_name__(self, owner, name):
        self.private = f"_{name}"

    def __get__(self, obj, objtype=None):
        if obj is None:
            return self
        return getattr(obj, self.private)

    def __set__(self, obj, value):
        if value <= 0:
            raise ValueError("must be positive")
        setattr(obj, self.private, value)

class Account:
    balance = Positive()

    def __init__(self, balance):
        self.balance = balance

acct = Account(10)
```

`property`, `classmethod`, `staticmethod`, and `functools.cached_property` are all descriptors.

## 3. Metaclasses

A metaclass is the class of a class. `type` is the default metaclass.

```python
class Registry(type):
    registry: dict[str, type] = {}

    def __new__(mcls, name, bases, namespace, **kwargs):
        cls = super().__new__(mcls, name, bases, namespace)
        if bases:  # skip the base class itself
            mcls.registry[name] = cls
        return cls

class Plugin(metaclass=Registry):
    pass

class CsvPlugin(Plugin):
    pass
```

Prefer `__init_subclass__` for most registration needs (simpler, no metaclass conflicts):

```python
class Plugin2:
    registry: dict[str, type] = {}

    def __init_subclass__(cls, **kwargs):
        super().__init_subclass__(**kwargs)
        Plugin2.registry[cls.__name__] = cls

class JsonPlugin(Plugin2):
    pass
```

## 4. Dataclasses

```python
from dataclasses import dataclass, field

@dataclass(frozen=True, slots=True, kw_only=True)
class Point:
    x: float
    y: float
    tags: tuple[str, ...] = ()

@dataclass
class Order:
    items: list[str] = field(default_factory=list)
    total: float = 0.0

    def __post_init__(self):
        if self.total < 0:
            raise ValueError("total must be non-negative")
```

| Feature | `dataclass` | `NamedTuple` | Pydantic `BaseModel` |
|---|---|---|---|
| Mutability | Optional (`frozen`) | Immutable | Mutable by default |
| Runtime validation | No (manual `__post_init__`) | No | Yes |
| Memory | `slots=True` helps | Tuple-based, compact | Heavier |
| Use case | Internal domain objects | Lightweight records | API boundaries, config |

## 5. Protocols and typing

Structural typing: a class conforms if it has the right methods, without inheriting.

```python
from typing import Protocol, runtime_checkable

@runtime_checkable
class Closeable(Protocol):
    def close(self) -> None: ...

class Socket:
    def close(self) -> None:
        print("closed")

def shutdown(item: Closeable) -> None:
    item.close()

shutdown(Socket())
print(isinstance(Socket(), Closeable))  # True
```

PEP 695 generics (3.12+):

```python
from collections.abc import Callable

def first[T](items: list[T]) -> T:
    return items[0]

type Handler[T] = Callable[[T], None]

class Stack[T]:
    def __init__(self) -> None:
        self._items: list[T] = []

    def push(self, item: T) -> None:
        self._items.append(item)
```

`ParamSpec` preserves decorator signatures:

```python
from collections.abc import Callable
from typing import ParamSpec, TypeVar

P = ParamSpec("P")
R = TypeVar("R")

def logged(func: Callable[P, R]) -> Callable[P, R]:
    def wrapper(*args: P.args, **kwargs: P.kwargs) -> R:
        return func(*args, **kwargs)
    return wrapper
```

`TypedDict` for dict-shaped data:

```python
from typing import TypedDict

class UserPayload(TypedDict):
    id: int
    name: str
```

## 6. Context managers

```python
from contextlib import contextmanager, ExitStack

@contextmanager
def opened(path: str):
    handle = open(path, "w", encoding="utf-8")
    try:
        yield handle
    finally:
        handle.close()

with ExitStack() as stack:
    files = [stack.enter_context(opened(f"out_{i}.txt")) for i in range(2)]
```

Class-based form implements `__enter__` and `__exit__`; returning `True` from `__exit__` suppresses an exception (use sparingly).

## 7. `__slots__`

```python
class Vec:
    __slots__ = ("x", "y")

    def __init__(self, x: float, y: float) -> None:
        self.x = x
        self.y = y
```

Slots remove the per-instance `__dict__`, reduce memory, and speed up attribute access. Trade-offs: no dynamic attributes, and weakref needs `"__weakref__"` in slots.

## 8. Pickling

`pickle` serializes Python objects. Never unpickle untrusted data: it can execute arbitrary code.

```python
import pickle

data = {"a": [1, 2, 3]}
blob = pickle.dumps(data, protocol=pickle.HIGHEST_PROTOCOL)
assert pickle.loads(blob) == data
```

Custom state with `__getstate__` / `__setstate__` excludes locks and open handles.

## 9. Import system

Lookup pipeline: `sys.modules` cache -> `sys.meta_path` finders -> loader executes module code -> module object cached.

```python
import importlib.util
import sys

def load_from_path(name: str, path: str):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module
```

Circular imports: move imports inside functions or use `typing.TYPE_CHECKING` for annotations.

## 10. Diagrams

### Decorator call chain

```mermaid
sequenceDiagram
    participant C as Caller
    participant W as wrapper (timed)
    participant F as original function
    C->>W: add(2, 3)
    W->>W: start timer
    W->>F: call with args
    F-->>W: 5
    W->>W: record elapsed
    W-->>C: 5
```

### Descriptor lookup

```mermaid
flowchart TD
    A["obj.attr"] --> B{"type(obj) has data descriptor for attr?"}
    B -->|yes| C["call descriptor __get__"]
    B -->|no| D{"attr in obj.__dict__?"}
    D -->|yes| E[return instance value]
    D -->|no| F{"non-data descriptor or class attr?"}
    F -->|yes| G[call __get__ or return class attr]
    F -->|no| H[AttributeError]
```

### Import pipeline

```mermaid
flowchart LR
    I[import x] --> SM{sys.modules?}
    SM -->|hit| R[return module]
    SM -->|miss| MP[sys.meta_path finders]
    MP --> L[loader.exec_module]
    L --> C[cache in sys.modules]
    C --> R
```

## 11. Tables

### Special methods quick reference

| Method | Triggered by |
|---|---|
| `__init__` | Object construction |
| `__new__` | Allocation (before `__init__`) |
| `__get__`/`__set__`/`__delete__` | Descriptor access |
| `__enter__`/`__exit__` | `with` statement |
| `__init_subclass__` | Subclass creation |
| `__set_name__` | Class body creation of descriptor |
| `__getstate__`/`__setstate__` | Pickling |

### Decorator patterns

| Pattern | Layers | Example |
|---|---|---|
| Plain | 2 | `@timed` |
| Parametrized | 3 | `@retry(times=3)` |
| Class decorator | 2 (returns class) | `@register` |
| Method-aware | 2 with `self` | Automatic via descriptor binding |

## 12. Best practices, anti-patterns, FAQ

### Best practices
- Always use `functools.wraps` in decorators.
- Prefer `__init_subclass__` over metaclasses for registration.
- Use `dataclass(frozen=True, slots=True)` for value objects.
- Use `Protocol` for dependencies, so tests can pass simple fakes.
- Use `ExitStack` for dynamic numbers of context managers.

### Anti-patterns
- Unpickling untrusted data.
- Metaclasses for problems solvable with decorators or `__init_subclass__`.
- Deep decorator stacks that obscure behavior.
- Mutable default values in dataclasses (raises `ValueError` at class creation; use `field(default_factory=...)`).
- Monkey-patching imported modules at runtime.

### FAQ
**Q: Why does `@property` beat a plain attribute sometimes?**
It lets you add validation or computation without changing the API.

**Q: `__new__` vs `__init__`?**
`__new__` creates the instance; `__init__` initializes it.

**Q: Should I use `Protocol` or ABC?**
Protocol for structural typing across boundaries; ABC when you need shared implementation or `isinstance` registration.

**Q: Why are `frozen` dataclasses hashable?**
Frozen dataclasses generate `__hash__` from their fields, making them usable as dict keys.

## 13. Performance benchmark (indicative)

Indicative only; results vary by machine and Python build.

**Methodology:** `timeit` with `number=1_000_000` for attribute access and `repeat=5`, reporting the minimum. CPython 3.12. A class with and without `__slots__`, and tuple-based vs dataclass record access.

| Operation | Relative cost (indicative) |
|---|---|
| Plain instance attribute read | 1.0x (baseline) |
| `__slots__` attribute read | ~1.0x to 1.1x |
| `property` read | ~2x to 3x |
| Decorator with `functools.wraps` call overhead | ~1.3x to 2x per call |

Memory: slotted instances are typically substantially smaller than dict-backed instances.

## 14. References
- Python Data Model (docs.python.org): descriptors, `__init_subclass__`, metaclasses
- PEP 487 (`__init_subclass__`), PEP 557 (dataclasses), PEP 544 (Protocols), PEP 612 (ParamSpec), PEP 695 (type parameter syntax)
- PEP 3115 (metaclass `__prepare__`), PEP 302 (import hooks), PEP 451 (ModuleSpec)
- Luciano Ramalho, *Fluent Python* (2nd ed.)

## 15. Interview questions (45)

### Basic
1. **What is a decorator?**
   A function that wraps another callable, returning a new callable with added behavior.
2. **What does `functools.wraps` do?**
   Copies `__name__`, `__doc__`, and other metadata from the wrapped function to the wrapper.
3. **What is a class decorator?**
   A decorator applied to a class definition, often used to register or modify the class.
4. **What is a dataclass?**
   A class decorator that generates `__init__`, `__repr__`, and `__eq__` from annotated fields.
5. **What is a context manager?**
   An object implementing `__enter__` and `__exit__` for use with `with`.
6. **What is `__slots__`?**
   A class attribute restricting instance attributes and removing the per-instance `__dict__`.
7. **What is a protocol?**
   A typing construct describing required methods or attributes, checked structurally.
8. **What is `pickle` used for?**
   Serializing Python objects to bytes and back.
9. **What is a metaclass?**
   The class of a class; `type` is the default.
10. **What is a descriptor?**
    An object defining `__get__`, `__set__`, or `__delete__` that controls attribute access on a class.
11. **What is `property`?**
    A built-in descriptor exposing getter/setter/deleter methods as attributes.
12. **What is `@staticmethod`?**
    A method with no implicit `self` or `cls` argument.
13. **What is `@classmethod`?**
    A method receiving the class as its first argument.
14. **What is `typing.Optional[X]` equivalent to in modern syntax?**
    `X | None`.
15. **What does `contextlib.contextmanager` do?**
    Turns a generator with one `yield` into a context manager.
16. **What is `dataclasses.field`?**
    Customizes per-field behavior, such as `default_factory`.
17. **What is `TypedDict`?**
    A type hint for dictionaries with fixed, typed keys.
18. **What is `ParamSpec`?**
    A type variable that captures a callable's parameter specification.
19. **What is `__post_init__`?**
    A hook in dataclasses called after the generated `__init__`.
20. **What is `isinstance` with a `runtime_checkable` Protocol?**
    It checks that the required members exist at runtime.
21. **What is `__init_subclass__`?**
    A hook called when a class is subclassed, used for registration or validation.
22. **What is `functools.cached_property`?**
    A descriptor that computes a value once and caches it on the instance.
23. **What is `ExitStack`?**
    A context manager that manages a dynamic collection of context managers.
24. **What is `sys.modules`?**
    A dict caching imported module objects by name.
25. **What is `import` caching?**
    Modules execute once and are reused from `sys.modules`.

### Intermediate
26. **How does a data descriptor differ from a non-data descriptor?**
    Data descriptors define `__set__` or `__delete__` and take precedence over the instance `__dict__`.
27. **Why does `__set_name__` exist?**
    It informs a descriptor of its attribute name when the owning class is created.
28. **Why is `__init_subclass__` often preferred to a metaclass?**
    It is simpler and avoids metaclass conflicts.
29. **When is a metaclass necessary?**
    When you must control class creation itself, such as `__prepare__` or changing the namespace.
30. **What is the difference between `__new__` and `__init__`?**
    `__new__` allocates and returns the instance; `__init__` initializes it.
31. **Why do frozen dataclasses need no manual `__hash__`?**
    With `frozen=True` and `eq=True`, dataclasses generate `__hash__`.
32. **What is `kw_only=True` in dataclasses?**
    Forces fields to be passed by keyword, avoiding ordering mistakes.
33. **How does `slots=True` change dataclass behavior?**
    It generates `__slots__`, reducing memory; it returns a new class.
34. **How do you handle a mutable default in a dataclass?**
    Use `field(default_factory=list)`.
35. **What is structural subtyping?**
    Compatibility based on shape (methods/attributes), not explicit inheritance.
36. **What is the difference between `TypeVar` and PEP 695 syntax?**
    PEP 695 (`def f[T]`) scopes type parameters in the syntax and is more concise.
37. **Why use `TypeVar` bound or constraints?**
    To restrict which types a generic accepts.
38. **What does `typing.overload` do?**
    Declares multiple signatures for type checkers; the implementation is a single function.
39. **How do you make a context manager reentrant or async?**
    Implement `__aenter__`/`__aexit__` for `async with`, or use `contextlib.asynccontextmanager`.
40. **Why should `__exit__` return `False` by default?**
    Returning True suppresses exceptions, which can hide errors.
41. **What is `copyreg` used for?**
    Registering pickling support for types that cannot be pickled by default.
42. **Why might pickled objects break across versions?**
    Class paths and attributes must match; renamed modules or classes fail to load.
43. **What is `importlib.reload` and when is it risky?**
    It re-executes a module; existing references keep old objects, so it is fragile.
44. **How do circular imports arise and how do you fix them?**
    Modules importing each other at top level; fix by moving imports or restructuring.
45. **What is `__getattr__` vs `__getattribute__`?**
    `__getattribute__` runs on every access; `__getattr__` runs only when normal lookup fails.

### Advanced
46. **Explain the full attribute lookup order for `obj.attr`.**
    Data descriptor on type, then instance `__dict__`, then non-data descriptor or class attribute, then `__getattr__` if the lookup raised AttributeError.
47. **How does `super()` work with multiple inheritance?**
    It follows the C3 linearization (MRO) of `type(self)`, not the parent's.
48. **Why can metaclass conflicts occur?**
    A class inherits from two classes with unrelated metaclasses; the metaclass must be a subclass of both.
49. **How would you implement a plugin system without global state?**
    Use an explicit registry object passed in via dependency injection, with `__init_subclass__` optionally registering classes.
50. **What are the security risks of pickle?**
    Deserialization can run arbitrary code via `__reduce__`; use JSON or signed formats for untrusted input.
51. **How do `ParamSpec` and `Concatenate` work together?**
    `Concatenate[Request, P]` describes a callable with a fixed leading parameter plus the original parameters.
52. **Why is `__slots__` incompatible with some multiple inheritance?**
    Multiple bases with non-empty slots cause layout conflicts.
53. **How do you ensure a decorator works on both sync and async functions?**
    Check `inspect.iscoroutinefunction` and return an async wrapper accordingly.
54. **What does `contextlib.suppress` do?**
    Suppresses specified exception types inside a `with` block.
55. **What is a `sys.meta_path` finder?**
    An object consulted during import to locate modules; custom finders enable import hooks.

### Architect
56. **How do you design a plugin architecture with safe extension points?**
    Stable Protocols as contracts, entry points for discovery, registries injected at startup, and versioned interfaces.
57. **When would you choose dataclasses vs Pydantic models?**
    Dataclasses for internal immutable domain objects; Pydantic at trust boundaries needing validation and serialization.
58. **How do you keep typing precise without excessive complexity?**
    Use Protocols for dependencies, TypedDict for payloads, ParamSpec for decorators, and avoid `Any` in public APIs.
59. **How would you structure a large package's import graph?**
    Layered architecture with one-way dependencies, `TYPE_CHECKING` for type-only imports, and enforced checks (import-linter).
60. **How do you evaluate whether to use a metaclass?**
    Only if you need to change class creation for many classes; otherwise prefer decorators or `__init_subclass__` for clarity.
