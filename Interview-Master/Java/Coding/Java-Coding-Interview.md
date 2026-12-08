# Java Coding Interview Guide (51 Classic Problems)

Each problem gives the statement, the approach, the time and space complexity, and a Java solution. The full, tested solutions with `main` asserts are in `examples/`.

| Problem file | Topics | IDs |
|--------------|--------|-----|
| `examples/ArraysAndStrings.java` | Arrays, hashing, strings | P1–P8 |
| `examples/SlidingWindowAndTwoPointers.java` | Sliding window, two pointers | P9–P14 |
| `examples/LinkedListProblems.java` | Linked lists | P15–P22 |
| `examples/TreeProblems.java` | Binary trees | P23–P28 |
| `examples/GraphProblems.java` | Graphs: BFS, DFS, topo sort, Dijkstra, union-find | P29–P34 |
| `examples/DynamicProgrammingProblems.java` | Dynamic programming | P35–P42 |
| `examples/HeapAndIntervals.java` | Heaps, intervals | P43–P49 |
| `examples/TrieProblems.java` | Trie | P50–P51 |

Run any file with Java 17 (no dependencies):

```powershell
javac --release 17 -d out Java\Coding\examples\ArraysAndStrings.java
java -cp out ArraysAndStrings
```

Each class has a `check(...)` helper that throws `AssertionError` on mismatch, so a clean run prints the passing checks and exits with code 0.

---

## Part A: Arrays and Strings (P1–P8)

### P1. Two Sum
**Statement:** Given an integer array and a target, return indices `i, j` (i ≠ j) such that `nums[i] + nums[j] == target`.
**Approach:** Scan once. For each value, check whether `target - value` is already in a hash map of value to index.
**Complexity:** O(n) time, O(n) space.

```java
static int[] twoSum(int[] nums, int target) {
    Map<Integer, Integer> seen = new HashMap<>();
    for (int i = 0; i < nums.length; i++) {
        Integer j = seen.get(target - nums[i]);
        if (j != null) return new int[]{j, i};
        seen.put(nums[i], i);
    }
    return new int[0];
}
```

### P2. Maximum Subarray (Kadane)
**Statement:** Return the largest sum of a contiguous non-empty subarray.
**Approach:** Keep the best sum ending at the current index. Either extend the previous run or start fresh.
**Complexity:** O(n) time, O(1) space.

```java
static int maxSubArray(int[] nums) {
    int best = nums[0], cur = nums[0];
    for (int i = 1; i < nums.length; i++) {
        cur = Math.max(nums[i], cur + nums[i]);
        best = Math.max(best, cur);
    }
    return best;
}
```

### P3. Product of Array Except Self
**Statement:** Return `out[i]` equal to the product of all elements except `nums[i]`, without division.
**Approach:** Write prefix products into `out`, then multiply by suffix products in a backward pass.
**Complexity:** O(n) time, O(1) extra space (output excluded).

```java
static int[] productExceptSelf(int[] nums) {
    int n = nums.length;
    int[] out = new int[n];
    out[0] = 1;
    for (int i = 1; i < n; i++) out[i] = out[i - 1] * nums[i - 1];
    int suffix = 1;
    for (int i = n - 1; i >= 0; i--) {
        out[i] *= suffix;
        suffix *= nums[i];
    }
    return out;
}
```

### P4. Valid Anagram
**Statement:** Return true if `t` is an anagram of `s` (lowercase a–z).
**Approach:** Count letters with a 26-slot array; increment for `s`, decrement for `t`.
**Complexity:** O(n) time, O(1) space.

```java
static boolean isAnagram(String s, String t) {
    if (s.length() != t.length()) return false;
    int[] count = new int[26];
    for (int i = 0; i < s.length(); i++) {
        count[s.charAt(i) - 'a']++;
        count[t.charAt(i) - 'a']--;
    }
    for (int c : count) if (c != 0) return false;
    return true;
}
```

### P5. Longest Palindromic Substring
**Statement:** Return the longest palindromic substring of `s`.
**Approach:** Expand around each of the 2n−1 centers (odd and even length).
**Complexity:** O(n²) time, O(1) space.

```java
static String longestPalindrome(String s) {
    int start = 0, bestLen = 0;
    for (int c = 0; c < s.length(); c++) {
        for (int len : new int[]{expand(s, c, c), expand(s, c, c + 1)}) {
            if (len > bestLen) {
                bestLen = len;
                start = c - (len - 1) / 2;
            }
        }
    }
    return s.substring(start, start + bestLen);
}

static int expand(String s, int l, int r) {
    while (l >= 0 && r < s.length() && s.charAt(l) == s.charAt(r)) { l--; r++; }
    return r - l - 1;
}
```

### P6. Rotate Array Right by k
**Statement:** Rotate the array to the right by `k` steps in place.
**Approach:** Reverse the whole array, reverse the first `k % n` elements, then reverse the rest.
**Complexity:** O(n) time, O(1) space.

