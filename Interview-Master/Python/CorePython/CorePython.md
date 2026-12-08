# Core Python: Interview Guide

Target: Python 3.12+. Runnable companion: [`examples/core_examples.py`](examples/core_examples.py).

## Contents
1. Data types and mutability
2. Scoping (LEGB)
3. Comprehensions
4. Exceptions
5. `*args` / `**kwargs`
6. `is` vs `==`
7. `copy` vs `deepcopy`
8. `pathlib`
9. `logging`
10. Typing basics
11. Diagrams
12. Tables
13. Best practices, anti-patterns, FAQ
14. Performance benchmark (indicative)
15. References
16. Interview questions (40+)

---

## 1. Data types and mutability

| Type | Mutable | Hashable | Notes |
|---|---|---|---|
| `int`, `float`, `complex`, `bool` | No | Yes | Immutable numbers |
| `str`, `bytes`, `tuple`, `frozenset` | No | Yes (if items hashable) | Usable as dict keys |
| `list`, `dict`, `set`, `bytearray` | Yes | No | Unhashable |
| `None`, `range` | No | Yes | |

Key point: immutability applies to the *binding of the object's state*, not to the contents of a mutable element inside a tuple.

```python
t = ([1, 2], 3)
t[0].append(99)        # OK: the list is mutable
# t[1] = 4             # TypeError: tuples don't support item assignment
print(t)               # ([1, 2, 99], 3)
```

Mutable default arguments are evaluated once, at function definition time:

```python
def bad(item, bucket=[]):
    bucket.append(item)
    return bucket

def good(item, bucket=None):
    if bucket is None:
        bucket = []
    bucket.append(item)
    return bucket
```

## 2. Scoping (LEGB)

Name resolution order: **L**ocal, **E**nclosing, **G**lobal, **B**uilt-in.

```python
x = "global"

def outer():
    x = "enclosing"
    def inner():
        nonlocal x          # rebind the enclosing name
        x = "changed"
    inner()
    return x

print(outer())  # changed
```

Use `global` only when unavoidable; prefer passing values and returning results.

## 3. Comprehensions

```python
squares = [n * n for n in range(10) if n % 2 == 0]
unique_lengths = {len(w) for w in ["a", "bb", "cc"]}
lookup = {w: len(w) for w in ["python", "go"]}
gen = (n for n in range(1_000_000))   # lazy; no list is built
```

Comprehensions have their own scope in Python 3 (the loop variable does not leak). Avoid nested comprehensions that hurt readability.

## 4. Exceptions

```python
def parse_int(text: str) -> int:
    try:
        value = int(text)
    except ValueError as exc:
        raise ValueError(f"not an integer: {text!r}") from exc
    else:
        return value
    finally:
        pass  # cleanup that must always run
```

- `raise ... from exc` preserves the chain (`__cause__`).
- Catch the narrowest exception possible; never use bare `except:`.
- Exception groups (3.11+): `except*` handles multiple errors from `ExceptionGroup`.

## 5. `*args` / `**kwargs`

```python
def report(title, /, *args, sep=" ", **kwargs):
    # title is positional-only; sep is keyword-only
    parts = [title, *map(str, args)]
    return sep.join(parts) + (f" {kwargs}" if kwargs else "")

print(report("Totals", 1, 2, sep=", ", region="EU"))
```

Parameter order: positional-only `/`, standard, `*args`, keyword-only, `**kwargs`.

## 6. `is` vs `==`

- `==` compares values (`__eq__`).
- `is` compares identity (same object in memory).

Use `is` only for singletons: `None`, `True`, `False`, sentinels. CPython caches small ints and some strings, so `is` on other values is unreliable.

## 7. `copy` vs `deepcopy`

```python
import copy

original = {"tags": ["a"]}
shallow = copy.copy(original)     # new outer dict, shared inner list
deep = copy.deepcopy(original)    # fully independent
original["tags"].append("b")
print(shallow["tags"], deep["tags"])  # ['a', 'b'] ['a']
```

## 8. `pathlib`

```python
from pathlib import Path

root = Path("data")
target = root / "reports" / "2025.csv"    # OS-independent joins
print(target.suffix, target.stem, target.parent)
```

Prefer `pathlib.Path` over `os.path` for new code.

## 9. `logging`

```python
import logging

log = logging.getLogger(__name__)     # one logger per module
logging.basicConfig(level=logging.INFO, format="%(levelname)s %(name)s: %(message)s")
log.info("loaded %d rows", 42)        # lazy formatting: pass args, not f-strings
```

Use `log.exception(...)` inside `except` to include the traceback.

## 10. Typing basics

```python
def mean(values: list[float]) -> float:
    return sum(values) / len(values)

def find(name: str, users: dict[str, int]) -> int | None:
    return users.get(name)
```

Built-in generics (`list[int]`) and `X | None` are standard since 3.9 and 3.10 respectively. Type hints are not enforced at runtime; use mypy or pyright.

## 11. Diagrams

### Name resolution (LEGB)

