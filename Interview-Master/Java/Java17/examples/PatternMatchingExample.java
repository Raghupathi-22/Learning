// Java 17 - Pattern matching for instanceof (JEP 394, final in Java 16, standard in 17)
// Compile: javac --release 17 PatternMatchingExample.java
// Run:     java PatternMatchingExample

import java.util.List;

public class PatternMatchingExample {

    static final class Money {
        private final long cents;
        private final String currency;

        Money(long cents, String currency) {
            this.cents = cents;
            this.currency = currency;
        }

        // Pattern variable replaces the explicit cast and the separate instanceof check.
        @Override
        public boolean equals(Object o) {
            return o instanceof Money m && m.cents == cents && m.currency.equals(currency);
        }

        @Override
        public int hashCode() {
            return 31 * Long.hashCode(cents) + currency.hashCode();
        }

        @Override
        public String toString() {
            return currency + " " + (cents / 100) + "." + String.format("%02d", cents % 100);
        }
    }

    // Pattern variables are definitely matched only where the compiler can prove it (flow scoping).
    static String describe(Object o) {
        if (o instanceof String s && !s.isBlank()) {
            return "non-blank string of length " + s.length();
        } else if (o instanceof Integer i && i > 100) {
            return "large integer " + i;
        } else if (o instanceof int[] arr) {
            return "int array of length " + arr.length;
        }
        return "other: " + o;
    }

    // Negated instanceof: 's' is in scope after the early return (flow scoping).
    static int safeLength(Object o) {
        if (!(o instanceof String s)) {
            return -1;
        }
        return s.length();
    }

    static int totalTextLength(List<?> items) {
        int total = 0;
        for (Object item : items) {
            if (item instanceof CharSequence cs) {
                total += cs.length();
            }
        }
        return total;
    }

    public static void main(String[] args) {
        System.out.println(describe("hello"));
        System.out.println(describe("   "));
        System.out.println(describe(512));
        System.out.println(describe(new int[] {1, 2, 3}));
        System.out.println(describe(3.14));

        System.out.println("safeLength(\"duke\") = " + safeLength("duke"));
        System.out.println("safeLength(42) = " + safeLength(42));

        System.out.println("total text length = " + totalTextLength(List.of("ab", 7, new StringBuilder("xyz"))));

        Money a = new Money(1050, "USD");
        Money b = new Money(1050, "USD");
        System.out.println(a + " equals " + b + " -> " + a.equals(b));
        System.out.println("equals non-money -> " + a.equals("USD 10.50"));
    }
}
