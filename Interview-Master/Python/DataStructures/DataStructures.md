# Python Data Structures — Interview Guide

> Companion code: [`examples/data_structures.py`](examples/data_structures.py) (standard library only, run with `python data_structures.py`; asserts run in `__main__`).

## 1. Built-in complexity table

| Structure | Access by index / key | Search | Insert | Delete | Notes |
|---|---|---|---|---|---|
| `list` | O(1) index | O(n) | append O(1) amortized; insert(0) O(n) | pop() O(1); pop(0) O(n) | Dynamic array |
| `tuple` | O(1) index | O(n) | — (immutable) | — | Hashable if items are |
| `dict` | O(1) avg | O(1) avg | O(1) avg amortized | O(1) avg | Hash table, insertion-ordered |
| `set` | — | O(1) avg | O(1) avg | O(1) avg | Hash table, no values |
| `collections.deque` | O(n) middle; O(1) ends | O(n) | O(1) at ends | O(1) at ends | Doubly linked blocks |
| `heapq` (list) | peek O(1) min | — | push O(log n) | pop O(log n) | Min-heap on a list |
| `bisect` on sorted list | O(log n) | O(log n) | insert O(n) | delete O(n) | Use for sorted static data |
| `OrderedDict` | O(1) | O(1) | O(1) | O(1) | `move_to_end` for LRU |

Worst case for dict/set is O(n) with pathological hashes; CPython uses randomized hashing for `str`/`bytes` to resist collisions attacks.

## 2. Hash table internals

```mermaid
flowchart LR
    K[key] --> H[hash(key)]
    H --> I[index = hash & mask]
    I --> P{slot empty?}
    P -- yes --> S[store entry]
    P -- no --> Q[probe next slot<br/>perturbed open addressing]
    Q --> E{key equal?}
    E -- yes --> U[update value]
    E -- no --> Q
```

- CPython dicts use **compact** storage: an index table of small ints plus a dense entries array. This keeps insertion order and improves cache behavior.
- When about two-thirds full, the table **resizes** (roughly 3x growth for small dicts, then amortized doubling). Resizing is O(n) but amortized O(1) per insert.
- `hash(obj)` must be consistent with `__eq__`: equal objects must have equal hashes, and mutable objects should not be hashable.

### Resizing observed (from the example)
The example prints `(len, sys.getsizeof)` each time the table reallocates; early steps land at 1, 6, 11 entries, showing growth in discrete jumps rather than per insert.

## 3. Dict ordering

- Since Python 3.7 (language guarantee), `dict` preserves insertion order.
- Deleting and re-inserting a key moves it to the end.
- Updating an existing key keeps its position.

## 4. Choosing a structure

```mermaid
flowchart TD
    A[Need a collection] --> B{Need key lookup?}
    B -- Yes --> C{Need order / ranges?}
    C -- Ordering only --> D[dict]
    C -- Sorted ranges --> E[sorted list + bisect or SortedContainers-style tree]
    B -- No --> F{Membership test only?}
    F -- Yes --> G[set]
    F -- No --> H{Both ends push/pop?}
    H -- Yes --> I[deque]
    H -- No --> J{Need min/max repeatedly?}
    J -- Yes --> K[heapq]
    J -- No --> L[list]
```

## 5. Collections module cheat sheet

| Type | Purpose | Interview tip |
|---|---|---|
| `deque` | Fast ends, bounded with `maxlen` | Use for BFS queues and sliding windows |
| `Counter` | Multiset counts | `most_common(k)` for top-k frequency |
| `defaultdict` | Auto-initialize missing keys | Avoids `if k not in d` boilerplate |
| `OrderedDict` | Order and `move_to_end` | Classic LRU building block |
| `ChainMap` | Layered lookups without copying | Config layering: env over defaults |
| `namedtuple` / `dataclass` | Lightweight records | Prefer `dataclass(slots=True)` for methods |

## 6. Structure diagrams

