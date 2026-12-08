# Design Patterns Masterclass (Java)

A focused interview guide covering SOLID, all 23 GoF patterns, microservice patterns, event-driven patterns, and resilience patterns. Code targets **Java 17** and uses no external libraries unless marked as Spring or Resilience4j (shown for interview context).

Runnable demos live in `examples/`:

| File | Covers |
|------|--------|
| `examples/CreationalPatternsDemo.java` | Abstract Factory, Builder, Factory Method, Prototype, Singleton |
| `examples/StructuralPatternsDemo.java` | Adapter, Bridge, Composite, Decorator, Facade, Flyweight, Proxy |
| `examples/BehavioralPatternsDemo.java` | Chain of Responsibility, Command, Interpreter, Iterator, Mediator, Memento, Observer, State, Strategy, Template Method, Visitor |
| `examples/ResiliencePatternsDemo.java` | Circuit Breaker, Retry with jitter, Bulkhead (Semaphore), Idempotency store |
| `examples/OutboxDemo.java` | Transactional Outbox with relay poller (in-memory) |
| `examples/SagaOrchestratorDemo.java` | Saga orchestration with compensation |

Compile and run any demo:

```powershell
javac --release 17 -d out examples\CreationalPatternsDemo.java
java -cp out CreationalPatternsDemo
```

---

## Table of Contents

