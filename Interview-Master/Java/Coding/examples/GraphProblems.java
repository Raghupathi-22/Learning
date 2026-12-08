import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;

/**
 * Graph problems: flood fill / islands, topological sort, BFS shortest path, Dijkstra,
 * union-find components, bipartite check.
 * Compile: javac --release 17 GraphProblems.java  |  Run: java GraphProblems
 */
public class GraphProblems {

    /** P29 Number of islands: DFS flood fill marks visited cells. O(R*C) time and space. */
    static int numIslands(char[][] grid) {
        int islands = 0;
        for (int r = 0; r < grid.length; r++) {
            for (int c = 0; c < grid[0].length; c++) {
                if (grid[r][c] == '1') {
                    islands++;
                    sink(grid, r, c);
                }
            }
        }
        return islands;
    }

    private static void sink(char[][] g, int r, int c) {
        if (r < 0 || c < 0 || r >= g.length || c >= g[0].length || g[r][c] != '1') return;
        g[r][c] = '0';
        sink(g, r + 1, c);
        sink(g, r - 1, c);
        sink(g, r, c + 1);
        sink(g, r, c - 1);
    }

    /** P30 Course schedule II: Kahn's algorithm (BFS on in-degree). Empty result means a cycle. O(V+E). */
    static int[] topologicalOrder(int numCourses, int[][] prerequisites) {
        List<List<Integer>> adj = new ArrayList<>();
        int[] indegree = new int[numCourses];
        for (int i = 0; i < numCourses; i++) adj.add(new ArrayList<>());
        for (int[] p : prerequisites) {          // edge p[1] -> p[0]
            adj.get(p[1]).add(p[0]);
            indegree[p[0]]++;
        }
        Deque<Integer> ready = new ArrayDeque<>();
        for (int i = 0; i < numCourses; i++) if (indegree[i] == 0) ready.add(i);
        int[] order = new int[numCourses];
        int idx = 0;
        while (!ready.isEmpty()) {
            int u = ready.poll();
            order[idx++] = u;
            for (int v : adj.get(u)) if (--indegree[v] == 0) ready.add(v);
        }
        return idx == numCourses ? order : new int[0];
    }

    /** P31 Shortest path in an unweighted graph: BFS level by level. O(V+E). Returns -1 if unreachable. */
    static int bfsShortestPath(List<List<Integer>> adj, int src, int dst) {
        int[] dist = new int[adj.size()];
        Arrays.fill(dist, -1);
        Deque<Integer> q = new ArrayDeque<>();
        dist[src] = 0;
        q.add(src);
        while (!q.isEmpty()) {
            int u = q.poll();
            if (u == dst) return dist[u];
            for (int v : adj.get(u)) {
                if (dist[v] == -1) {
                    dist[v] = dist[u] + 1;
                    q.add(v);
                }
            }
        }
        return -1;
    }

    /** P32 Dijkstra with a min-heap of {node, distance}. O((V+E) log V). Non-negative weights only. */
    static int[] dijkstra(List<List<int[]>> adj, int src) {
        int[] dist = new int[adj.size()];
        Arrays.fill(dist, Integer.MAX_VALUE);
        dist[src] = 0;
        PriorityQueue<int[]> pq = new PriorityQueue<>((a, b) -> Integer.compare(a[1], b[1]));
        pq.add(new int[]{src, 0});
        while (!pq.isEmpty()) {
            int[] cur = pq.poll();
            int u = cur[0];
            if (cur[1] > dist[u]) continue;     // stale entry
            for (int[] e : adj.get(u)) {        // e = {to, weight}
                int nd = dist[u] + e[1];
                if (nd < dist[e[0]]) {
                    dist[e[0]] = nd;
                    pq.add(new int[]{e[0], nd});
                }
            }
        }
        return dist;
    }

    /** P33 Connected components with union-find (path halving + union by size). Near O(E * alpha(V)). */
    static final class UnionFind {
        private final int[] parent, size;
        int components;
        UnionFind(int n) {
            parent = new int[n];
            size = new int[n];
            components = n;
            for (int i = 0; i < n; i++) { parent[i] = i; size[i] = 1; }
        }
        int find(int x) {
            while (parent[x] != x) {
                parent[x] = parent[parent[x]];
                x = parent[x];
            }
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

    /** P34 Bipartite check: BFS 2-coloring over every component. O(V+E). */
    static boolean isBipartite(List<List<Integer>> adj) {
        int n = adj.size();
        int[] color = new int[n];
        Arrays.fill(color, -1);
        for (int s = 0; s < n; s++) {
            if (color[s] != -1) continue;
            Deque<Integer> q = new ArrayDeque<>();
            q.add(s);
            color[s] = 0;
            while (!q.isEmpty()) {
                int u = q.poll();
                for (int v : adj.get(u)) {
                    if (color[v] == -1) {
                        color[v] = 1 - color[u];
                        q.add(v);
                    } else if (color[v] == color[u]) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    static void check(String name, Object actual, Object expected) {
        if (!Objects.equals(actual, expected)) {
            throw new AssertionError(name + " expected=" + expected + " actual=" + actual);
        }
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        char[][] grid = {
                "11000".toCharArray(),
                "11000".toCharArray(),
                "00100".toCharArray(),
                "00011".toCharArray()
        };
        check("P29 numIslands", numIslands(grid), 3);

        check("P30 topological order", Arrays.toString(topologicalOrder(4, new int[][]{{1, 0}, {2, 0}, {3, 1}, {3, 2}})),
                "[0, 1, 2, 3]");
        check("P30 cycle detection", topologicalOrder(2, new int[][]{{0, 1}, {1, 0}}).length, 0);

        List<List<Integer>> g = new ArrayList<>();
        for (int i = 0; i < 5; i++) g.add(new ArrayList<>());
        int[][] undirected = {{0, 1}, {1, 2}, {0, 3}, {3, 4}};
        for (int[] e : undirected) { g.get(e[0]).add(e[1]); g.get(e[1]).add(e[0]); }
        check("P31 BFS shortest path", bfsShortestPath(g, 0, 4), 2);

        List<List<int[]>> w = new ArrayList<>();
        for (int i = 0; i < 4; i++) w.add(new ArrayList<>());
        w.get(0).add(new int[]{1, 1});
        w.get(0).add(new int[]{2, 4});
        w.get(1).add(new int[]{2, 2});
        w.get(2).add(new int[]{3, 1});
        check("P32 Dijkstra", Arrays.toString(dijkstra(w, 0)), "[0, 1, 3, 4]");

        UnionFind uf = new UnionFind(5);
        uf.union(0, 1);
        uf.union(3, 4);
        check("P33 components", uf.components, 3);
        check("P33 redundant edge", uf.union(0, 1), false);

        List<List<Integer>> even = new ArrayList<>();
        for (int i = 0; i < 4; i++) even.add(new ArrayList<>());
        int[][] cycle4 = {{0, 1}, {1, 2}, {2, 3}, {3, 0}};
        for (int[] e : cycle4) { even.get(e[0]).add(e[1]); even.get(e[1]).add(e[0]); }
        check("P34 bipartite even cycle", isBipartite(even), true);
        even.get(0).add(2);
        even.get(2).add(0);
        check("P34 bipartite with chord", isBipartite(even), false);
    }
}