### LRU cache (doubly linked list + hash map)
```mermaid
flowchart LR
    H[HEAD sentinel] <--> A[key 3] <--> B[key 1] <--> C[key 4] <--> T[TAIL sentinel]
    M[(map: key to node)] -. O(1) lookup .-> A
    M -.-> B
    M -.-> C
    note1[MRU near HEAD, LRU near TAIL<br/>evict from TAIL.prev]
```

### Binary search tree
```mermaid
graph TD
    5 --> 3
    5 --> 8
    3 --> 1
    3 --> 4
    8 --> 9
```

### Trie for prefix "ca"
```mermaid
graph TD
    root --> c
    c --> a
    a --> r((car ✔))
    r --> t((cart ✔))
    a --> t2((cat ✔))
```

### Graph (adjacency list) BFS
```mermaid
graph LR
    A --- B
    A --- C
    B --- D
    C --- D
```

### Union-Find
```mermaid
flowchart TD
    R1[root 0] --> A1[1]
    R1 --> A2[2]
    R2[root 3] --> A3[4]
```

## 7. Implementation notes

| Structure | Key implementation detail | Complexity |
|---|---|---|
| Singly linked list | `push_back` walks the list: O(n). Keep a tail pointer for O(1) | Reverse in O(n) with three pointers |
| BST | Unbalanced; degenerates to O(n) on sorted input | Balanced trees: AVL, Red-Black |
| Trie | One dict per node; memory heavy but fast prefix queries | O(L) per op, L = word length |
| LRU | Sentinels remove edge cases | get/put O(1) |
| Union-Find | Path halving + union by size | ~O(α(n)) amortized |
| Graph BFS | `deque` plus visited set | O(V + E) |

## 8. Indicative benchmark

**Methodology**
- `timeit.repeat(..., number=1000, repeat=3)`, reporting the minimum; Python 3.14.4, Windows, single machine.
- Containers pre-filled with 100,000 integers.
- Operations: front insert + front removal (`list.insert(0)` + `pop(0)` vs `deque.appendleft` + `popleft`), and membership of a missing value (`list` vs `set`).

| Operation (1000 repetitions) | Time (min of 3) | Interpretation |
|---|---|---|
| `list.insert(0,x)` + `list.pop(0)` | ~0.049 s | O(n) shifting of 100k elements each time |
| `deque.appendleft` + `deque.popleft` | ~0.00004 s | O(1) at both ends, roughly three orders of magnitude faster here |
| `-1 in list` (100k items, miss) | ~0.82 s | Linear scan |
| `-1 in set` (100k items, miss) | ~0.00002 s | Hash lookup |

These are machine-specific; rerun with the same method on your hardware before quoting.

## 9. Best practices

1. Use `set` or `dict` for membership checks instead of `list`.
2. Use `deque` for queues; never `list.pop(0)` in loops.
3. Use `heapq` for priority queues; push tuples `(priority, counter, item)` to break ties safely.
4. Use `bisect.insort` for maintaining small sorted lists; use a proper sorted container for large dynamic data.
5. Use `defaultdict(list)` / `Counter` to simplify grouping and counting.
6. Keep dict keys immutable and hashable; use `tuple` instead of `list` as keys.
7. Pre-size or batch-build large collections (`list(comprehension)`, `dict.fromkeys`) to avoid repeated resizing.
8. Use `__slots__` on hot, numerous small objects to cut memory.

## 10. Anti-patterns

| Anti-pattern | Why it's slow or buggy | Fix |
|---|---|---|
| `x in some_list` inside a loop | O(n) per check, O(n²) overall | Convert to `set` once |
| `list.pop(0)` as a queue | O(n) shifting | `deque.popleft()` |
| `list.insert(0, x)` repeatedly | O(n) each | `deque.appendleft` or reverse at end |
| Mutable default argument `def f(x=[])` | Shared state across calls | `None` sentinel |
| Mutable objects as dict keys or set members | Hash changes, lookups break | Use tuples or frozen dataclasses |
| Hash/eq inconsistency in custom classes | Duplicates or lost entries | Define `__hash__` from the same fields as `__eq__` |
| Building strings with `+=` in a loop | Quadratic copies in some cases | `''.join(parts)` |
| Deleting from a list while iterating it | Skips elements | Build a new list or iterate a copy |

