// Java 21 - Record patterns (JEP 440, final in Java 21)
// Compile: javac --release 21 RecordPatternsExample.java
// Run:     java RecordPatternsExample

public class RecordPatternsExample {

    record Point(int x, int y) {}

    sealed interface Shape permits Line, Dot {}

    record Line(Point start, Point end) implements Shape {}

    record Dot(Point center) implements Shape {}

    record Box<T>(T content) {}

    // Nested record deconstruction in a switch, with an exhaustive sealed hierarchy.
    static int squaredLength(Shape shape) {
        return switch (shape) {
            case Line(Point(var x1, var y1), Point(var x2, var y2)) ->
                    (x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1);
            case Dot(Point p) -> 0;
        };
    }

    // Record pattern in instanceof with a guard-like condition.
    static String originLabel(Object o) {
        if (o instanceof Point(int x, int y) && x == 0 && y == 0) {
            return "origin";
        }
        if (o instanceof Point(int x, int y)) {
            return "point(" + x + "," + y + ")";
        }
        return "not a point";
    }

    // Generic record pattern: the type argument is inferred from the target.
    static String unbox(Box<?> box) {
        return switch (box) {
            case Box(String s) -> "string box: " + s;
            case Box(Integer i) -> "integer box: " + (i + 1);
            case Box(var other) -> "other box: " + other;
        };
    }

    static String classify(Shape shape) {
        return switch (shape) {
            case Line(Point s, Point e) when s.equals(e) -> "degenerate line at " + s;
            case Line(Point s, Point e) -> "line " + s + " -> " + e;
            case Dot(Point(int x, int y)) -> "dot at " + x + "," + y;
        };
    }

    public static void main(String[] args) {
        Shape line = new Line(new Point(1, 2), new Point(4, 6));
        System.out.println("squared length = " + squaredLength(line));          // 9 + 16 = 25
        System.out.println(classify(line));
        System.out.println(classify(new Line(new Point(2, 2), new Point(2, 2))));
        System.out.println(classify(new Dot(new Point(7, 8))));

        System.out.println(originLabel(new Point(0, 0)));
        System.out.println(originLabel(new Point(3, 9)));
        System.out.println(originLabel("nope"));

        System.out.println(unbox(new Box<>("duke")));
        System.out.println(unbox(new Box<>(41)));
        System.out.println(unbox(new Box<>(2.5)));
    }
}
