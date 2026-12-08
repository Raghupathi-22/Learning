import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Creational GoF patterns: Abstract Factory, Builder, Factory Method, Prototype, Singleton.
 * Compile: javac --release 17 CreationalPatternsDemo.java
 */
public class CreationalPatternsDemo {

    // ===================== Abstract Factory =====================
    interface Button { String render(); }
    interface Checkbox { String render(); }

    interface UiFactory {
        Button createButton();
        Checkbox createCheckbox();
    }

    static class LightUiFactory implements UiFactory {
        @Override public Button createButton() { return () -> "[light button]"; }
        @Override public Checkbox createCheckbox() { return () -> "[light checkbox]"; }
    }

    static class DarkUiFactory implements UiFactory {
        @Override public Button createButton() { return () -> "[dark button]"; }
        @Override public Checkbox createCheckbox() { return () -> "[dark checkbox]"; }
    }

    // ===================== Builder =====================
    static final class Pizza {
        private final String size;
        private final List<String> toppings;
        private final boolean extraCheese;

        private Pizza(Builder b) {
            this.size = b.size;
            this.toppings = List.copyOf(b.toppings);
            this.extraCheese = b.extraCheese;
        }

        static Builder builder(String size) { return new Builder(size); }

        @Override public String toString() {
            return "Pizza{size=" + size + ", toppings=" + toppings + ", extraCheese=" + extraCheese + "}";
        }

        static final class Builder {
            private final String size;
            private final List<String> toppings = new ArrayList<>();
            private boolean extraCheese;

            private Builder(String size) { this.size = Objects.requireNonNull(size); }

            Builder topping(String t) { toppings.add(t); return this; }
            Builder extraCheese() { this.extraCheese = true; return this; }
            Pizza build() { return new Pizza(this); }
        }
    }

    // ===================== Factory Method =====================
    interface Notification { void send(String msg); }

    static abstract class NotificationCreator {
        abstract Notification createNotification();          // factory method
        void announce(String msg) { createNotification().send(msg); }
    }

    static class EmailCreator extends NotificationCreator {
        @Override Notification createNotification() { return m -> System.out.println("Email: " + m); }
    }

    static class SmsCreator extends NotificationCreator {
        @Override Notification createNotification() { return m -> System.out.println("SMS: " + m); }
    }

    // ===================== Prototype =====================
    static class Document implements Cloneable {
        String title;
        List<String> sections;

        Document(String title, List<String> sections) {
            this.title = title;
            this.sections = new ArrayList<>(sections);
        }

        @Override
        public Document clone() {
            try {
                Document copy = (Document) super.clone();
                copy.sections = new ArrayList<>(this.sections); // deep-copy mutable state
                return copy;
            } catch (CloneNotSupportedException e) {
                throw new AssertionError(e);
            }
        }

        @Override public String toString() { return title + " " + sections; }
    }

    // ===================== Singleton =====================
    /** Double-checked locking with volatile. */
    static final class AppConfig {
        private static volatile AppConfig instance;
        private AppConfig() { }

        static AppConfig getInstance() {
            AppConfig local = instance;
            if (local == null) {
                synchronized (AppConfig.class) {
                    local = instance;
                    if (local == null) {
                        instance = local = new AppConfig();
                    }
                }
            }
            return local;
        }
    }

    /** Enum singleton: serialization- and reflection-safe. */
    enum RequestCounter {
        INSTANCE;
        private int hits;
        synchronized int hit() { return ++hits; }
    }

    public static void main(String[] args) {
        System.out.println("== Abstract Factory ==");
        for (UiFactory f : List.<UiFactory>of(new LightUiFactory(), new DarkUiFactory())) {
            System.out.println(f.createButton().render() + " " + f.createCheckbox().render());
        }

        System.out.println("== Builder ==");
        Pizza p = Pizza.builder("L").topping("olives").topping("basil").extraCheese().build();
        System.out.println(p);

        System.out.println("== Factory Method ==");
        List<NotificationCreator> creators = List.of(new EmailCreator(), new SmsCreator());
        creators.forEach(c -> c.announce("Order shipped"));

        System.out.println("== Prototype ==");
        Document original = new Document("Spec", List.of("intro", "api"));
        Document copy = original.clone();
        copy.sections.add("appendix");
        copy.title = "Spec v2";
        System.out.println("original: " + original);
        System.out.println("copy:     " + copy);

        System.out.println("== Singleton ==");
        System.out.println("same AppConfig? " + (AppConfig.getInstance() == AppConfig.getInstance()));
        RequestCounter.INSTANCE.hit();
        System.out.println("enum hits = " + RequestCounter.INSTANCE.hit());
    }
}
