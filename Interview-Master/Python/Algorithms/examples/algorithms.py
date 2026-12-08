"""Classic algorithms for interview preparation (standard library only).

Sorting (quick, merge, heap, counting), binary search variants, BFS/DFS,
Dijkstra, topological sort, dynamic programming (LCS, knapsack, coin change,
edit distance), sliding window, two pointers, backtracking (N-Queens,
permutations), and union-find. Complexities are noted per function.

Run:  python algorithms.py
"""
from __future__ import annotations

import heapq
from collections import defaultdict, deque
from typing import Dict, Hashable, Iterable, List, Optional, Sequence, Tuple


# ---------------------------------------------------------------------------
# Sorting
# ---------------------------------------------------------------------------
def quick_sort(a: Sequence[int]) -> List[int]:
    """Average O(n log n), worst O(n^2) (mitigated by random pivot). Not stable."""
    import random

    arr = list(a)

    def _qs(lo: int, hi: int) -> None:
        while lo < hi:
            pivot = arr[random.randint(lo, hi)]
            i, j = lo, hi
            while i <= j:  # Hoare-style three-way-ish partition
                while arr[i] < pivot:
                    i += 1
                while arr[j] > pivot:
                    j -= 1
                if i <= j:
                    arr[i], arr[j] = arr[j], arr[i]
                    i += 1
                    j -= 1
            # recurse into smaller side first to bound stack depth
            if j - lo < hi - i:
                _qs(lo, j)
                lo = i
            else:
                _qs(i, hi)
                hi = j

    _qs(0, len(arr) - 1)
    return arr


def merge_sort(a: Sequence[int]) -> List[int]:
    """O(n log n) time, O(n) extra space. Stable."""
    if len(a) <= 1:
        return list(a)
    mid = len(a) // 2
    left, right = merge_sort(a[:mid]), merge_sort(a[mid:])
    out: List[int] = []
    i = j = 0
    while i < len(left) and j < len(right):
        if left[i] <= right[j]:
            out.append(left[i]); i += 1
        else:
            out.append(right[j]); j += 1
    out.extend(left[i:])
    out.extend(right[j:])
    return out


