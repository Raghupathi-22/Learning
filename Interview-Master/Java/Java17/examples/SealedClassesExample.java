// Java 17 - Sealed classes and interfaces (JEP 409, final in Java 17)
// Compile: javac --release 17 SealedClassesExample.java
// Run:     java SealedClassesExample
//
// Note: exhaustive pattern-matching switch over sealed types is a PREVIEW in 17 (JEP 406),
// so this example uses an instanceof chain, which is final in 17.

public class SealedClassesExample {

    // Sealed interface: only the listed types may implement it.
    sealed interface Shape permits Circle, Rectangle, Square {}

    // Records are implicitly final, so they satisfy the "final/sealed/non-sealed" requirement.
    record Circle(double radius) implements Shape {}
    record Rectangle(double width, double height) implements Shape {}
    record Square(double side) implements Shape {}

    // Sealed abstract class with one final leaf, one sealed-less leaf, and one non-sealed extension point.
    static sealed abstract class Vehicle permits Car, Truck, Bike {}

    static final class Car extends Vehicle {}

    static final class Truck extends Vehicle {}

    // non-sealed re-opens the hierarchy below Bike.
    static non-sealed class Bike extends Vehicle {}

    static class ElectricBike extends Bike {}

    static double area(Shape shape) {
        if (shape instanceof Circle c) {
            return Math.PI * c.radius() * c.radius();
        }
        if (shape instanceof Rectangle r) {
            return r.width() * r.height();
        }
        if (shape instanceof Square s) {
            return s.side() * s.side();
        }
        // Unreachable while the hierarchy stays sealed; guards against future edits.
        throw new AssertionError("Unknown shape: " + shape);
    }

    static String describe(Vehicle vehicle) {
        if (vehicle instanceof Car) {
            return "car";
        } else if (vehicle instanceof Truck) {
            return "truck";
        } else if (vehicle instanceof Bike) {
            return "bike (open for extension)";
        }
        throw new AssertionError("Unknown vehicle");
    }

    public static void main(String[] args) {
        Shape[] shapes = { new Circle(1.0), new Rectangle(2.0, 3.0), new Square(4.0) };
        for (Shape s : shapes) {
            System.out.printf("%s -> area %.2f%n", s, area(s));
        }

        System.out.println(describe(new Car()));
        System.out.println(describe(new ElectricBike()));
        System.out.println("Vehicle permits: " + Vehicle.class.isSealed());
        System.out.println("Bike sealed? " + Bike.class.isSealed());
    }
}