```java
static void rotate(int[] nums, int k) {
    int n = nums.length;
    k %= n;
    reverse(nums, 0, n - 1);
    reverse(nums, 0, k - 1);
    reverse(nums, k, n - 1);
}

static void reverse(int[] a, int i, int j) {
    while (i < j) { int t = a[i]; a[i++] = a[j]; a[j--] = t; }
}
```

### P7. Merge Two Sorted Arrays In Place
**Statement:** `nums1` has length `m + n` with the first `m` values sorted. Merge `nums2` (length `n`) into `nums1`.
**Approach:** Fill from the back so unread values in `nums1` are not overwritten.
**Complexity:** O(m + n) time, O(1) space.

```java
static void mergeInPlace(int[] nums1, int m, int[] nums2, int n) {
    int i = m - 1, j = n - 1, k = m + n - 1;
    while (j >= 0) {
        nums1[k--] = (i >= 0 && nums1[i] > nums2[j]) ? nums1[i--] : nums2[j--];
    }
}
```

### P8. String Run-Length Compression
**Statement:** Compress `"aaabcc"` to `"a3b1c2"`. Keep the original if the result is not shorter (variant: always compress).
**Approach:** Walk runs and append the character and its count.
**Complexity:** O(n) time, O(n) output.

```java
static String compress(String s) {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < s.length(); ) {
        int j = i;
        while (j < s.length() && s.charAt(j) == s.charAt(i)) j++;
        sb.append(s.charAt(i)).append(j - i);
        i = j;
    }
    return sb.toString();
}
```

---

## Part B: Sliding Window and Two Pointers (P9–P14)

### P9. Longest Substring Without Repeating Characters
**Statement:** Return the length of the longest substring with all distinct characters.
**Approach:** Variable window. Track each character's last index and jump the left edge past any repeat.
**Complexity:** O(n) time, O(min(n, alphabet)) space.

```java
static int lengthOfLongestSubstring(String s) {
    Map<Character, Integer> last = new HashMap<>();
    int best = 0, left = 0;
    for (int right = 0; right < s.length(); right++) {
        char c = s.charAt(right);
        if (last.containsKey(c) && last.get(c) >= left) left = last.get(c) + 1;
        last.put(c, right);
        best = Math.max(best, right - left + 1);
    }
    return best;
}
```

### P10. Minimum Window Substring
**Statement:** Return the smallest substring of `s` that contains every character of `t` (with multiplicity), or `""`.
**Approach:** Expand the right edge until the window is valid, then shrink the left edge while it stays valid. Track a `missing` counter.
**Complexity:** O(|s| + |t|) time, O(alphabet) space.

```java
static String minWindow(String s, String t) {
    int[] need = new int[128];
    for (char c : t.toCharArray()) need[c]++;
    int missing = t.length(), bestL = 0, bestR = Integer.MAX_VALUE;
    for (int l = 0, r = 0; r < s.length(); r++) {
        if (need[s.charAt(r)]-- > 0) missing--;
        while (missing == 0) {
            if (r - l < bestR - bestL) { bestL = l; bestR = r; }
            if (++need[s.charAt(l++)] > 0) missing++;
        }
    }
    return bestR == Integer.MAX_VALUE ? "" : s.substring(bestL, bestR + 1);
}
```

### P11. Trapping Rain Water
**Statement:** Given elevation heights, compute how much water is trapped after rain.
**Approach:** Two pointers. The side with the smaller max can be resolved immediately.
**Complexity:** O(n) time, O(1) space.

```java
static int trap(int[] h) {
    int l = 0, r = h.length - 1, lMax = 0, rMax = 0, water = 0;
    while (l < r) {
        if (h[l] < h[r]) {
            lMax = Math.max(lMax, h[l]);
            water += lMax - h[l++];
        } else {
            rMax = Math.max(rMax, h[r]);
            water += rMax - h[r--];
        }
    }
    return water;
}
```

### P12. 3Sum
**Statement:** Return all unique triplets that sum to zero.
**Approach:** Sort. Fix `i`, then use two pointers on the rest. Skip duplicates at each level.
**Complexity:** O(n²) time, O(1) extra space (excluding output).

```java
static List<List<Integer>> threeSum(int[] nums) {
    Arrays.sort(nums);
    List<List<Integer>> out = new ArrayList<>();
    for (int i = 0; i < nums.length - 2; i++) {
        if (i > 0 && nums[i] == nums[i - 1]) continue;
        int l = i + 1, r = nums.length - 1;
        while (l < r) {
            int sum = nums[i] + nums[l] + nums[r];
            if (sum < 0) l++;
            else if (sum > 0) r--;
            else {
                out.add(List.of(nums[i], nums[l], nums[r]));
                while (l < r && nums[l] == nums[l + 1]) l++;
                while (l < r && nums[r] == nums[r - 1]) r--;
                l++; r--;
            }
        }
    }
    return out;
}
```

### P13. Container With Most Water
**Statement:** Choose two vertical lines that, with the x-axis, hold the most water.
**Approach:** Start with the widest pair. Always move the shorter side, because the height limit is the minimum.
**Complexity:** O(n) time, O(1) space.

