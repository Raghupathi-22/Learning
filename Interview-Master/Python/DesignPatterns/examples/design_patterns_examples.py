"""Design pattern examples in idiomatic Python (standard library only).

Covers GoF patterns (Pythonic variants), SOLID, Repository, Unit of Work,
Dependency Injection, and Circuit Breaker.

Run:  python design_patterns_examples.py
"""
from __future__ import annotations

import functools
import time
from abc import ABC, abstractmethod
from collections.abc import Callable, Iterator
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional, Protocol


# ---------------------------------------------------------------------------
# Singleton: a module is already a singleton; metaclass variant shown too.
# ---------------------------------------------------------------------------
class _Config:
    def __init__(self) -> None:
        self.env = "prod"


config = _Config()  # module-level instance = Pythonic singleton


class SingletonMeta(type):
    _instances: Dict[type, Any] = {}

    def __call__(cls, *args: Any, **kwargs: Any) -> Any:
        if cls not in cls._instances:
            cls._instances[cls] = super().__call__(*args, **kwargs)
        return cls._instances[cls]


class Database(metaclass=SingletonMeta):
    def __init__(self) -> None:
        self.connected = True


# ---------------------------------------------------------------------------
# Factory: registry of creators keyed by name (open/closed friendly).
# ---------------------------------------------------------------------------
class Notifier(Protocol):
    def send(self, message: str) -> str: ...


class EmailNotifier:
    def send(self, message: str) -> str:
        return f"email:{message}"


class SmsNotifier:
    def send(self, message: str) -> str:
        return f"sms:{message}"


_NOTIFIERS: Dict[str, Callable[[], Notifier]] = {
    "email": EmailNotifier,
    "sms": SmsNotifier,
}


def notifier_factory(kind: str) -> Notifier:
    try:
        return _NOTIFIERS[kind]()
    except KeyError as exc:
        raise ValueError(f"unknown notifier: {kind}") from exc


# ---------------------------------------------------------------------------
# Builder: dataclass with fluent setters, or keyword arguments in Python.
# ---------------------------------------------------------------------------
@dataclass
class HttpRequest:
    url: str
    method: str = "GET"
    headers: Dict[str, str] = field(default_factory=dict)
    timeout: float = 5.0


class HttpRequestBuilder:
    def __init__(self, url: str) -> None:
        self._req = HttpRequest(url=url)

    def method(self, m: str) -> "HttpRequestBuilder":
        self._req.method = m
        return self

    def header(self, k: str, v: str) -> "HttpRequestBuilder":
        self._req.headers[k] = v
        return self

    def build(self) -> HttpRequest:
        return self._req


# ---------------------------------------------------------------------------
# Strategy: plain callables replace one-method classes.
# ---------------------------------------------------------------------------
def price_regular(amount: float) -> float:
    return amount


def price_vip(amount: float) -> float:
    return amount * 0.8


def checkout(amount: float, strategy: Callable[[float], float] = price_regular) -> float:
    return round(strategy(amount), 2)


# ---------------------------------------------------------------------------
# Observer: subscribers are callables; Subject stays decoupled.
# ---------------------------------------------------------------------------
class EventBus:
    def __init__(self) -> None:
        self._subs: Dict[str, List[Callable[[Any], None]]] = {}

    def subscribe(self, topic: str, handler: Callable[[Any], None]) -> None:
        self._subs.setdefault(topic, []).append(handler)

    def publish(self, topic: str, payload: Any) -> None:
        for handler in self._subs.get(topic, []):
            handler(payload)


# ---------------------------------------------------------------------------
# Decorator: function decorators (Pythonic) and object wrappers (GoF).
# ---------------------------------------------------------------------------
def logged(fn: Callable[..., Any]) -> Callable[..., Any]:
    calls: List[str] = []

    @functools.wraps(fn)
    def wrapper(*args: Any, **kwargs: Any) -> Any:
        calls.append(fn.__name__)
        return fn(*args, **kwargs)

    wrapper.calls = calls  # type: ignore[attr-defined]
    return wrapper


