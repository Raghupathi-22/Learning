"""Data structures examples for interview preparation (standard library only).

Covers: list/tuple/dict/set behaviour, dict ordering and resizing, collections
(deque, Counter, defaultdict, OrderedDict, ChainMap, namedtuple), heapq,
bisect, LinkedList, BST, Trie, LRU cache (two implementations), adjacency-list
Graph, and Union-Find. Every section asserts its expected behaviour.

Run:  python data_structures.py
"""
from __future__ import annotations

import bisect
import heapq
import sys
from collections import ChainMap, Counter, OrderedDict, defaultdict, deque, namedtuple
from dataclasses import dataclass
from typing import Any, Dict, Generic, Hashable, Iterable, Iterator, List, Optional, Set, Tuple, TypeVar

T = TypeVar("T")


# ---------------------------------------------------------------------------
# Built-in containers: behaviour and resizing
# ---------------------------------------------------------------------------
def dict_resizing_demo(n: int = 10_000) -> List[Tuple[int, int]]:
    """Return (length, capacity-ish getsizeof) pairs showing amortized growth steps."""
    d: Dict[int, int] = {}
    last = sys.getsizeof(d)
    steps: List[Tuple[int, int]] = []
    for i in range(n):
        d[i] = i
        size = sys.getsizeof(d)
        if size != last:  # the table was reallocated (resize)
            steps.append((len(d), size))
            last = size
    return steps


def dict_ordering_demo() -> List[str]:
    d = {"b": 2, "a": 1}
    d["c"] = 3
    del d["b"]
    d["b"] = 20          # re-inserted: goes to the end
    return list(d)        # insertion order is guaranteed since Python 3.7


def set_and_hash_demo() -> Tuple[bool, bool]:
    class Point:
        def __init__(self, x: int, y: int) -> None:
            self.x, self.y = x, y

        def __eq__(self, other: object) -> bool:
            return isinstance(other, Point) and (self.x, self.y) == (other.x, other.y)

        def __hash__(self) -> int:
            return hash((self.x, self.y))  # equal objects must hash equally

    s = {Point(1, 2)}
    return Point(1, 2) in s, Point(2, 1) in s


def tuple_immutability_demo() -> Tuple[bool, bool]:
    t = (1, [2, 3])
    t[1].append(4)  # the tuple is immutable, the list inside is not
    try:
        t[0] = 9  # type: ignore[index]
        raised = False
    except TypeError:
        raised = True
    return raised, t[1] == [2, 3, 4]


# ---------------------------------------------------------------------------
# collections
# ---------------------------------------------------------------------------
def collections_demo() -> Dict[str, Any]:
    dq: deque = deque([1, 2, 3], maxlen=4)
    dq.appendleft(0)        # O(1) at both ends
    dq.append(4)            # maxlen drops from the opposite end
    counts = Counter("mississippi")
    groups: Dict[str, List[int]] = defaultdict(list)
    for word, n in [("a", 1), ("b", 2), ("a", 3)]:
        groups[word].append(n)
    od: "OrderedDict[str, int]" = OrderedDict([("x", 1), ("y", 2)])
    od.move_to_end("x")     # reorder in O(1)
    chain = ChainMap({"env": "dev"}, {"env": "prod", "region": "eu"})
    Pair = namedtuple("Pair", ["left", "right"])
    p = Pair(1, right=2)
    return {
        "deque": list(dq),
        "counter_top": counts.most_common(1)[0],
        "defaultdict": dict(groups),
        "ordereddict": list(od),
        "chainmap_env": chain["env"],
        "chainmap_region": chain["region"],
        "namedtuple": (p.left, p.right, p._asdict()),
    }


# ---------------------------------------------------------------------------
# heapq and bisect
# ---------------------------------------------------------------------------
def heap_top_k(nums: Iterable[int], k: int) -> List[int]:
    """Top-k largest using a size-k min-heap: O(n log k)."""
    heap: List[int] = []
    for x in nums:
        if len(heap) < k:
            heapq.heappush(heap, x)
        elif x > heap[0]:
            heapq.heapreplace(heap, x)
    return sorted(heap, reverse=True)


def bisect_demo(values: List[int], target: int) -> Tuple[int, bool]:
    """Insertion point into a sorted list and whether the value is present."""
    idx = bisect.bisect_left(values, target)
    return idx, idx < len(values) and values[idx] == target


# ---------------------------------------------------------------------------
# Singly linked list
# ---------------------------------------------------------------------------
class _Node(Generic[T]):
    __slots__ = ("value", "next")

    def __init__(self, value: T, nxt: Optional["_Node[T]"] = None) -> None:
        self.value = value
        self.next = nxt


