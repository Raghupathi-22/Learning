# Algorithms in Python: Interview Guide

A study guide for coding interviews covering sorting, searching, graphs, dynamic programming, sliding windows, two pointers, backtracking, and union-find. Every technique is implemented in [`examples/algorithms.py`](examples/algorithms.py) using only the standard library. Run it with:

```powershell
python examples\algorithms.py
```

The script contains assertions in `__main__` that check each algorithm against known answers.

---

## 1. Complexity cheat sheet

```mermaid
flowchart LR
    A[Problem constraints] --> B{n size}
    B -->|n <= 20| C[Brute force / bitmask / backtracking]
    B -->|n <= 1e3| D[O of n squared DP or grid]
    B -->|n <= 1e5| E[O of n log n sort or heap]
    B -->|n <= 1e7| F[O of n linear scan or two pointers]
    B -->|n large| G[O of log n binary search or O of 1 hash]
```

| Technique | Typical complexity | When to reach for it |
|---|---|---|
| Sorting (built-in Timsort) | O(n log n) time, O(n) space | Almost always the first step for pair/interval problems |
| Binary search | O(log n) | Sorted data, or a monotonic predicate over answers |
| Hash map / set | O(1) average | Frequency counts, lookups, "seen" sets |
| Two pointers | O(n) | Sorted arrays, palindromes, pair sums |
| Sliding window | O(n) | Contiguous subarray or substring with a constraint |
| BFS | O(V + E) | Shortest path in unweighted graphs, level order |
| DFS | O(V + E) | Connectivity, cycles, topological order, backtracking |
| Dijkstra (heap) | O((V + E) log V) | Shortest path with non-negative weights |
| Dynamic programming | Usually states x transitions | Overlapping subproblems and optimal substructure |
| Backtracking | Often exponential | Enumerate constrained combinations with pruning |
| Union-Find | O(alpha(n)) per op | Dynamic connectivity, Kruskal's MST |

---

## 2. Technique overview

```mermaid
mindmap
  root((Algorithms))
    Sorting
      Quick sort
      Merge sort
      Heap sort
      Counting sort
    Searching
      Binary search variants
      Lower and upper bound
    Graphs
      BFS and DFS
      Dijkstra
      Topological sort
      Union-Find and Kruskal
    Dynamic programming
      LCS and edit distance
      Knapsack
      Coin change
      Kadane
    Patterns
      Sliding window
      Two pointers
      Backtracking
```

### Sorting algorithms

```mermaid
flowchart TD
    S[Sort input] --> Q{Key range small integers?}
    Q -->|yes| C[Counting sort O of n plus k]
    Q -->|no| R{Need stability or worst case guarantee?}
    R -->|stable| M[Merge sort O of n log n]
    R -->|worst case guarantee, in place| H[Heap sort O of n log n]
    R -->|average speed, in place| QS[Quick sort average O of n log n]
```

### Binary search decision flow

```mermaid
flowchart LR
    P[Predicate on index] --> M{Monotonic?}
    M -->|false...false true...true| L[Find first true, lower bound]
    M -->|true...true false...false| U[Find last true, upper bound]
    M -->|answer space numeric| A[Binary search on answer]
```

---

## 3. Classic problems: approach and complexity

The table lists 35 classic problems. Most map to a function in `examples/algorithms.py`.