```java
static int maxArea(int[] h) {
    int l = 0, r = h.length - 1, best = 0;
    while (l < r) {
        best = Math.max(best, Math.min(h[l], h[r]) * (r - l));
        if (h[l] < h[r]) l++; else r--;
    }
    return best;
}
```

### P14. Maximum Sum of a Fixed-Size Window
**Statement:** Return the maximum sum of any `k` consecutive elements.
**Approach:** Slide the window by adding the entering element and removing the leaving one.
**Complexity:** O(n) time, O(1) space.

```java
static int maxSumFixedWindow(int[] a, int k) {
    int sum = 0;
    for (int i = 0; i < k; i++) sum += a[i];
    int best = sum;
    for (int i = k; i < a.length; i++) {
        sum += a[i] - a[i - k];
        best = Math.max(best, sum);
    }
    return best;
}
```

---

## Part C: Linked Lists (P15–P22)

Assumed node type: `static class ListNode { int val; ListNode next; ListNode(int v) { val = v; } }`.

### P15. Reverse a Linked List (iterative)
**Statement:** Reverse a singly linked list.
**Approach:** Keep `prev` and `cur`. Point each node backward before moving on.
**Complexity:** O(n) time, O(1) space.

```java
static ListNode reverse(ListNode head) {
    ListNode prev = null;
    while (head != null) {
        ListNode next = head.next;
        head.next = prev;
        prev = head;
        head = next;
    }
    return prev;
}
```

### P16. Reverse a Linked List (recursive)
**Statement:** Same as P15, recursively.
**Approach:** Reverse the rest, then attach the current head to the tail of the reversed rest.
**Complexity:** O(n) time, O(n) call stack.

```java
static ListNode reverseRecursive(ListNode head) {
    if (head == null || head.next == null) return head;
    ListNode newHead = reverseRecursive(head.next);
    head.next.next = head;
    head.next = null;
    return newHead;
}
```

### P17. Detect a Cycle (Floyd)
**Statement:** Return true if the list contains a cycle.
**Approach:** A slow pointer moves one step and a fast pointer moves two. They meet only if a cycle exists.
**Complexity:** O(n) time, O(1) space.

```java
static boolean hasCycle(ListNode head) {
    ListNode slow = head, fast = head;
    while (fast != null && fast.next != null) {
        slow = slow.next;
        fast = fast.next.next;
        if (slow == fast) return true;
    }
    return false;
}
```

### P18. Cycle Start Node
**Statement:** Return the node where the cycle begins, or null.
**Approach:** After the pointers meet, restart one pointer at head. Advancing both one step at a time makes them meet at the entry node.
**Complexity:** O(n) time, O(1) space.

```java
static ListNode cycleStart(ListNode head) {
    ListNode slow = head, fast = head;
    while (fast != null && fast.next != null) {
        slow = slow.next;
        fast = fast.next.next;
        if (slow == fast) {
            ListNode p = head;
            while (p != slow) { p = p.next; slow = slow.next; }
            return p;
        }
    }
    return null;
}
```

### P19. Merge Two Sorted Lists
**Statement:** Merge two sorted lists into one sorted list.
**Approach:** Use a dummy head and append the smaller front node each time.
**Complexity:** O(m + n) time, O(1) extra space.

```java
static ListNode mergeTwoSorted(ListNode a, ListNode b) {
    ListNode dummy = new ListNode(0), tail = dummy;
    while (a != null && b != null) {
        if (a.val <= b.val) { tail.next = a; a = a.next; }
        else { tail.next = b; b = b.next; }
        tail = tail.next;
    }
    tail.next = (a != null) ? a : b;
    return dummy.next;
}
```

### P20. Remove the Nth Node From the End
**Statement:** Remove the nth node counted from the end and return the head.
**Approach:** Advance `fast` by n nodes. Then move `fast` and `slow` together until `fast` reaches the last node. Use a dummy head to handle removing the first node.
**Complexity:** O(n) time, O(1) space.

```java
static ListNode removeNthFromEnd(ListNode head, int n) {
    ListNode dummy = new ListNode(0);
    dummy.next = head;
    ListNode fast = dummy, slow = dummy;
    for (int i = 0; i <= n; i++) fast = fast.next;
    while (fast != null) { fast = fast.next; slow = slow.next; }
    slow.next = slow.next.next;
    return dummy.next;
}
```

### P21. Add Two Numbers (reversed digit lists)
**Statement:** Two lists hold digits in reverse order. Return their sum as a list.
**Approach:** Add digit by digit with a carry, walking both lists together.
**Complexity:** O(max(m, n)) time, O(max(m, n)) space for the result.

```java
static ListNode addTwoNumbers(ListNode a, ListNode b) {
    ListNode dummy = new ListNode(0), tail = dummy;
    int carry = 0;
    while (a != null || b != null || carry != 0) {
        int sum = carry;
        if (a != null) { sum += a.val; a = a.next; }
        if (b != null) { sum += b.val; b = b.next; }
        tail.next = new ListNode(sum % 10);
        tail = tail.next;
        carry = sum / 10;
    }
    return dummy.next;
}
```

