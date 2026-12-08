import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Java 11 collection and functional additions:
 * Collection.toArray(IntFunction), Predicate.not, Optional.isEmpty,
 * plus the Java 10 copy factories (List.copyOf, Set.copyOf, Collectors.toUnmodifiableList).
 *
 * Compile: javac --release 11 CollectionImprovementsExample.java
 * Run:     java CollectionImprovementsExample
 */
public class CollectionImprovementsExample {

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    static void simpleExample() {
        System.out.println("--- simpleExample ---");
        List<String> names = List.of("ann", "", "bob");
        // Java 11: typed array creation via generator; no need for new String[0].
        String[] array = names.toArray(String[]::new);
        System.out.println("length=" + array.length + " first=" + array[0]);
    }

    static void intermediateExample() {
        System.out.println("--- intermediateExample ---");
        List<String> raw = List.of("alpha", " ", "", "beta", "   ");
        // Predicate.not replaces the lambda negation  s -> !s.isBlank()
        List<String> cleaned = raw.stream()
                .filter(Predicate.not(String::isBlank))
                .collect(Collectors.toList());
        System.out.println("cleaned=" + cleaned);

        Optional<String> maybe = cleaned.stream().filter(s -> s.startsWith("z")).findFirst();
        System.out.println("optional isEmpty=" + maybe.isEmpty());
    }

    static void productionExample() {
        System.out.println("--- productionExample ---");
        // Defensive copies that cannot be mutated by callers; nulls are rejected.
        List<String> mutable = new java.util.ArrayList<>();
        mutable.add("EUR");
        mutable.add("USD");
        List<String> snapshot = List.copyOf(mutable);
        mutable.add("JPY");
        System.out.println("snapshot=" + snapshot + " (immutable, size " + snapshot.size() + ")");

        Set<String> codes = Set.copyOf(snapshot);
        System.out.println("codes contains USD: " + codes.contains("USD"));

        Map<String, Integer> lengths = snapshot.stream()
                .collect(Collectors.toUnmodifiableMap(s -> s, String::length));
        System.out.println("lengths=" + lengths);
    }

    static void interviewExample() {
        System.out.println("--- interviewExample ---");
        Collection<String> c = List.of("x", "y");
        // toArray(IntFunction) is a default method on Collection.
        Object[] objects = c.toArray(Object[]::new);
        System.out.println("Q: Why not toArray(new T[0])? A: IntFunction form avoids the wrong-size array pitfall and is type-safe.");
        System.out.println("objects=" + objects.length);
        System.out.println("Q: Is List.copyOf a view? A: No, it copies; the result is unmodifiable.");
    }

    static void performanceExample() {
        System.out.println("--- performanceExample ---");
        List<Integer> data = new java.util.ArrayList<>();
        for (int i = 0; i < 100_000; i++) {
            data.add(i % 3 == 0 ? null : i);
        }
        long start = System.nanoTime();
        Integer[] nonNull = data.stream()
                .filter(Predicate.not(v -> v == null))
                .toArray(Integer[]::new);
        long elapsedUs = (System.nanoTime() - start) / 1_000;
        System.out.println("filtered to " + nonNull.length + " elements in ~" + elapsedUs + " us (indicative)");
    }
}
