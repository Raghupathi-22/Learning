// Java 26 - JEP 500: Prepare to Make Final Mean Final (Final in JDK 26)
// Compile: javac --release 26 Jep500_FinalFieldMutationWarnings.java
// Run:     java Jep500_FinalFieldMutationWarnings
// Strict:  java --illegal-final-field-mutation=deny Jep500_FinalFieldMutationWarnings
//          (option name/default to be confirmed against JDK 26 release notes)
//
// NOTE: Not compiled or executed against JDK 26 in this repo (only JDK 8/21 installed).

import java.lang.reflect.Field;

public class Jep500_FinalFieldMutationWarnings {

    static final class Config {
        private final String endpoint;
        Config(String endpoint) { this.endpoint = endpoint; }
        String endpoint() { return endpoint; }
    }

    // Deep reflection that mutates a final field. JDK 26 warns about this by default.
    static void mutateViaReflection(Config cfg, String newValue) throws ReflectiveOperationException {
        Field f = Config.class.getDeclaredField("endpoint");
        f.setAccessible(true);
        f.set(cfg, newValue);
    }

    static void simpleExample() throws ReflectiveOperationException {
        System.out.println("== simpleExample ==");
        Config c = new Config("https://a.example");
        mutateViaReflection(c, "https://b.example");
        System.out.println("endpoint now: " + c.endpoint());
    }

    static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        // Preferred alternative: construct a new immutable instance instead of mutating.
        Config original = new Config("https://a.example");
        Config updated = new Config("https://b.example");
        System.out.println(original.endpoint() + " -> " + updated.endpoint());
    }

    static void productionExample() {
        System.out.println("== productionExample ==");
        // Audit pattern: scan logs for the JDK 26 warning instead of reflecting in production code.
        System.out.println("Run tests with the warning enabled and collect 'illegal final field' log lines.");
    }

    static void interviewExample() throws ReflectiveOperationException {
        System.out.println("== interviewExample ==");
        // Q: Why is a final field write dangerous? A: the JIT may have folded the old value.
        Config c = new Config("x");
        mutateViaReflection(c, "y");
        System.out.println("Reflection succeeded, which is exactly what JEP 500 flags. value=" + c.endpoint());
    }

    static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Final fields can be treated as constants by the JIT; mutation defeats that.
        // Measure with JMH in a real project; this method only shows the shape of the test.
        long start = System.nanoTime();
        int sum = 0;
        Config c = new Config("p");
        for (int i = 0; i < 1_000_000; i++) {
            sum += c.endpoint().length();
        }
        System.out.println("sum=" + sum + " elapsedMs=" + (System.nanoTime() - start) / 1_000_000);
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }
}
