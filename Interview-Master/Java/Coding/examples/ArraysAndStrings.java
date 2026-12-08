import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Array and string problems. Each method documents its approach; main runs self-checks.
 * Compile: javac --release 17 ArraysAndStrings.java  |  Run: java ArraysAndStrings
 */
public class ArraysAndStrings {

    /** P1 Two Sum: hash map of value -> index. O(n) time, O(n) space. */
    static int[] twoSum(int[] nums, int target) {
        Map<Integer, Integer> seen = new HashMap<>();
        for (int i = 0; i < nums.length; i++) {
            Integer j = seen.get(target - nums[i]);
            if (j != null) return new int[]{j, i};
            seen.put(nums[i], i);
        }
        return new int[0];
    }

    /** P2 Maximum subarray (Kadane). O(n) time, O(1) space. */
    static int maxSubArray(int[] nums) {
        int best = nums[0], cur = nums[0];
        for (int i = 1; i < nums.length; i++) {
            cur = Math.max(nums[i], cur + nums[i]);
            best = Math.max(best, cur);
        }
        return best;
    }

    /** P3 Product of array except self: prefix pass then suffix pass, no division. O(n) time, O(1) extra. */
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

    /** P4 Valid anagram (lowercase a-z): count array. O(n) time, O(1) space. */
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

    /** P5 Longest palindromic substring: expand around each center (odd and even). O(n^2) time, O(1) space. */
    static String longestPalindrome(String s) {
        if (s == null || s.isEmpty()) return "";
        int start = 0, maxLen = 1;
        for (int i = 0; i < s.length(); i++) {
            int len = Math.max(expand(s, i, i), expand(s, i, i + 1));
            if (len > maxLen) {
                maxLen = len;
                start = i - (len - 1) / 2;
            }
        }
        return s.substring(start, start + maxLen);
    }

    private static int expand(String s, int l, int r) {
        while (l >= 0 && r < s.length() && s.charAt(l) == s.charAt(r)) {
            l--;
            r++;
        }
        return r - l - 1;
    }

    /** P6 Rotate array right by k: reverse all, reverse two parts. O(n) time, O(1) space. */
    static void rotate(int[] nums, int k) {
        int n = nums.length;
        k %= n;
        reverse(nums, 0, n - 1);
        reverse(nums, 0, k - 1);
        reverse(nums, k, n - 1);
    }

    private static void reverse(int[] a, int i, int j) {
        while (i < j) {
            int t = a[i];
            a[i++] = a[j];
            a[j--] = t;
        }
    }

    /** P7 Merge two sorted arrays in place (nums1 has room for m + n). Fill from the back. O(m+n) time. */
    static void mergeInPlace(int[] nums1, int m, int[] nums2, int n) {
        int i = m - 1, j = n - 1, k = m + n - 1;
        while (j >= 0) {
            if (i >= 0 && nums1[i] > nums2[j]) nums1[k--] = nums1[i--];
            else nums1[k--] = nums2[j--];
        }
    }

    /** P8 String run-length compression: "aaabcc" -> "a3b1c2". O(n) time. */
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

    static void check(String name, Object actual, Object expected) {
        boolean ok = (actual instanceof int[] a && expected instanceof int[] e)
                ? Arrays.equals(a, e) : java.util.Objects.equals(actual, expected);
        if (!ok) throw new AssertionError(name + " expected=" + expected + " actual=" + actual);
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        check("P1 twoSum", twoSum(new int[]{2, 7, 11, 15}, 9), new int[]{0, 1});
        check("P2 maxSubArray", maxSubArray(new int[]{-2, 1, -3, 4, -1, 2, 1, -5, 4}), 6);
        check("P3 productExceptSelf", productExceptSelf(new int[]{1, 2, 3, 4}), new int[]{24, 12, 8, 6});
        check("P4 isAnagram", isAnagram("anagram", "nagaram"), true);
        check("P4 isAnagram negative", isAnagram("rat", "car"), false);
        check("P5 longestPalindrome", longestPalindrome("babad").length(), 3);
        check("P5 longestPalindrome even", longestPalindrome("cbbd"), "bb");
        int[] rot = {1, 2, 3, 4, 5, 6, 7};
        rotate(rot, 3);
        check("P6 rotate", rot, new int[]{5, 6, 7, 1, 2, 3, 4});
        int[] merged = {1, 2, 3, 0, 0, 0};
        mergeInPlace(merged, 3, new int[]{2, 5, 6}, 3);
        check("P7 mergeInPlace", merged, new int[]{1, 2, 2, 3, 5, 6});
        check("P8 compress", compress("aaabcc"), "a3b1c2");
    }
}
