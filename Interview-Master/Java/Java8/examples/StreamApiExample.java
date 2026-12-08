import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Java 8 Stream API: lazy pipelines of intermediate operations terminated by a single terminal operation.
 * Streams are single-use and do not store data.
 */
public class StreamApiExample {

    static class Order {
        final String id;
        final String customer;
        final double amount;
        final List<String> items;

        Order(String id, String customer, double amount, List<String> items) {
            this.id = id;
            this.customer = customer;
            this.amount = amount;
            this.items = items;
        }

        @Override
        public String toString() {
            return id;
        }
    }

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    public static void simpleExample() {
        System.out.println("== simpleExample ==");
        List<String> names = Arrays.asList("ann", "bob", "cy", "dana");
        List<String> result = names.stream()
                .filter(n -> n.length() > 2)   // intermediate
                .map(String::toUpperCase)      // intermediate
                .collect(Collectors.toList()); // terminal
        System.out.println("Filtered & mapped: " + result);

        long count = names.stream().filter(n -> n.startsWith("b")).count();
        System.out.println("Names starting with b: " + count);
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        List<List<Integer>> nested = Arrays.asList(Arrays.asList(1, 2), Arrays.asList(2, 3), Arrays.asList(4));
        List<Integer> flat = nested.stream()
                .flatMap(List::stream)  // flatten
                .distinct()             // remove duplicates (stateful)
                .sorted()               // stateful: buffers all elements
                .collect(Collectors.toList());
        System.out.println("flatMap+distinct+sorted: " + flat);

        List<Integer> page = IntStream.rangeClosed(1, 20).boxed()
                .skip(5)
                .limit(3)
                .collect(Collectors.toList());
        System.out.println("skip(5).limit(3): " + page);

        // peek is for debugging only; it shows when elements actually flow through
        Stream.of("a", "b", "c")
                .peek(s -> System.out.println("peek before terminal: " + s))
                .map(String::toUpperCase)
                .forEach(s -> System.out.println("forEach: " + s));
    }

    public static void productionExample() {
        System.out.println("== productionExample ==");
        List<Order> orders = Arrays.asList(
                new Order("o1", "acme", 120.0, Arrays.asList("keyboard", "mouse")),
                new Order("o2", "globex", 35.5, Arrays.asList("cable")),
                new Order("o3", "acme", 899.99, Arrays.asList("monitor", "stand")),
                new Order("o4", "initech", 0.0, Arrays.<String>asList()));

        double totalAcmeRevenue = orders.stream()
                .filter(o -> "acme".equals(o.customer))
                .mapToDouble(o -> o.amount)   // DoubleStream avoids boxing
                .sum();
        System.out.println("Acme revenue: " + totalAcmeRevenue);

        List<String> allItems = orders.stream()
                .flatMap(o -> o.items.stream())
                .sorted()
                .collect(Collectors.toList());
        System.out.println("All items: " + allItems);

        Optional<Order> largest = orders.stream()
                .max((a, b) -> Double.compare(a.amount, b.amount));
        System.out.println("Largest order: " + largest.map(Object::toString).orElse("none"));
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        // Laziness + short-circuiting: only the first matching element is processed
        Optional<String> firstLong = Stream.of("aa", "bbbb", "cccccc", "dd")
                .peek(s -> System.out.println("checking " + s))
                .filter(s -> s.length() > 3)
                .findFirst();
        System.out.println("findFirst = " + firstLong.orElse("none"));

        // Infinite stream made finite with limit (short-circuit)
        System.out.println("iterate+limit: " + Stream.iterate(1, x -> x * 2).limit(6).collect(Collectors.toList()));

        // Streams cannot be reused: the second terminal operation throws
        Stream<String> once = Stream.of("x");
        once.count();
        try {
            once.count();
        } catch (IllegalStateException ex) {
            System.out.println("Reuse fails: " + ex.getMessage());
        }
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Primitive streams avoid boxing; prefer IntStream/LongStream/DoubleStream for numeric work.
        long boxedSum = IntStream.range(0, 1_000_000).boxed().mapToLong(Integer::longValue).sum();
        long primitiveSum = IntStream.range(0, 1_000_000).asLongStream().sum();
        System.out.println("boxedSum = " + boxedSum + ", primitiveSum = " + primitiveSum);
        System.out.println("Indicative only: prefer primitive streams in hot paths; measure with JMH.");
    }
}
