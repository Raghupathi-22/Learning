"""Advanced Python examples: decorators, descriptors, metaclasses, dataclasses,
protocols, typing, context managers, __slots__, pickling, import system.

Run: python advanced_examples.py
Target: Python 3.12+ (standard library only).
"""

from __future__ import annotations

import functools
import importlib.util
import json
import pickle
import sys
import time
from contextlib import ExitStack, contextmanager, nullcontext
from dataclasses import dataclass, field
from typing import Callable, ClassVar, Protocol, runtime_checkable, TypeVar, ParamSpec, TypedDict

P = ParamSpec("P")
R = TypeVar("R")


# ---------------------------------------------------------------------------
# 1. Decorators
# ---------------------------------------------------------------------------
def timed(func: Callable[P, R]) -> Callable[P, R]:
    """Simple timing decorator; functools.wraps preserves name and docstring."""

    @functools.wraps(func)
    def wrapper(*args: P.args, **kwargs: P.kwargs) -> R:
        start = time.perf_counter()
        try:
            return func(*args, **kwargs)
        finally:
            elapsed = time.perf_counter() - start
            print(f"[timed] {func.__name__} took {elapsed * 1000:.2f} ms")

    return wrapper


def retry(attempts: int = 3, exceptions: tuple[type[BaseException], ...] = (Exception,)):
    """Parametrized decorator: retries on the given exceptions."""

    def decorator(func: Callable[P, R]) -> Callable[P, R]:
        @functools.wraps(func)
        def wrapper(*args: P.args, **kwargs: P.kwargs) -> R:
            for attempt in range(1, attempts + 1):
                try:
                    return func(*args, **kwargs)
                except exceptions as exc:
                    if attempt == attempts:
                        raise
                    print(f"[retry] attempt {attempt} failed: {exc!r}")
        return wrapper

    return decorator


_flaky_calls = {"n": 0}


@retry(attempts=3, exceptions=(ConnectionError,))
def flaky_fetch() -> str:
    _flaky_calls["n"] += 1
    if _flaky_calls["n"] < 3:
        raise ConnectionError("temporary failure")
    return "payload"


@functools.lru_cache(maxsize=128)
def fib(n: int) -> int:
    return n if n < 2 else fib(n - 1) + fib(n - 2)


def singleton(cls):
    """Class decorator that enforces a single instance."""
    instances: dict[type, object] = {}

    @functools.wraps(cls, updated=())
    def get_instance(*args, **kwargs):
        if cls not in instances:
            instances[cls] = cls(*args, **kwargs)
        return instances[cls]

    return get_instance


@singleton
class Config:
    def __init__(self) -> None:
        self.env = "prod"


def demo_decorators() -> None:
    print("\n== Decorators ==")
    print("flaky_fetch ->", flaky_fetch(), "after", _flaky_calls["n"], "calls")
    print("fib(50) =", fib(50), "| cache:", fib.cache_info().hits, "hits")
    print("singleton same object:", Config() is Config())
    print("wraps keeps name:", timed.__name__, "|", flaky_fetch.__name__)
    _ = timed(lambda: sum(range(10_000)))()


# ---------------------------------------------------------------------------
# 2. Descriptors
# ---------------------------------------------------------------------------
class Positive:
    """Data descriptor (defines __set__) that validates a positive number."""

    def __set_name__(self, owner: type, name: str) -> None:
        self.private = f"_{name}"

    def __get__(self, instance, owner=None):
        if instance is None:
            return self
        return getattr(instance, self.private)

    def __set__(self, instance, value: float) -> None:
        if value <= 0:
            raise ValueError(f"{self.private[1:]} must be positive, got {value}")
        setattr(instance, self.private, value)


class Product:
    price = Positive()
    quantity = Positive()

    def __init__(self, price: float, quantity: float) -> None:
        self.price = price
        self.quantity = quantity

    @property
    def total(self) -> float:
        return self.price * self.quantity


def demo_descriptors() -> None:
    print("\n== Descriptors ==")
    p = Product(9.5, 4)
    print("total:", p.total)
    try:
        p.price = -1
    except ValueError as exc:
        print("validation:", exc)


# ---------------------------------------------------------------------------
# 3. Metaclasses and __init_subclass__ registries
# ---------------------------------------------------------------------------
class PluginRegistry:
    """Registry built with __init_subclass__ (no metaclass needed)."""

    registry: ClassVar[dict[str, type]] = {}

    def __init_subclass__(cls, /, plugin_name: str = "", **kwargs) -> None:
        super().__init_subclass__(**kwargs)
        name = plugin_name or cls.__name__.lower()
        PluginRegistry.registry[name] = cls


class CsvExporter(PluginRegistry, plugin_name="csv"):
    def export(self) -> str:
        return "a,b\n1,2"


class JsonExporter(PluginRegistry, plugin_name="json"):
    def export(self) -> str:
        return '{"a": 1, "b": 2}'


class SingletonMeta(type):
    """Metaclass that makes each class a singleton."""

    _instances: ClassVar[dict[type, object]] = {}

    def __call__(cls, *args, **kwargs):
        if cls not in SingletonMeta._instances:
            SingletonMeta._instances[cls] = super().__call__(*args, **kwargs)
        return SingletonMeta._instances[cls]


