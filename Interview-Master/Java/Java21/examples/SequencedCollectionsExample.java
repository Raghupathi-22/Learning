// Java 21 - Sequenced Collections (JEP 431, final in Java 21)
// Compile: javac --release 21 SequencedCollectionsExample.java
// Run:     java SequencedCollectionsExample

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.SequencedCollection;
import java.util.SequencedMap;
import java.util.SequencedSet;

public class SequencedCollectionsExample {

    // Generic helper: works for any SequencedCollection (List, Deque, LinkedHashSet, SortedSet...).
    static <E> E lastOrDefault(SequencedCollection<E> seq, E fallback) {
        return seq.isEmpty() ? fallback : seq.getLast();
    }

    public static void main(String[] args) {
        // 1. Lists: uniform first/last access, no more list.get(list.size() - 1).
        List<String> list = new ArrayList<>(List.of("b", "c"));
        list.addFirst("a");
        list.addLast("d");
        System.out.println("list = " + list + ", first=" + list.getFirst() + ", last=" + list.getLast());

        // 2. reversed() is a live view, not a copy.
        List<String> reversed = list.reversed();
        System.out.println("reversed view = " + reversed);
        reversed.set(0, "D");                       // writes through to the original list
        System.out.println("original after write-through = " + list);

        // 3. Removal from both ends.
        list.removeFirst();
        list.removeLast();
        System.out.println("after removing ends = " + list);

        // 4. LinkedHashSet: addFirst on an existing element moves it to the front.
        SequencedSet<String> set = new LinkedHashSet<>(List.of("x", "y", "z"));
        set.addFirst("z");
        System.out.println("set = " + set + ", reversed = " + set.reversed());

        // 5. LinkedHashMap: ordered first/last entries and putFirst/putLast.
        SequencedMap<String, Integer> map = new LinkedHashMap<>();
        map.put("two", 2);
        map.put("three", 3);
        map.putFirst("one", 1);
        map.putLast("two", 2);                      // moves "two" to the end
        System.out.println("map = " + map);
        System.out.println("firstEntry = " + map.firstEntry() + ", lastEntry = " + map.lastEntry());
        System.out.println("reversed map = " + map.reversed());
        System.out.println("reversed keys = " + map.sequencedKeySet().reversed());
        Map.Entry<String, Integer> polled = map.pollFirstEntry();
        System.out.println("polled " + polled + ", remaining " + map);

        // 6. Helper method using the common supertype.
        System.out.println("lastOrDefault(list) = " + lastOrDefault(list, "none"));
        System.out.println("lastOrDefault(empty) = " + lastOrDefault(new ArrayList<String>(), "none"));

        // 7. Empty collections throw NoSuchElementException from getFirst/getLast.
        try {
            new ArrayList<String>().getFirst();
        } catch (NoSuchElementException e) {
            System.out.println("getFirst on empty list -> NoSuchElementException");
        }
    }
}