class LinkedList(Generic[T]):
    def __init__(self, items: Iterable[T] = ()) -> None:
        self.head: Optional[_Node[T]] = None
        self._size = 0
        for item in items:
            self.push_back(item)

    def __len__(self) -> int:
        return self._size

    def __iter__(self) -> Iterator[T]:
        cur = self.head
        while cur:
            yield cur.value
            cur = cur.next

    def push_front(self, value: T) -> None:
        self.head = _Node(value, self.head)
        self._size += 1

    def push_back(self, value: T) -> None:
        node = _Node(value)
        if self.head is None:
            self.head = node
        else:
            cur = self.head
            while cur.next:
                cur = cur.next
            cur.next = node
        self._size += 1

    def reverse(self) -> None:
        prev: Optional[_Node[T]] = None
        cur = self.head
        while cur:
            cur.next, prev, cur = prev, cur, cur.next
        self.head = prev


# ---------------------------------------------------------------------------
# Binary search tree (unbalanced; mention AVL/Red-Black in interviews)
# ---------------------------------------------------------------------------
@dataclass
class _TreeNode:
    key: int
    left: Optional["_TreeNode"] = None
    right: Optional["_TreeNode"] = None


class BST:
    def __init__(self) -> None:
        self.root: Optional[_TreeNode] = None

    def insert(self, key: int) -> None:
        def _ins(node: Optional[_TreeNode], key: int) -> _TreeNode:
            if node is None:
                return _TreeNode(key)
            if key < node.key:
                node.left = _ins(node.left, key)
            elif key > node.key:
                node.right = _ins(node.right, key)
            return node

        self.root = _ins(self.root, key)

    def contains(self, key: int) -> bool:
        cur = self.root
        while cur:
            if key == cur.key:
                return True
            cur = cur.left if key < cur.key else cur.right
        return False

    def inorder(self) -> List[int]:
        out: List[int] = []

        def _walk(n: Optional[_TreeNode]) -> None:
            if n:
                _walk(n.left)
                out.append(n.key)
                _walk(n.right)

        _walk(self.root)
        return out

    def height(self) -> int:
        def _h(n: Optional[_TreeNode]) -> int:
            return 0 if n is None else 1 + max(_h(n.left), _h(n.right))

        return _h(self.root)


# ---------------------------------------------------------------------------
# Trie (prefix tree)
# ---------------------------------------------------------------------------
class Trie:
    def __init__(self) -> None:
        self._children: Dict[str, "Trie"] = {}
        self._is_word = False

    def insert(self, word: str) -> None:
        node = self
        for ch in word:
            node = node._children.setdefault(ch, Trie())
        node._is_word = True

    def _find(self, prefix: str) -> Optional["Trie"]:
        node: Optional[Trie] = self
        for ch in prefix:
            if node is None:
                return None
            node = node._children.get(ch)
        return node

    def search(self, word: str) -> bool:
        node = self._find(word)
        return bool(node and node._is_word)

    def starts_with(self, prefix: str) -> List[str]:
        start = self._find(prefix)
        results: List[str] = []

        def _collect(node: "Trie", path: str) -> None:
            if node._is_word:
                results.append(path)
            for ch, child in sorted(node._children.items()):
                _collect(child, path + ch)

        if start is not None:
            _collect(start, prefix)
        return results


# ---------------------------------------------------------------------------
# LRU cache: (1) OrderedDict, (2) manual doubly linked list + dict
# ---------------------------------------------------------------------------
class LRUCacheOrdered:
    def __init__(self, capacity: int) -> None:
        self.capacity = capacity
        self._d: "OrderedDict[Hashable, Any]" = OrderedDict()

    def get(self, key: Hashable) -> Any:
        if key not in self._d:
            return -1
        self._d.move_to_end(key)
        return self._d[key]

    def put(self, key: Hashable, value: Any) -> None:
        if key in self._d:
            self._d.move_to_end(key)
        self._d[key] = value
        if len(self._d) > self.capacity:
            self._d.popitem(last=False)  # evict least recently used


class _DNode:
    __slots__ = ("key", "value", "prev", "next")

    def __init__(self, key: Hashable = None, value: Any = None) -> None:
        self.key, self.value = key, value
        self.prev: Optional[_DNode] = None
        self.next: Optional[_DNode] = None


class LRUCache:
    """O(1) get/put using a hash map plus a doubly linked list with sentinels."""

    def __init__(self, capacity: int) -> None:
        self.capacity = capacity
        self._map: Dict[Hashable, _DNode] = {}
        self._head = _DNode()  # most recent side
        self._tail = _DNode()  # least recent side
        self._head.next = self._tail
        self._tail.prev = self._head

    def _unlink(self, node: _DNode) -> None:
        node.prev.next, node.next.prev = node.next, node.prev  # type: ignore[union-attr]

    def _push_front(self, node: _DNode) -> None:
        node.prev, node.next = self._head, self._head.next
        self._head.next.prev = node  # type: ignore[union-attr]
        self._head.next = node

    def get(self, key: Hashable) -> Any:
        node = self._map.get(key)
        if node is None:
            return -1
        self._unlink(node)
        self._push_front(node)
        return node.value

    def put(self, key: Hashable, value: Any) -> None:
        node = self._map.get(key)
        if node:
            node.value = value
            self._unlink(node)
            self._push_front(node)
            return
        if len(self._map) >= self.capacity:
            lru = self._tail.prev
            assert lru is not None and lru is not self._head
            self._unlink(lru)
            del self._map[lru.key]
        node = _DNode(key, value)
        self._map[key] = node
        self._push_front(node)