class Database(metaclass=SingletonMeta):
    pass


def demo_metaclasses() -> None:
    print("\n== Metaclasses ==")
    print("registry keys:", sorted(PluginRegistry.registry))
    print("csv export:", PluginRegistry.registry["csv"]().export())
    print("metaclass singleton:", Database() is Database())
    print("type(Database):", type(Database).__name__)


# ---------------------------------------------------------------------------
# 4. Dataclasses
# ---------------------------------------------------------------------------
@dataclass(frozen=True, slots=True, order=True)
class Money:
    amount_cents: int
    currency: str = "USD"

    def __post_init__(self) -> None:
        if self.amount_cents < 0:
            raise ValueError("amount must be non-negative")


@dataclass(slots=True)
class Cart:
    owner: str
    items: list[str] = field(default_factory=list)   # never use [] as a default

    def add(self, sku: str) -> None:
        self.items.append(sku)


def demo_dataclasses() -> None:
    print("\n== Dataclasses ==")
    m1, m2 = Money(500), Money(750)
    print("ordering:", m1 < m2, "| equality:", Money(500) == m1)
    try:
        m1.amount_cents = 10  # frozen
    except AttributeError as exc:
        print("frozen:", type(exc).__name__)
    cart = Cart("alice")
    cart.add("SKU-1")
    print("cart:", cart)


# ---------------------------------------------------------------------------
# 5. Protocols (structural typing) and TypedDict
# ---------------------------------------------------------------------------
@runtime_checkable
class Closeable(Protocol):
    def close(self) -> None: ...


class FileLike:
    def close(self) -> None:
        print("FileLike closed")


class NotCloseable:
    pass


class UserRecord(TypedDict):
    id: int
    name: str


def shutdown(resource: Closeable) -> None:
    resource.close()


def demo_protocols() -> None:
    print("\n== Protocols & TypedDict ==")
    shutdown(FileLike())  # no inheritance needed
    print("isinstance NotCloseable:", isinstance(NotCloseable(), Closeable))
    user: UserRecord = {"id": 1, "name": "Ada"}
    print("typed dict:", user)


# ---------------------------------------------------------------------------
# 6. Context managers
# ---------------------------------------------------------------------------
class Timer:
    """Class-based context manager. __exit__ returns False: exceptions propagate."""

    def __enter__(self) -> "Timer":
        self.start = time.perf_counter()
        return self

    def __exit__(self, exc_type, exc, tb) -> bool:
        self.elapsed = time.perf_counter() - self.start
        return False


@contextmanager
def transaction(name: str):
    print(f"BEGIN {name}")
    try:
        yield name
    except Exception:
        print(f"ROLLBACK {name}")
        raise
    else:
        print(f"COMMIT {name}")


def demo_context_managers() -> None:
    print("\n== Context managers ==")
    with Timer() as t:
        sum(range(1000))
    print("timer elapsed is float:", isinstance(t.elapsed, float))
    with transaction("orders"):
        pass
    try:
        with transaction("payments"):
            raise RuntimeError("boom")
    except RuntimeError:
        print("exception re-raised to caller")
    with ExitStack() as stack:
        resources = [stack.enter_context(nullcontext(i)) for i in range(2)]
        print("ExitStack entered:", resources)


# ---------------------------------------------------------------------------
# 7. __slots__ and memory
# ---------------------------------------------------------------------------
class PointDict:
    def __init__(self, x: int, y: int) -> None:
        self.x = x
        self.y = y


class PointSlots:
    __slots__ = ("x", "y")

    def __init__(self, x: int, y: int) -> None:
        self.x = x
        self.y = y


def demo_slots() -> None:
    print("\n== __slots__ ==")
    d, s = PointDict(1, 2), PointSlots(1, 2)
    print("has __dict__:", hasattr(d, "__dict__"), "| slots has __dict__:", hasattr(s, "__dict__"))
    try:
        s.z = 3  # type: ignore[attr-defined]
    except AttributeError:
        print("slots blocks arbitrary attributes")


# ---------------------------------------------------------------------------
# 8. Pickling
# ---------------------------------------------------------------------------
@dataclass
class Job:
    job_id: int
    payload: dict


def demo_pickling() -> None:
    print("\n== Pickling ==")
    blob = pickle.dumps(Job(1, {"k": "v"}))
    restored = pickle.loads(blob)
    print("round trip:", restored)
    print("never unpickle untrusted data; use JSON/msgpack for external input")


# ---------------------------------------------------------------------------
# 9. Import system introspection
# ---------------------------------------------------------------------------
def demo_import_system() -> None:
    print("\n== Import system ==")
    spec = importlib.util.find_spec("json")
    print("json spec origin exists:", spec is not None and spec.origin is not None)
    print("sys.modules cached:", "json" in sys.modules)
    print("json.dumps available:", callable(json.dumps))


def main() -> None:
    demo_decorators()
    demo_descriptors()
    demo_metaclasses()
    demo_dataclasses()
    demo_protocols()
    demo_context_managers()
    demo_slots()
    demo_pickling()
    demo_import_system()


if __name__ == "__main__":
    main()