def heap_sort(a: Sequence[int]) -> List[int]:
    """O(n log n) time, O(1) extra space (in-place sift-down). Not stable."""
    arr = list(a)
    n = len(arr)

    def sift_down(start: int, end: int) -> None:
        root = start
        while True:
            child = 2 * root + 1
            if child > end:
                return
            if child + 1 <= end and arr[child] < arr[child + 1]:
                child += 1
            if arr[root] >= arr[child]:
                return
            arr[root], arr[child] = arr[child], arr[root]
            root = child

    for start in range(n // 2 - 1, -1, -1):  # heapify: O(n)
        sift_down(start, n - 1)
    for end in range(n - 1, 0, -1):
        arr[0], arr[end] = arr[end], arr[0]
        sift_down(0, end - 1)
    return arr


def counting_sort(a: Sequence[int]) -> List[int]:
    """O(n + k) where k = value range. Works for non-negative integers here."""
    if not a:
        return []
    if min(a) < 0:
        raise ValueError("counting_sort demo supports non-negative ints only")
    counts = [0] * (max(a) + 1)
    for x in a:
        counts[x] += 1
    out: List[int] = []
    for value, c in enumerate(counts):
        out.extend([value] * c)
    return out


# ---------------------------------------------------------------------------
# Binary search variants
# ---------------------------------------------------------------------------
def lower_bound(a: Sequence[int], target: int) -> int:
    """First index i with a[i] >= target. O(log n)."""
    lo, hi = 0, len(a)
    while lo < hi:
        mid = (lo + hi) // 2
        if a[mid] < target:
            lo = mid + 1
        else:
            hi = mid
    return lo


def first_occurrence(a: Sequence[int], target: int) -> int:
    idx = lower_bound(a, target)
    return idx if idx < len(a) and a[idx] == target else -1


def search_rotated(a: Sequence[int], target: int) -> int:
    """Search in rotated sorted array (distinct values). O(log n)."""
    lo, hi = 0, len(a) - 1
    while lo <= hi:
        mid = (lo + hi) // 2
        if a[mid] == target:
            return mid
        if a[lo] <= a[mid]:  # left half sorted
            if a[lo] <= target < a[mid]:
                hi = mid - 1
            else:
                lo = mid + 1
        else:  # right half sorted
            if a[mid] < target <= a[hi]:
                lo = mid + 1
            else:
                hi = mid - 1
    return -1


def integer_sqrt(n: int) -> int:
    """Binary search on the answer. O(log n)."""
    lo, hi = 0, n
    while lo <= hi:
        mid = (lo + hi) // 2
        if mid * mid <= n < (mid + 1) * (mid + 1):
            return mid
        if mid * mid < n:
            lo = mid + 1
        else:
            hi = mid - 1
    return hi


# ---------------------------------------------------------------------------
# Graph traversal
# ---------------------------------------------------------------------------
def bfs_shortest_path_grid(grid: List[str], start: Tuple[int, int], goal: Tuple[int, int]) -> int:
    """Unweighted shortest path on a grid ('#' = wall). Returns -1 if unreachable. O(R*C)."""
    rows, cols = len(grid), len(grid[0])
    q = deque([(start, 0)])
    seen = {start}
    while q:
        (r, c), dist = q.popleft()
        if (r, c) == goal:
            return dist
        for dr, dc in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nr, nc = r + dr, c + dc
            if 0 <= nr < rows and 0 <= nc < cols and grid[nr][nc] != "#" and (nr, nc) not in seen:
                seen.add((nr, nc))
                q.append(((nr, nc), dist + 1))
    return -1


def dfs_connected_components(n: int, edges: Iterable[Tuple[int, int]]) -> int:
    """Count components in an undirected graph with iterative DFS. O(V + E)."""
    adj: Dict[int, List[int]] = defaultdict(list)
    for u, v in edges:
        adj[u].append(v)
        adj[v].append(u)
    seen = [False] * n
    components = 0
    for s in range(n):
        if seen[s]:
            continue
        components += 1
        stack = [s]
        seen[s] = True
        while stack:
            node = stack.pop()
            for nxt in adj[node]:
                if not seen[nxt]:
                    seen[nxt] = True
                    stack.append(nxt)
    return components


# ---------------------------------------------------------------------------
# Dijkstra (non-negative weights) with heapq. O((V + E) log V)
# ---------------------------------------------------------------------------
def dijkstra(graph: Dict[Hashable, List[Tuple[Hashable, int]]], source: Hashable) -> Dict[Hashable, int]:
    dist: Dict[Hashable, int] = {source: 0}
    pq: List[Tuple[int, int, Hashable]] = [(0, 0, source)]  # (dist, tiebreak, node)
    counter = 1
    while pq:
        d, _, node = heapq.heappop(pq)
        if d > dist.get(node, float("inf")):
            continue  # stale entry (lazy deletion)
        for nxt, w in graph.get(node, []):
            nd = d + w
            if nd < dist.get(nxt, float("inf")):
                dist[nxt] = nd
                heapq.heappush(pq, (nd, counter, nxt))
                counter += 1
    return dist


# ---------------------------------------------------------------------------
# Topological sort (Kahn's algorithm) — detects cycles. O(V + E)
# ---------------------------------------------------------------------------
def topological_sort(n: int, prerequisites: Iterable[Tuple[int, int]]) -> Optional[List[int]]:
    """prerequisites contains (a, b): a must come before b. Returns None on cycle."""
    indeg = [0] * n
    adj: Dict[int, List[int]] = defaultdict(list)
    for a, b in prerequisites:
        adj[a].append(b)
        indeg[b] += 1
    q = deque(i for i in range(n) if indeg[i] == 0)
    order: List[int] = []
    while q:
        node = q.popleft()
        order.append(node)
        for nxt in adj[node]:
            indeg[nxt] -= 1
            if indeg[nxt] == 0:
                q.append(nxt)
    return order if len(order) == n else None


# ---------------------------------------------------------------------------
# Dynamic programming
# ---------------------------------------------------------------------------
def lcs(a: str, b: str) -> int:
    """Longest common subsequence length. O(mn) time, O(min) space with rolling row."""
    if len(b) > len(a):
        a, b = b, a
    prev = [0] * (len(b) + 1)
    for ch in a:
        cur = [0]
        for j, cb in enumerate(b, 1):
            cur.append(prev[j - 1] + 1 if ch == cb else max(prev[j], cur[j - 1]))
        prev = cur
    return prev[-1]


def knapsack_01(weights: Sequence[int], values: Sequence[int], capacity: int) -> int:
    """0/1 knapsack. O(n * W) time, O(W) space."""
    best = [0] * (capacity + 1)
    for w, v in zip(weights, values):
        for cap in range(capacity, w - 1, -1):  # reverse so each item used once
            best[cap] = max(best[cap], best[cap - w] + v)
    return best[capacity]


def coin_change_min(coins: Sequence[int], amount: int) -> int:
    """Minimum coins to make amount (unbounded). Returns -1 if impossible. O(amount * len(coins))."""
    INF = amount + 1
    dp = [0] + [INF] * amount
    for x in range(1, amount + 1):
        for c in coins:
            if c <= x and dp[x - c] + 1 < dp[x]:
                dp[x] = dp[x - c] + 1
    return dp[amount] if dp[amount] != INF else -1


def coin_change_ways(coins: Sequence[int], amount: int) -> int:
    """Number of combinations (order ignored). O(amount * len(coins))."""
    ways = [1] + [0] * amount
    for c in coins:
        for x in range(c, amount + 1):
            ways[x] += ways[x - c]
    return ways[amount]


def edit_distance(a: str, b: str) -> int:
    """Levenshtein distance. O(mn) time, O(n) space."""
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cost = 0 if ca == cb else 1
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost))
        prev = cur
    return prev[-1]