### P22. LRU Cache
**Statement:** Implement `get` and `put` in O(1) average time with least-recently-used eviction.
**Approach:** The shortcut is `LinkedHashMap` in access order with `removeEldestEntry`. The from-scratch version uses a HashMap plus a doubly linked list. The from-scratch version is in `Java/SystemDesign/examples/LruCache.java`.
**Complexity:** O(1) average time per operation, O(capacity) space.

```java
static class LRU<K, V> extends LinkedHashMap<K, V> {
    private final int capacity;
    LRU(int capacity) { super(16, 0.75f, true); this.capacity = capacity; }
    @Override protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
        return size() > capacity;
    }
}
```

---

## Part D: Binary Trees (P23–P28)

Assumed node type: `static class TreeNode { int val; TreeNode left, right; TreeNode(int v) { val = v; } }`.

### P23. Maximum Depth
**Statement:** Return the number of nodes on the longest root-to-leaf path.
**Approach:** Post-order recursion. The depth is 1 plus the larger child depth.
**Complexity:** O(n) time, O(h) stack.

```java
static int maxDepth(TreeNode root) {
    if (root == null) return 0;
    return 1 + Math.max(maxDepth(root.left), maxDepth(root.right));
}
```

### P24. Validate a Binary Search Tree
**Statement:** Return true if the tree is a valid BST.
**Approach:** Pass `(min, max)` bounds down. Each node must lie strictly within its bounds. Use `long` so that `Integer.MIN_VALUE` and `MAX_VALUE` nodes are handled.
**Complexity:** O(n) time, O(h) stack.

```java
static boolean isValidBST(TreeNode root) {
    return valid(root, Long.MIN_VALUE, Long.MAX_VALUE);
}

static boolean valid(TreeNode n, long lo, long hi) {
    if (n == null) return true;
    if (n.val <= lo || n.val >= hi) return false;
    return valid(n.left, lo, n.val) && valid(n.right, n.val, hi);
}
```

### P25. Level-Order Traversal
**Statement:** Return the values grouped by level, from top to bottom.
**Approach:** BFS with a queue. Process one level at a time by capturing the queue size.
**Complexity:** O(n) time, O(n) space.

```java
static List<List<Integer>> levelOrder(TreeNode root) {
    List<List<Integer>> out = new ArrayList<>();
    if (root == null) return out;
    Deque<TreeNode> q = new ArrayDeque<>(List.of(root));
    while (!q.isEmpty()) {
        List<Integer> level = new ArrayList<>();
        for (int sz = q.size(); sz > 0; sz--) {
            TreeNode n = q.poll();
            level.add(n.val);
            if (n.left != null) q.add(n.left);
            if (n.right != null) q.add(n.right);
        }
        out.add(level);
    }
    return out;
}
```

### P26. Lowest Common Ancestor (general binary tree)
**Statement:** Return the lowest node that has both `p` and `q` as descendants (a node counts as its own descendant).
**Approach:** Recurse. If the current node equals `p` or `q`, return it. If both sides return non-null, the current node is the LCA.
**Complexity:** O(n) time, O(h) stack.

```java
static TreeNode lowestCommonAncestor(TreeNode root, TreeNode p, TreeNode q) {
    if (root == null || root == p || root == q) return root;
    TreeNode l = lowestCommonAncestor(root.left, p, q);
    TreeNode r = lowestCommonAncestor(root.right, p, q);
    if (l != null && r != null) return root;
    return l != null ? l : r;
}
```

### P27. Diameter of a Binary Tree
**Statement:** Return the number of edges on the longest path between any two nodes.
**Approach:** Height function that updates a global best with `leftHeight + rightHeight` at each node.
**Complexity:** O(n) time, O(h) stack.

```java
static int diameter(TreeNode root) {
    int[] best = {0};
    height(root, best);
    return best[0];
}

static int height(TreeNode n, int[] best) {
    if (n == null) return 0;
    int l = height(n.left, best), r = height(n.right, best);
    best[0] = Math.max(best[0], l + r);
    return 1 + Math.max(l, r);
}
```

### P28. Serialize and Deserialize a Binary Tree
**Statement:** Convert a tree to a string and back. Use `#` for null children.
**Approach:** Pre-order traversal with a sentinel. Deserialize by consuming tokens in the same order.
**Complexity:** O(n) time and space.

```java
static String serialize(TreeNode root) {
    StringBuilder sb = new StringBuilder();
    ser(root, sb);
    return sb.toString();
}

static void ser(TreeNode n, StringBuilder sb) {
    if (n == null) { sb.append("#,"); return; }
    sb.append(n.val).append(',');
    ser(n.left, sb);
    ser(n.right, sb);
}

static TreeNode deserialize(String data) {
    Deque<String> tokens = new ArrayDeque<>(Arrays.asList(data.split(",")));
    return des(tokens);
}

static TreeNode des(Deque<String> t) {
    String v = t.poll();
    if (v == null || v.equals("#")) return null;
    TreeNode n = new TreeNode(Integer.parseInt(v));
    n.left = des(t);
    n.right = des(t);
    return n;
}
```