| # | Problem | Approach | Time | Space | Function |
|---|---|---|---|---|---|
| 1 | Sort an array | Quick sort with random pivot | O(n log n) avg | O(log n) stack | `quick_sort` |
| 2 | Sort with stability | Top-down merge sort | O(n log n) | O(n) | `merge_sort` |
| 3 | Sort with guaranteed bound | Heap sort using heapq | O(n log n) | O(n) (copy) | `heap_sort` |
| 4 | Sort small non-negative integers | Counting sort | O(n + k) | O(k) | `counting_sort` |
| 5 | Find target in sorted array | Binary search (first occurrence) | O(log n) | O(1) | `first_occurrence` |
| 6 | First index with value >= x | Lower bound | O(log n) | O(1) | `lower_bound` |
| 7 | Last index with value <= x | Upper bound minus one | O(log n) | O(1) | write-up only |
| 8 | Search in rotated sorted array | Binary search on the sorted half | O(log n) | O(1) | `search_rotated` |
| 9 | Shortest path in grid | BFS with visited set | O(R*C) | O(R*C) | `bfs_shortest_path_grid` |
| 10 | Count connected components | Iterative DFS | O(V + E) | O(V + E) | `dfs_connected_components` |
| 11 | Shortest weighted path | Dijkstra with min-heap | O((V+E) log V) | O(V + E) | `dijkstra` |
| 12 | Order tasks with dependencies | Kahn's algorithm | O(V + E) | O(V + E) | `topological_sort` |
| 13 | Longest common subsequence | 2D DP, rolling rows optional | O(m*n) | O(m*n) | `lcs` |
| 14 | 0/1 knapsack | 1D DP iterated backwards | O(n*W) | O(W) | `knapsack_01` |
| 15 | Minimum coins for amount | Unbounded DP | O(n*amount) | O(amount) | `coin_change_min` |
| 16 | Edit (Levenshtein) distance | 2D DP | O(m*n) | O(min(m,n)) with rows | `edit_distance` |
| 17 | Maximum subarray sum | Kadane's algorithm | O(n) | O(1) | `max_subarray` |
| 18 | Longest substring without repeats | Sliding window with last-seen map | O(n) | O(min(n, sigma)) | `longest_unique_substring` |
| 19 | Minimum window containing chars | Sliding window with counters | O(m + n) | O(sigma) | `min_window_containing` |
| 20 | Pair with target sum (sorted) | Two pointers | O(n) | O(1) | `two_sum_sorted` |
| 21 | Container with most water | Two pointers moving shorter side | O(n) | O(1) | write-up only |
| 22 | Three sum to zero | Sort, fix one, two pointers | O(n^2) | O(1) extra | `three_sum` |
| 23 | Palindrome check with skips | Two pointers | O(n) | O(1) | write-up only |
| 24 | N-Queens count | Backtracking with column/diagonal sets | O(n!) pruned | O(n) | `n_queens` |
| 25 | All permutations | Backtracking with used flags | O(n * n!) | O(n) recursion | `permutations` |
| 26 | All subsets | Backtracking include/exclude | O(n * 2^n) | O(n) recursion | `subsets` |
| 27 | Connected components with union-find | DSU with path compression and union by rank | O(E alpha(V)) | O(V) | `DSU` |
| 28 | Minimum spanning tree weight | Kruskal with DSU | O(E log E) | O(V + E) | `kruskal_mst_weight` |
| 29 | Number of islands | DFS flood fill on grid | O(R*C) | O(R*C) | write-up only |
| 30 | Coin change ways | Unbounded knapsack counting | O(n*amount) | O(amount) | `coin_change_ways` |
| 31 | Longest increasing subsequence | Patience with bisect | O(n log n) | O(n) | write-up only |
| 32 | Kth largest element | Min-heap of size k | O(n log k) | O(k) | write-up only |
| 33 | Merge intervals | Sort by start, sweep | O(n log n) | O(n) | write-up only |
| 34 | Subarray sum equals k | Prefix sums with hash map | O(n) | O(n) | write-up only |
| 35 | Top k frequent | Counter plus heap | O(n log k) | O(n) | write-up only |

Rows marked "write-up only" are covered by the approach notes below but are not implemented in the example file. The rest map to functions in `examples/algorithms.py`.

### Write-up highlights

**Quick sort.** Partition around a pivot, recurse on both sides. Use a random pivot to avoid adversarial O(n^2) inputs. Not stable.

**Merge sort.** Split, sort halves, merge. Stable and worst-case O(n log n). Preferred for linked lists and external sorting.

**Binary search variants.** Track a half-open or closed interval consistently. Lower bound returns the first index where `a[i] >= x`. Upper bound returns the first index where `a[i] > x`. Off-by-one errors are the most common failure.

**BFS on grids.** Mark visited when enqueuing, not when dequeuing, to avoid duplicate work. Use `deque`.

**Dijkstra.** Push `(dist, node)` into a heap, skip stale entries on pop. Fails with negative edges; use Bellman-Ford instead.

**Topological sort.** Kahn's algorithm uses in-degree counts. If the output length is less than V, the graph has a cycle.

**LCS and edit distance.** `dp[i][j]` depends on `dp[i-1][j]`, `dp[i][j-1]`, and `dp[i-1][j-1]`. Rolling arrays reduce memory to one row.

**0/1 knapsack.** Iterate capacity downward so each item is used at most once. Iterating upward would reuse items, which gives the unbounded version.

**Coin change.** For minimum coins, `dp[a] = min(dp[a - c] + 1)`. For the number of ways, iterate coins in the outer loop to avoid counting permutations.

**Kadane.** Keep the best sum ending at the current index. Reset when it becomes negative. Implemented as `max_subarray`.

**Sliding window.** Expand the right edge, shrink the left edge while the window is invalid. Each index enters and leaves at most once, which gives O(n).

**Two pointers.** On sorted data, move the pointer that can improve the answer. For container-with-water, moving the taller side can never help.

**Three sum.** Sort, then for each fixed index run two pointers over the rest. Skip duplicates to keep the output unique.

**N-Queens.** Track occupied columns and the two diagonal families (`r - c` and `r + c`) in sets for O(1) checks. Pruning makes it much faster than O(n!).