def max_subarray(nums: Sequence[int]) -> int:
    """Kadane's algorithm. O(n)."""
    best = cur = nums[0]
    for x in nums[1:]:
        cur = max(x, cur + x)
        best = max(best, cur)
    return best


def climb_stairs(n: int) -> int:
    """Fibonacci-style DP. O(n) time, O(1) space."""
    a, b = 1, 1
    for _ in range(n):
        a, b = b, a + b
    return a


# ---------------------------------------------------------------------------
# Sliding window and two pointers
# ---------------------------------------------------------------------------
def longest_unique_substring(s: str) -> int:
    """Sliding window with last-seen index map. O(n)."""
    last: Dict[str, int] = {}
    start = best = 0
    for i, ch in enumerate(s):
        if ch in last and last[ch] >= start:
            start = last[ch] + 1
        last[ch] = i
        best = max(best, i - start + 1)
    return best


def min_window_containing(s: str, t: str) -> str:
    """Smallest window of s containing all chars of t. O(|s| + |t|)."""
    from collections import Counter

    need = Counter(t)
    missing = len(t)
    best_lo, best_hi = 0, -1
    lo = 0
    for hi, ch in enumerate(s):
        if need[ch] > 0:
            missing -= 1
        need[ch] -= 1
        while missing == 0:
            if best_hi < 0 or hi - lo < best_hi - best_lo:
                best_lo, best_hi = lo, hi
            need[s[lo]] += 1
            if need[s[lo]] > 0:
                missing += 1
            lo += 1
    return "" if best_hi < 0 else s[best_lo : best_hi + 1]


def two_sum_sorted(a: Sequence[int], target: int) -> Optional[Tuple[int, int]]:
    """Two pointers on sorted input. O(n) time, O(1) space."""
    i, j = 0, len(a) - 1
    while i < j:
        s = a[i] + a[j]
        if s == target:
            return i, j
        if s < target:
            i += 1
        else:
            j -= 1
    return None


def three_sum(nums: Sequence[int]) -> List[List[int]]:
    """Unique triplets summing to zero. O(n^2)."""
    arr = sorted(nums)
    out: List[List[int]] = []
    for i in range(len(arr) - 2):
        if i and arr[i] == arr[i - 1]:
            continue
        lo, hi = i + 1, len(arr) - 1
        while lo < hi:
            s = arr[i] + arr[lo] + arr[hi]
            if s == 0:
                out.append([arr[i], arr[lo], arr[hi]])
                lo += 1
                hi -= 1
                while lo < hi and arr[lo] == arr[lo - 1]:
                    lo += 1
            elif s < 0:
                lo += 1
            else:
                hi -= 1
    return out


# ---------------------------------------------------------------------------
# Backtracking
# ---------------------------------------------------------------------------
def n_queens(n: int) -> int:
    """Count N-Queens solutions with bitmasks-free set pruning. Worst case O(n!)."""
    cols: set = set()
    diag1: set = set()
    diag2: set = set()

    def place(row: int) -> int:
        if row == n:
            return 1
        total = 0
        for c in range(n):
            if c in cols or (row - c) in diag1 or (row + c) in diag2:
                continue
            cols.add(c); diag1.add(row - c); diag2.add(row + c)
            total += place(row + 1)
            cols.remove(c); diag1.remove(row - c); diag2.remove(row + c)
        return total

    return place(0)


def permutations(items: Sequence[int]) -> List[List[int]]:
    """All permutations by swap-backtracking. O(n * n!)."""
    arr = list(items)
    out: List[List[int]] = []

    def bt(k: int) -> None:
        if k == len(arr):
            out.append(arr.copy())
            return
        for i in range(k, len(arr)):
            arr[k], arr[i] = arr[i], arr[k]
            bt(k + 1)
            arr[k], arr[i] = arr[i], arr[k]

    bt(0)
    return out