class UppercaseNotifier:
    """Object decorator: adds behaviour around any Notifier."""

    def __init__(self, inner: Notifier) -> None:
        self._inner = inner

    def send(self, message: str) -> str:
        return self._inner.send(message.upper())


# ---------------------------------------------------------------------------
# Adapter: make a legacy API match the interface the app expects.
# ---------------------------------------------------------------------------
class LegacyXmlPrinter:
    def print_xml(self, xml_text: str) -> str:
        return f"<printed>{xml_text}</printed>"


class JsonPrinterAdapter:
    """Exposes print_json(dict) on top of the legacy XML printer."""

    def __init__(self, legacy: LegacyXmlPrinter) -> None:
        self._legacy = legacy

    def print_json(self, data: Dict[str, Any]) -> str:
        body = "".join(f"<{k}>{v}</{k}>" for k, v in data.items())
        return self._legacy.print_xml(body)


# ---------------------------------------------------------------------------
# Command: encapsulate actions with undo support.
# ---------------------------------------------------------------------------
class Command(ABC):
    @abstractmethod
    def execute(self) -> None: ...

    @abstractmethod
    def undo(self) -> None: ...


class Document:
    def __init__(self) -> None:
        self.text = ""


class AppendCommand(Command):
    def __init__(self, doc: Document, s: str) -> None:
        self._doc, self._s = doc, s

    def execute(self) -> None:
        self._doc.text += self._s

    def undo(self) -> None:
        self._doc.text = self._doc.text[: -len(self._s)]


class CommandHistory:
    def __init__(self) -> None:
        self._done: List[Command] = []

    def run(self, cmd: Command) -> None:
        cmd.execute()
        self._done.append(cmd)

    def undo(self) -> None:
        if self._done:
            self._done.pop().undo()


# ---------------------------------------------------------------------------
# Iterator: generator function is the idiomatic iterator.
# ---------------------------------------------------------------------------
class Countdown:
    def __init__(self, start: int) -> None:
        self._start = start

    def __iter__(self) -> Iterator[int]:
        n = self._start
        while n > 0:
            yield n
            n -= 1


# ---------------------------------------------------------------------------
# State: each state is an object that decides the next transition.
# ---------------------------------------------------------------------------
class OrderState(ABC):
    @abstractmethod
    def next(self, order: "Order") -> None: ...


class Pending(OrderState):
    def next(self, order: "Order") -> None:
        order.state = Shipped()


class Shipped(OrderState):
    def next(self, order: "Order") -> None:
        order.state = Delivered()


class Delivered(OrderState):
    def next(self, order: "Order") -> None:
        raise RuntimeError("already delivered")


class Order:
    def __init__(self) -> None:
        self.state: OrderState = Pending()

    def advance(self) -> None:
        self.state.next(self)


# ---------------------------------------------------------------------------
# Template Method: base defines the skeleton, subclasses fill hooks.
# ---------------------------------------------------------------------------
class DataReport(ABC):
    def generate(self) -> str:  # template method
        return "\n".join([self.header(), self.body(), self.footer()])

    def header(self) -> str:
        return "== report =="

    @abstractmethod
    def body(self) -> str: ...

    def footer(self) -> str:
        return "== end =="


class SalesReport(DataReport):
    def body(self) -> str:
        return "sales: 42"


# ---------------------------------------------------------------------------
# Proxy: __getattr__ forwards to a lazily created real object and logs access.
# ---------------------------------------------------------------------------
class ExpensiveService:
    created = 0

    def __init__(self) -> None:
        ExpensiveService.created += 1

    def compute(self, x: int) -> int:
        return x * 10