```mermaid
flowchart LR
    L[Local function scope] --> E[Enclosing function scopes]
    E --> G[Module globals]
    G --> B[Builtins]
    B --> X[NameError]
```

### Object identity and mutability

```mermaid
flowchart TD
    A[Variable name] -->|binding| O[Object in heap]
    O --> ID[id / identity]
    O --> T[type]
    O --> V[value]
    T -->|mutable?| M{list, dict, set}
    M -->|yes| MUT[In-place changes visible through all names]
    M -->|no| IMM[Rebinding creates a new object]
```

## 12. Tables

### Shallow vs deep copy

| Operation | Outer object | Nested objects | Use when |
|---|---|---|---|
| `copy.copy` / `list(x)` / `x[:]` | new | shared | Only top-level changes needed |
| `copy.deepcopy` | new | new | Fully independent structure |
| assignment `y = x` | same | same | Aliasing (intentional) |

### Exception handling patterns

| Pattern | Purpose |
|---|---|
| `try/except` | Recover from an expected error |
| `try/finally` | Guarantee cleanup |
| `try/except/else` | Keep the success path outside the `try` |
| `raise ... from` | Preserve causal chain |
| `except*` | Handle `ExceptionGroup` members |

## 13. Best practices, anti-patterns, FAQ

### Best practices
- Use `None` defaults for mutable arguments.
- Prefer comprehensions and generators over manual loops that build lists.
- Use `pathlib`, `logging` with `%`-style lazy args, and `with` for resources.
- Catch specific exceptions; re-raise with context.
- Type-annotate public APIs and run mypy/pyright in CI.

### Anti-patterns
- Bare `except:` (swallows `KeyboardInterrupt`).
- Mutable default arguments.
- `from module import *` (pollutes namespace).
- Comparing with `== None` or `is` for values (use `is None` / `==` respectively).
- Building big strings with `+=` in loops (use `"".join`).
- Catching and silently ignoring exceptions.

### FAQ
**Q: Why does `a = b = []` surprise people?**
Both names reference the same list. Use separate literals.

**Q: Are tuples immutable?**
The tuple's slots are fixed, but contained mutable objects can change.

**Q: When is `global` acceptable?**
Rarely; module-level constants or singletons configured at startup.

**Q: `list` vs `tuple` for records?**
Use tuples or `NamedTuple`/dataclasses for fixed-shape records.

## 14. Performance benchmark (indicative)

Indicative only; numbers vary by machine, Python build, and load.

**Methodology:** `timeit` with `number=200` and `repeat=5`, CPython 3.12, reporting the minimum. Inputs: `range(1_000_000)`.

| Snippet | Relative cost (indicative) |
|---|---|
| `[x * 2 for x in data]` | 1.0x (baseline) |
| `list(map(lambda x: x * 2, data))` | ~1.2x to 1.5x |
| Manual `for` with `append` | ~1.3x to 1.6x |
| `"".join` of 10k strings | Much faster than repeated `+=` (quadratic) |

Rule of thumb: measure before optimizing; `"".join` vs `+=` in loops is the most common real-world win.

## 15. References
- Python Language Reference: Data model, Name resolution, Exceptions (docs.python.org)
- PEP 8 (style), PEP 484 (type hints), PEP 634 (pattern matching), PEP 654 (exception groups)
- `pathlib`, `logging`, `copy`, `typing` standard library docs
- Luciano Ramalho, *Fluent Python* (2nd ed.)

## 16. Interview questions (45)

### Basic
1. **What are Python's mutable and immutable built-in types?**
   Mutable: list, dict, set, bytearray. Immutable: int, float, str, bytes, tuple, frozenset.
2. **What is the difference between `==` and `is`?**
   `==` compares value; `is` compares identity.
3. **What is LEGB?**
   Name lookup order: Local, Enclosing, Global, Built-in.
4. **What is a list comprehension?**
   A concise expression building a list from an iterable, e.g. `[x*x for x in r]`.
5. **What does `None` represent?**
   The singleton null value, commonly used as "no value".
6. **What is the difference between a list and a tuple?**
   Lists are mutable; tuples are immutable and hashable if their items are.
7. **How do you handle exceptions?**
   `try/except/else/finally`.
8. **What is `finally` used for?**
   Code that always runs, e.g. cleanup.
9. **What is `*args`?**
   A tuple of extra positional arguments.
10. **What is `**kwargs`?**
    A dict of extra keyword arguments.
11. **What is a dictionary?**
    A mapping of hashable keys to values, insertion-ordered since 3.7.
12. **What is a set?**
    An unordered collection of unique hashable items.
13. **How do you open a file safely?**
    `with open(path) as f:`.
14. **What is `pathlib.Path` for?**
    Object-oriented, platform-independent path handling.
15. **How do you get a logger?**
    `logging.getLogger(__name__)`.
16. **What is a docstring?**
    A string literal as the first statement of a module, class, or function, available as `__doc__`.
17. **What does `range` return?**
    A lazy range object, not a list.