def subsets(items: Sequence[int]) -> List[List[int]]:
    """Power set via backtracking. O(n * 2^n)."""
    out: List[List[int]] = []
    path: List[int] = []

    def bt(start: int) -> None:
        out.append(path.copy())
        for i in range(start, len(items)):
            path.append(items[i])
            bt(i + 1)
            path.pop()

    bt(0)
    return out


# ---------------------------------------------------------------------------
# Union-Find (compact version for graph problems)
# ---------------------------------------------------------------------------
class DSU:
    def __init__(self, n: int) -> None:
        self.p = list(range(n))
        self.r = [0] * n

    def find(self, x: int) -> int:
        while self.p[x] != x:
            self.p[x] = self.p[self.p[x]]
            x = self.p[x]
        return x

    def union(self, a: int, b: int) -> bool:
        ra, rb = self.find(a), self.find(b)
        if ra == rb:
            return False
        if self.r[ra] < self.r[rb]:
            ra, rb = rb, ra
        self.p[rb] = ra
        if self.r[ra] == self.r[rb]:
            self.r[ra] += 1
        return True


def kruskal_mst_weight(n: int, edges: List[Tuple[int, int, int]]) -> int:
    """Minimum spanning tree weight. O(E log E)."""
    dsu = DSU(n)
    total = 0
    for w, u, v in sorted(edges):
        if dsu.union(u, v):
            total += w
    return total


# ---------------------------------------------------------------------------
# Self-checks
# ---------------------------------------------------------------------------
def main() -> None:
    import random

    data = [random.randint(-50, 50) for _ in range(200)]
    expected = sorted(data)
    assert quick_sort(data) == expected
    assert merge_sort(data) == expected
    assert heap_sort(data) == expected
    assert counting_sort([3, 1, 2, 3, 0]) == [0, 1, 2, 3, 3]
    print("sorting: ok")

    arr = [1, 2, 2, 2, 3, 5]
    assert lower_bound(arr, 2) == 1
    assert first_occurrence(arr, 2) == 1 and first_occurrence(arr, 4) == -1
    assert search_rotated([4, 5, 6, 7, 0, 1, 2], 0) == 4
    assert search_rotated([4, 5, 6, 7, 0, 1, 2], 3) == -1
    assert integer_sqrt(17) == 4 and integer_sqrt(16) == 4
    print("binary search variants: ok")

    grid = ["..#", "..#", "..."]
    assert bfs_shortest_path_grid(grid, (0, 0), (2, 2)) == 4
    assert bfs_shortest_path_grid(grid, (0, 0), (0, 2)) == -1
    assert dfs_connected_components(5, [(0, 1), (1, 2), (3, 4)]) == 2
    print("BFS / DFS: ok")

    g = {
        "A": [("B", 1), ("C", 4)],
        "B": [("C", 2), ("D", 5)],
        "C": [("D", 1)],
    }
    assert dijkstra(g, "A") == {"A": 0, "B": 1, "C": 3, "D": 4}
    print("Dijkstra: ok")

    order = topological_sort(4, [(0, 1), (0, 2), (1, 3), (2, 3)])
    assert order is not None and order.index(0) < order.index(3)
    assert topological_sort(2, [(0, 1), (1, 0)]) is None
    print("topological sort: ok")

    assert lcs("ABCBDAB", "BDCABA") == 4
    assert knapsack_01([1, 3, 4, 5], [1, 4, 5, 7], 7) == 9
    assert coin_change_min([1, 2, 5], 11) == 3 and coin_change_min([2], 3) == -1
    assert coin_change_ways([1, 2, 5], 5) == 4
    assert edit_distance("kitten", "sitting") == 3
    assert max_subarray([-2, 1, -3, 4, -1, 2, 1, -5, 4]) == 6
    assert climb_stairs(5) == 8
    print("dynamic programming: ok")

    assert longest_unique_substring("abcabcbb") == 3
    assert min_window_containing("ADOBECODEBANC", "ABC") == "BANC"
    assert two_sum_sorted([1, 2, 4, 7, 11], 9) == (1, 3)
    assert sorted(three_sum([-1, 0, 1, 2, -1, -4])) == [[-1, -1, 2], [-1, 0, 1]]
    print("sliding window + two pointers: ok")

    assert n_queens(6) == 4 and n_queens(8) == 92
    assert len(permutations([1, 2, 3])) == 6
    assert len(subsets([1, 2, 3])) == 8
    print("backtracking: ok")

    assert kruskal_mst_weight(4, [(1, 0, 1), (4, 1, 2), (3, 0, 2), (2, 2, 3)]) == 6
    print("union-find + Kruskal: ok")

    print("All algorithm examples passed.")


if __name__ == "__main__":
    main()
