import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sliding window and two-pointer problems.
 * Compile: javac --release 17 SlidingWindowAndTwoPointers.java  |  Run: java SlidingWindowAndTwoPointers
 */
public class SlidingWindowAndTwoPointers {

    /** P9 Longest substring without repeating characters: variable window + last-seen index. O(n) / O(min(n, alphabet)). */
    static int lengthOfLongestSubstring(String s) {
        Map<Character, Integer> lastSeen = new HashMap<>();
        int best = 0, left = 0;
        for (int right = 0; right < s.length(); right++) {
            char c = s.charAt(right);
            Integer prev = lastSeen.get(c);
            if (prev != null && prev >= left) left = prev + 1;   // jump left past the duplicate
            lastSeen.put(c, right);
            best = Math.max(best, right - left + 1);
        }
        return best;
    }

    /** P10 Minimum window substring: need-counter + missing count. O(|s| + |t|) time. */
    static String minWindow(String s, String t) {
        if (t.isEmpty() || s.length() < t.length()) return "";
        int[] need = new int[128];
        for (char c : t.toCharArray()) need[c]++;
        int missing = t.length();
        int bestStart = 0, bestLen = Integer.MAX_VALUE, left = 0;
        for (int right = 0; right < s.length(); right++) {
            if (need[s.charAt(right)]-- > 0) missing--;
            while (missing == 0) {
                if (right - left + 1 < bestLen) {
                    bestLen = right - left + 1;
                    bestStart = left;
                }
                char d = s.charAt(left++);
                if (++need[d] > 0) missing++;
            }
        }
        return bestLen == Integer.MAX_VALUE ? "" : s.substring(bestStart, bestStart + bestLen);
    }

    /** P11 Trapping rain water: two pointers tracking left/right max. O(n) time, O(1) space. */
    static int trap(int[] h) {
        int l = 0, r = h.length - 1, leftMax = 0, rightMax = 0, water = 0;
        while (l < r) {
            if (h[l] < h[r]) {
                leftMax = Math.max(leftMax, h[l]);
                water += leftMax - h[l++];
            } else {
                rightMax = Math.max(rightMax, h[r]);
                water += rightMax - h[r--];
            }
        }
        return water;
    }

    /** P12 3Sum: sort, fix i, two pointers for the rest, skip duplicates. O(n^2) time. */
    static List<List<Integer>> threeSum(int[] nums) {
        Arrays.sort(nums);
        List<List<Integer>> out = new ArrayList<>();
        for (int i = 0; i < nums.length - 2; i++) {
            if (i > 0 && nums[i] == nums[i - 1]) continue;
            int l = i + 1, r = nums.length - 1;
            while (l < r) {
                int sum = nums[i] + nums[l] + nums[r];
                if (sum == 0) {
                    out.add(List.of(nums[i], nums[l], nums[r]));
                    while (l < r && nums[l] == nums[l + 1]) l++;
                    while (l < r && nums[r] == nums[r - 1]) r--;
                    l++;
                    r--;
                } else if (sum < 0) {
                    l++;
                } else {
                    r--;
                }
            }
        }
        return out;
    }

    /** P13 Container with most water: move the shorter side. O(n) time, O(1) space. */
    static int maxArea(int[] h) {
        int l = 0, r = h.length - 1, best = 0;
        while (l < r) {
            best = Math.max(best, Math.min(h[l], h[r]) * (r - l));
            if (h[l] < h[r]) l++;
            else r--;
        }
        return best;
    }

    /** P14 Maximum sum of fixed-size window k. O(n) time. */
    static int maxSumFixedWindow(int[] nums, int k) {
        int sum = 0;
        for (int i = 0; i < k; i++) sum += nums[i];
        int best = sum;
        for (int i = k; i < nums.length; i++) {
            sum += nums[i] - nums[i - k];
            best = Math.max(best, sum);
        }
        return best;
    }

    static void check(String name, Object actual, Object expected) {
        if (!java.util.Objects.equals(actual, expected)) {
            throw new AssertionError(name + " expected=" + expected + " actual=" + actual);
        }
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        check("P9 longest unique substring", lengthOfLongestSubstring("abcabcbb"), 3);
        check("P9 all same", lengthOfLongestSubstring("bbbbb"), 1);
        check("P10 minWindow", minWindow("ADOBECODEBANC", "ABC"), "BANC");
        check("P10 minWindow none", minWindow("a", "aa"), "");
        check("P11 trap", trap(new int[]{0, 1, 0, 2, 1, 0, 1, 3, 2, 1, 2, 1}), 6);
        check("P12 threeSum", threeSum(new int[]{-1, 0, 1, 2, -1, -4}).toString(), "[[-1, -1, 2], [-1, 0, 1]]");
        check("P13 maxArea", maxArea(new int[]{1, 8, 6, 2, 5, 4, 8, 3, 7}), 49);
        check("P14 fixed window", maxSumFixedWindow(new int[]{2, 1, 5, 1, 3, 2}, 3), 9);
    }
}
