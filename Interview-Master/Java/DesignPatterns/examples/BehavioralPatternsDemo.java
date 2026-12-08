import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * Behavioral GoF patterns: Chain of Responsibility, Command, Interpreter, Iterator, Mediator,
 * Memento, Observer, State, Strategy, Template Method, Visitor.
 * Compile: javac --release 17 BehavioralPatternsDemo.java
 */
public class BehavioralPatternsDemo {

    // ===================== Chain of Responsibility =====================
    static abstract class Handler {
        private Handler next;
        Handler linkWith(Handler next) { this.next = next; return next; }
        void handle(int amount) {
            if (canHandle(amount)) System.out.println("approved by " + name() + ": " + amount);
            else if (next != null) next.handle(amount);
            else System.out.println("rejected: " + amount);
        }
        abstract boolean canHandle(int amount);
        abstract String name();
    }
    static class TeamLead extends Handler {
        boolean canHandle(int a) { return a <= 1_000; }
        String name() { return "TeamLead"; }
    }
    static class Manager extends Handler {
        boolean canHandle(int a) { return a <= 10_000; }
        String name() { return "Manager"; }
    }

    // ===================== Command =====================
    interface Command { void execute(); void undo(); }

    static class Light { private boolean on; void on() { on = true; System.out.println("light on"); } void off() { on = false; System.out.println("light off"); } }

    static class LightOnCommand implements Command {
        private final Light light;
        LightOnCommand(Light l) { light = l; }
        public void execute() { light.on(); }
        public void undo() { light.off(); }
    }

    static class CommandInvoker {
        private final Deque<Command> history = new ArrayDeque<>();
        void run(Command c) { c.execute(); history.push(c); }
        void undoLast() { if (!history.isEmpty()) history.pop().undo(); }
    }

    // ===================== Interpreter =====================
    /** Tiny expression grammar: expr := term (('+'|'-') term)*  ; supports integers and parentheses-free sums. */
    interface Expr { int eval(Map<String, Integer> env); }

    static Expr num(int n) { return env -> n; }
    static Expr var(String name) { return env -> env.getOrDefault(name, 0); }
    static Expr add(Expr l, Expr r) { return env -> l.eval(env) + r.eval(env); }
    static Expr sub(Expr l, Expr r) { return env -> l.eval(env) - r.eval(env); }

    // ===================== Iterator =====================
    static class Range implements Iterable<Integer> {
        private final int from, to;
        Range(int from, int to) { this.from = from; this.to = to; }
        public java.util.Iterator<Integer> iterator() {
            return new java.util.Iterator<>() {
                int cur = from;
                public boolean hasNext() { return cur < to; }
                public Integer next() { return cur++; }
            };
        }
    }

    // ===================== Mediator =====================
    static class ChatRoom {
        private final Map<String, User> users = new HashMap<>();
        void join(User u) { users.put(u.name, u); u.room = this; }
        void send(String from, String to, String msg) {
            User target = users.get(to);
            if (target != null) target.receive(from, msg);
        }
    }
    static class User {
        final String name; ChatRoom room;
        User(String name) { this.name = name; }
        void send(String to, String msg) { room.send(name, to, msg); }
        void receive(String from, String msg) { System.out.println(name + " <- " + from + ": " + msg); }
    }

    // ===================== Memento =====================
    static class Editor {
        private String text = "";
        void type(String s) { text += s; }
        String text() { return text; }
        Memento save() { return new Memento(text); }
        void restore(Memento m) { text = m.state; }

        /** Opaque snapshot; only Editor reads state. */
        static final class Memento {
            private final String state;
            private Memento(String s) { state = s; }
        }
    }

    // ===================== Observer =====================
    interface Listener { void onPriceChange(String symbol, double price); }

    static class PriceFeed {
        private final List<Listener> listeners = new ArrayList<>();
        void subscribe(Listener l) { listeners.add(l); }
        void publish(String symbol, double price) { listeners.forEach(l -> l.onPriceChange(symbol, price)); }
    }

    // ===================== State =====================
    interface OrderState { void next(OrderContext ctx); String label(); }