class LazyLoggingProxy:
    def __init__(self, factory: Callable[[], Any]) -> None:
        object.__setattr__(self, "_factory", factory)
        object.__setattr__(self, "_real", None)
        object.__setattr__(self, "access_log", [])

    def _get_real(self) -> Any:
        if self._real is None:  # type: ignore[attr-defined]
            object.__setattr__(self, "_real", self._factory())
        return self._real  # type: ignore[attr-defined]

    def __getattr__(self, name: str) -> Any:  # only called for missing attributes
        self.access_log.append(name)
        return getattr(self._get_real(), name)


# ---------------------------------------------------------------------------
# SOLID: small, focused abstractions the rest of the code depends on.
# ---------------------------------------------------------------------------
class ReportStore(Protocol):  # Dependency Inversion: depend on abstraction
    def save(self, key: str, value: str) -> None: ...
    def load(self, key: str) -> Optional[str]: ...


class ReportService:  # Single Responsibility: orchestration only
    def __init__(self, store: ReportStore) -> None:  # Dependency Injection
        self._store = store

    def publish(self, key: str, text: str) -> None:
        self._store.save(key, text.strip())

    def fetch(self, key: str) -> Optional[str]:
        return self._store.load(key)


# ---------------------------------------------------------------------------
# Repository: collection-like interface hiding persistence details.
# ---------------------------------------------------------------------------
@dataclass(frozen=True)
class User:
    id: int
    name: str


class UserRepository(Protocol):
    def add(self, user: User) -> None: ...
    def get(self, user_id: int) -> Optional[User]: ...


class InMemoryUserRepository:
    def __init__(self) -> None:
        self._data: Dict[int, User] = {}

    def add(self, user: User) -> None:
        self._data[user.id] = user

    def get(self, user_id: int) -> Optional[User]:
        return self._data.get(user_id)


# ---------------------------------------------------------------------------
# Unit of Work: collect changes; commit all or roll back all.
# ---------------------------------------------------------------------------
class UnitOfWork:
    def __init__(self, repo: InMemoryUserRepository) -> None:
        self._repo = repo
        self._pending: List[User] = []

    def register_new(self, user: User) -> None:
        self._pending.append(user)

    def __enter__(self) -> "UnitOfWork":
        return self

    def __exit__(self, exc_type, exc, tb) -> bool:
        if exc_type is None:
            self.commit()
        else:
            self.rollback()
        return False  # propagate exceptions

    def commit(self) -> None:
        for user in self._pending:
            self._repo.add(user)
        self._pending.clear()

    def rollback(self) -> None:
        self._pending.clear()


# ---------------------------------------------------------------------------
# Circuit Breaker: fail fast after repeated failures, retry after cool-down.
# ---------------------------------------------------------------------------
class CircuitOpenError(RuntimeError):
    pass


class CircuitBreaker:
    def __init__(self, max_failures: int, reset_after: float,
                 clock: Callable[[], float] = time.monotonic) -> None:
        self._max = max_failures
        self._reset_after = reset_after
        self._clock = clock
        self._failures = 0
        self._opened_at: Optional[float] = None

    @property
    def state(self) -> str:
        if self._opened_at is None:
            return "CLOSED"
        if self._clock() - self._opened_at >= self._reset_after:
            return "HALF_OPEN"
        return "OPEN"

    def call(self, fn: Callable[..., Any], *args: Any, **kwargs: Any) -> Any:
        if self.state == "OPEN":
            raise CircuitOpenError("circuit is open")
        try:
            result = fn(*args, **kwargs)
        except Exception:
            self._failures += 1
            if self._failures >= self._max or self.state == "HALF_OPEN":
                self._opened_at = self._clock()
            raise
        self._failures = 0
        self._opened_at = None
        return result