---

## Part E: Graphs (P29–P34)

### P29. Number of Islands
**Statement:** Count connected components of `'1'` cells in a 2D grid (4-directional).
**Approach:** Scan cells. On each unvisited land cell, increment the count and flood-fill with DFS, marking cells visited.
**Complexity:** O(R·C) time and space.

```java
static int numIslands(char[][] grid) {
    int count = 0;
    for (int r = 0; r < grid.length; r++)
        for (int c = 0; c < grid[0].length; c++)
            if (grid[r][c] == '1') { count++; sink(grid, r, c); }
    return count;
}

static void sink(char[][] g, int r, int c) {
    if (r < 0 || c < 0 || r >= g.length || c >= g[0].length || g[r][c] != '1') return;
    g[r][c] = '0';
    sink(g, r + 1, c); sink(g, r - 1, c); sink(g, r, c + 1); sink(g, r, c - 1);
}
```

### P30. Course Schedule II (Topological Order)
**Statement:** Given `n` courses and prerequisite pairs `[course, prereq]`, return a valid order, or an empty array if there is a cycle.
**Approach:** Kahn's algorithm. Start from nodes with in-degree 0 and remove edges as they are processed. If fewer than `n` nodes are output, there is a cycle.
**Complexity:** O(V + E) time and space.

```java
static int[] topologicalOrder(int n, int[][] prereqs) {
    List<List<Integer>> adj = new ArrayList<>();
    for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
    int[] indeg = new int[n];
    for (int[] p : prereqs) { adj.get(p[1]).add(p[0]); indeg[p[0]]++; }
    Deque<Integer> q = new ArrayDeque<>();
    for (int i = 0; i < n; i++) if (indeg[i] == 0) q.add(i);
    int[] order = new int[n];
    int k = 0;
    while (!q.isEmpty()) {
        int u = q.poll();
        order[k++] = u;
        for (int v : adj.get(u)) if (--indeg[v] == 0) q.add(v);
    }
    return k == n ? order : new int[0];
}
```

### P31. Shortest Path in an Unweighted Graph
**Statement:** Return the minimum number of edges from `src` to `dst`, or -1 if unreachable.
**Approach:** BFS explores level by level, so the first time `dst` is dequeued gives the shortest distance.
**Complexity:** O(V + E) time, O(V) space.

```java
static int bfsShortestPath(List<List<Integer>> g, int src, int dst) {
    int[] dist = new int[g.size()];
    Arrays.fill(dist, -1);
    Deque<Integer> q = new ArrayDeque<>();
    dist[src] = 0;
    q.add(src);
    while (!q.isEmpty()) {
        int u = q.poll();
        if (u == dst) return dist[u];
        for (int v : g.get(u)) {
            if (dist[v] == -1) { dist[v] = dist[u] + 1; q.add(v); }
        }
    }
    return -1;
}
```

### P32. Dijkstra's Shortest Path
**Statement:** Given non-negative weighted edges, return the shortest distance from `src` to every node.
**Approach:** Min-heap of `{node, distance}`. Skip stale entries when popped.
**Complexity:** O((V + E) log V) time, O(V + E) space.

```java
static long[] dijkstra(List<List<int[]>> g, int src) {
    long[] dist = new long[g.size()];
    Arrays.fill(dist, Long.MAX_VALUE);
    dist[src] = 0;
    PriorityQueue<long[]> pq = new PriorityQueue<>(Comparator.comparingLong(a -> a[1]));
    pq.add(new long[]{src, 0});
    while (!pq.isEmpty()) {
        long[] cur = pq.poll();
        int u = (int) cur[0];
        if (cur[1] > dist[u]) continue;
        for (int[] e : g.get(u)) {
            long nd = dist[u] + e[1];
            if (nd < dist[e[0]]) { dist[e[0]] = nd; pq.add(new long[]{e[0], nd}); }
        }
    }
    return dist;
}
```

### P33. Connected Components with Union-Find
**Statement:** Count components after a set of union operations, and detect a redundant edge.
**Approach:** Union-find with path halving and union by size. Each `union` returns false when the two nodes are already connected.
**Complexity:** Near O(E · α(V)) time, O(V) space.

```java
static class UnionFind {
    final int[] parent, size;
    int components;
    UnionFind(int n) {
        parent = new int[n]; size = new int[n]; components = n;
        for (int i = 0; i < n; i++) { parent[i] = i; size[i] = 1; }
    }
    int find(int x) {
        while (parent[x] != x) { parent[x] = parent[parent[x]]; x = parent[x]; }
        return x;
    }
    boolean union(int a, int b) {
        int ra = find(a), rb = find(b);
        if (ra == rb) return false;
        if (size[ra] < size[rb]) { int t = ra; ra = rb; rb = t; }
        parent[rb] = ra;
        size[ra] += size[rb];
        components--;
        return true;
    }
}
```

