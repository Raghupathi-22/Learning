import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BinaryOperator;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;

/**
 * Java 8 java.util.function package and custom functional interfaces.
 * A functional interface has exactly one abstract method; it may be annotated with @FunctionalInterface.
 */
public class FunctionalInterfaceExample {

    /** Custom functional interface: one abstract method, any number of default/static helpers. */
    @FunctionalInterface
    interface Validator<T> {
        boolean validate(T value);

        default Validator<T> and(Validator<T> other) {
            return v -> this.validate(v) && other.validate(v);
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
        Predicate<String> nonEmpty = s -> !s.isEmpty();
        Function<String, Integer> length = String::length;
        Supplier<String> hello = () -> "hello";
        Consumer<String> printer = System.out::println;
        BiFunction<Integer, Integer, Integer> add = (a, b) -> a + b;
        UnaryOperator<String> upper = String::toUpperCase;
        BinaryOperator<Integer> max = BinaryOperator.maxBy(Integer::compare);

        System.out.println("nonEmpty(\"\") = " + nonEmpty.test(""));
        System.out.println("length(\"abc\") = " + length.apply("abc"));
        printer.accept("supplier says: " + hello.get());
        System.out.println("add(2,3) = " + add.apply(2, 3));
        System.out.println("upper = " + upper.apply("java"));
        System.out.println("max(7,9) = " + max.apply(7, 9));
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        Predicate<Integer> even = n -> n % 2 == 0;
        Predicate<Integer> positive = n -> n > 0;
        System.out.println("even AND positive (4): " + even.and(positive).test(4));
        System.out.println("even OR positive (-3): " + even.or(positive).test(-3));
        System.out.println("NOT even (3): " + even.negate().test(3));

        Function<Integer, Integer> doubleIt = x -> x * 2;
        Function<Integer, Integer> plusThree = x -> x + 3;
        // compose: apply right first; andThen: apply left first
        System.out.println("doubleIt.compose(plusThree)(1) = " + doubleIt.compose(plusThree).apply(1)); // (1+3)*2 = 8
        System.out.println("doubleIt.andThen(plusThree)(1) = " + doubleIt.andThen(plusThree).apply(1)); // (1*2)+3 = 5

        Consumer<String> first = s -> System.out.println("first: " + s);
        Consumer<String> second = s -> System.out.println("second: " + s);
        first.andThen(second).accept("event");

        BiConsumer<String, Integer> pair = (k, v) -> System.out.println(k + "->" + v);
        pair.accept("answer", 42);

        BiPredicate<String, Integer> longerThan = (s, n) -> s.length() > n;
        System.out.println("longerThan(\"hello\", 3) = " + longerThan.test("hello", 3));

        ToIntFunction<String> len = String::length;
        System.out.println("ToIntFunction(\"abcd\") = " + len.applyAsInt("abcd"));
    }

    public static void productionExample() {
        System.out.println("== productionExample ==");
        // Composable validation pipeline built from functional interfaces
        Validator<String> notBlank = s -> s != null && !s.trim().isEmpty();
        Validator<String> maxLength = s -> s.length() <= 20;
        Validator<String> emailLike = s -> s.contains("@");
        Validator<String> usernameRule = notBlank.and(maxLength).and(emailLike);

        List<String> inputs = Arrays.asList("alice@example.com", "  ", "no-at-sign", "a_very_long_username_exceeding_limit@x.io");
        for (String input : inputs) {
            System.out.println("'" + input + "' valid? " + usernameRule.validate(input));
        }
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        // UnaryOperator<T> extends Function<T, T>; identity function is Function.identity()
        Function<String, String> id = Function.identity();
        UnaryOperator<String> trim = String::trim;
        Function<String, String> chained = trim.andThen(id);
        System.out.println("chained(\"  x  \") = '" + chained.apply("  x  ") + "'");

        // Specialised primitive variants avoid autoboxing
        IntPredicate isOdd = n -> n % 2 != 0;
        IntBinaryOperator sum = (a, b) -> a + b;
        System.out.println("isOdd(7) = " + isOdd.test(7) + ", sum(2,5) = " + sum.applyAsInt(2, 5));
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Using IntPredicate / IntBinaryOperator avoids Integer boxing in hot loops.
        IntPredicate even = n -> (n & 1) == 0;
        IntBinaryOperator add = (a, b) -> a + b;
        int total = 0;
        for (int i = 0; i < 1_000; i++) {
            if (even.test(i)) {
                total = add.applyAsInt(total, i);
            }
        }
        System.out.println("Sum of even numbers below 1000 = " + total);
        System.out.println("Indicative only: benchmark boxed vs primitive variants with JMH.");
    }
}
