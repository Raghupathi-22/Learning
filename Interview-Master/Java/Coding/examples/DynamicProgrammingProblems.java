import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Dynamic programming problems.
 * Compile: javac --release 17 DynamicProgrammingProblems.java  |  Run: java DynamicProgrammingProblems
 */
public class DynamicProgrammingProblems {

    /** P35 Climbing stairs (Fibonacci recurrence with two variables). O(n) time, O(1) space. */
    static long climbStairs(int n) {
        long a = 1, b = 1;
        for (int i = 2; i <= n; i++) { long t = a + b; a = b; b = t; }
        return b;
    }

    /** P36 House robber: dp over "rob i" vs "skip i" with rolling variables. O(n) time, O(1) space. */
    static int rob(int[] nums) {
        int take = 0, skip = 0;
        for (int x : nums) {
            int newTake = skip + x;
            skip = Math.max(skip, take);
            take = newTake;
        }
        return Math.max(take, skip);
    }

    /** P37 Longest increasing subsequence: patience sorting with binary search on tails. O(n log n). */
    static int lengthOfLIS(int[] nums) {
        int[] tails = new int[nums.length];
        int size = 0;
        for (int x : nums) {
            int lo = 0, hi = size;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (tails[mid] < x) lo = mid + 1;
                else hi = mid;
            }
            tails[lo] = x;
            if (lo == size) size++;
        }
        return size;
    }

    /** P38 Coin change (unbounded, min coins). dp[a] = min coins to make amount a. O(amount * coins). */
    static int coinChange(int[] coins, int amount) {
        int[] dp = new int[amount + 1];
        Arrays.fill(dp, Integer.MAX_VALUE);
        dp[0] = 0;
        for (int a = 1; a <= amount; a++) {
            for (int c : coins) {
                if (c <= a && dp[a - c] != Integer.MAX_VALUE) {
                    dp[a] = Math.min(dp[a], dp[a - c] + 1);
                }
            }
        }
        return dp[amount] == Integer.MAX_VALUE ? -1 : dp[amount];
    }

    /** P39 Longest common subsequence. dp[i][j] over prefixes. O(mn) time and space. */
    static int longestCommonSubsequence(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                dp[i][j] = a.charAt(i - 1) == b.charAt(j - 1)
                        ? dp[i - 1][j - 1] + 1
                        : Math.max(dp[i - 1][j], dp[i][j - 1]);
            }
        }
        return dp[a.length()][b.length()];
    }

    /** P40 Edit distance (Levenshtein). Insert, delete, replace each cost 1. O(mn) time, O(n) space with rolling row. */
    static int editDistance(String s, String t) {
        int[] prev = new int[t.length() + 1];
        for (int j = 0; j <= t.length(); j++) prev[j] = j;
        for (int i = 1; i <= s.length(); i++) {
            int[] cur = new int[t.length() + 1];
            cur[0] = i;
            for (int j = 1; j <= t.length(); j++) {
                if (s.charAt(i - 1) == t.charAt(j - 1)) cur[j] = prev[j - 1];
                else cur[j] = 1 + Math.min(prev[j - 1], Math.min(prev[j], cur[j - 1]));
            }
            prev = cur;
        }
        return prev[t.length()];
    }

    /** P41 0/1 knapsack with a 1-D array iterated right to left so each item is used at most once. O(n*W). */
    static int knapsack(int[] weights, int[] values, int capacity) {
        int[] best = new int[capacity + 1];
        for (int i = 0; i < weights.length; i++) {
            for (int w = capacity; w >= weights[i]; w--) {
                best[w] = Math.max(best[w], best[w - weights[i]] + values[i]);
            }
        }
        return best[capacity];
    }

    /** P42 Word break: dp[i] = can prefix of length i be segmented. O(n^2) with hash set lookups. */
    static boolean wordBreak(String s, Set<String> dict) {
        boolean[] dp = new boolean[s.length() + 1];
        dp[0] = true;
        for (int i = 1; i <= s.length(); i++) {
            for (int j = 0; j < i && !dp[i]; j++) {
                dp[i] = dp[j] && dict.contains(s.substring(j, i));
            }
        }
        return dp[s.length()];
    }

    static void check(String name, Object actual, Object expected) {
        if (!Objects.equals(actual, expected)) {
            throw new AssertionError(name + " expected=" + expected + " actual=" + actual);
        }
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        check("P35 climbStairs(5)", climbStairs(5), 8L);
        check("P36 rob", rob(new int[]{2, 7, 9, 3, 1}), 12);
        check("P37 LIS", lengthOfLIS(new int[]{10, 9, 2, 5, 3, 7, 101, 18}), 4);
        check("P38 coinChange", coinChange(new int[]{1, 2, 5}, 11), 3);
        check("P38 coinChange impossible", coinChange(new int[]{2}, 3), -1);
        check("P39 LCS", longestCommonSubsequence("abcde", "ace"), 3);
        check("P40 editDistance", editDistance("horse", "ros"), 3);
        check("P41 knapsack", knapsack(new int[]{1, 3, 4, 5}, new int[]{1, 4, 5, 7}, 7), 9);
        check("P42 wordBreak", wordBreak("leetcode", new HashSet<>(Set.of("leet", "code"))), true);
        check("P42 wordBreak false", wordBreak("catsandog", new HashSet<>(Set.of("cats", "dog", "sand", "and", "cat"))), false);
    }
}
