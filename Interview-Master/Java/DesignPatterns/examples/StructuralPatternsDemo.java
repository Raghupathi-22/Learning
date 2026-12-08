import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Structural GoF patterns: Adapter, Bridge, Composite, Decorator, Facade, Flyweight, Proxy.
 * Compile: javac --release 17 StructuralPatternsDemo.java
 */
public class StructuralPatternsDemo {

    // ===================== Adapter =====================
    /** Target interface the client expects. */
    interface PaymentGateway { void pay(int cents); }

    /** Incompatible third-party API. */
    static class LegacyStripeClient {
        void chargeDollars(double dollars) { System.out.println("Legacy charged $" + dollars); }
    }

    static class StripeAdapter implements PaymentGateway {
        private final LegacyStripeClient legacy;
        StripeAdapter(LegacyStripeClient legacy) { this.legacy = legacy; }
        @Override public void pay(int cents) { legacy.chargeDollars(cents / 100.0); }
    }

    // ===================== Bridge =====================
    /** Abstraction (shape) and implementor (renderer) vary independently. */
    interface Renderer { String draw(String shape); }
    static class VectorRenderer implements Renderer { public String draw(String s) { return "vector:" + s; } }
    static class RasterRenderer implements Renderer { public String draw(String s) { return "raster:" + s; } }

    static abstract class Shape {
        protected final Renderer renderer;
        Shape(Renderer r) { this.renderer = r; }
        abstract String render();
    }
    static class Circle extends Shape {
        Circle(Renderer r) { super(r); }
        @Override String render() { return renderer.draw("circle"); }
    }
    static class Square extends Shape {
        Square(Renderer r) { super(r); }
        @Override String render() { return renderer.draw("square"); }
    }

    // ===================== Composite =====================
    interface FileSystemNode { long size(); String name(); }

    static class FileNode implements FileSystemNode {
        private final String name; private final long size;
        FileNode(String name, long size) { this.name = name; this.size = size; }
        public long size() { return size; }
        public String name() { return name; }
    }

    static class DirNode implements FileSystemNode {
        private final String name;
        private final List<FileSystemNode> children = new ArrayList<>();
        DirNode(String name) { this.name = name; }
        DirNode add(FileSystemNode n) { children.add(n); return this; }
        public long size() { return children.stream().mapToLong(FileSystemNode::size).sum(); }
        public String name() { return name; }
    }

    // ===================== Decorator =====================
    interface DataSource { String read(); void write(String data); }

    static class PlainFileSource implements DataSource {
        private String buffer = "";
        public String read() { return buffer; }
        public void write(String data) { buffer = data; }
    }

    /** Base decorator delegates; concrete decorators add behaviour. */
    static abstract class DataSourceDecorator implements DataSource {
        protected final DataSource wrapped;
        DataSourceDecorator(DataSource wrapped) { this.wrapped = wrapped; }
        public String read() { return wrapped.read(); }
        public void write(String data) { wrapped.write(data); }
    }

    static class UpperCaseDecorator extends DataSourceDecorator {
        UpperCaseDecorator(DataSource d) { super(d); }
        @Override public void write(String data) { super.write(data.toUpperCase()); }
    }

    static class ReverseDecorator extends DataSourceDecorator {
        ReverseDecorator(DataSource d) { super(d); }
        @Override public String read() { return new StringBuilder(super.read()).reverse().toString(); }
    }

    // ===================== Facade =====================
    static class Inventory { boolean reserve(String sku) { return true; } }
    static class Billing { void charge(String user, int cents) { System.out.println("charged " + user + " " + cents); } }
    static class Shipping { void schedule(String sku) { System.out.println("shipping " + sku); } }

    /** Simple entry point hiding three subsystems. */
    static class CheckoutFacade {
        private final Inventory inventory = new Inventory();
        private final Billing billing = new Billing();
        private final Shipping shipping = new Shipping();

        String placeOrder(String user, String sku, int cents) {
            if (!inventory.reserve(sku)) return "OUT_OF_STOCK";
            billing.charge(user, cents);
            shipping.schedule(sku);
            return "CONFIRMED";
        }
    }

    // ===================== Flyweight =====================
    /** Intrinsic state (font, glyph) is shared; extrinsic position is passed in. */
    static final class Glyph {
        private final char symbol; private final String font;
        Glyph(char symbol, String font) { this.symbol = symbol; this.font = font; }
        void draw(int x, int y) { System.out.println("draw '" + symbol + "' (" + font + ") at " + x + "," + y); }
    }

    static class GlyphFactory {
        private final Map<String, Glyph> cache = new HashMap<>();
        Glyph get(char c, String font) {
            return cache.computeIfAbsent(c + "|" + font, k -> new Glyph(c, font));
        }
        int size() { return cache.size(); }
    }

    // ===================== Proxy =====================
    interface Image { void display(); }

    static class RealImage implements Image {
        private final String file;
        RealImage(String file) { this.file = file; System.out.println("loading " + file + " from disk"); }
        public void display() { System.out.println("displaying " + file); }
    }

    /** Virtual proxy: lazy loading. */
    static class LazyImageProxy implements Image {
        private final String file;
        private RealImage real;
        LazyImageProxy(String file) { this.file = file; }
        public void display() {
            if (real == null) real = new RealImage(file);
            real.display();
        }
    }

    public static void main(String[] args) {
        System.out.println("== Adapter ==");
        PaymentGateway gw = new StripeAdapter(new LegacyStripeClient());
        gw.pay(1999);

        System.out.println("== Bridge ==");
        System.out.println(new Circle(new VectorRenderer()).render());
        System.out.println(new Square(new RasterRenderer()).render());

        System.out.println("== Composite ==");
        DirNode root = new DirNode("root")
                .add(new FileNode("a.txt", 100))
                .add(new DirNode("img").add(new FileNode("p.png", 900)));
        System.out.println(root.name() + " size=" + root.size());

        System.out.println("== Decorator ==");
        DataSource ds = new ReverseDecorator(new UpperCaseDecorator(new PlainFileSource()));
        ds.write("hello");
        System.out.println("read: " + ds.read());

        System.out.println("== Facade ==");
        System.out.println(new CheckoutFacade().placeOrder("alice", "SKU-1", 4999));

        System.out.println("== Flyweight ==");
        GlyphFactory factory = new GlyphFactory();
        for (int i = 0; i < 3; i++) factory.get('A', "Arial").draw(i, 0);
        System.out.println("distinct glyph objects: " + factory.size());

        System.out.println("== Proxy ==");
        Image img = new LazyImageProxy("cat.jpg");
        System.out.println("proxy created, nothing loaded yet");
        img.display();
        img.display();
    }
}