# ---------------------------------------------------------------------------
# Graph: adjacency list
# ---------------------------------------------------------------------------
class Graph:
    def __init__(self, directed: bool = False) -> None:
        self.directed = directed
        self.adj: Dict[Hashable, List[Hashable]] = defaultdict(list)

    def add_edge(self, u: Hashable, v: Hashable) -> None:
        self.adj[u].append(v)
        if not self.directed:
            self.adj[v].append(u)
        else:
            self.adj.setdefault(v, [])

    def bfs(self, start: Hashable) -> List[Hashable]:
        seen = {start}
        order: List[Hashable] = []
        q = deque([start])
        while q:
            node = q.popleft()
            order.append(node)
            for nxt in self.adj[node]:
                if nxt not in seen:
                    seen.add(nxt)
                    q.append(nxt)
        return order


# ---------------------------------------------------------------------------
# Union-Find with path compression and union by size
# ---------------------------------------------------------------------------
class UnionFind:
    def __init__(self, n: int) -> None:
        self.parent = list(range(n))
        self.size = [1] * n
        self.components = n

    def find(self, x: int) -> int:
        while self.parent[x] != x:
            self.parent[x] = self.parent[self.parent[x]]  # path halving
            x = self.parent[x]
        return x

    def union(self, a: int, b: int) -> bool:
        ra, rb = self.find(a), self.find(b)
        if ra == rb:
            return False
        if self.size[ra] < self.size[rb]:
            ra, rb = rb, ra
        self.parent[rb] = ra
        self.size[ra] += self.size[rb]
        self.components -= 1
        return True


def main() -> None:
    steps = dict_resizing_demo(1_000)
    assert len(steps) > 1 and all(a[0] < b[0] for a, b in zip(steps, steps[1:]))
    print("dict resizing steps (len, bytes):", steps[:3], "...")

    assert dict_ordering_demo() == ["a", "c", "b"]
    assert set_and_hash_demo() == (True, False)
    assert tuple_immutability_demo() == (True, True)
    print("dict/set/tuple semantics: ok")

    c = collections_demo()
    assert c["deque"] == [1, 2, 3, 4]
    assert c["counter_top"] == ("i", 4)
    assert c["defaultdict"] == {"a": [1, 3], "b": [2]}
    assert c["ordereddict"] == ["y", "x"]
    assert c["chainmap_env"] == "dev" and c["chainmap_region"] == "eu"
    assert c["namedtuple"][:2] == (1, 2)
    print("collections: ok")

    assert heap_top_k([5, 1, 9, 3, 7, 8], 3) == [9, 8, 7]
    assert bisect_demo([1, 3, 5, 7], 5) == (2, True)
    assert bisect_demo([1, 3, 5, 7], 4) == (2, False)
    print("heapq + bisect: ok")

    ll = LinkedList([1, 2, 3])
    ll.push_front(0)
    ll.reverse()
    assert list(ll) == [3, 2, 1, 0] and len(ll) == 4
    print("LinkedList: ok")

    bst = BST()
    for k in [5, 3, 8, 1, 4, 9, 3]:
        bst.insert(k)
    assert bst.inorder() == [1, 3, 4, 5, 8, 9]
    assert bst.contains(4) and not bst.contains(7)
    assert bst.height() == 3
    print("BST: ok")

    trie = Trie()
    for w in ["car", "cart", "cat", "dog"]:
        trie.insert(w)
    assert trie.search("cart") and not trie.search("ca")
    assert trie.starts_with("car") == ["car", "cart"]
    print("Trie: ok")

    for cache_cls in (LRUCacheOrdered, LRUCache):
        cache = cache_cls(2)
        cache.put(1, 1)
        cache.put(2, 2)
        assert cache.get(1) == 1
        cache.put(3, 3)            # evicts key 2
        assert cache.get(2) == -1
        cache.put(4, 4)            # evicts key 1
        assert cache.get(1) == -1 and cache.get(3) == 3 and cache.get(4) == 4
    print("LRU cache (OrderedDict and manual DLL): ok")

    g = Graph()
    for u, v in [("A", "B"), ("A", "C"), ("B", "D"), ("C", "D")]:
        g.add_edge(u, v)
    assert g.bfs("A") == ["A", "B", "C", "D"]
    print("Graph adjacency list + BFS: ok")

    uf = UnionFind(5)
    assert uf.union(0, 1) and uf.union(1, 2) and not uf.union(0, 2)
    assert uf.find(0) == uf.find(2) and uf.components == 3
    print("Union-Find: ok")

    print("All data structure examples passed.")


if __name__ == "__main__":
    main()
