import java.util.Arrays;

/**
 * JEP 181 (Java 11): Nest-based access control. Classes in the same nest
 * (an outer class and its nested classes) access each other's private members directly.
 * Before Java 11, javac generated synthetic accessors (access$000 etc.) for this.
 *
 * Compile: javac --release 11 NestBasedAccessExample.java
 * Run:     java NestBasedAccessExample
 * Inspect: javap -p -c NestBasedAccessExample$Inner   (no access$ methods in 11+)
 */
public class NestBasedAccessExample {

    private int secret = 42;

    private static String hidden() {
        return "private-static";
    }

    static class Inner {
        private int counter = 7;

        int readOuter(NestBasedAccessExample outer) {
            // Direct access to a private field of the enclosing class: legal since Java 11 via nestmates.
            return outer.secret + counter;
        }
    }

    class Member {
        String describe() {
            return "member sees secret=" + secret + " via " + hidden();
        }
    }

    public static void main(String[] args) {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    static void simpleExample() {
        System.out.println("--- simpleExample ---");
        NestBasedAccessExample outer = new NestBasedAccessExample();
        Inner inner = new Inner();
        System.out.println("inner reads outer private: " + inner.readOuter(outer));
    }

    static void intermediateExample() {
        System.out.println("--- intermediateExample ---");
        NestBasedAccessExample outer = new NestBasedAccessExample();
        System.out.println(outer.new Member().describe());
    }

    static void productionExample() {
        System.out.println("--- productionExample ---");
        Class<?> host = Inner.class.getNestHost();
        System.out.println("nest host of Inner: " + host.getName());
        System.out.println("Inner is nestmate of outer: " + Inner.class.isNestmateOf(NestBasedAccessExample.class));
        Class<?>[] members = NestBasedAccessExample.class.getNestMembers();
        System.out.println("nest members: " + Arrays.toString(
                Arrays.stream(members).map(Class::getSimpleName).toArray()));
    }

    static void interviewExample() {
        System.out.println("--- interviewExample ---");
        System.out.println("Q: Why did reflection-based private access change? A: Nestmate attributes are read by the JVM; reflection still uses setAccessible/module rules.");
        System.out.println("Q: Does this change class file version? A: Yes, NestHost/NestMembers attributes require class file version 55 (Java 11).");
    }

    static void performanceExample() {
        System.out.println("--- performanceExample ---");
        NestBasedAccessExample outer = new NestBasedAccessExample();
        Inner inner = new Inner();
        long sum = 0;
        for (int i = 0; i < 1_000_000; i++) {
            sum += inner.readOuter(outer);
        }
        System.out.println("sum=" + sum + " (no synthetic accessor call overhead in Java 11+)");
    }
}
