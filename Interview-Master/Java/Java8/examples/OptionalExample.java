import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;

/**
 * Java 8 Optional: an explicit container that may or may not hold a non-null value.
 * Intended as a return type to signal absence, not as a field, parameter, or collection element.
 */
public class OptionalExample {

    static class Address {
        private final String zip;

        Address(String zip) {
            this.zip = zip;
        }

        Optional<String> getZip() {
            return Optional.ofNullable(zip);
        }
    }

    static class User {
        private final String name;
        private final Address address;

        User(String name, Address address) {
            this.name = name;
            this.address = address;
        }

        Optional<Address> getAddress() {
            return Optional.ofNullable(address);
        }

        String getName() {
            return name;
        }
    }

    private static final Map<String, User> USERS = new HashMap<>();

    static {
        USERS.put("u1", new User("Ravi", new Address("560001")));
        USERS.put("u2", new User("Mia", null));
    }

    static Optional<User> findUser(String id) {
        return Optional.ofNullable(USERS.get(id));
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
        Optional<String> present = Optional.of("value");
        Optional<String> absent = Optional.empty();
        Optional<String> nullable = Optional.ofNullable(null);

        System.out.println("present.isPresent() = " + present.isPresent());
        System.out.println("absent.orElse(\"default\") = " + absent.orElse("default"));
        System.out.println("nullable.isPresent() = " + nullable.isPresent());
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        Optional<String> upper = Optional.of("java").map(String::toUpperCase);
        System.out.println("map: " + upper.get());

        // flatMap avoids Optional<Optional<T>> when the mapper itself returns an Optional
        String zip = findUser("u1")
                .flatMap(User::getAddress)
                .flatMap(Address::getZip)
                .orElse("unknown");
        System.out.println("zip for u1 = " + zip);

        findUser("u1").ifPresent(u -> System.out.println("found " + u.getName()));
        System.out.println("filter(len>3) on 'abc': " + Optional.of("abc").filter(s -> s.length() > 3).isPresent());
    }

    public static void productionExample() {
        System.out.println("== productionExample ==");
        // Missing data is translated into a domain-specific decision at the boundary
        String zip = findUser("u2")
                .flatMap(User::getAddress)
                .flatMap(Address::getZip)
                .orElse("00000"); // explicit default for an absent zip
        System.out.println("zip for u2 (defaulted) = " + zip);

        try {
            requireZip("u2");
        } catch (IllegalArgumentException ex) {
            System.out.println("Caught expected: " + ex.getMessage());
        }
    }

    static String requireZip(String userId) {
        return findUser(userId)
                .flatMap(User::getAddress)
                .flatMap(Address::getZip)
                .orElseThrow(() -> new IllegalArgumentException("No zip on file for user " + userId));
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        // orElse evaluates its argument EAGERLY; orElseGet evaluates the supplier only when empty
        Optional<String> value = Optional.of("cached");
        String a = value.orElse(expensiveDefault("orElse"));
        String b = value.orElseGet(() -> expensiveDefault("orElseGet"));
        System.out.println("results: " + a + ", " + b);

        // Optional.get() without a check is an anti-pattern; prefer orElse/orElseGet/orElseThrow
        System.out.println("Anti-pattern: Optional.empty().get() throws NoSuchElementException");
    }

    private static String expensiveDefault(String label) {
        System.out.println("  computing default for " + label);
        return "default-" + label;
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Optional allocates a wrapper object. In hot paths, prefer null checks or primitive variants
        // (OptionalInt, OptionalLong, OptionalDouble) to avoid boxing.
        OptionalInt max = IntStream.of(3, 9, 4).max();
        System.out.println("OptionalInt max = " + max.getAsInt());
        System.out.println("Indicative only: JIT escape analysis often removes short-lived Optionals; verify with JMH.");
    }
}
