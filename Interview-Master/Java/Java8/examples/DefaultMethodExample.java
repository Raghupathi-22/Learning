package Java.Java8.examples;

import java.util.Arrays;
import java.util.List;

/**
 * Java 8 default and static interface methods: evolve interfaces without breaking implementors.
 * Class methods always win over interface defaults; conflicting defaults must be resolved explicitly.
 */
public class DefaultMethodExample {

    interface Notifier {
        void send(String message);

        // Default method: added later without breaking existing implementations
        default void sendAll(List<String> messages) {
            for (String m : messages) {
                send(m);
            }
        }

        // Static interface method: utility factory, not inherited by implementors
        static Notifier console() {
            return msg -> System.out.println("[console] " + msg);
        }
    }

    interface Auditable {
        default String describe() {
            return "auditable";
        }
    }

    interface Loggable {
        default String describe() {
            return "loggable";
        }
    }

    /** Diamond problem: must override describe() when two interfaces supply conflicting defaults. */
    static class AuditedLogger implements Auditable, Loggable {
        @Override
        public String describe() {
            return Auditable.super.describe() + "+" + Loggable.super.describe();
        }
    }

    /** A class method always takes precedence over an interface default. */
    static class Base {
        public String describe() {
            return "class-wins";
        }
    }

    static class Derived extends Base implements Auditable {
        // no override needed: Base.describe() wins over Auditable.describe()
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
        Notifier n = Notifier.console();
        n.send("single message");
        n.sendAll(Arrays.asList("first", "second"));
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        System.out.println("AuditedLogger.describe() = " + new AuditedLogger().describe());
        System.out.println("Derived.describe() = " + new Derived().describe());
    }

    public static void productionExample() {
        System.out.println("== productionExample ==");
        // Java 8 added default methods such as List.sort, Map.getOrDefault, Iterable.forEach
        // to existing collection interfaces without breaking third-party implementations.
        List<String> items = Arrays.asList("b", "a", "c");
        items.forEach(System.out::println);
        System.out.println("Map default methods: getOrDefault, merge, computeIfAbsent");
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        System.out.println("Interface static methods are NOT inherited: Notifier.console() must be called on Notifier.");
        System.out.println("Default methods cannot override Object methods such as equals/hashCode/toString.");
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Default methods are ordinary virtual methods; the JIT devirtualises them when the
        // receiver type is monomorphic, so there is no meaningful steady-state penalty.
        Notifier n = msg -> { };
        long start = System.nanoTime();
        for (int i = 0; i < 1_000; i++) {
            n.sendAll(Arrays.asList("x"));
        }
        System.out.println("1000 default-method dispatches completed in ~" + (System.nanoTime() - start) / 1_000 + "us");
        System.out.println("Indicative only: use JMH for real measurements.");
    }
}