# ---------------------------------------------------------------------------
# Demonstrations / self-checks
# ---------------------------------------------------------------------------
def main() -> None:
    assert config.env == "prod"
    assert Database() is Database()
    print("Singleton: ok")

    assert notifier_factory("email").send("hi") == "email:hi"
    try:
        notifier_factory("pigeon")
    except ValueError:
        pass
    else:
        raise AssertionError("expected ValueError")
    print("Factory: ok")

    req = HttpRequestBuilder("https://x.test").method("POST").header("A", "1").build()
    assert (req.method, req.headers, req.timeout) == ("POST", {"A": "1"}, 5.0)
    print("Builder: ok")

    assert checkout(100, price_vip) == 80.0 and checkout(100) == 100.0
    print("Strategy: ok")

    bus = EventBus()
    seen: List[Any] = []
    bus.subscribe("order", seen.append)
    bus.subscribe("order", lambda p: seen.append(p * 2))
    bus.publish("order", 3)
    assert seen == [3, 6]
    print("Observer: ok")

    @logged
    def add(a: int, b: int) -> int:
        return a + b

    assert add(1, 2) == 3 and add.calls == ["add"]  # type: ignore[attr-defined]
    assert UppercaseNotifier(EmailNotifier()).send("hi") == "email:HI"
    print("Decorator (function + object): ok")

    adapter = JsonPrinterAdapter(LegacyXmlPrinter())
    assert adapter.print_json({"a": 1}) == "<printed><a>1</a></printed>"
    print("Adapter: ok")

    doc = Document()
    hist = CommandHistory()
    hist.run(AppendCommand(doc, "foo"))
    hist.run(AppendCommand(doc, "bar"))
    hist.undo()
    assert doc.text == "foo"
    print("Command with undo: ok")

    assert list(Countdown(3)) == [3, 2, 1]
    print("Iterator: ok")

    order = Order()
    order.advance(); order.advance()
    assert isinstance(order.state, Delivered)
    try:
        order.advance()
    except RuntimeError:
        pass
    else:
        raise AssertionError("expected RuntimeError")
    print("State machine: ok")

    assert SalesReport().generate() == "== report ==\nsales: 42\n== end =="
    print("Template Method: ok")

    ExpensiveService.created = 0
    proxy = LazyLoggingProxy(ExpensiveService)
    assert ExpensiveService.created == 0  # not created yet
    assert proxy.compute(4) == 40
    assert proxy.compute(5) == 50 and ExpensiveService.created == 1
    assert proxy.access_log == ["compute", "compute"]
    print("Proxy (lazy + logging): ok")

    class MemoryStore:
        def __init__(self) -> None:
            self.data: Dict[str, str] = {}

        def save(self, key: str, value: str) -> None:
            self.data[key] = value

        def load(self, key: str) -> Optional[str]:
            return self.data.get(key)

    service = ReportService(MemoryStore())  # DI: inject a fake store
    service.publish("r1", "  quarterly  ")
    assert service.fetch("r1") == "quarterly"
    print("SOLID / Dependency Injection: ok")

    repo = InMemoryUserRepository()
    with UnitOfWork(repo) as uow:
        uow.register_new(User(1, "ada"))
    assert repo.get(1) == User(1, "ada")
    try:
        with UnitOfWork(repo) as uow:
            uow.register_new(User(2, "bob"))
            raise RuntimeError("boom")
    except RuntimeError:
        pass
    assert repo.get(2) is None
    print("Repository + Unit of Work: ok")

    now = [0.0]
    breaker = CircuitBreaker(max_failures=2, reset_after=10, clock=lambda: now[0])

    def flaky() -> None:
        raise IOError("down")

    for _ in range(2):
        try:
            breaker.call(flaky)
        except IOError:
            pass
    assert breaker.state == "OPEN"
    try:
        breaker.call(lambda: "ok")
    except CircuitOpenError:
        pass
    else:
        raise AssertionError("expected CircuitOpenError")
    now[0] = 11.0
    assert breaker.state == "HALF_OPEN"
    assert breaker.call(lambda: "ok") == "ok" and breaker.state == "CLOSED"
    print("Circuit breaker: ok")

    print("All design pattern examples passed.")


if __name__ == "__main__":
    main()
