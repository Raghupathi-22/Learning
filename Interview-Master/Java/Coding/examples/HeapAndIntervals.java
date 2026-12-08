import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;

/**
 * Heap and interval problems.
 * Compile: javac --release 17 HeapAndIntervals.java  |  Run: java HeapAndIntervals
 */
public class HeapAndIntervals {

    /** P43 Kth largest element: min-heap of size k. O(n log k) time, O(k) space. */
    static int findKthLargest(int[] nums, int k) {
        PriorityQueue<Integer> minHeap = new PriorityQueue<>();
        for (int x : nums) {
            minHeap.offer(x);
            if (minHeap.size() > k) minHeap.poll();
        }
        return minHeap.peek();
    }

    /** P44 Top K frequent elements: count map + min-heap keyed by frequency. O(n log k). */
    static List<Integer> topKFrequent(int[] nums, int k) {
        Map<Integer, Integer> freq = new HashMap<>();
        for (int x : nums) freq.merge(x, 1, Integer::sum);
        PriorityQueue<Map.Entry<Integer, Integer>> heap =
                new PriorityQueue<>(Map.Entry.comparingByValue());
        for (Map.Entry<Integer, Integer> e : freq.entrySet()) {
            heap.offer(e);
            if (heap.size() > k) heap.poll();
        }
        List<Integer> out = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : heap) out.add(e.getKey());
        Collections.sort(out);
        return out;
    }

    /** P45 Merge overlapping intervals: sort by start, extend the last merged interval. O(n log n). */
    static int[][] mergeIntervals(int[][] intervals) {
        Arrays.sort(intervals, Comparator.comparingInt(a -> a[0]));
        List<int[]> out = new ArrayList<>();
        for (int[] iv : intervals) {
            if (out.isEmpty() || out.get(out.size() - 1)[1] < iv[0]) {
                out.add(new int[]{iv[0], iv[1]});
            } else {
                int[] last = out.get(out.size() - 1);
                last[1] = Math.max(last[1], iv[1]);
            }
        }
        return out.toArray(new int[0][]);
    }

    /** P46 Insert interval into a sorted, non-overlapping list in one pass. O(n). */
    static int[][] insertInterval(int[][] intervals, int[] newInterval) {
        List<int[]> out = new ArrayList<>();
        int i = 0, n = intervals.length;
        int start = newInterval[0], end = newInterval[1];
        while (i < n && intervals[i][1] < start) out.add(intervals[i++]);
        while (i < n && intervals[i][0] <= end) {
            start = Math.min(start, intervals[i][0]);
            end = Math.max(end, intervals[i][1]);
            i++;
        }
        out.add(new int[]{start, end});
        while (i < n) out.add(intervals[i++]);
        return out.toArray(new int[0][]);
    }

    /** P47 Minimum meeting rooms: sort starts and ends separately, two pointers. O(n log n). */
    static int minMeetingRooms(int[][] meetings) {
        int n = meetings.length;
        int[] starts = new int[n], ends = new int[n];
        for (int i = 0; i < n; i++) { starts[i] = meetings[i][0]; ends[i] = meetings[i][1]; }
        Arrays.sort(starts);
        Arrays.sort(ends);
        int rooms = 0, best = 0, e = 0;
        for (int s = 0; s < n; s++) {
            if (starts[s] < ends[e]) rooms++;
            else e++;
            best = Math.max(best, rooms);
        }
        return best;
    }

    /** P48 Median from data stream: max-heap for lower half, min-heap for upper half. add O(log n), median O(1). */
    static final class MedianFinder {
        private final PriorityQueue<Integer> low = new PriorityQueue<>(Collections.reverseOrder());
        private final PriorityQueue<Integer> high = new PriorityQueue<>();

        void add(int num) {
            low.offer(num);
            high.offer(low.poll());
            if (high.size() > low.size()) low.offer(high.poll());
        }

        double median() {
            if (low.isEmpty()) throw new IllegalStateException("no numbers");
            if (low.size() > high.size()) return low.peek();
            return (low.peek() + high.peek()) / 2.0;
        }
    }

    /** P49 Merge k sorted arrays: heap of {value, arrayIndex, elementIndex}. O(N log k). */
    static int[] mergeKSorted(int[][] arrays) {
        PriorityQueue<int[]> heap = new PriorityQueue<>(Comparator.comparingInt(a -> a[0]));
        int total = 0;
        for (int i = 0; i < arrays.length; i++) {
            total += arrays[i].length;
            if (arrays[i].length > 0) heap.offer(new int[]{arrays[i][0], i, 0});
        }
        int[] out = new int[total];
        int k = 0;
        while (!heap.isEmpty()) {
            int[] top = heap.poll();
            out[k++] = top[0];
            int nextIdx = top[2] + 1;
            if (nextIdx < arrays[top[1]].length) {
                heap.offer(new int[]{arrays[top[1]][nextIdx], top[1], nextIdx});
            }
        }
        return out;
    }

    static void check(String name, Object actual, Object expected) {
        if (!Objects.equals(actual, expected)) {
            throw new AssertionError(name + " expected=" + expected + " actual=" + actual);
        }
        System.out.println("PASS " + name);
    }

    static String show(int[][] m) {
        return Arrays.deepToString(m);
    }

    public static void main(String[] args) {
        check("P43 kth largest", findKthLargest(new int[]{3, 2, 1, 5, 6, 4}, 2), 5);
        check("P44 top K frequent", topKFrequent(new int[]{1, 1, 1, 2, 2, 3}, 2), List.of(1, 2));
        check("P45 merge intervals", show(mergeIntervals(new int[][]{{1, 3}, {2, 6}, {8, 10}, {15, 18}})),
                "[[1, 6], [8, 10], [15, 18]]");
        check("P46 insert interval", show(insertInterval(new int[][]{{1, 3}, {6, 9}}, new int[]{2, 5})),
                "[[1, 5], [6, 9]]");
        check("P47 min meeting rooms", minMeetingRooms(new int[][]{{0, 30}, {5, 10}, {15, 20}}), 2);
        MedianFinder mf = new MedianFinder();
        mf.add(1);
        mf.add(2);
        check("P48 median even", mf.median(), 1.5);
        mf.add(3);
        check("P48 median odd", mf.median(), 2.0);
        check("P49 merge k sorted", Arrays.toString(mergeKSorted(new int[][]{{1, 4, 5}, {1, 3, 4}, {2, 6}})),
                "[1, 1, 2, 3, 4, 4, 5, 6]");
    }
}
