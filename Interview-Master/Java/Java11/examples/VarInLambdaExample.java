import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/**
 * JEP 323 (Java 11): 'var' is allowed in implicitly typed lambda parameters.
 * Its main value is attaching annotations (e.g. @NotNull) to lambda parameters
 * without spelling out the parameter types.
 *
 * Compile: javac --release 11 VarInLambdaExample.java
 * Run:     java VarInLambdaExample
 */
public class VarInLambdaExample {

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.PARAMETER)
    @interface NotNull {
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
        BiFunction<String, String, String> implicit = (a, b) -> a + " " + b;
        BiFunction<String, String, String> withVar = (var a, var b) -> a + " " + b;
        System.out.println(implicit.apply("Hello", "World"));
        System.out.println(withVar.apply("Hello", "Var"));
    }

    static void intermediateExample() {
        System.out.println("--- intermediateExample ---");
        // 'final var' is legal: the parameter is final, its type is inferred.
        BiFunction<Integer, Integer, Integer> sum = (final var x, final var y) -> x + y;
        System.out.println("sum = " + sum.apply(3, 4));

        List<String> names = List.of("alice", "bob", "carol");
        List<String> upper = names.stream()
                .map((var s) -> s.toUpperCase())
                .collect(Collectors.toList());
        System.out.println(upper);
    }

    static void productionExample() {
        System.out.println("--- productionExample ---");
        // Annotations on lambda parameters require the 'var' (or explicit type) form.
        BiFunction<String, Integer, String> order = (@NotNull var sku, @NotNull var qty) -> {
            if (sku.isBlank() || qty <= 0) {
                throw new IllegalArgumentException("invalid order: " + sku + " x " + qty);
            }
            return "ORDER[" + sku.strip() + " x" + qty + "]";
        };
        System.out.println(order.apply("  ABC-1  ", 2));
        try {
            order.apply(" ", 1);
        } catch (IllegalArgumentException ex) {
            System.out.println("rejected: " + ex.getMessage());
        }
    }

    static void interviewExample() {
        System.out.println("--- interviewExample ---");
        // Mixing forms is a compile error:
        //   (var a, b) -> a + b      // error: cannot mix 'var' and implicitly-typed parameters
        // All-implicit or all-var are the only legal forms.
        BiFunction<Integer, Integer, Integer> mul = (var a, var b) -> a * b;
        System.out.println("3 * 5 = " + mul.apply(3, 5));
        System.out.println("Answer: 'var' in lambdas is syntax only; the type is still inferred at compile time.");
    }

    static void performanceExample() {
        System.out.println("--- performanceExample ---");
        // 'var' is a compile-time construct: the bytecode for (var a) and (a) is identical.
        BiFunction<Long, Long, Long> add = (var a, var b) -> a + b;
        List<Long> results = new ArrayList<>();
        for (long i = 0; i < 5; i++) {
            results.add(add.apply(i, i * 2));
        }
        System.out.println("results = " + results);
        System.out.println("No runtime overhead: both forms compile to the same invokedynamic/LambdaMetafactory call.");
    }
}
