"""Core Python examples for interview preparation.

Run: python core_examples.py
Target: Python 3.12+ (standard library only).
"""

from __future__ import annotations

import copy
import logging
import sys
from pathlib import Path
from typing import Iterable


# ---------------------------------------------------------------------------
# 1. Data types and mutability
# ---------------------------------------------------------------------------
def demo_mutability() -> None:
    print("\n== Mutability ==")
    # Immutable: int, str, tuple, frozenset. Mutable: list, dict, set.
    a = "abc"
    b = a
    b += "d"           # creates a new str; a is unchanged
    print("str:", a, b)

    x = [1, 2]
    y = x
    y.append(3)        # mutates the shared list
    print("list shared:", x, y, "same object:", x is y)

    # Tuples are immutable, but may hold mutable items.
    t = ([1], 2)
    t[0].append(99)
    print("tuple with mutable item:", t)


# ---------------------------------------------------------------------------
# 2. Scoping (LEGB) and closures
# ---------------------------------------------------------------------------
counter_value = "global"


def demo_legb() -> None:
    print("\n== LEGB scoping ==")
    enclosing = "enclosing"

    def inner() -> None:
        local = "local"
        print("L:", local, "| E:", enclosing, "| G:", counter_value, "| B:", len.__name__)

    inner()


def make_counter():
    """Closure: inner function captures `count` from enclosing scope."""
    count = 0

    def increment() -> int:
        nonlocal count
        count += 1
        return count

    return increment


def demo_closure() -> None:
    print("\n== Closures ==")
    c1 = make_counter()
    c2 = make_counter()
    print("c1:", c1(), c1(), "c2:", c2())

    # Late-binding pitfall: all lambdas see the final value of i.
    late = [lambda: i for i in range(3)]
    # Fix: bind the current value as a default argument.
    bound = [lambda i=i: i for i in range(3)]
    print("late binding:", [f() for f in late], "bound:", [f() for f in bound])


# ---------------------------------------------------------------------------
# 3. Comprehensions and generator expressions
# ---------------------------------------------------------------------------
def demo_comprehensions() -> None:
    print("\n== Comprehensions ==")
    squares = {n: n * n for n in range(5)}
    evens = {n % 3 for n in range(10)}
    flat = [x for row in [[1, 2], [3, 4]] for x in row]
    lazy_sum = sum(n * n for n in range(1_000))  # generator expression: O(1) memory
    print("dict:", squares)
    print("set:", evens)
    print("flat:", flat)
    print("lazy sum:", lazy_sum)


# ---------------------------------------------------------------------------
# 4. Exceptions
# ---------------------------------------------------------------------------
class InsufficientFundsError(Exception):
    """Domain-specific exception with extra context."""

    def __init__(self, balance: float, amount: float) -> None:
        super().__init__(f"balance {balance} < amount {amount}")
        self.balance = balance
        self.amount = amount


def withdraw(balance: float, amount: float) -> float:
    if amount > balance:
        raise InsufficientFundsError(balance, amount)
    return balance - amount


def demo_exceptions() -> None:
    print("\n== Exceptions ==")
    try:
        withdraw(10, 50)
    except InsufficientFundsError as exc:
        print("caught:", exc, "| balance:", exc.balance)
    else:
        print("no error")
    finally:
        print("finally always runs")

    try:
        try:
            int("x")
        except ValueError as inner:
            raise RuntimeError("wrapped") from inner   # exception chaining
    except RuntimeError as outer:
        print("cause:", type(outer.__cause__).__name__)


# ---------------------------------------------------------------------------
# 5. *args / **kwargs and keyword-only parameters
# ---------------------------------------------------------------------------
def describe(a: int, /, b: int, *args: int, flag: bool = False, **kwargs: str) -> str:
    """a is positional-only, b is positional-or-keyword, flag is keyword-only."""
    return f"a={a} b={b} args={args} flag={flag} kwargs={kwargs}"


def demo_args_kwargs() -> None:
    print("\n== *args / **kwargs ==")
    print(describe(1, 2, 3, 4, flag=True, color="red"))
    params = {"flag": True, "tag": "x"}
    print(describe(1, 2, **params))


# ---------------------------------------------------------------------------
# 6. is vs ==, small-int caching, interning
# ---------------------------------------------------------------------------
def demo_identity() -> None:
    print("\n== is vs == ==")
    a = [1, 2]
    b = [1, 2]
    print("== :", a == b, "| is :", a is b)
    small_a, small_b = int("256"), int("256")
    big_a, big_b = int("1000"), int("1000")
    print("small ints cached:", small_a is small_b, "| large ints:", big_a is big_b)
    print("None check idiom:", None is None)


# ---------------------------------------------------------------------------
# 7. Shallow vs deep copy
# ---------------------------------------------------------------------------
def demo_copy() -> None:
    print("\n== copy vs deepcopy ==")
    original = {"tags": ["a", "b"]}
    shallow = copy.copy(original)
    deep = copy.deepcopy(original)
    original["tags"].append("c")
    print("shallow sees change:", shallow["tags"])
    print("deep isolated:", deep["tags"])


# ---------------------------------------------------------------------------
# 8. pathlib
# ---------------------------------------------------------------------------
def demo_pathlib() -> None:
    print("\n== pathlib ==")
    base = Path(__file__).resolve().parent
    target = base / "sample_output.txt"
    target.write_text("hello pathlib\n", encoding="utf-8")
    print("exists:", target.exists(), "| name:", target.name, "| suffix:", target.suffix)
    print("content:", target.read_text(encoding="utf-8").strip())
    target.unlink()  # clean up
    print("cleaned up:", not target.exists())


# ---------------------------------------------------------------------------
# 9. Logging (structured, not print)
# ---------------------------------------------------------------------------
def demo_logging() -> None:
    print("\n== logging ==")
    logger = logging.getLogger("core_examples")
    handler = logging.StreamHandler(sys.stdout)
    handler.setFormatter(logging.Formatter("%(levelname)s %(name)s: %(message)s"))
    logger.handlers = [handler]
    logger.setLevel(logging.INFO)
    logger.propagate = False
    logger.debug("hidden at INFO level")
    logger.info("order %s processed", 42)
    logger.warning("retrying payment")


# ---------------------------------------------------------------------------
# 10. Typing basics (PEP 604 unions, PEP 585 builtin generics)
# ---------------------------------------------------------------------------
def total_length(items: Iterable[str | bytes]) -> int:
    return sum(len(i) for i in items)


def demo_typing() -> None:
    print("\n== Typing basics ==")
    print("total length:", total_length(["ab", b"cde"]))


# ---------------------------------------------------------------------------
# Entry point
# ---------------------------------------------------------------------------
def main() -> None:
    demo_mutability()
    demo_legb()
    demo_closure()
    demo_comprehensions()
    demo_exceptions()
    demo_args_kwargs()
    demo_identity()
    demo_copy()
    demo_pathlib()
    demo_logging()
    demo_typing()


if __name__ == "__main__":
    main()
