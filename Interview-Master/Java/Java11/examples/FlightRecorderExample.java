import jdk.jfr.Category;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;

/**
 * JEP 328 (Java 11): Java Flight Recorder (JFR) is open-sourced in OpenJDK and
 * includes low-overhead custom events. This example defines an OrderProcessed event
 * and records it with the programmatic Recording API.
 *
 * Run with JFR enabled from the command line (Java 11):
 *   java -XX:StartFlightRecording=duration=60s,filename=orders.jfr,settings=profile FlightRecorderExample
 * Inspect the result with:
 *   jfr print --events jdk.ExecutionSample orders.jfr
 *   jfr summary orders.jfr
 * Or open orders.jfr in JDK Mission Control (jmc).
 * Continuous recording on a running app: jcmd <pid> JFR.start name=prod duration=2m filename=prod.jfr
 *
 * Compile: javac --release 11 FlightRecorderExample.java
 */
public class FlightRecorderExample {

    @Name("com.example.OrderProcessed")
    @Label("Order Processed")
    @Category({"Demo", "Orders"})
    @Description("Emitted once per processed order")
    static class OrderProcessed extends Event {
        @Label("Order Id")
        String orderId;

        @Label("Amount (cents)")
        long amountCents;
    }

    public static void main(String[] args) throws Exception {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    static void processOrder(String id, long cents) {
        OrderProcessed event = new OrderProcessed();
        event.begin();
        try {
            // Simulated business work.
            long checksum = 0;
            for (int i = 0; i < 10_000; i++) {
                checksum += (id.hashCode() ^ i) & 0xFF;
            }
            event.orderId = id + (checksum < 0 ? "!" : "");
            event.amountCents = cents;
        } finally {
            event.commit();
        }
    }

    static void simpleExample() {
        System.out.println("--- simpleExample ---");
        processOrder("ORD-1", 1999);
        System.out.println("Event emitted (no-op unless a recording is active).");
    }

    static void intermediateExample() {
        System.out.println("--- intermediateExample ---");
        OrderProcessed probe = new OrderProcessed();
        System.out.println("event enabled by default: " + probe.isEnabled());
        for (int i = 0; i < 3; i++) {
            processOrder("ORD-" + i, 100L * i);
        }
        System.out.println("emitted 3 events");
    }

    static void productionExample() throws IOException {
        System.out.println("--- productionExample ---");
        Path dump = Paths.get("orders-demo.jfr");
        try (Recording recording = new Recording()) {
            recording.enable("com.example.OrderProcessed").withThreshold(Duration.ZERO);
            recording.setName("orders-demo");
            recording.start();
            for (int i = 0; i < 50; i++) {
                processOrder("PROD-" + i, 500L + i);
            }
            recording.stop();
            recording.dump(dump);
        }
        int count = 0;
        for (RecordedEvent e : RecordingFile.readAllEvents(dump)) {
            if (e.getEventType().getName().equals("com.example.OrderProcessed")) {
                count++;
            }
        }
        System.out.println("recorded OrderProcessed events: " + count);
        Files.deleteIfExists(dump);
    }

    static void interviewExample() {
        System.out.println("--- interviewExample ---");
        System.out.println("Q: Why is JFR safe in production? A: Events are thread-local buffered with ~1% overhead at default profile settings.");
        System.out.println("Q: JFR vs JMC? A: JFR records data inside the JVM; JMC is the GUI that analyses .jfr files.");
    }

    static void performanceExample() {
        System.out.println("--- performanceExample ---");
        long start = System.nanoTime();
        for (int i = 0; i < 1_000; i++) {
            processOrder("PERF-" + i, i);
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        System.out.println("1000 events in ~" + elapsedMs + " ms (indicative; overhead depends on enabled events)");
    }
}
