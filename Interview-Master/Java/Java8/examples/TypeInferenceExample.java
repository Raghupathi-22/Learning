import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Java 8 type inference improvements (JEP 101 generalised target-type inference):
 * inference uses the target type of a poly expression (assignment, return, method argument, lambda body).
 * Note: the 'var' keyword is NOT available in Java 8; it arrived in Java 10.
 */
public class TypeInferenceExample {

    static class Person {
        final String name;
        final int age;

        Person(String name, int age) {
            this.name = name;
            this.age = age;
        }

        String getName() {
            return name;
        }

        int getAge() {
            return age;
        }
    }

    static <T> List<T> pick(boolean useFirst, List<T> first, List<T> second) {
        return useFirst ? first : second;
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
        // Java 8 infers T from the target type; no explicit <String> needed
        List<String> empty = Collections.emptyList();
        List<String> fromMethod = pick(false, Collections.emptyList(), Arrays.asList("fallback"));
        System.out.println("empty size=" + empty.size() + ", pick=" + fromMethod);
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        // Lambda parameter types are inferred from the functional interface's target type
        Function<String, Integer> len = s -> s.length();
        System.out.println("len(\"inference\") = " + len.apply("inference"));

        // Generic method inference across a stream pipeline
        Map<Boolean, List<Integer>> parts = Arrays.asList(1, 2, 3, 4, 5).stream()
                .collect(Collectors.partitioningBy(n -> n % 2 == 0));
        System.out.println("Partitioned: " + parts);

        // Target typing in a conditional expression (poly expression)
        boolean flag = true;
        List<String> chosen = flag ? new ArrayList<String>() : Collections.<String>emptyList();
        System.out.println("chosen = " + chosen);
    }

    public static void productionExample() {
        System.out.println("== productionExample ==");
        List<Person> people = Arrays.asList(new Person("Zed", 30), new Person("Amy", 25), new Person("Bo", 30));

        // Inference resolves Comparator.comparing's type from the method reference
        List<Person> sorted = new ArrayList<>(people);
        sorted.sort(Comparator.comparing(Person::getAge).thenComparing(Person::getName));
        System.out.println("Sorted: " + sorted.stream().map(Person::getName).collect(Collectors.toList()));
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        List<Person> people = Arrays.asList(new Person("Zed", 30), new Person("Amy", 25));

        // This form does NOT compile in Java 8, because the lambda parameter 'p' is inferred as Object
        // before .reversed() is applied:
        //   people.sort(Comparator.comparing(p -> p.getAge()).reversed());
        // Fix: supply the parameter type explicitly.
        Comparator<Person> byAgeDesc = Comparator.comparing((Person p) -> p.getAge()).reversed();
        List<Person> copy = new ArrayList<>(people);
        copy.sort(byAgeDesc);
        System.out.println("Explicit lambda type fixes inference: " + copy.get(0).getName());
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Type inference is a compile-time feature: it has no runtime cost.
        // Generics are erased in bytecode after type checking.
        List<Integer> nums = Arrays.asList(5, 3, 8);
        System.out.println("Max via inferred generic call = " + Collections.max(nums));
        System.out.println("Runtime cost of inference: none (compile-time only).");
    }
}