18. **What is truthiness?**
    Empty containers, `0`, `None`, and `False` are falsy; most else is truthy.
19. **What is string formatting with f-strings?**
    `f"{value:.2f}"` embeds expressions at runtime.
20. **What is `enumerate`?**
    Yields `(index, item)` pairs.
21. **What is `zip`?**
    Pairs items from multiple iterables, stopping at the shortest (use `strict=True` to require equal length).
22. **What is a generator expression?**
    Like a list comprehension with parentheses that produces values lazily.
23. **How do you swap two variables?**
    `a, b = b, a`.
24. **What is `dict.get`?**
    Returns a value or a default without raising `KeyError`.
25. **What is the `__name__ == "__main__"` idiom?**
    Runs code only when the file is executed directly, not imported.

### Intermediate
26. **Why are mutable default arguments dangerous?**
    The default object is created once and shared across calls.
27. **Explain `nonlocal` vs `global`.**
    `nonlocal` rebinds a name in an enclosing function scope; `global` rebinds a module-level name.
28. **What is the difference between shallow and deep copy?**
    Shallow copies the outer container only; deep copies recursively.
29. **Why does `copy.copy` on a nested list still share data?**
    Only the top-level container is copied; inner objects are references.
30. **What is `raise ... from ...`?**
    Sets `__cause__`, preserving the original exception chain.
31. **What is an `ExceptionGroup`?**
    A container of multiple exceptions, handled with `except*`.
32. **What is keyword-only argument syntax?**
    Parameters after `*` or `*args` must be passed by name.
33. **What is positional-only syntax?**
    Parameters before `/` cannot be passed by keyword.
34. **Why use `"".join` instead of `+=` in loops?**
    Repeated `+=` on strings can be quadratic; `join` is linear.
35. **What does `sorted` use under the hood?**
    Timsort, stable, O(n log n) worst case.
36. **What is `functools.partial`?**
    Creates a callable with some arguments pre-filled.
37. **What is `itertools.chain`?**
    Iterates over multiple iterables sequentially without copying.
38. **How does `dict` ordering work?**
    Insertion order is guaranteed since Python 3.7.
39. **What is the difference between `sort()` and `sorted()`?**
    `sort()` is in-place and returns `None`; `sorted()` returns a new list.
40. **How do you use `Path.glob`?**
    `Path(".").glob("**/*.py")` yields matching paths.
41. **What is `logging`'s lazy formatting?**
    Passing `log.info("%s", x)` defers string interpolation until the record is emitted.
42. **What are the logging levels?**
    DEBUG, INFO, WARNING, ERROR, CRITICAL.
43. **Why avoid `from module import *`?**
    It hides where names come from and can overwrite existing names.
44. **What is a generator function?**
    A function using `yield`, returning a lazy iterator.
45. **How do you check a type safely?**
    `isinstance(value, Type)`, which respects subclasses.

### Advanced
46. **Explain how name lookup works in closures.**
    Free variables are captured as cells; the closure keeps the cell alive, so later changes are visible.
47. **Why does `is` with small ints sometimes return `True`?**
    CPython caches integers in roughly the range -5 to 256; this is an implementation detail, so never rely on it.
48. **What is the difference between `__eq__` and `__hash__` contracts?**
    Equal objects must have equal hashes; mutable objects with value-based equality should not be hashable.
49. **How does `try/finally` interact with `return`?**
    `finally` runs before the function returns, and it can override the return value.
50. **When does `copy.deepcopy` fail?**
    With uncopyable objects (locks, open file handles) or unusual `__deepcopy__` behavior; use `__deepcopy__` or `memo` deliberately.
51. **How do you make a class hashable with mutable state?**
    You generally should not; if identity-based, keep default `__hash__`.
52. **What is `__slots__` in core terms?**
    Restricts instance attributes and removes the per-instance `__dict__`, saving memory.
53. **Explain exception chaining with implicit context.**
    An exception raised while handling another sets `__context__` automatically.
54. **What does `typing.TYPE_CHECKING` do?**
    It is `False` at runtime and `True` for type checkers, used to avoid circular imports.
55. **How would you design a retry on transient errors?**
    Catch specific exceptions, use bounded attempts with exponential backoff and jitter, and log each failure.

### Architect
56. **How would you structure logging for a large application?**
    Module-level loggers, configuration in one entry point, structured (JSON) output, correlation IDs via `contextvars`.
57. **How do you choose between exceptions and return values for errors?**
    Exceptions for exceptional or unrecoverable conditions; result types or return values for expected outcomes in hot paths.
58. **How would you avoid accidental shared state in a shared library?**
    No mutable module-level defaults, explicit dependency injection, and immutable configuration objects.
59. **How do you evaluate whether a Python hot path needs optimization?**
    Profile with `cProfile`, measure with `timeit`, and quantify before changing algorithms or data structures.
60. **How would you enforce typing across a codebase?**
    Incremental strict mypy/pyright config, typed public APIs first, CI gates, and avoiding `Any` leakage.