**Permutations and subsets.** Backtrack by choosing and un-choosing elements. Total output size bounds the runtime.

**Union-Find.** Path compression with union by rank gives effectively constant time per operation (inverse Ackermann).

**Kruskal.** Sort edges by weight, add an edge if its endpoints are in different components.

**LIS with bisect.** Maintain `tails[k]`, the smallest tail of an increasing subsequence of length k+1. Use `bisect_left` to place each value.

**Kth largest.** A min-heap of size k keeps the k largest seen values. The root is the kth largest.

**Merge intervals.** Sort by start. Extend the current interval if the next start is less than or equal to its end.

**Subarray sum equals k.** Store prefix-sum counts in a hash map. Each prefix `p` with `p - k` already seen contributes.

**Top k frequent.** Build a `Counter`, then use `heapq.nlargest` or a bounded heap.

---

## 4. Best practices

- Clarify input constraints (n, value range, duplicates, negatives) before coding. Constraints choose the algorithm.
- State the brute-force solution first, then optimize. Interviewers value the reasoning path.
- Prefer `collections.deque` for queues and `heapq` for priority queues. Avoid `list.pop(0)`.
- Use `bisect` for sorted-list searches instead of hand-written loops when correctness matters.
- Write helper functions for repeated neighbor logic (grid directions).
- Use iterative DFS or raise `sys.setrecursionlimit` carefully. Python's default recursion limit is about 1000.
- Use `math.inf` or `float('inf')` as sentinels, and check for unreachable results explicitly.
- Test with edge cases: empty input, single element, all equal, all negative, unreachable target.
- Keep DP table dimensions explicit and document the meaning of each state in a comment.

## 5. Anti-patterns

- Recomputing values in recursion without memoization (exponential Fibonacci).
- Using `list.insert(0, x)` or `list.pop(0)` in a loop, which is O(n) per call.
- Marking BFS nodes visited on dequeue, which can enqueue the same node many times.
- Iterating the knapsack capacity upward for a 0/1 problem.
- Using floating-point comparisons for equality in graph distances.
- Sorting inside a loop when one sort outside the loop suffices.
- Deep recursion on large inputs without considering the call stack limit.
- Forgetting to skip duplicates in three-sum style problems, which yields duplicate triplets.

---

## 6. Benchmark (indicative)

These numbers are indicative. They come from single runs on a Windows laptop with CPython 3.14, and they will vary with hardware and load. Treat them as relative comparisons, not absolute claims.

**Methodology.** Use `timeit.repeat` with several repeats and take the minimum. Keep input data fixed with a seeded `random.Random`. Measure only the function call, not data generation. Compare implementations on the same inputs.

**Suggested reproduction:**

```python
import random, timeit
from algorithms import quick_sort, merge_sort, heap_sort

rng = random.Random(42)
data = [rng.randrange(10**6) for _ in range(100_000)]
for fn in (quick_sort, merge_sort, heap_sort, sorted):
    t = min(timeit.repeat(lambda: fn(data), number=1, repeat=5))
    print(f"{fn.__name__:>12}: {t*1000:8.1f} ms")
```

**Expected pattern (qualitative):**

| Operation | Relative cost | Why |
|---|---|---|
| Built-in `sorted` (Timsort, C) | Fastest by a large margin | Implemented in C, adaptive |
| `merge_sort` (pure Python) | Several times slower than `sorted` | Interpreted loops, extra allocations |
| `quick_sort` (pure Python) | Similar to merge sort | Interpreted, recursive partitioning |
| `heap_sort` (heapq) | Moderate | `heapq` is C-accelerated, but still n log n pops |
| `list.pop(0)` loop vs `deque.popleft()` | Orders of magnitude apart for large n | O(n) shift vs O(1) |
| Linear `in` on list vs `set` | Linear vs constant lookups | Hash-based membership |

**Practical takeaway:** in production Python, use built-in `sorted`, `bisect`, and `heapq` first. Hand-written versions are for interviews and for understanding.

---

## 7. Interview questions

### Basic

1. What is the difference between time complexity and space complexity?
2. Explain Big-O, Big-Omega, and Big-Theta with an example each.
3. How does binary search work, and what precondition does it need?
4. What is the difference between BFS and DFS, and when would you choose each?
5. What is a stable sort, and which common algorithms are stable?
6. Why is `deque.popleft()` faster than `list.pop(0)`?
7. What is a heap, and what does Python's `heapq` provide?
8. What does memoization do, and how does it differ from tabulation?
9. What is a two-pointer technique, and what input property does it often need?
10. What is the time complexity of Python's built-in `sorted`?
11. How do you detect a cycle in a directed graph?
12. What is recursion depth, and what limit does CPython impose by default?
13. What is the difference between an array and a linked list for random access?
14. What does "amortized O(1)" mean for Python's `list.append`?
15. What is a hash collision and how does it affect set lookups?

