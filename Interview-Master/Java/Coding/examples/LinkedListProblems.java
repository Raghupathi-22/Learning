import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Linked list problems, including an LRU cache built on LinkedHashMap.
 * Compile: javac --release 17 LinkedListProblems.java  |  Run: java LinkedListProblems
 */
public class LinkedListProblems {

    static final class ListNode {
        int val;
        ListNode next;
        ListNode(int val) { this.val = val; }
        ListNode(int val, ListNode next) { this.val = val; this.next = next; }
    }

    static ListNode fromArray(int... vals) {
        ListNode dummy = new ListNode(0), tail = dummy;
        for (int v : vals) { tail.next = new ListNode(v); tail = tail.next; }
        return dummy.next;
    }

    static List<Integer> toList(ListNode head) {
        List<Integer> out = new ArrayList<>();
        for (ListNode c = head; c != null; c = c.next) out.add(c.val);
        return out;
    }

    /** P15 Reverse a linked list (iterative). O(n) time, O(1) space. */
    static ListNode reverse(ListNode head) {
        ListNode prev = null, cur = head;
        while (cur != null) {
            ListNode next = cur.next;
            cur.next = prev;
            prev = cur;
            cur = next;
        }
        return prev;
    }

    /** P16 Reverse recursively. O(n) time, O(n) stack. */
    static ListNode reverseRecursive(ListNode head) {
        if (head == null || head.next == null) return head;
        ListNode newHead = reverseRecursive(head.next);
        head.next.next = head;
        head.next = null;
        return newHead;
    }

    /** P17 Detect cycle (Floyd tortoise and hare). O(n) time, O(1) space. */
    static boolean hasCycle(ListNode head) {
        ListNode slow = head, fast = head;
        while (fast != null && fast.next != null) {
            slow = slow.next;
            fast = fast.next.next;
            if (slow == fast) return true;
        }
        return false;
    }

    /** P18 Cycle start: after meeting, restart one pointer from head; they meet at the entry node. */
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

    /** P19 Merge two sorted lists using a dummy head. O(m+n) time, O(1) space. */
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

    /** P20 Remove Nth node from end: two pointers with a gap of n. O(n) time, O(1) space. */
    static ListNode removeNthFromEnd(ListNode head, int n) {
        ListNode dummy = new ListNode(0, head);
        ListNode fast = dummy, slow = dummy;
        for (int i = 0; i <= n; i++) fast = fast.next;
        while (fast != null) { fast = fast.next; slow = slow.next; }
        slow.next = slow.next.next;
        return dummy.next;
    }

    /** P21 Add two numbers stored as reversed digit lists. O(max(m,n)) time. */
    static ListNode addTwoNumbers(ListNode a, ListNode b) {
        ListNode dummy = new ListNode(0), tail = dummy;
        int carry = 0;
        while (a != null || b != null || carry != 0) {
            int sum = carry + (a != null ? a.val : 0) + (b != null ? b.val : 0);
            carry = sum / 10;
            tail.next = new ListNode(sum % 10);
            tail = tail.next;
            if (a != null) a = a.next;
            if (b != null) b = b.next;
        }
        return dummy.next;
    }

    /** P22 LRU cache using LinkedHashMap in access order; removeEldestEntry evicts. O(1) average per op. */
    static final class LRUCache<K, V> extends LinkedHashMap<K, V> {
        private static final long serialVersionUID = 1L;
        private final int capacity;
        LRUCache(int capacity) {
            super(16, 0.75f, true);   // accessOrder = true
            this.capacity = capacity;
        }
        @Override
        protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            return size() > capacity;
        }
    }

    static void check(String name, Object actual, Object expected) {
        if (!Objects.equals(actual, expected)) {
            throw new AssertionError(name + " expected=" + expected + " actual=" + actual);
        }
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        check("P15 reverse", toList(reverse(fromArray(1, 2, 3, 4))), List.of(4, 3, 2, 1));
        check("P16 reverseRecursive", toList(reverseRecursive(fromArray(1, 2, 3))), List.of(3, 2, 1));

        ListNode cyclic = fromArray(3, 2, 0, -4);
        cyclic.next.next.next.next = cyclic.next;   // tail -> node with value 2
        check("P17 hasCycle", hasCycle(cyclic), true);
        check("P17 hasCycle negative", hasCycle(fromArray(1, 2)), false);
        check("P18 cycleStart", cycleStart(cyclic).val, 2);

        check("P19 mergeTwoSorted", toList(mergeTwoSorted(fromArray(1, 2, 4), fromArray(1, 3, 4))),
                List.of(1, 1, 2, 3, 4, 4));
        check("P20 removeNthFromEnd", toList(removeNthFromEnd(fromArray(1, 2, 3, 4, 5), 2)), List.of(1, 2, 3, 5));
        check("P21 addTwoNumbers", toList(addTwoNumbers(fromArray(2, 4, 3), fromArray(5, 6, 4))), List.of(7, 0, 8));

        LRUCache<String, Integer> lru = new LRUCache<>(2);
        lru.put("a", 1);
        lru.put("b", 2);
        lru.get("a");
        lru.put("c", 3);                         // evicts b
        check("P22 LRU evicts least recent", lru.containsKey("b"), false);
        check("P22 LRU keeps recent", lru.keySet().toString(), "[a, c]");
    }
}