### P34. Bipartite Check
**Statement:** Return true if the graph can be 2-colored so that no edge joins two nodes of the same color.
**Approach:** BFS from every uncolored node, assigning alternating colors. A conflict means an odd cycle.
**Complexity:** O(V + E) time and space.

```java
static boolean isBipartite(List<List<Integer>> g) {
    int[] color = new int[g.size()];
    Arrays.fill(color, -1);
    for (int s = 0; s < g.size(); s++) {
        if (color[s] != -1) continue;
        Deque<Integer> q = new ArrayDeque<>();
        color[s] = 0;
        q.add(s);
        while (!q.isEmpty()) {
            int u = q.poll();
            for (int v : g.get(u)) {
                if (color[v] == -1) { color[v] = 1 - color[u]; q.add(v); }
                else if (color[v] == color[u]) return false;
            }
        }
    }
    return true;
}
```

---

## Part F: Dynamic Programming (P35–P42)

### P35. Climbing Stairs
**Statement:** Count distinct ways to climb `n` steps taking 1 or 2 at a time.
**Approach:** `ways(n) = ways(n-1) + ways(n-2)`. Keep only the last two values.
**Complexity:** O(n) time, O(1) space.

```java
static long climbStairs(int n) {
    long a = 1, b = 1;
    for (int i = 2; i <= n; i++) { long t = a + b; a = b; b = t; }
    return b;
}
```

### P36. House Robber
**Statement:** Maximize the sum of non-adjacent house values.
**Approach:** At each house, either rob it (`prev2 + x`) or skip it (`prev1`). Roll two variables.
**Complexity:** O(n) time, O(1) space.

```java
static int rob(int[] nums) {
    int take = 0, skip = 0;
    for (int x : nums) {
        int newTake = skip + x;
        skip = Math.max(skip, take);
        take = newTake;
    }
    return Math.max(take, skip);
}
```

### P37. Longest Increasing Subsequence
**Statement:** Return the length of the longest strictly increasing subsequence.
**Approach:** Patience sorting. Keep `tails[len]` as the smallest tail of an increasing subsequence of length `len+1`. Use binary search for each element.
**Complexity:** O(n log n) time, O(n) space.

```java
static int lengthOfLIS(int[] nums) {
    int[] tails = new int[nums.length];
    int size = 0;
    for (int x : nums) {
        int i = Arrays.binarySearch(tails, 0, size, x);
        if (i < 0) i = -(i + 1);
        tails[i] = x;
        if (i == size) size++;
    }
    return size;
}
```

### P38. Coin Change (minimum coins)
**Statement:** Return the minimum number of coins to make `amount`, or -1 if impossible.
**Approach:** Bottom-up `dp[a] = min(dp[a - c] + 1)` over all coins `c`.
**Complexity:** O(amount × coins) time, O(amount) space.

```java
static int coinChange(int[] coins, int amount) {
    int INF = amount + 1;
    int[] dp = new int[amount + 1];
    Arrays.fill(dp, INF);
    dp[0] = 0;
    for (int a = 1; a <= amount; a++)
        for (int c : coins)
            if (c <= a) dp[a] = Math.min(dp[a], dp[a - c] + 1);
    return dp[amount] >= INF ? -1 : dp[amount];
}
```

### P39. Longest Common Subsequence
**Statement:** Return the length of the longest subsequence common to two strings.
**Approach:** `dp[i][j]` covers prefixes. Match means `dp[i-1][j-1] + 1`. Otherwise take the max of skipping one character.
**Complexity:** O(m·n) time and space.

```java
static int longestCommonSubsequence(String a, String b) {
    int[][] dp = new int[a.length() + 1][b.length() + 1];
    for (int i = 1; i <= a.length(); i++)
        for (int j = 1; j <= b.length(); j++)
            dp[i][j] = a.charAt(i - 1) == b.charAt(j - 1)
                ? dp[i - 1][j - 1] + 1
                : Math.max(dp[i - 1][j], dp[i][j - 1]);
    return dp[a.length()][b.length()];
}
```

### P40. Edit Distance (Levenshtein)
**Statement:** Minimum insertions, deletions, and replacements to turn `a` into `b`.
**Approach:** Same table as LCS. Match costs nothing. Otherwise `1 + min(insert, delete, replace)`. The rolling-row version uses O(n) space.
**Complexity:** O(m·n) time, O(n) space with rolling rows.

```java
static int editDistance(String a, String b) {
    int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
    for (int j = 0; j <= b.length(); j++) prev[j] = j;
    for (int i = 1; i <= a.length(); i++) {
        cur[0] = i;
        for (int j = 1; j <= b.length(); j++) {
            cur[j] = a.charAt(i - 1) == b.charAt(j - 1)
                ? prev[j - 1]
                : 1 + Math.min(prev[j - 1], Math.min(prev[j], cur[j - 1]));
        }
        int[] t = prev; prev = cur; cur = t;
    }
    return prev[b.length()];
}
```

