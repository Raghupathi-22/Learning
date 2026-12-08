// Java 21 - Pattern matching for switch (JEP 441, final in Java 21)
// Compile: javac --release 21 PatternMatchingSwitchExample.java
// Run:     java PatternMatchingSwitchExample

import java.util.List;

public class PatternMatchingSwitchExample {

    sealed interface Shape permits Circle, Rectangle, Triangle {}

    record Circle(double radius) implements Shape {}
    record Rectangle(double width, double height) implements Shape {}
    record Triangle(double base, double height) implements Shape {}

    // Exhaustive over a sealed hierarchy: no default needed; adding a new Shape breaks compilation here.
    static double area(Shape shape) {
        return switch (shape) {
            case Circle c -> Math.PI * c.radius() * c.radius();
            case Rectangle r -> r.width() * r.height();
            case Triangle t -> 0.5 * t.base() * t.height();
        };
    }

    // Guarded patterns (when clauses), null handling and dominance order (specific before general).
    static String describe(Object obj) {
        return switch (obj) {
            case null -> "null input";
            case Integer i when i > 100 -> "large int " + i;
            case Integer i -> "int " + i;
            case String s when s.isBlank() -> "blank string";
            case String s -> "string of length " + s.length();
            case int[] arr -> "int array of " + arr.length;
            case List<?> list when list.isEmpty() -> "empty list";
            case List<?> list -> "list of " + list.size();
            default -> "other: " + obj.getClass().getSimpleName();
        };
    }

    // Switch statement form with patterns: must still be exhaustive for sealed types.
    static String kind(Shape shape) {
        String result;
        switch (shape) {
            case Circle c -> result = "round";
            case Rectangle r -> result = "four-sided";
            case Triangle t -> result = "three-sided";
        }
        return result;
    }

    // Combining 'case null, default' to handle null and the fallback in one arm.
    static String safeLabel(Object o) {
        return switch (o) {
            case String s -> "text:" + s;
            case null, default -> "unknown";
        };
    }

    public static void main(String[] args) {
        List<Shape> shapes = List.of(new Circle(1), new Rectangle(2, 3), new Triangle(4, 5));
        for (Shape s : shapes) {
            System.out.printf("%s area=%.2f kind=%s%n", s, area(s), kind(s));
        }

        Object[] samples = { null, 7, 512, "   ", "duke", new int[] {1, 2}, List.of(), List.of(1, 2), 3.5 };
        for (Object sample : samples) {
            System.out.println(describe(sample));
        }

        System.out.println(safeLabel("ok") + " | " + safeLabel(null) + " | " + safeLabel(99));
    }
}