1. [SOLID Principles](#1-solid-principles)
2. [Creational Patterns](#2-creational-patterns)
3. [Structural Patterns](#3-structural-patterns)
4. [Behavioral Patterns](#4-behavioral-patterns)
5. [Microservice Patterns](#5-microservice-patterns)
6. [Event-Driven Patterns](#6-event-driven-patterns)
7. [CQRS](#7-cqrs)
8. [Saga](#8-saga)
9. [Transactional Outbox](#9-transactional-outbox)
10. [Circuit Breaker](#10-circuit-breaker)
11. [Bulkhead](#11-bulkhead)
12. [Retry with Exponential Backoff and Jitter](#12-retry-with-exponential-backoff-and-jitter)
13. [Idempotency](#13-idempotency)
14. [Anti-Patterns](#14-anti-patterns)
15. [Interview Question Bank](#15-interview-question-bank)

---

## 1. SOLID Principles

### 1.1 Single Responsibility Principle (SRP)

A class should have one reason to change.

**Bad**

```java
class Invoice {
    double amount;
    double total() { return amount * 1.18; }
    void saveToDatabase() { /* JDBC code */ }
    void printPdf() { /* PDF rendering */ }
}
```

**Good**

```java
record Invoice(double amount) {
    double total() { return amount * 1.18; }
}

interface InvoiceRepository { void save(Invoice invoice); }
interface InvoicePrinter { void print(Invoice invoice); }
```

**Real-world example:** a Spring `@Service` handles business rules, while a `@Repository` handles persistence and a PDF renderer handles output.

### 1.2 Open/Closed Principle (OCP)

Software entities should be open for extension and closed for modification.

**Bad**

```java
class DiscountCalculator {
    double discount(String customerType, double price) {
        if (customerType.equals("REGULAR")) return price * 0.05;
        if (customerType.equals("VIP")) return price * 0.20;
        return 0; // every new type edits this method
    }
}
```

**Good**

```java
interface DiscountPolicy { double apply(double price); }

class RegularDiscount implements DiscountPolicy { public double apply(double p) { return p * 0.05; } }
class VipDiscount implements DiscountPolicy { public double apply(double p) { return p * 0.20; } }

class DiscountCalculator {
    private final DiscountPolicy policy;
    DiscountCalculator(DiscountPolicy policy) { this.policy = policy; }
    double discount(double price) { return policy.apply(price); }
}
```

**Real-world example:** `javax.servlet.Filter` chains. New filters are added without changing the container.

### 1.3 Liskov Substitution Principle (LSP)

Subtypes must be usable wherever their base type is used, without breaking the contract.

**Bad**

```java
class Rectangle {
    protected int w, h;
    void setW(int w) { this.w = w; }
    void setH(int h) { this.h = h; }
    int area() { return w * h; }
}
class Square extends Rectangle {
    @Override void setW(int w) { this.w = w; this.h = w; } // silently changes the contract
    @Override void setH(int h) { this.w = h; this.h = h; }
}
```

**Good**

```java
sealed interface Shape permits Rect, Sq {}
record Rect(int w, int h) implements Shape {}
record Sq(int side) implements Shape {}

static int area(Shape s) {
    return switch (s) {
        case Rect r -> r.w() * r.h();
        case Sq q -> q.side() * q.side();
    };
}
```

**Real-world example:** `List` implementations (`ArrayList`, `LinkedList`) all honor the `List` contract. `Collections.unmodifiableList` throws on mutation, which is a known LSP tension and is documented.

### 1.4 Interface Segregation Principle (ISP)

Clients should not depend on methods they do not use.

**Bad**

```java
interface Worker {
    void work();
    void eat();
}
class Robot implements Worker {
    public void work() { }
    public void eat() { throw new UnsupportedOperationException(); }
}
```

**Good**

```java
interface Workable { void work(); }
interface Feedable { void eat(); }
class Robot implements Workable { public void work() { } }
```

**Real-world example:** JDK's `Iterable` versus `Collection`. Code that only iterates depends on the small interface.

### 1.5 Dependency Inversion Principle (DIP)

High-level modules should depend on abstractions, not on concrete low-level modules.

**Bad**

```java
class OrderService {
    private final MySqlOrderRepo repo = new MySqlOrderRepo(); // hard-wired
}
```

**Good**

```java
interface OrderRepo { void save(String orderId); }

class OrderService {
    private final OrderRepo repo;
    OrderService(OrderRepo repo) { this.repo = repo; }   // constructor injection
}
```

**Real-world example:** Spring's `@Autowired` constructor injection. Tests pass an in-memory fake.

---

## 2. Creational Patterns

### 2.1 Abstract Factory

**Intent:** Provide an interface for creating families of related objects without naming their concrete classes.

**Problem:** A UI toolkit must produce matching Windows or Mac widgets, and mixing them is a bug.

```mermaid
classDiagram
    class GuiFactory {
        <<interface>>
        +createButton() Button
        +createCheckbox() Checkbox
    }
    class WinFactory
    class MacFactory
    class Button {
        <<interface>>
    }
    class Checkbox {
        <<interface>>
    }
    GuiFactory <|.. WinFactory
    GuiFactory <|.. MacFactory
    WinFactory ..> Button : creates
    MacFactory ..> Button : creates
```

```java
interface Button { String render(); }
interface Checkbox { String render(); }

interface GuiFactory {
    Button createButton();
    Checkbox createCheckbox();
}

class WinFactory implements GuiFactory {
    public Button createButton() { return () -> "[Win button]"; }
    public Checkbox createCheckbox() { return () -> "[Win checkbox]"; }
}
```

**Real-world JDK example:** `javax.xml.parsers.DocumentBuilderFactory` and `javax.xml.transform.TransformerFactory` produce consistent parser families. `java.util.Calendar.getInstance()` is a related factory.

**When NOT to use:** if only one product family will ever exist. The extra interfaces add indirection with no benefit.

**Interview Q&A**

- *Q: How does Abstract Factory differ from Factory Method?* A: Abstract Factory creates a family of related products through object composition. Factory Method uses inheritance to defer the creation of one product to subclasses.
- *Q: How do you add a new product type?* A: Adding a new method to the factory interface touches every implementation. This is the main drawback.

### 2.2 Builder

**Intent:** Separate the construction of a complex object from its representation, so the same process can build different results.

**Problem:** Constructors with many optional parameters (telescoping constructors) are unreadable and error-prone.

```mermaid
classDiagram
    class Pizza {
        -String size
        -List~String~ toppings
        -boolean extraCheese
    }
    class Builder {
        +size(String) Builder
        +topping(String) Builder
        +extraCheese() Builder
        +build() Pizza
    }
    Builder ..> Pizza : builds
```

```java
final class Pizza {
    private final String size;
    private final java.util.List<String> toppings;
    private final boolean extraCheese;

    private Pizza(Builder b) {
        this.size = b.size;
        this.toppings = java.util.List.copyOf(b.toppings);
        this.extraCheese = b.extraCheese;
    }

    static Builder builder(String size) { return new Builder(size); }

    static final class Builder {
        private final String size;
        private final java.util.List<String> toppings = new java.util.ArrayList<>();
        private boolean extraCheese;

        private Builder(String size) { this.size = size; }
        Builder topping(String t) { toppings.add(t); return this; }
        Builder extraCheese() { this.extraCheese = true; return this; }
        Pizza build() { return new Pizza(this); }
    }
}
```

**Real-world JDK/Spring example:** `StringBuilder`, `java.net.http.HttpRequest.newBuilder()`, `Stream.builder()`, Lombok `@Builder`, and `UriComponentsBuilder` in Spring.

**When NOT to use:** simple objects with two or three required fields. A record or a constructor is clearer.

**Interview Q&A**

- *Q: Why is `Pizza` immutable here?* A: Its fields are final and the list is copied. Once built, it is thread-safe with no extra synchronization.
- *Q: Builder versus a telescoping constructor?* A: Builder gives named steps, optional fields, and validation in `build()`.

### 2.3 Factory Method

**Intent:** Define an interface for creating an object, but let subclasses decide which class to instantiate.

**Problem:** A logistics app needs `createTransport()`, and the choice of Truck or Ship depends on the subclass.

```mermaid
classDiagram
    class Logistics {
        <<abstract>>
        +planDelivery()
        #createTransport() Transport
    }
    class RoadLogistics {
        #createTransport() Transport
    }
    class SeaLogistics {
        #createTransport() Transport
    }
    class Transport {
        <<interface>>
        +deliver()
    }
    Logistics <|-- RoadLogistics
    Logistics <|-- SeaLogistics
    RoadLogistics ..> Transport
    SeaLogistics ..> Transport
```

```java
interface Transport { String deliver(); }

abstract class Logistics {
    String planDelivery() { return createTransport().deliver(); }
    protected abstract Transport createTransport();
}

class RoadLogistics extends Logistics {
    protected Transport createTransport() { return () -> "truck delivery"; }
}
```

**Real-world JDK example:** `Charset.forName`, `NumberFormat.getInstance()`, and `Executors.newFixedThreadPool` (which returns an `ExecutorService` built by a factory method).

**When NOT to use:** when a static factory method or a `switch` over a type enum is enough. Subclassing just to change instantiation is heavy.

**Interview Q&A**

- *Q: Factory Method or static factory?* A: A static factory is simpler and does not allow subclassing. Use Factory Method when subclasses must vary the product.
- *Q: What is the typical structure?* A: A creator class with an abstract factory method and concrete subclasses that override it.

### 2.4 Prototype

**Intent:** Create new objects by copying an existing instance, rather than by calling a constructor.

**Problem:** Creating an object is expensive (for example, it loads large data), and clones of a template are needed.

```mermaid
classDiagram
    class Prototype {
        <<interface>>
        +copy() Prototype
    }
    class Document {
        -String title
        -List~String~ pages
        +copy() Document
    }
    Prototype <|.. Document
```

```java
final class Document implements Cloneable {
    String title;
    java.util.List<String> pages;

    Document(String title, java.util.List<String> pages) {
        this.title = title;
        this.pages = pages;
    }

    Document deepCopy() {
        return new Document(title, new java.util.ArrayList<>(pages));
    }
}
```

**Real-world JDK example:** `ArrayList(Collection)` copy constructor (a shallow copy of elements), `Object.clone()` (a shallow copy, with `Cloneable`), and Spring's `@Scope("prototype")` beans, which return a new instance on each lookup.

**When NOT to use:** when the object graph has many cycles or mutable nested state. `Cloneable` is broken in practice. Prefer a copy constructor.

**Interview Q&A**

- *Q: Shallow or deep copy?* A: A shallow copy shares nested references. Deep copy duplicates them. The example above copies the list to avoid sharing.
- *Q: Why avoid `Cloneable`?* A: It has no `clone()` method, `clone()` is protected in `Object`, and it always returns `Object`. A copy constructor is safer.

### 2.5 Singleton

**Intent:** Ensure a class has exactly one instance and provide global access to it.

**Problem:** A configuration registry or connection pool should not be duplicated.

```mermaid
classDiagram
    class Singleton {
        -static Singleton instance
        -Singleton()
        +static getInstance() Singleton
    }
```

```java
final class Registry {
    private Registry() { }

    private enum Holder { INSTANCE; final Registry value = new Registry(); }

    static Registry getInstance() { return Holder.INSTANCE.value; }
}
```

The enum singleton is the most robust form. It is safe under reflection and serialization. Double-checked locking with `volatile` is an alternative.

**Real-world JDK example:** `Runtime.getRuntime()`, `Collections.emptyList()`, and the `Spring` default singleton scope.

**When NOT to use:** when it hides dependencies and makes tests hard. Prefer DI-managed singleton beans, where the container guarantees one instance per context.

**Interview Q&A**

- *Q: Why is `static` initialization thread-safe?* A: The JVM guarantees class initialization happens once, under a lock, so the holder idiom needs no extra synchronization.
- *Q: Is Singleton an anti-pattern?* A: Global mutable state is. A stateless or DI-managed singleton is usually fine.

---

## 3. Structural Patterns

### 3.1 Adapter

**Intent:** Convert the interface of a class into the interface a client expects.

**Problem:** A legacy `XmlPaymentGateway` must be used through a new `PaymentGateway` interface.

```mermaid
classDiagram
    class PaymentGateway {
        <<interface>>
        +pay(double amount) String
    }
    class LegacyXmlGateway {
        +sendXml(String xml) String
    }
    class XmlGatewayAdapter {
        -LegacyXmlGateway legacy
        +pay(double amount) String
    }
    PaymentGateway <|.. XmlGatewayAdapter
    XmlGatewayAdapter --> LegacyXmlGateway
```

```java
interface PaymentGateway { String pay(double amount); }

final class LegacyXmlGateway {
    String sendXml(String xml) { return "<ok>" + xml + "</ok>"; }
}

final class XmlGatewayAdapter implements PaymentGateway {
    private final LegacyXmlGateway legacy;
    XmlGatewayAdapter(LegacyXmlGateway legacy) { this.legacy = legacy; }
    public String pay(double amount) {
        return legacy.sendXml("<amount>" + amount + "</amount>");
    }
}
```

**Real-world JDK example:** `java.util.Arrays.asList`, `InputStreamReader` (adapts a byte stream to a char stream), and `Collections.list(Enumeration)`.

**When NOT to use:** when you own both sides. Change the interface directly.

**Interview Q&A**

- *Q: Adapter versus Facade?* A: Adapter makes an existing interface match a target. Facade defines a new simpler interface over a subsystem.
- *Q: Object adapter versus class adapter?* A: Java favors object adapters (composition). Class adapters need multiple inheritance.

### 3.2 Bridge

**Intent:** Decouple an abstraction from its implementation so both can vary independently.

**Problem:** Shapes (Circle, Square) and renderers (Vector, Raster) would otherwise need a class per combination.

```mermaid
classDiagram
    class Shape {
        <<abstract>>
        #Renderer renderer
        +draw()*
    }
    class Circle
    class Square
    class Renderer {
        <<interface>>
        +renderCircle()
        +renderSquare()
    }
    class VectorRenderer
    class RasterRenderer
    Shape <|-- Circle
    Shape <|-- Square
    Shape --> Renderer
    Renderer <|.. VectorRenderer
    Renderer <|.. RasterRenderer
```

```java
interface Renderer { String drawCircle(double r); }

abstract class Shape {
    protected final Renderer renderer;
    Shape(Renderer renderer) { this.renderer = renderer; }
    abstract String draw();
}

final class Circle extends Shape {
    private final double r;
    Circle(Renderer renderer, double r) { super(renderer); this.r = r; }
    String draw() { return renderer.drawCircle(r); }
}
```

**Real-world JDK example:** JDBC. `DriverManager` (abstraction) uses a vendor `Driver` implementation. `java.util.logging` handlers and formatters vary independently.

**When NOT to use:** when there is only one implementation dimension. The extra indirection is wasted.

**Interview Q&A**

- *Q: How is Bridge different from Adapter?* A: Bridge is designed up front to separate two dimensions. Adapter is retrofitted to make incompatible interfaces work.
- *Q: What problem does it solve?* A: The class explosion problem (m × n subclasses reduced to m + n).

### 3.3 Composite

**Intent:** Compose objects into tree structures so that clients treat individual objects and compositions uniformly.

**Problem:** A file system where a folder and a file both report size.

```mermaid
classDiagram
    class Node {
        <<interface>>
        +size() long
    }
    class FileNode {
        -long bytes
        +size() long
    }
    class Folder {
        -List~Node~ children
        +add(Node)
        +size() long
    }
    Node <|.. FileNode
    Node <|.. Folder
    Folder o-- Node : children
```

```java
interface Node { long size(); }

record FileNode(long bytes) implements Node {
    public long size() { return bytes; }
}

final class Folder implements Node {
    private final java.util.List<Node> children = new java.util.ArrayList<>();
    void add(Node n) { children.add(n); }
    public long size() {
        long total = 0;
        for (Node n : children) total += n.size();
        return total;
    }
}
```

**Real-world JDK example:** `java.awt.Container` with `Component`, the DOM (`org.w3c.dom.Node`), and Spring's `CompositePropertySource`.

**When NOT to use:** when the hierarchy is flat or when children need different operations. Forcing a uniform interface then leaks type checks.

**Interview Q&A**

- *Q: Where does Composite break down?* A: When leaf and composite must expose different operations, you need `instanceof` checks, which weakens the abstraction.
- *Q: Is the child list owned by the composite?* A: Yes. Callers use `add` and `remove` through the composite, which keeps the invariants.

### 3.4 Decorator

**Intent:** Attach responsibilities to an object dynamically by wrapping it, without subclassing.

**Problem:** Combining stream features (buffering, compression, encryption) gives exponential subclasses.

```mermaid
classDiagram
    class DataSource {
        <<interface>>
        +write(String)
        +read() String
    }
    class FileDataSource
    class DataSourceDecorator {
        <<abstract>>
        #DataSource wrapped
    }
    class EncryptionDecorator
    class CompressionDecorator
    DataSource <|.. FileDataSource
    DataSource <|.. DataSourceDecorator
    DataSourceDecorator <|-- EncryptionDecorator
    DataSourceDecorator <|-- CompressionDecorator
    DataSourceDecorator o-- DataSource
```

```java
interface Text { String render(); }

final class Plain implements Text {
    public String render() { return "hello"; }
}

abstract class Decorator implements Text {
    protected final Text inner;
    Decorator(Text inner) { this.inner = inner; }
}

final class Bold extends Decorator {
    Bold(Text inner) { super(inner); }
    public String render() { return "<b>" + inner.render() + "</b>"; }
}
```

Usage: `new Bold(new Plain()).render()` produces `<b>hello</b>`.

**Real-world JDK example:** `java.io` streams. `new BufferedReader(new InputStreamReader(new FileInputStream(f)))` is a chain of decorators. Spring's `TransactionAwareDataSourceProxy` and `HttpServletRequestWrapper`.

**When NOT to use:** when the wrapper chain becomes deep and order-dependent, making debugging hard.

**Interview Q&A**

- *Q: Decorator versus inheritance?* A: Decorators add behavior at runtime and combine freely. Inheritance is fixed at compile time.
- *Q: What is the identity pitfall?* A: `decorated == original` is false, and `instanceof` checks against the concrete type fail.

### 3.5 Facade

**Intent:** Provide a simplified, unified interface to a complex subsystem.

**Problem:** Placing an order requires inventory, payment, and shipping calls in the right order.

```mermaid
classDiagram
    class OrderFacade {
        +placeOrder(String item)
    }
    class Inventory {
        +reserve(String item)
    }
    class Payment {
        +charge(String item)
    }
    class Shipping {
        +ship(String item)
    }
    OrderFacade --> Inventory
    OrderFacade --> Payment
    OrderFacade --> Shipping
```

```java
final class OrderFacade {
    private final Inventory inventory = new Inventory();
    private final Payment payment = new Payment();
    private final Shipping shipping = new Shipping();

    void placeOrder(String item) {
        inventory.reserve(item);
        payment.charge(item);
        shipping.ship(item);
    }
}

final class Inventory { void reserve(String i) { System.out.println("reserved " + i); } }
final class Payment { void charge(String i) { System.out.println("charged " + i); } }
final class Shipping { void ship(String i) { System.out.println("shipped " + i); } }
```

**Real-world JDK/Spring example:** `java.sql.DriverManager.getConnection`, `javax.faces`, and Spring's `JdbcTemplate` (a facade over JDBC boilerplate).

**When NOT to use:** when clients need fine-grained control. A facade should not hide everything.

**Interview Q&A**

- *Q: Does a facade prevent direct access to subsystems?* A: No. It only offers a simpler path. Subsystems remain accessible.
- *Q: Facade versus API Gateway?* A: Both simplify access. A gateway is a network-level, cross-cutting component, while a facade is an in-process class.

### 3.6 Flyweight

**Intent:** Share common state between many objects to save memory, by separating intrinsic (shared) and extrinsic (per-call) state.

**Problem:** A text editor creates a `Character` object for each of millions of glyphs.

```mermaid
classDiagram
    class GlyphFactory {
        -Map cache
        +get(char) Glyph
    }
    class Glyph {
        -char symbol
        +draw(int x, int y)
    }
    GlyphFactory --> Glyph : shares
```

```java
final class Glyph {
    private final char symbol;   // intrinsic, shared
    Glyph(char symbol) { this.symbol = symbol; }
    String draw(int x, int y) { return symbol + "@" + x + "," + y; } // x,y extrinsic
}

final class GlyphFactory {
    private final java.util.Map<Character, Glyph> cache = new java.util.HashMap<>();
    Glyph get(char c) { return cache.computeIfAbsent(c, Glyph::new); }
}
```

**Real-world JDK example:** `Integer.valueOf` caches -128 to 127. `String` literal interning. `Boolean.TRUE` and `Boolean.FALSE`.

**When NOT to use:** when objects hold little state, or when the cache grows unbounded. Thread safety of the shared map also needs care.

**Interview Q&A**

- *Q: What is intrinsic versus extrinsic state?* A: Intrinsic state is shared and immutable (the character glyph). Extrinsic state is passed in by the client (position).
- *Q: Why does `Integer.valueOf` matter in equality?* A: `==` is only reliable inside the cache range. Use `equals`.

### 3.7 Proxy

**Intent:** Provide a surrogate that controls access to another object (lazy loading, security, remote, logging).

**Problem:** An expensive image must load only when displayed, and access must be logged.

```mermaid
classDiagram
    class Image {
        <<interface>>
        +display()
    }
    class RealImage {
        -String file
        +display()
    }
    class ImageProxy {
        -RealImage real
        -String file
        +display()
    }
    Image <|.. RealImage
    Image <|.. ImageProxy
    ImageProxy --> RealImage : lazily creates
```

```java
interface Image { void display(); }

final class RealImage implements Image {
    RealImage(String file) { System.out.println("loading " + file); }
    public void display() { System.out.println("showing"); }
}

final class ImageProxy implements Image {
    private final String file;
    private RealImage real;
    ImageProxy(String file) { this.file = file; }
    public void display() {
        if (real == null) real = new RealImage(file);  // lazy
        real.display();
    }
}
```

**Real-world JDK/Spring example:** `java.lang.reflect.Proxy` and dynamic proxies used by JDK-based `@Transactional` and `@Async`. Spring AOP creates CGLIB or JDK proxies. Hibernate lazy-loading proxies.

**When NOT to use:** when the proxy adds latency with no control benefit. Self-invocation inside a Spring bean bypasses the proxy, which is a common bug.

**Interview Q&A**

- *Q: Proxy versus Decorator?* A: Proxy controls access, and it often manages the lifecycle of the real object. Decorator adds behavior and is composed by the client.
- *Q: Why does `@Transactional` not work on self-calls?* A: The call bypasses the Spring proxy, so no transaction interceptor runs.

---

## 4. Behavioral Patterns

### 4.1 Chain of Responsibility

**Intent:** Pass a request along a chain of handlers until one handles it.

**Problem:** Support tickets escalate from L1 to L2 to L3 depending on severity.

```mermaid
classDiagram
    class Handler {
        <<abstract>>
        -Handler next
        +setNext(Handler) Handler
        +handle(int severity)
    }
    class L1Support
    class L2Support
    class L3Support
    Handler <|-- L1Support
    Handler <|-- L2Support
    Handler <|-- L3Support
    Handler --> Handler : next
```

```java
abstract class Handler {
    private Handler next;
    Handler setNext(Handler n) { this.next = n; return n; }
    void handle(int severity) {
        if (canHandle(severity)) process(severity);
        else if (next != null) next.handle(severity);
        else System.out.println("unhandled " + severity);
    }
    abstract boolean canHandle(int severity);
    abstract void process(int severity);
}

final class L1 extends Handler {
    boolean canHandle(int s) { return s <= 1; }
    void process(int s) { System.out.println("L1 handled " + s); }
}
```

**Real-world JDK/Spring example:** `javax.servlet.FilterChain`, Spring Security's `SecurityFilterChain`, and `java.util.logging.Logger` parent handlers.

**When NOT to use:** when every handler must always run (use a pipeline) or when the chain is required to be short and predictable.

**Interview Q&A**

- *Q: What is the main risk?* A: A request may fall off the end unhandled, or the chain may be misconfigured.
- *Q: How does it differ from Decorator?* A: The chain stops when one handler handles the request. Decorators always delegate.

### 4.2 Command

**Intent:** Encapsulate a request as an object so it can be queued, logged, undone, or parameterized.

**Problem:** A text editor needs undo and redo for operations.

```mermaid
classDiagram
    class Command {
        <<interface>>
        +execute()
        +undo()
    }
    class Light {
        +on()
        +off()
    }
    class LightOnCommand
    class Invoker {
        +press(Command)
    }
    Command <|.. LightOnCommand
    LightOnCommand --> Light
    Invoker --> Command
```

```java
interface Command {
    void execute();
    void undo();
}

final class Light {
    boolean on;
}

final class LightOnCommand implements Command {
    private final Light light;
    LightOnCommand(Light light) { this.light = light; }
    public void execute() { light.on = true; }
    public void undo() { light.on = false; }
}
```

**Real-world JDK/Spring example:** `java.lang.Runnable` and `Callable` (commands for executors), Spring `JobRunner`, and Spring Batch steps.

**When NOT to use:** simple direct method calls with no need for undo, queuing, or logging.

**Interview Q&A**

- *Q: How is undo implemented?* A: Each command stores enough state to reverse itself, or a stack of executed commands is replayed in reverse.
- *Q: Command versus Strategy?* A: Command captures a request to be executed later. Strategy selects an algorithm to use now.

### 4.3 Interpreter

**Intent:** Define a grammar for a language and an interpreter that evaluates sentences in it.

**Problem:** Evaluate simple boolean expressions such as `true AND (false OR true)`.

```mermaid
classDiagram
    class Expr {
        <<interface>>
        +interpret() boolean
    }
    class Terminal {
        +interpret() boolean
    }
    class And {
        -Expr left
        -Expr right
        +interpret() boolean
    }
    class Or {
        -Expr left
        -Expr right
        +interpret() boolean
    }
    Expr <|.. Terminal
    Expr <|.. And
    Expr <|.. Or
```

```java
interface Expr { boolean interpret(); }

record Const(boolean value) implements Expr {
    public boolean interpret() { return value; }
}
record And(Expr l, Expr r) implements Expr {
    public boolean interpret() { return l.interpret() && r.interpret(); }
}
record Or(Expr l, Expr r) implements Expr {
    public boolean interpret() { return l.interpret() || r.interpret(); }
}
```

**Real-world JDK/Spring example:** `java.util.regex.Pattern` compiles and interprets a regex grammar. `SpEL` (Spring Expression Language) parses expressions into an AST.

**When NOT to use:** complex grammars. Use a parser generator (ANTLR) instead, since the number of classes grows quickly.

**Interview Q&A**

- *Q: When is Interpreter appropriate?* A: For small, stable grammars where the AST is simple and performance is not critical.
- *Q: What is the main drawback?* A: Each grammar rule becomes a class, so large grammars are unmanageable.

### 4.4 Iterator

**Intent:** Provide sequential access to a collection's elements without exposing its internal structure.

**Problem:** A custom tree must be traversed without the client knowing its shape.

```mermaid
classDiagram
    class Iterable~T~ {
        <<interface>>
        +iterator() Iterator~T~
    }
    class Iterator~T~ {
        <<interface>>
        +hasNext() boolean
        +next() T
    }
    class Bag~T~
    class BagIterator~T~
    Iterable <|.. Bag
    Iterator <|.. BagIterator
    Bag ..> BagIterator : creates
```

```java
final class Range implements Iterable<Integer> {
    private final int lo, hi;
    Range(int lo, int hi) { this.lo = lo; this.hi = hi; }

    public java.util.Iterator<Integer> iterator() {
        return new java.util.Iterator<>() {
            private int cur = lo;
            public boolean hasNext() { return cur < hi; }
            public Integer next() {
                if (!hasNext()) throw new java.util.NoSuchElementException();
                return cur++;
            }
        };
    }
}
```

**Real-world JDK example:** `java.util.Iterator`, the enhanced for-loop, `Stream.iterator()`, and `ResultSet`.

**When NOT to use:** when a `Stream` or simple index loop is clearer. Also avoid modifying a collection while iterating (`ConcurrentModificationException`).

**Interview Q&A**

- *Q: What is fail-fast?* A: `ArrayList` iterators throw `ConcurrentModificationException` if the list is structurally modified during iteration.
- *Q: Use `Iterator.remove()` or `removeIf`?* A: `Iterator.remove()` is safe during iteration. `removeIf` is the concise form.

### 4.5 Mediator

**Intent:** Centralize communication between objects so they do not reference each other directly.

**Problem:** A chat room where users must not send messages to each other directly.

```mermaid
classDiagram
    class ChatMediator {
        <<interface>>
        +send(String msg, User from)
    }
    class ChatRoom {
        -List~User~ users
        +send(String msg, User from)
    }
    class User {
        -ChatMediator mediator
        +receive(String msg)
        +send(String msg)
    }
    ChatMediator <|.. ChatRoom
    ChatRoom o-- User
    User --> ChatMediator
```

```java
interface ChatMediator { void send(String msg, User from); }

final class User {
    private final String name;
    private final ChatMediator mediator;
    User(String name, ChatMediator m) { this.name = name; this.mediator = m; }
    void send(String msg) { mediator.send(msg, this); }
    void receive(String msg) { System.out.println(name + " got: " + msg); }
    String name() { return name; }
}
```

**Real-world JDK/Spring example:** `java.util.concurrent.Executor` coordinating tasks, Spring's `ApplicationEventPublisher` acting as a mediator between beans, and the Air Traffic Control analogy.

**When NOT to use:** when the mediator becomes a god object that knows all business logic.

**Interview Q&A**

- *Q: Mediator versus Observer?* A: Observer broadcasts to subscribers. Mediator centralizes two-way coordination between peers.
- *Q: Risk?* A: The mediator grows large and hard to maintain.

### 4.6 Memento

**Intent:** Capture and externalize an object's state so it can be restored later, without violating encapsulation.

**Problem:** A game needs checkpoints and rollback.

```mermaid
classDiagram
    class Originator {
        -String state
        +save() Memento
        +restore(Memento)
    }
    class Memento {
        -String state
    }
    class Caretaker {
        -Deque~Memento~ history
    }
    Originator ..> Memento : creates
    Caretaker o-- Memento
```

```java
final class Editor {
    private String text = "";

    record Memento(String text) { }

    Memento save() { return new Memento(text); }
    void restore(Memento m) { this.text = m.text(); }
    void type(String s) { text += s; }
    String text() { return text; }
}
```

Caretaker usage: keep a `Deque<Memento>` and pop on undo.

**Real-world JDK example:** `java.io.Serializable` snapshots, `javax.swing.undo.UndoManager`, and Spring Batch `ExecutionContext` checkpoints.

**When NOT to use:** when state is very large. Snapshots consume memory. Consider the Command pattern with deltas instead.

**Interview Q&A**

- *Q: How is encapsulation preserved?* A: The memento is opaque to the caretaker, and only the originator reads its fields.
- *Q: Memory concern?* A: Each memento copies state. Limit history depth or store diffs.

### 4.7 Observer

**Intent:** Define a one-to-many dependency so that when one object changes state, all dependents are notified.

**Problem:** A stock price change must update multiple displays.

```mermaid
classDiagram
    class Subject {
        <<interface>>
        +subscribe(Observer)
        +unsubscribe(Observer)
        +notifyAll()
    }
    class Observer {
        <<interface>>
        +update(String event)
    }
    class StockTicker {
        -List~Observer~ observers
    }
    class Display
    Subject <|.. StockTicker
    Observer <|.. Display
    StockTicker o-- Observer
```

```java
interface Listener { void onPrice(String symbol, double price); }

final class StockTicker {
    private final java.util.List<Listener> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    void subscribe(Listener l) { listeners.add(l); }
    void setPrice(String symbol, double price) {
        listeners.forEach(l -> l.onPrice(symbol, price));
    }
}
```

**Real-world JDK/Spring example:** `java.beans.PropertyChangeListener`, `java.util.Observer` (deprecated since Java 9), `Flow.Publisher` and `Flow.Subscriber` (Java 9+ reactive streams), and Spring `@EventListener`.

**When NOT to use:** when notification order matters or when there is a risk of cascading updates. Listener exceptions can break the chain.

**Interview Q&A**

- *Q: Why `CopyOnWriteArrayList`?* A: It allows concurrent subscribe and notify without `ConcurrentModificationException`, at the cost of copying on writes.
- *Q: Why was `java.util.Observer` deprecated?* A: It used a synchronized notify and had weak typing. `Flow` replaced it.

### 4.8 State

**Intent:** Allow an object to change behavior when its internal state changes. The object appears to change its class.

**Problem:** A vending machine behaves differently in the NoCoin, HasCoin, and Sold states.

```mermaid
stateDiagram-v2
    [*] --> NoCoin
    NoCoin --> HasCoin : insertCoin
    HasCoin --> NoCoin : ejectCoin
    HasCoin --> Sold : pressButton
    Sold --> NoCoin : dispense
```

```java
interface VendingState { void insertCoin(Machine m); void dispense(Machine m); }

final class Machine {
    VendingState state = new NoCoin();
    void insertCoin() { state.insertCoin(this); }
    void dispense() { state.dispense(this); }
}

final class NoCoin implements VendingState {
    public void insertCoin(Machine m) { m.state = new HasCoin(); System.out.println("coin in"); }
    public void dispense(Machine m) { System.out.println("insert coin first"); }
}

final class HasCoin implements VendingState {
    public void insertCoin(Machine m) { System.out.println("already has coin"); }
    public void dispense(Machine m) { System.out.println("dispensing"); m.state = new NoCoin(); }
}
```

**Real-world JDK/Spring example:** `java.util.concurrent.ThreadPoolExecutor` run states, Spring Statemachine, and the `Thread.State` lifecycle.

**When NOT to use:** when there are only two states with trivial transitions. An enum with a switch is enough.

**Interview Q&A**

- *Q: State versus Strategy?* A: State changes behavior automatically based on internal transitions. Strategy is chosen by the client and usually does not change itself.
- *Q: Where do transitions live?* A: In the state classes, so adding a state is local.

### 4.9 Strategy

**Intent:** Define a family of algorithms, encapsulate each one, and make them interchangeable.

**Problem:** Sorting or pricing rules that vary by context.

```mermaid
classDiagram
    class Strategy {
        <<interface>>
        +compute(double) double
    }
    class Context {
        -Strategy strategy
        +checkout(double) double
    }
    class StandardPricing
    class HolidayPricing
    Strategy <|.. StandardPricing
    Strategy <|.. HolidayPricing
    Context --> Strategy
```

```java
@FunctionalInterface
interface PricingStrategy { double price(double base); }

final class Checkout {
    private final PricingStrategy strategy;
    Checkout(PricingStrategy s) { this.strategy = s; }
    double total(double base) { return strategy.price(base); }
}

// usage:
// new Checkout(b -> b * 0.9).total(100);
```

**Real-world JDK/Spring example:** `Comparator` passed to `Collections.sort`, `java.util.function.Function` as a strategy, and Spring `PlatformTransactionManager` implementations.

**When NOT to use:** when there is only one algorithm, or when the choice never changes at runtime.

**Interview Q&A**

- *Q: Why are lambdas good strategies?* A: Most strategies are single-method interfaces, so a lambda avoids a class per algorithm.
- *Q: How do you select a strategy?* A: A factory or a map of name to strategy, usually injected by Spring with `@Qualifier`.

### 4.10 Template Method

**Intent:** Define the skeleton of an algorithm in a base class, deferring some steps to subclasses.

**Problem:** Data import follows the same steps (read, parse, validate, save) for CSV and JSON.

```mermaid
classDiagram
    class Importer {
        <<abstract>>
        +importData() final
        #read()*
        #parse()*
        #validate()
        #save()
    }
    class CsvImporter
    class JsonImporter
    Importer <|-- CsvImporter
    Importer <|-- JsonImporter
```

```java
abstract class Importer {
    // template method: final so subclasses cannot change the order
    final void importData() {
        String raw = read();
        Object parsed = parse(raw);
        validate(parsed);
        System.out.println("saved " + parsed);
    }
    protected abstract String read();
    protected abstract Object parse(String raw);
    protected void validate(Object o) { }
}

final class CsvImporter extends Importer {
    protected String read() { return "a,b"; }
    protected Object parse(String raw) { return raw.split(","); }
}
```

**Real-world JDK/Spring example:** `java.io.InputStream.readAllBytes` calls `read`, `AbstractList` (`get` and `size` drive iteration), Spring `JdbcTemplate` and `RestTemplate` callbacks.

**When NOT to use:** when the steps vary independently. Composition with Strategy is more flexible.

**Interview Q&A**

- *Q: Why make the template method final?* A: To guarantee the algorithm's structure and prevent subclasses from breaking it.
- *Q: Template Method versus Strategy?* A: Template Method uses inheritance and fixes the skeleton. Strategy uses composition and swaps the whole algorithm.

### 4.11 Visitor

**Intent:** Represent an operation over an object structure as a separate object, so new operations can be added without changing the element classes.

**Problem:** Compute area, export to JSON, and render for several shape types without editing each shape.

```mermaid
classDiagram
    class Shape {
        <<interface>>
        +accept(Visitor)
    }
    class Circle
    class Square
    class Visitor {
        <<interface>>
        +visit(Circle)
        +visit(Square)
    }
    class AreaVisitor
    Shape <|.. Circle
    Shape <|.. Square
    Visitor <|.. AreaVisitor
    Circle ..> Visitor : accept
```

```java
interface ShapeVisitor<R> {
    R visit(Circle c);
    R visit(Square s);
}

sealed interface Shape permits Circle, Square {
    <R> R accept(ShapeVisitor<R> v);
}

record Circle(double r) implements Shape {
    public <R> R accept(ShapeVisitor<R> v) { return v.visit(this); }
}
record Square(double s) implements Shape {
    public <R> R accept(ShapeVisitor<R> v) { return v.visit(this); }
}

final class AreaVisitor implements ShapeVisitor<Double> {
    public Double visit(Circle c) { return Math.PI * c.r() * c.r(); }
    public Double visit(Square s) { return s.s() * s.s(); }
}
```

Java 21 pattern matching `switch` offers an alternative to Visitor for sealed hierarchies.

**Real-world JDK example:** `javax.lang.model.element.ElementVisitor`, `java.nio.file.FileVisitor`, and the Java compiler's AST `TreeVisitor`.

**When NOT to use:** when the element hierarchy changes often. Each new element type forces changes to every visitor.

**Interview Q&A**

- *Q: What is double dispatch?* A: `accept` dispatches on the element type, and `visit` dispatches on the visitor's overload, resolving both types.
- *Q: Visitor versus pattern matching?* A: Pattern matching on sealed types is simpler, but Visitor centralizes operations per type and is better for many operations on a stable hierarchy.

---

## 5. Microservice Patterns

| Pattern | Problem it solves | Key trade-off |
|---------|-------------------|---------------|
| API Gateway | Clients need one entry point, plus auth, rate limits, and routing | Single point of failure and a potential bottleneck |
| Service Discovery | Instances move; hard-coded hosts break | Registry must be highly available |
| Database per Service | Services must evolve schemas independently | No cross-service joins or ACID transactions |
| Strangler Fig | Replace a monolith incrementally | Two systems run side by side during migration |
| BFF (Backend for Frontend) | One generic API serves web, mobile, and TV poorly | More services to maintain |
| Sidecar | Cross-cutting concerns (TLS, retries, metrics) in each pod | Extra resource use and latency |

### 5.1 API Gateway

```mermaid
flowchart LR
    C[Client] --> GW[API Gateway]
    GW -->|/orders| O[Order Service]
    GW -->|/users| U[User Service]
    GW -->|/catalog| P[Product Service]
```

Responsibilities: routing, authentication (JWT validation), rate limiting, TLS termination, request aggregation. Spring Cloud Gateway and Kong are common choices.

**Interview Q&A**

- *Q: Should the gateway contain business logic?* A: No. Keep it thin. Business logic in the gateway becomes a bottleneck and a deployment coupling.
- *Q: How do you avoid the gateway becoming a single point of failure?* A: Run multiple stateless replicas behind a load balancer, and keep health checks and autoscaling in place.

### 5.2 Service Discovery

Two forms:

- **Client-side:** the client queries a registry (Eureka, Consul) and load-balances itself.
- **Server-side:** a load balancer or Kubernetes Service resolves the name to a healthy pod.

```yaml
# Spring Boot application.yml (Eureka client)
eureka:
  client:
    service-url:
      defaultZone: http://eureka:8761/eureka/
```

**Interview Q&A**

- *Q: What happens when the registry is down?* A: Clients cache the last known instance list, so the system keeps working for existing instances.
- *Q: Client-side versus server-side discovery?* A: Client-side gives more control, and server-side keeps clients simpler. Kubernetes uses server-side discovery through DNS and Services.

### 5.3 Database per Service

Each service owns its data store. Other services reach the data through APIs or events, never by querying the tables directly.

```mermaid
flowchart LR
    OS[Order Service] --> ODB[(Order DB)]
    PS[Payment Service] --> PDB[(Payment DB)]
    OS -- event --> PS
```

**Interview Q&A**

- *Q: How do you query data across services?* A: Use API composition, CQRS read models, or a materialized view fed by events.
- *Q: What do you give up?* A: Cross-service ACID transactions. Use sagas instead.

### 5.4 Strangler Fig

Route traffic for one feature at a time from the monolith to a new service, through a proxy or gateway. Once a feature is fully migrated, the monolith code is removed.

```mermaid
flowchart LR
    C[Client] --> P[Facade / Proxy]
    P -->|migrated routes| N[New Service]
    P -->|legacy routes| M[Monolith]
```

**Interview Q&A**

- *Q: Why not a big-bang rewrite?* A: High risk, long freeze, and business value delayed. The strangler approach ships value continuously.
- *Q: How do you handle shared data during migration?* A: Use change data capture or dual writes with reconciliation, and move ownership one aggregate at a time.

### 5.5 Backend for Frontend (BFF)

A dedicated gateway per client type, which shapes responses for that client.

```mermaid
flowchart LR
    W[Web App] --> BW[Web BFF]
    M[Mobile App] --> BM[Mobile BFF]
    BW --> S1[Order]
    BW --> S2[Catalog]
    BM --> S1
    BM --> S2
```

**Interview Q&A**

- *Q: BFF versus a generic gateway?* A: BFF is owned by the frontend team and tailors payloads (for example, smaller mobile responses).
- *Q: Downside?* A: Duplicated logic across BFFs. Extract shared logic into libraries or services.

### 5.6 Sidecar

A helper process runs next to the main container in the same pod and handles cross-cutting concerns. Istio's Envoy proxy is the common example, handling mTLS, retries, and telemetry.

**Interview Q&A**

- *Q: Sidecar versus library?* A: A sidecar is language-agnostic and updated independently. A library is faster and avoids a network hop.
- *Q: Cost?* A: Extra CPU, memory, and a small latency increase per call.

---

## 6. Event-Driven Patterns

### 6.1 Event Sourcing

Store every state change as an immutable event. Current state is derived by replaying events. Snapshots speed up replay.

```java
sealed interface AccountEvent permits Deposited, Withdrawn {}
record Deposited(String accountId, long amount) implements AccountEvent {}
record Withdrawn(String accountId, long amount) implements AccountEvent {}

final class Account {
    long balance;
    void apply(AccountEvent e) {
        balance += switch (e) {
            case Deposited d -> d.amount();
            case Withdrawn w -> -w.amount();
        };
    }
}
```

**Interview Q&A**

- *Q: How do you change an event schema?* A: Use versioned events and upcasters that transform old events on read.
- *Q: What is the main operational challenge?* A: Replay time, growing streams, and eventual consistency for projections.

### 6.2 Publish/Subscribe (Pub/Sub)

Publishers send messages to a topic without knowing the subscribers. Subscribers receive copies according to their subscriptions. Kafka topics with consumer groups, Google Pub/Sub, and SNS to SQS fan-out are examples.

**Interview Q&A**

- *Q: Pub/Sub versus queue?* A: A queue delivers each message to one consumer. Pub/Sub delivers to every subscription.
- *Q: How do you handle a slow subscriber?* A: Use a separate subscription and buffer, with backpressure or a dead-letter queue.

### 6.3 Event Notification versus Event-Carried State Transfer

| Aspect | Event notification | Event-carried state transfer |
|--------|-------------------|------------------------------|
| Payload | Minimal (IDs only) | Full state of the changed entity |
| Consumer | Calls back to the source for details | Stores what it needs locally |
| Coupling | Lower payload, higher runtime coupling | Higher data duplication, lower runtime coupling |
| Example | `OrderPlaced{orderId}` | `CustomerUpdated{id, name, address}` |

**Interview Q&A**

- *Q: When should you pick notification?* A: When payloads are large or volatile, or the consumer rarely needs the data.
- *Q: Risk of state transfer?* A: Event ordering and schema evolution; consumers must handle stale or out-of-order events.

---

## 7. CQRS

**Command Query Responsibility Segregation** separates the write model (commands that change state, enforcing invariants) from the read model (denormalized projections optimized for queries).

```mermaid
flowchart LR
    C[Command API] --> W[Write Model / Aggregate]
    W -->|events| B[(Event Store / Broker)]
    B --> P[Projector]
    P --> R[(Read Model DB)]
    Q[Query API] --> R
```

```java
interface QueryHandler<Q, R> { R handle(Q query); }
interface CommandHandler<C> { void handle(C command); }

record PlaceOrder(String orderId, String sku) {}
record OrderView(String orderId, String status) {}
```

**Interview Q&A**

- *Q: Is CQRS always needed with event sourcing?* A: No. They are independent. CQRS is often used without event sourcing.
- *Q: What is the consistency model?* A: Eventual. Read models lag writes, so the UI must tolerate stale reads or read its own writes.

---

## 8. Saga

A saga manages a distributed transaction as a sequence of local transactions, each with a compensating action for rollback. Sagas trade isolation for availability.

### 8.1 Choreography

Services react to each other's events without a central coordinator.

```mermaid
sequenceDiagram
    participant O as Order
    participant P as Payment
    participant I as Inventory
    O->>O: create order (PENDING)
    O-->>P: OrderCreated
    P->>P: charge card
    P-->>I: PaymentCompleted
    I->>I: reserve stock
    alt stock unavailable
        I-->>P: StockFailed
        P->>P: refund (compensate)
        P-->>O: PaymentRefunded
        O->>O: mark CANCELLED
    else success
        I-->>O: StockReserved
        O->>O: mark CONFIRMED
    end
```

- Pros: no single point of control, loose coupling.
- Cons: the workflow is implicit and hard to trace. Cyclic dependencies appear as the system grows.

### 8.2 Orchestration

A central orchestrator issues commands and tracks state. Java example: `examples/SagaOrchestratorDemo.java`.

```mermaid
sequenceDiagram
    participant Orc as Saga Orchestrator
    participant P as Payment
    participant I as Inventory
    Orc->>P: charge(orderId)
    P-->>Orc: ok
    Orc->>I: reserve(orderId)
    I-->>Orc: failed
    Orc->>P: refund(orderId) (compensate)
    P-->>Orc: ok
    Orc->>Orc: order = FAILED
```

- Pros: explicit workflow, easier to monitor and to add timeouts.
- Cons: the orchestrator can become a central component, and it adds coupling.

**Interview Q&A**

- *Q: Choreography or orchestration?* A: Choreography for simple flows with few services. Orchestration for complex, branching workflows that need visibility.
- *Q: Are compensations always exact undos?* A: No. Some actions are not reversible (sent emails), so compensations are semantic (send a correction notice).
- *Q: What about isolation?* A: Sagas lack isolation, so use semantic locks, versioning, or pending states to prevent dirty reads.

---

## 9. Transactional Outbox

**Problem:** A service must update its database and publish an event atomically. A dual write (DB commit, then broker publish) can lose or duplicate messages.

**Solution:** Write the event to an `outbox` table in the same local transaction as the business change. A relay poller (or CDC tool such as Debezium) reads the outbox and publishes to the broker.

```sql
CREATE TABLE orders (
    id         VARCHAR(64) PRIMARY KEY,
    status     VARCHAR(32) NOT NULL
);

CREATE TABLE outbox (
    id            UUID PRIMARY KEY,
    aggregate_id  VARCHAR(64) NOT NULL,
    event_type    VARCHAR(64) NOT NULL,
    payload       JSON        NOT NULL,
    created_at    TIMESTAMP   NOT NULL DEFAULT now(),
    published_at  TIMESTAMP   NULL
);
```

Write side (Spring, one transaction):

```java
@Service
class OrderService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    OrderService(JdbcTemplate jdbc, ObjectMapper json) { this.jdbc = jdbc; this.json = json; }

    @Transactional
    public void placeOrder(String orderId) throws Exception {
        jdbc.update("INSERT INTO orders(id, status) VALUES (?, ?)", orderId, "PLACED");
        String payload = json.writeValueAsString(java.util.Map.of("orderId", orderId));
        jdbc.update("INSERT INTO outbox(id, aggregate_id, event_type, payload) VALUES (?, ?, ?, ?::json)",
                java.util.UUID.randomUUID(), orderId, "OrderPlaced", payload);
    }
}
```

Relay poller (at-least-once delivery):

```java
@Component
class OutboxRelay {
    private final JdbcTemplate jdbc;
    private final EventBroker broker;   // e.g. KafkaTemplate wrapper

    OutboxRelay(JdbcTemplate jdbc, EventBroker broker) { this.jdbc = jdbc; this.broker = broker; }

    @Scheduled(fixedDelay = 500)
    @Transactional
    public void relay() {
        var rows = jdbc.queryForList(
            "SELECT id, event_type, payload FROM outbox WHERE published_at IS NULL ORDER BY created_at LIMIT 100");
        for (var row : rows) {
            broker.publish((String) row.get("event_type"), row.get("payload").toString()); // key on aggregate_id in practice
            jdbc.update("UPDATE outbox SET published_at = now() WHERE id = ?", row.get("id"));
        }
    }
}
```

Crash between publish and update causes a duplicate. Consumers must be idempotent (see [Idempotency](#13-idempotency)). The in-memory simulation is in `examples/OutboxDemo.java`.

**Interview Q&A**

- *Q: Why not publish after commit?* A: A crash after commit but before publish loses the event.
- *Q: At-least-once or exactly-once?* A: The outbox gives at-least-once. Exactly-once effect is achieved with consumer dedupe.
- *Q: Polling versus CDC?* A: CDC (Debezium reading the WAL) has lower latency and no polling load. Polling is simpler to operate.
- *Q: How do you keep ordering?* A: Partition the broker topic by aggregate ID and read the outbox in insertion order.

---

## 10. Circuit Breaker

Prevents repeated calls to a failing dependency, giving it time to recover and failing fast.

### 10.1 State Machine

```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> OPEN : failure rate >= threshold
    OPEN --> HALF_OPEN : wait duration elapsed
    HALF_OPEN --> CLOSED : trial calls succeed
    HALF_OPEN --> OPEN : trial call fails
```

### 10.2 Resilience4j Example

```java
CircuitBreakerConfig config = CircuitBreakerConfig.custom()
        .failureRateThreshold(50)                 // percent
        .slidingWindowSize(20)
        .waitDurationInOpenState(Duration.ofSeconds(10))
        .permittedNumberOfCallsInHalfOpenState(3)
        .build();

CircuitBreaker cb = CircuitBreaker.of("payments", config);
Supplier<String> decorated = CircuitBreaker.decorateSupplier(cb, () -> paymentClient.charge());
String result = Try.ofSupplier(decorated)
        .recover(CallNotPermittedException.class, ex -> "fallback")
        .get();
```

Spring Boot users typically use `@CircuitBreaker(name = "payments", fallbackMethod = "fallback")` from `resilience4j-spring-boot3`. A runnable hand-rolled version is in `examples/ResiliencePatternsDemo.java`.

**Interview Q&A**

- *Q: Why a half-open state?* A: It probes whether the dependency has recovered, so traffic does not flood it at once.
- *Q: What is a good fallback?* A: Cached data, a default value, or a queued request. Never silently return success for a write.
- *Q: Circuit breaker versus retry?* A: Retry handles transient faults on one call. The breaker stops calls when a dependency is broadly unhealthy. Use both, with retry inside the breaker.
- *Q: What should count as a failure?* A: Timeouts and 5xx responses. Typically not 4xx client errors.

---

## 11. Bulkhead

Isolates resources so that one slow dependency cannot exhaust the whole service. Named after ship compartments.

- **Semaphore bulkhead:** limits concurrent calls per dependency without extra threads.
- **Thread-pool bulkhead:** runs calls on a dedicated pool.

```java
Semaphore paymentPermits = new Semaphore(10);   // at most 10 concurrent payment calls

boolean acquired = paymentPermits.tryAcquire(100, TimeUnit.MILLISECONDS);
if (!acquired) throw new RejectedExecutionException("payments bulkhead full");
try {
    return paymentClient.charge();
} finally {
    paymentPermits.release();
}
```

Resilience4j provides `Bulkhead` and `ThreadPoolBulkhead`. Runnable version in `examples/ResiliencePatternsDemo.java`.

**Interview Q&A**

- *Q: Semaphore versus thread pool bulkhead?* A: Semaphore is lightweight and runs on the caller thread. Thread pool gives stronger isolation and timeouts but adds overhead.
- *Q: How do you size it?* A: Use observed latency and throughput (Little's law: concurrency = throughput × latency), then add headroom.

---

## 12. Retry with Exponential Backoff and Jitter

Retry only transient failures (timeouts, 503, connection reset), and only for idempotent operations.

Delay for attempt `n`: `min(cap, base × 2^n)` with **full jitter**: `sleep = random(0, delay)`. Jitter spreads retries so clients do not synchronize into a thundering herd.

```java
static long backoffWithFullJitter(int attempt, long baseMs, long capMs, java.util.Random rnd) {
    long exp = Math.min(capMs, baseMs * (1L << Math.min(attempt, 30)));
    return (long) (rnd.nextDouble() * exp);
}
```

Resilience4j: `RetryConfig.custom().maxAttempts(4).intervalFunction(IntervalFunction.ofExponentialRandomBackoff(200, 2.0))`.

**Interview Q&A**

- *Q: Why jitter?* A: Without it, failing clients retry at the same instants and overload the recovering service.
- *Q: Can you retry a POST?* A: Only with an idempotency key. Otherwise a retry may create duplicates.
- *Q: How do retries interact with timeouts?* A: The total budget must fit within the caller's deadline. Set per-attempt timeouts and an overall cap.

---

## 13. Idempotency

An operation is idempotent if repeating it has the same effect as doing it once. Essential for retries, at-least-once messaging, and payments.

### 13.1 Idempotency Keys

The client sends a unique `Idempotency-Key` header. The server stores the key and the response. A repeat with the same key returns the stored response without re-executing.

### 13.2 Dedupe Table

```sql
CREATE TABLE processed_events (
    event_id     VARCHAR(64) PRIMARY KEY,   -- unique constraint enforces dedupe
    processed_at TIMESTAMP NOT NULL
);
```

Consumer (same transaction as the business effect):

```java
@Transactional
public void handle(String eventId, Runnable effect) {
    try {
        jdbc.update("INSERT INTO processed_events(event_id, processed_at) VALUES (?, now())", eventId);
    } catch (DuplicateKeyException dup) {
        return;   // already processed
    }
    effect.run();
}
```

Because the insert and the effect share a transaction, a crash cannot record the event without applying it.

In-memory version: `examples/ResiliencePatternsDemo.java` (`IdempotencyStore`).

**Interview Q&A**

- *Q: Where should the key be checked?* A: Atomically with the business write. A check-then-act without a unique constraint has a race.
- *Q: How long to keep keys?* A: Long enough to cover the longest retry window (for example, 24 hours), then expire them.
- *Q: Is GET idempotent?* A: Yes by HTTP semantics. PUT and DELETE are idempotent. POST is not, unless keyed.

---

## 14. Anti-Patterns

| Anti-pattern | Symptom | Fix |
|--------------|---------|-----|
| God Object | One class does everything | Split by responsibility (SRP) |
| Singleton abuse | Global mutable state, hidden dependencies | Constructor injection |
| Anemic domain model | Entities are data bags; logic lives in services | Move invariants into the domain |
| Distributed monolith | Services deploy together and share a DB | Database per service, async contracts |
| Chatty services | Many synchronous calls per request | Batch APIs, BFF, or CQRS read model |
| Shared database | Multiple services write the same tables | Own data; expose APIs or events |
| Retry storm | Retries without backoff or jitter | Exponential backoff, jitter, breaker |
| Dual write | DB and broker updated separately | Transactional outbox |
| Service Locator | Components pull dependencies from a registry | Dependency injection |
| Premature abstraction | Interfaces with one implementation everywhere | Introduce a pattern when a second use appears |
| Golden hammer | Using Saga or CQRS where a local transaction suffices | Choose the simplest pattern that meets requirements |
| Lava flow | Dead code kept "just in case" | Delete and rely on version control |

---

## 15. Interview Question Bank

Consolidated questions for quick revision. Answers are in the sections above.

1. **SRP:** How do you tell if a class has too many responsibilities? *Answer:* If changes to unrelated requirements force edits to the same class.
2. **OCP:** How do you add a new payment method without changing existing code? *Answer:* Introduce a strategy interface and register new implementations.
3. **LSP:** Why is `Square extends Rectangle` a problem? *Answer:* Setting width changes height, which breaks the base-class contract.
4. **ISP:** What is a fat interface and why is it harmful? *Answer:* Implementers are forced to implement methods they do not need, creating fragile coupling.
5. **DIP:** How does Spring implement DIP? *Answer:* Beans depend on interfaces, and the container injects implementations.
6. **Abstract Factory:** Give a JDK example. *Answer:* `DocumentBuilderFactory`, `TransformerFactory`.
7. **Builder:** When would you prefer Builder over a constructor? *Answer:* Many optional parameters, or when validation happens at the end.
8. **Builder:** How does Lombok's `@Builder` relate? *Answer:* It generates the nested builder class at compile time.
9. **Factory Method:** How does it differ from a static factory method? *Answer:* Subclasses decide the product, and the method can be overridden.
10. **Prototype:** Why is `Cloneable` considered broken? *Answer:* `clone()` is protected, returns `Object`, and skips constructors.
11. **Singleton:** Why is the enum singleton preferred? *Answer:* It is safe under serialization and reflection.
12. **Singleton:** What problem does a Spring singleton bean not solve? *Answer:* It is one per container, not one per JVM, and it is not global state.
13. **Adapter:** Adapter versus Facade? *Answer:* Adapter converts an interface; Facade simplifies a subsystem.
14. **Bridge:** How does Bridge avoid class explosion? *Answer:* It separates two dimensions so m + n classes replace m × n.
15. **Composite:** What is the main risk? *Answer:* Leaf and composite operations diverge, forcing type checks.
16. **Decorator:** How does `BufferedReader` use Decorator? *Answer:* It wraps a `Reader` and adds buffering.
17. **Facade:** Does a facade hide subsystems? *Answer:* No, it offers a simpler path without blocking direct access.
18. **Flyweight:** Which JDK class uses it? *Answer:* `Integer.valueOf` caches small values.
19. **Proxy:** Why does self-invocation bypass `@Transactional`? *Answer:* The call does not go through the proxy.
20. **Proxy:** JDK dynamic proxy versus CGLIB? *Answer:* JDK proxies require an interface; CGLIB subclasses the class.
21. **Chain of Responsibility:** What happens if no handler accepts? *Answer:* It must define a default or it silently drops the request.
22. **Command:** How does undo use Command? *Answer:* Each command knows how to reverse itself.
23. **Interpreter:** When is it a poor choice? *Answer:* Large or evolving grammars; use a parser generator.
24. **Iterator:** What is fail-fast? *Answer:* Iterators throw `ConcurrentModificationException` on unexpected structural changes.
25. **Mediator:** Mediator versus Observer? *Answer:* Mediator centralizes peer coordination; Observer broadcasts to subscribers.
26. **Memento:** How is encapsulation kept? *Answer:* The memento is opaque to the caretaker.
27. **Observer:** Why use `CopyOnWriteArrayList`? *Answer:* Safe concurrent iteration during notification.
28. **Observer:** Why was `java.util.Observer` deprecated? *Answer:* It had weak typing and synchronization issues; `Flow` replaced it.
29. **State:** State versus Strategy? *Answer:* State changes itself on transitions; Strategy is chosen by the client.
30. **Strategy:** Why are lambdas good strategies? *Answer:* Most strategies are single-method interfaces.
31. **Template Method:** Why make the template final? *Answer:* To prevent subclasses from breaking the algorithm's order.
32. **Visitor:** What is double dispatch? *Answer:* Dispatch on both the element type (accept) and visitor overload (visit).
33. **Event sourcing:** How do you evolve event schemas? *Answer:* Versioned events and upcasters.
34. **Pub/Sub:** Pub/Sub versus queue? *Answer:* Queues deliver to one consumer; Pub/Sub delivers to all subscriptions.
35. **Notification versus state transfer:** Which has better decoupling? *Answer:* Notification keeps payloads small but requires callbacks; state transfer removes callbacks but duplicates data.
36. **CQRS:** Does CQRS require event sourcing? *Answer:* No, they are independent.
37. **Saga:** Choreography versus orchestration? *Answer:* Choreography is decentralized and implicit; orchestration is explicit and centralized.
38. **Saga:** Why are compensations not always exact undos? *Answer:* Some side effects, like emails, cannot be reversed.
39. **Outbox:** Why is publishing after commit unsafe? *Answer:* A crash in between loses the event.
40. **Outbox:** How do you guarantee ordering? *Answer:* Partition by aggregate ID and process the outbox in order.
41. **Circuit Breaker:** Why a half-open state? *Answer:* To test recovery with limited traffic.
42. **Circuit Breaker:** Which failures should trip it? *Answer:* Timeouts and 5xx, not 4xx client errors.
43. **Bulkhead:** Semaphore versus thread pool bulkhead? *Answer:* Semaphore is lightweight; thread pool gives stronger isolation.
44. **Retry:** Why full jitter? *Answer:* It prevents synchronized retries from overloading the dependency.
45. **Retry:** Can you retry non-idempotent calls? *Answer:* Only with idempotency keys.
46. **Idempotency:** Where should the duplicate check happen? *Answer:* Atomically with the business write, using a unique constraint.
47. **Idempotency:** How long should keys live? *Answer:* At least the maximum retry window.
48. **API Gateway:** Should it contain business logic? *Answer:* No; keep it thin.
49. **Service discovery:** What if the registry is down? *Answer:* Clients use cached instance lists.
50. **Database per service:** How do you query across services? *Answer:* API composition, CQRS read models, or event-fed projections.
51. **Strangler Fig:** Why not a rewrite? *Answer:* High risk and delayed value; incremental migration reduces risk.
52. **Anti-patterns:** What is a distributed monolith? *Answer:* Services that must deploy together and share a database.