### P41. 0/1 Knapsack
**Statement:** Maximize value with items used at most once and total weight ≤ `W`.
**Approach:** 1-D array. Iterate capacity from high to low so each item is counted once.
**Complexity:** O(n·W) time, O(W) space.

```java
static int knapsack(int[] weights, int[] values, int W) {
    int[] dp = new int[W + 1];
    for (int i = 0; i < weights.length; i++)
        for (int cap = W; cap >= weights[i]; cap--)
            dp[cap] = Math.max(dp[cap], dp[cap - weights[i]] + values[i]);
    return dp[W];
}
```

### P42. Word Break
**Statement:** Return true if `s` can be split into dictionary words.
**Approach:** `dp[i]` means the prefix of length `i` is segmentable. For each `i`, check every `j < i` where `dp[j]` holds and `s[j..i)` is in the dictionary.
**Complexity:** O(n²) substring checks, O(n) space.

```java
static boolean wordBreak(String s, Set<String> dict) {
    boolean[] dp = new boolean[s.length() + 1];
    dp[0] = true;
    for (int i = 1; i <= s.length(); i++)
        for (int j = 0; j < i && !dp[i]; j++)
            dp[i] = dp[j] && dict.contains(s.substring(j, i));
    return dp[s.length()];
}
```

---

## Part G: Heaps and Intervals (P43–P49)

### P43. Kth Largest Element
**Statement:** Return the kth largest element in an array.
**Approach:** Min-heap of size k. The root is the kth largest once the heap is full.
**Complexity:** O(n log k) time, O(k) space.

```java
static int findKthLargest(int[] nums, int k) {
    PriorityQueue<Integer> pq = new PriorityQueue<>();
    for (int x : nums) {
        pq.add(x);
        if (pq.size() > k) pq.poll();
    }
    return pq.peek();
}
```

### P44. Top K Frequent Elements
**Statement:** Return the k most frequent values.
**Approach:** Count with a map. Keep a min-heap of size k keyed by frequency.
**Complexity:** O(n log k) time, O(n) space.

```java
static List<Integer> topKFrequent(int[] nums, int k) {
    Map<Integer, Integer> freq = new HashMap<>();
    for (int x : nums) freq.merge(x, 1, Integer::sum);
    PriorityQueue<Map.Entry<Integer, Integer>> pq =
        new PriorityQueue<>(Map.Entry.comparingByValue());
    for (var e : freq.entrySet()) {
        pq.add(e);
        if (pq.size() > k) pq.poll();
    }
    List<Integer> out = new ArrayList<>();
    for (var e : pq) out.add(e.getKey());
    Collections.sort(out);
    return out;
}
```

### P45. Merge Overlapping Intervals
**Statement:** Merge all overlapping `[start, end]` intervals.
**Approach:** Sort by start. Extend the last merged interval when the next start is within it.
**Complexity:** O(n log n) time, O(n) space.

```java
static int[][] mergeIntervals(int[][] intervals) {
    Arrays.sort(intervals, Comparator.comparingInt(a -> a[0]));
    List<int[]> out = new ArrayList<>();
    for (int[] iv : intervals) {
        if (out.isEmpty() || out.get(out.size() - 1)[1] < iv[0]) out.add(iv.clone());
        else out.get(out.size() - 1)[1] = Math.max(out.get(out.size() - 1)[1], iv[1]);
    }
    return out.toArray(new int[0][]);
}
```

### P46. Insert Interval
**Statement:** Insert a new interval into a sorted, non-overlapping list and merge as needed.
**Approach:** One pass. Copy intervals that end before the new one, merge those that overlap, then copy the rest.
**Complexity:** O(n) time, O(n) space.

```java
static int[][] insertInterval(int[][] intervals, int[] newIv) {
    List<int[]> out = new ArrayList<>();
    int i = 0, n = intervals.length;
    while (i < n && intervals[i][1] < newIv[0]) out.add(intervals[i++]);
    while (i < n && intervals[i][0] <= newIv[1]) {
        newIv[0] = Math.min(newIv[0], intervals[i][0]);
        newIv[1] = Math.max(newIv[1], intervals[i][1]);
        i++;
    }
    out.add(newIv);
    while (i < n) out.add(intervals[i++]);
    return out.toArray(new int[0][]);
}
```

### P47. Minimum Meeting Rooms
**Statement:** Return the minimum number of rooms needed for all meetings.
**Approach:** Sort start times and end times separately. Use two pointers: a start before the earliest end needs a new room.
**Complexity:** O(n log n) time, O(n) space.

```java
static int minMeetingRooms(int[][] meetings) {
    int n = meetings.length;
    int[] starts = new int[n], ends = new int[n];
    for (int i = 0; i < n; i++) { starts[i] = meetings[i][0]; ends[i] = meetings[i][1]; }
    Arrays.sort(starts);
    Arrays.sort(ends);
    int rooms = 0, best = 0, e = 0;
    for (int s : starts) {
        if (s < ends[e]) rooms++;
        else e++;
        best = Math.max(best, rooms);
    }
    return best;
}
```