## 11. Frequently asked questions

**Q: Why is `dict` lookup O(1) on average but O(n) worst case?**
A: Hash collisions can chain probes. CPython's probing and randomized string hashing keep typical behavior O(1).

**Q: Does `set` preserve order?**
A: No guarantee. Use `dict` keys if order matters.

**Q: Why is `list` append amortized O(1)?**
A: Capacity grows geometrically (~1.125x in CPython), so reallocations are rare and their cost is spread across appends.

**Q: `tuple` vs `list` for performance?**
A: Tuples are slightly smaller and faster to create; they are also hashable when their contents are.

**Q: When is `OrderedDict` still useful, given `dict` is ordered?**
A: For `move_to_end` and `popitem(last=False)` operations, and explicit order-equality semantics.

**Q: How do I implement a priority queue with decrease-key?**
A: Use `heapq` with lazy deletion: push the new entry and skip stale ones on pop.

## 12. References

- Python docs: [Built-in types (complexity notes)](https://docs.python.org/3/library/stdtypes.html), [collections](https://docs.python.org/3/library/collections.html), [heapq](https://docs.python.org/3/library/heapq.html), [bisect](https://docs.python.org/3/library/bisect.html)
- Raymond Hettinger, [Modern Dictionaries](https://www.youtube.com/watch?v=p33CVV29OG8) (PyCon talk on compact dicts)
- [CPython `dictobject.c` design notes](https://github.com/python/cpython/blob/main/InternalDocs/)
- Cormen, Leiserson, Rivest, Stein, *Introduction to Algorithms* (CLRS)
- Sedgewick & Wayne, *Algorithms* (4th ed.)

## 13. Interview questions

### Basic

1. **What is the time complexity of `list.append`?**
   Amortized O(1).
2. **What is the time complexity of `x in list` vs `x in set`?**
   O(n) vs average O(1).
3. **Are Python dicts ordered?**
   Yes, insertion order is guaranteed since Python 3.7.
4. **What is a tuple and why is it hashable?**
   An immutable sequence; hashable if all its elements are hashable.
5. **What does `collections.Counter` do?**
   Counts hashable items and offers `most_common`.
6. **What is `defaultdict` used for?**
   Providing a default value for missing keys via a factory such as `list`.
7. **When would you use a `deque`?**
   Fast appends and pops at both ends, e.g., BFS queues or sliding windows.
8. **What is a heap?**
   A tree-based structure satisfying the heap property; Python's `heapq` implements a min-heap on a list.
9. **What does `bisect` do?**
   Performs binary search on sorted lists to find insertion points.
10. **What is a linked list?**
    A sequence of nodes each pointing to the next (and possibly previous) node.
11. **What is a BST?**
    A binary tree where left descendants are smaller and right descendants are larger than the node.
12. **What is a trie?**
    A tree where each path from the root spells a string prefix; used for prefix search.

### Intermediate

13. **How does CPython's dict store entries?**
    An index table of small integers pointing into a dense, insertion-ordered entries array.
14. **Why does a dict resize, and what does it cost?**
    When load factor gets high it reallocates and reinserts entries: O(n) for that operation, amortized O(1) overall.
15. **What makes an object usable as a dict key?**
    A stable hash consistent with equality, which generally means immutability.
16. **Why must `__eq__` and `__hash__` agree?**
    Hash-based containers locate items by hash then compare with equality; disagreement causes missing or duplicate entries.
17. **Explain amortized analysis using list growth.**
    Each resize copies all elements but happens geometrically less often, so the total copying across n appends is O(n).
18. **Implement LRU eviction in O(1).**
    Use a hash map from key to node in a doubly linked list ordered by recency, or `OrderedDict.move_to_end`/`popitem`.
19. **How would you find the top-k frequent items?**
    `Counter.most_common(k)` for simplicity, or a size-k min-heap over counts for streaming input (O(n log k)).
20. **Why is `heapq` min-heap only and how do you build a max-heap?**
    Store negated values or wrap items with reversed comparison.
21. **How do you make a priority queue stable for equal priorities?**
    Push `(priority, insertion_counter, item)` so ties break by insertion order.
22. **What is `ChainMap` and when is it useful?**
    A view combining multiple mappings in order; useful for layered configuration without copying.
23. **Compare `namedtuple` and `dataclass`.**
    `namedtuple` is immutable and tuple-like; `dataclass` is mutable by default, supports methods and defaults, and can use `slots=True`.
24. **Why do you use sentinel nodes in linked lists?**
    They remove special cases for empty lists and edge insertion/removal.

### Advanced

25. **Describe CPython's compact dict layout and why it's faster than the older design.**
    Indices are small (1–8 bytes) and entries are dense, reducing memory and improving iteration cache locality.
26. **Why does `set` iteration order vary between runs for strings?**
    String hashing is randomized per process (PYTHONHASHSEED) to prevent hash-flooding DoS attacks.
27. **How would you implement a sorted container supporting O(log n) insert and rank queries?**
    A balanced BST or skip list with subtree sizes; or a Fenwick tree over compressed coordinates for static ranges.
28. **Explain union by rank/size plus path compression and the complexity achieved.**
    Keeps trees shallow and flattens paths; the amortized cost is O(α(n)), the inverse Ackermann function.
29. **How does a Trie trade memory for speed, and how would you compress it?**
    Each node holds a dict, which is heavy. Compress with radix/Patricia tries, or use arrays for fixed alphabets.
30. **How do you implement a graph for 10 million edges efficiently in Python?**
    Use CSR-style arrays (`array` or NumPy) instead of dict-of-lists, avoid per-edge objects, and process in batches.
31. **What is the cost of `copy.deepcopy` on a nested dict and when is it a problem?**
    It recursively copies every object with a memo table: slow and memory intensive. Use structured copies or immutable designs.
32. **Why does `sys.getsizeof` underreport container memory?**
    It reports only the container's own allocation, not the objects it references.

### Architect

33. **Design an in-memory cache for a service with TTL and LRU eviction.**
    Combine a dict for O(1) lookup, a recency list (or OrderedDict), and an expiry heap with lazy cleanup; protect with locks or shard by key hash; expose metrics for hit ratio.
34. **How would you choose between a B-tree-backed store and a hash index for a database?**
    Hash indexes give O(1) equality lookups but no range scans; B-trees support ranges, ordering, and disk-friendly pages. Choose by query patterns.
35. **Design rate limiting for 1M keys using bounded memory.**
    Token bucket or sliding window counters in a hash map with eviction, or probabilistic structures such as Count-Min Sketch for approximate counts.
36. **How would you handle top-k trending queries over a stream with limited memory?**
    Count-Min Sketch plus a size-k heap, or Space-Saving algorithm; accept approximation bounds.
37. **Discuss the memory overhead of Python objects in large datasets and mitigation strategies.**
    Each object has header overhead; use `__slots__`, `array`, NumPy, or `struct`-packed bytes, and interning for repeated strings.
38. **Design a consistent hashing ring for a cache cluster.**
    Hash nodes and keys onto a ring, use virtual nodes for balance, and find the successor via `bisect` on sorted hash positions.
39. **How would you implement a concurrent hash map in Python?**
    Lock striping over dict segments, or rely on GIL-atomic single operations with explicit locks for compound updates; on free-threaded builds, use explicit locks.
40. **What structure would you use to support autocomplete for 50M terms?**
    A compressed trie or FST/radix tree, sharded by prefix, with top-k popularity stored per node and precomputed suggestions for hot prefixes.
