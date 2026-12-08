import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Java 8 method references: a compact syntax for lambdas that only delegate to an existing method.
 * Four forms: static, bound instance, unbound instance, and constructor references.
 */
public class MethodReferenceExample {

    static class Person {
        private final String name;
        private final int age;

        Person(String name, int age) {
            this.name = name;
            this.age = age;
        }

        Person(String name) {
            this(name, 0);
        }

        String getName() {
            return name;
        }

        int getAge() {
            return age;
        }

        @Override
        public String toString() {
            return name + "(" + age + ")";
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
        // Static method reference: ClassName::staticMethod
        Function<String, Integer> parse = Integer::parseInt;
        System.out.println("parse(\"123\") = " + parse.apply("123"));

        // Bound instance method reference: instance::method
        String prefix = "Hello, ";
        Function<String, String> greet = prefix::concat;
        System.out.println(greet.apply("World"));

        // Unbound instance method reference: ClassName::instanceMethod (first arg is receiver)
        Function<String, String> upper = String::toUpperCase;
        System.out.println("upper = " + upper.apply("java"));
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        // Constructor reference
        Supplier<List<String>> listFactory = ArrayList::new;
        List<String> list = listFactory.get();
        list.add("created via ArrayList::new");
        System.out.println(list);

        // Constructor reference with one argument
        Function<String, Person> personByName = Person::new;
        System.out.println("personByName = " + personByName.apply("Alice"));

        // Constructor reference with two arguments via BiFunction
        BiFunction<String, Integer, Person> personFull = Person::new;
        System.out.println("personFull = " + personFull.apply("Bob", 30));

        // Array constructor reference
        IntFunction<String[]> arrayFactory = String[]::new;
        String[] arr = arrayFactory.apply(3);
        System.out.println("array length = " + arr.length);
    }

    public static void productionExample() {
        System.out.println("== productionExample ==");
        List<Person> people = Arrays.asList(new Person("carol", 41), new Person("dave", 25), new Person("erin", 33));

        List<String> normalisedNames = people.stream()
                .map(Person::getName)           // unbound instance reference
                .map(String::toUpperCase)       // unbound instance reference
                .collect(Collectors.toList());
        System.out.println("Names: " + normalisedNames);

        // Bound reference to a collaborator (e.g. a logger or service)
        List<String> log = new ArrayList<>();
        people.stream()
                .map(Person::toString)
                .forEach(log::add);             // bound reference: log::add
        System.out.println("Log entries: " + log);
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        // The four kinds of method reference, side by side
        Function<Integer, String> staticRef = String::valueOf;          // static
        Function<String, String> boundRef = "prefix-"::concat;          // bound
        Function<String, Integer> unboundRef = String::length;          // unbound
        Supplier<Person> ctorRef = () -> new Person("anon");            // equivalent lambda for a no-arg ctor

        System.out.println(staticRef.apply(5) + " " + boundRef.apply("x") + " " + unboundRef.apply("four") + " " + ctorRef.get());
        // Method references do NOT change semantics: they are compiled to invokedynamic
        // with the same LambdaMetafactory bootstrap as lambdas.
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        // Method references and equivalent lambdas compile to the same invokedynamic call-site
        // shape, so there is no inherent runtime penalty for choosing one over the other.
        Function<String, Integer> viaRef = String::length;
        Function<String, Integer> viaLambda = s -> s.length();
        System.out.println("viaRef(\"perf\") = " + viaRef.apply("perf") + ", viaLambda = " + viaLambda.apply("perf"));
        System.out.println("Indicative only: validate with JMH if performance matters.");
    }
}