### P48. Median from a Data Stream
**Statement:** Support `addNum` and `findMedian` on a stream of integers.
**Approach:** Keep a max-heap for the lower half and a min-heap for the upper half, balanced in size.
**Complexity:** `addNum` O(log n), `findMedian` O(1), O(n) space.

```java
static class MedianFinder {
    private final PriorityQueue<Integer> lo = new PriorityQueue<>(Comparator.reverseOrder());
    private final PriorityQueue<Integer> hi = new PriorityQueue<>();
    void addNum(int x) {
        lo.add(x);
        hi.add(lo.poll());
        if (hi.size() > lo.size()) lo.add(hi.poll());
    }
    double median() {
        if (lo.size() > hi.size()) return lo.peek();
        return (lo.peek() + hi.peek()) / 2.0;
    }
}
```

### P49. Merge K Sorted Arrays
**Statement:** Merge `k` sorted arrays into one sorted array.
**Approach:** Min-heap that holds one element from each array, as `{value, arrayIndex, elementIndex}`.
**Complexity:** O(N log k) time, where N is the total number of elements.

```java
static int[] mergeKSorted(int[][] arrays) {
    PriorityQueue<int[]> pq = new PriorityQueue<>(Comparator.comparingInt(a -> a[0]));
    int total = 0;
    for (int i = 0; i < arrays.length; i++) {
        total += arrays[i].length;
        if (arrays[i].length > 0) pq.add(new int[]{arrays[i][0], i, 0});
    }
    int[] out = new int[total];
    int k = 0;
    while (!pq.isEmpty()) {
        int[] top = pq.poll();
        out[k++] = top[0];
        if (top[2] + 1 < arrays[top[1]].length)
            pq.add(new int[]{arrays[top[1]][top[2] + 1], top[1], top[2] + 1});
    }
    return out;
}
```

---

## Part H: Tries (P50–P51)

### P50. Trie: Insert, Search, StartsWith
**Statement:** Implement a prefix tree with `insert`, `search` (exact word), and `startsWith` (prefix).
**Approach:** Each node holds 26 children and an end-of-word flag.
**Complexity:** O(L) per operation, where L is the word length.

```java
static class Trie {
    private final Trie[] next = new Trie[26];
    private boolean end;
    void insert(String w) {
        Trie node = this;
        for (char c : w.toCharArray()) {
            if (node.next[c - 'a'] == null) node.next[c - 'a'] = new Trie();
            node = node.next[c - 'a'];
        }
        node.end = true;
    }
    boolean search(String w) { Trie n = find(w); return n != null && n.end; }
    boolean startsWith(String p) { return find(p) != null; }
    private Trie find(String s) {
        Trie node = this;
        for (char c : s.toCharArray()) {
            node = node.next[c - 'a'];
            if (node == null) return null;
        }
        return node;
    }
}
```

### P51. Word Dictionary with `.` Wildcard
**Statement:** Add words, and search with `.` matching any single letter.
**Approach:** Standard trie. At a `.`, recurse into every non-null child.
**Complexity:** O(L) typical. Worst case is O(26^L) when every position is a wildcard.

```java
static class WordDictionary {
    private final WordDictionary[] next = new WordDictionary[26];
    private boolean end;
    void addWord(String w) {
        WordDictionary node = this;
        for (char c : w.toCharArray()) {
            if (node.next[c - 'a'] == null) node.next[c - 'a'] = new WordDictionary();
            node = node.next[c - 'a'];
        }
        node.end = true;
    }
    boolean search(String w) { return search(w, 0); }
    private boolean search(String w, int i) {
        if (i == w.length()) return end;
        char c = w.charAt(i);
        if (c != '.') {
            WordDictionary child = next[c - 'a'];
            return child != null && child.search(w, i + 1);
        }
        for (WordDictionary child : next)
            if (child != null && child.search(w, i + 1)) return true;
        return false;
    }
}
```

---

## Complexity Cheat Sheet

| Pattern | Typical complexity | Problems |
|---------|-------------------|----------|
| Hash map lookup | O(n) time, O(n) space | P1, P4, P9, P44 |
| Sliding window / two pointers | O(n) time, O(1) space | P9–P14 |
| Heap top-k | O(n log k) | P43, P44, P49 |
| Sort then scan | O(n log n) | P12, P45–P47 |
| BFS / DFS on graph | O(V + E) | P29, P31, P34 |
| Dijkstra | O((V + E) log V) | P32 |
| DP table | O(states × transition) | P38–P42 |
| Trie operation | O(L) | P50, P51 |

## Interview Tips

- Clarify inputs first: empty input, duplicates, negative values, cycles, and the size of the alphabet.
- State the brute force, then optimize. Explain the trade-off.
- For DP, define the state in words before writing the recurrence.
- Test with one normal case, one edge case, and one failing case.