### Intermediate

16. Compare quick sort and merge sort: stability, worst case, memory, and practical speed.
17. Why does randomizing the pivot in quick sort help?
18. Explain lower bound and upper bound. How do they relate to `bisect`?
19. How do you binary search on the answer? Give an example.
20. Why does Dijkstra fail with negative edges, and what would you use instead?
21. Explain how Kahn's algorithm detects cycles.
22. In 0/1 knapsack, why must the capacity loop go backwards when using a 1D array?
23. How does the coin change ways problem avoid counting permutations?
24. Explain the sliding window invariant for "longest substring without repeating characters."
25. How does Kadane's algorithm work, and why is it O(n)?
26. What makes three sum produce duplicate triplets, and how do you avoid them?
27. Explain path compression and union by rank. What complexity do they give?
28. Why does Kruskal's algorithm need a union-find structure?
29. Explain the pruning used in N-Queens backtracking.
30. How would you find the kth largest element without sorting everything? Compare the trade-offs.
31. What is the relationship between LIS and patience sorting?
32. How do prefix sums combined with a hash map solve subarray sum equals k?
33. What is the difference between DP top-down and bottom-up in terms of recursion limits?
34. How would you reconstruct the LCS string, not just its length?

### Advanced

35. Design an algorithm to find the minimum number of operations to transform one string into another with a weighted cost per operation. What changes in the DP?
36. Prove or argue why greedy works for interval scheduling but not for 0/1 knapsack.
37. How would you find the median of a data stream? Discuss two heaps and their complexity.
38. Given a graph with up to 10^6 edges, which shortest path algorithm would you choose, and why?
39. Explain how A* differs from Dijkstra and what makes a heuristic admissible.
40. How would you solve a Sudoku efficiently with backtracking? Describe constraint propagation.
41. Explain the Bellman-Ford algorithm and how it detects negative cycles.
42. How do you find all strongly connected components? Compare Tarjan and Kosaraju.
43. When would you use a segment tree or Fenwick tree instead of prefix sums?
44. Explain the Boyer-Moore or KMP string matching idea at a high level.

### Architect

45. You need to rank billions of items by a score with frequent updates. Which data structures and algorithms would you combine, and what are the trade-offs?
46. How would you design a rate-limited scheduler with priorities using heaps, and how does it scale across machines?
47. Describe how you would find near-duplicate documents at web scale. Discuss MinHash and locality-sensitive hashing.
48. A graph does not fit in memory. Outline an external-memory approach to BFS and connected components.
49. Compare DP over a DAG versus DP over a general state graph. When does Dijkstra-style relaxation apply?
50. How would you choose between a heap, a balanced BST, and a sorted list for a dynamic order statistics service? Include costs for insert, delete, and k-th query.

---

## 8. FAQ

**Q: Should I memorize implementations?**
A: Know the core ideas and be able to write binary search, BFS, DFS, Dijkstra, and a DP table from memory. Everything else you can derive.

**Q: How do I recognize a DP problem?**
A: Look for "minimum", "maximum", "number of ways", or "is it possible" combined with overlapping subproblems that can be indexed by a small state.

**Q: Recursion or iteration?**
A: Recursion is clearer for trees and backtracking. Iteration avoids stack limits for deep graphs. Mention the trade-off.

**Q: What does `sys.setrecursionlimit` do, and is it safe?**
A: It raises the recursion cap. Raising it too high can crash the interpreter with a C-stack overflow. Prefer an explicit stack.

**Q: Why is the file using `heapq` instead of a custom heap?**
A: `heapq` is implemented in C and is well tested. Interviews sometimes ask for a custom heap; be ready to explain sift-up and sift-down.

**Q: How do I verify my solution quickly?**
A: Write a brute-force version and compare on random small inputs with a seeded generator.

---

## 9. References

- Cormen, Leiserson, Rivest, Stein. *Introduction to Algorithms* (CLRS), 4th edition.
- Skiena. *The Algorithm Design Manual*.
- Python documentation: [`heapq`](https://docs.python.org/3/library/heapq.html), [`bisect`](https://docs.python.org/3/library/bisect.html), [`collections`](https://docs.python.org/3/library/collections.html), [`timeit`](https://docs.python.org/3/library/timeit.html).
- Python Wiki: [TimeComplexity](https://wiki.python.org/moin/TimeComplexity).
- Knuth, *The Art of Computer Programming*, Vol. 3 (sorting and searching).
- Tarjan (1975), "Efficiency of a Good But Not Linear Set Union Algorithm" (union-find analysis).
- LeetCode and NeetCode problem lists for practice (external, not bundled here).