    static class OrderContext {
        private OrderState state = new Created();
        void setState(OrderState s) { state = s; }
        void advance() { state.next(this); System.out.println("-> " + state.label()); }
    }
    static class Created implements OrderState {
        public void next(OrderContext c) { c.setState(new Paid()); }
        public String label() { return "PAID"; }
    }
    static class Paid implements OrderState {
        public void next(OrderContext c) { c.setState(new Shipped()); }
        public String label() { return "SHIPPED"; }
    }
    static class Shipped implements OrderState {
        public void next(OrderContext c) { /* terminal */ }
        public String label() { return "SHIPPED (terminal)"; }
    }

    // ===================== Strategy =====================
    interface PricingStrategy { int price(int base); }

    // Lambdas are the idiomatic Strategy in modern Java.
    static final PricingStrategy REGULAR = base -> base;
    static final PricingStrategy MEMBER = base -> (int) Math.round(base * 0.9);

    // ===================== Template Method =====================
    static abstract class ReportGenerator {
        /** Final template: fixed algorithm skeleton. */
        final String generate() { return header() + body() + footer(); }
        protected String header() { return "<report>"; }
        protected abstract String body();
        protected String footer() { return "</report>"; }
    }
    static class SalesReport extends ReportGenerator {
        @Override protected String body() { return "<sales>1200</sales>"; }
    }

    // ===================== Visitor =====================
    interface Shape { <R> R accept(ShapeVisitor<R> v); }
    interface ShapeVisitor<R> { R visitCircle(Circle c); R visitRect(Rect r); }

    static final class Circle implements Shape {
        final double r; Circle(double r) { this.r = r; }
        public <R> R accept(ShapeVisitor<R> v) { return v.visitCircle(this); }
    }
    static final class Rect implements Shape {
        final double w, h; Rect(double w, double h) { this.w = w; this.h = h; }
        public <R> R accept(ShapeVisitor<R> v) { return v.visitRect(this); }
    }

    /** New operation without touching Shape classes. */
    static class AreaVisitor implements ShapeVisitor<Double> {
        public Double visitCircle(Circle c) { return Math.PI * c.r * c.r; }
        public Double visitRect(Rect r) { return r.w * r.h; }
    }

    public static void main(String[] args) {
        System.out.println("== Chain of Responsibility ==");
        Handler chain = new TeamLead();
        chain.linkWith(new Manager());
        chain.handle(500);
        chain.handle(5_000);
        chain.handle(50_000);

        System.out.println("== Command ==");
        Light light = new Light();
        CommandInvoker invoker = new CommandInvoker();
        invoker.run(new LightOnCommand(light));
        invoker.undoLast();

        System.out.println("== Interpreter ==");
        Expr e = sub(add(var("x"), num(10)), num(3));
        System.out.println("x=5 -> " + e.eval(Map.of("x", 5)));

        System.out.println("== Iterator ==");
        for (int i : new Range(1, 4)) System.out.print(i + " ");
        System.out.println();

        System.out.println("== Mediator ==");
        ChatRoom room = new ChatRoom();
        User alice = new User("alice"), bob = new User("bob");
        room.join(alice); room.join(bob);
        alice.send("bob", "hi bob");

        System.out.println("== Memento ==");
        Editor ed = new Editor();
        ed.type("Hello");
        Editor.Memento snap = ed.save();
        ed.type(" World");
        System.out.println("before restore: " + ed.text());
        ed.restore(snap);
        System.out.println("after restore:  " + ed.text());

        System.out.println("== Observer ==");
        PriceFeed feed = new PriceFeed();
        feed.subscribe((s, p) -> System.out.println("dashboard " + s + "=" + p));
        feed.subscribe((s, p) -> System.out.println("alerts    " + s + "=" + p));
        feed.publish("ACME", 42.5);

        System.out.println("== State ==");
        OrderContext order = new OrderContext();
        order.advance();
        order.advance();
        order.advance();

        System.out.println("== Strategy ==");
        Map<String, PricingStrategy> strategies = Map.of("regular", REGULAR, "member", MEMBER);
        strategies.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(en -> System.out.println(en.getKey() + " price=" + en.getValue().price(1000)));

        System.out.println("== Template Method ==");
        System.out.println(new SalesReport().generate());

        System.out.println("== Visitor ==");
        List<Shape> shapes = List.of(new Circle(1), new Rect(2, 3));
        AreaVisitor av = new AreaVisitor();
        for (Shape s : shapes) System.out.printf("area=%.2f%n", s.accept(av));
    }
}
