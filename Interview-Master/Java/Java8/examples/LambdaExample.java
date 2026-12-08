import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Java 8 lambda expressions: concise anonymous functions, effectively-final captures,
 * and invokedynamic-based code generation (no extra .class file per lambda).
 */
public class LambdaExample {

    private String name = "outer-instance";

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    public static void simpleExample() {
        System.out.println("== simpleExample ==");
        Runnable greeting = () -> System.out.println("Hello from a lambda");
        greeting.run();

        Comparator<String> byLength = (a, b) -> Integer.compare(a.length(), b.length());
        List<String> names = new ArrayList<>(Arrays.asList("Charlie", "al", "Bob"));
        names.sort(byLength);
        System.out.println("Sorted by length: " + names);
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        int base = 10; // effectively final: never reassigned, so it can be captured
        Function<Integer, Integer> addBase = x -> x + base;
        System.out.println("addBase(5) = " + addBase.apply(5));

        // Explicitly typed parameters and a block body with return
        BiFunction<Integer, Integer, Integer> multiply = (Integer a, Integer b) -> {
            int result = a * b;
            return result;
        };
        System.out.println("multiply(3, 4) = " + multiply.apply(3, 4));

        // Each loop iteration creates a fresh effectively-final variable for the lambda
        List<Supplier<String>> suppliers = new ArrayList<>();
        for (String item : Arrays.asList("x", "y", "z")) {
            suppliers.add(() -> "item=" + item);
        }
        for (Supplier<String> s : suppliers) {
            System.out.println(s.get());
        }
    }

    public static void productionExample() {
        System.out.println("== productionExample ==");
        // A tiny in-process event bus: handlers are lambdas registered per topic
        Map<String, List<Consumer<String>>> handlers = new HashMap<>();

        handlers.computeIfAbsent("order.created", k -> new ArrayList<>())
                .add(payload -> System.out.println("[billing] charging for " + payload));
        handlers.computeIfAbsent("order.created", k -> new ArrayList<>())
                .add(payload -> System.out.println("[email] confirmation for " + payload));

        publish(handlers, "order.created", "order-42");
        publish(handlers, "order.cancelled", "order-43"); // no subscribers: silently ignored
    }

    private static void publish(Map<String, List<Consumer<String>>> handlers, String topic, String payload) {
        handlers.getOrDefault(topic, new ArrayList<>()).forEach(h -> h.accept(payload));
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        // Lambdas do NOT introduce a new scope for 'this' (anonymous classes do).
        LambdaExample outer = new LambdaExample();
        outer.printNameFromLambda();
        outer.printNameFromAnonymousClass();
    }

    private void printNameFromLambda() {
        Runnable r = () -> System.out.println("lambda this.name = " + this.name);
        r.run();
    }

    private void printNameFromAnonymousClass() {
        Runnable r = new Runnable() {
            private String name = "anonymous-instance";

            @Override
            public void run() {
                // 'this' is the anonymous Runnable here
                System.out.println("anonymous this.name = " + this.name);
            }
        };
        r.run();
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Non-capturing lambdas are typically linked once and reused by the JVM,
        // so repeated evaluation does not allocate a new object each time.
        Supplier<String> nonCapturing = () -> "constant";
        Supplier<String> again = () -> "constant";
        System.out.println("Both suppliers return: " + nonCapturing.get() + " / " + again.get());
        System.out.println("Indicative only: measure with JMH before drawing conclusions.");
    }
}
