import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Transactional Outbox simulation (in-memory). The "database transaction" writes the order AND the
 * outbox row together; a relay poller publishes unpublished rows to a broker (at-least-once), and the
 * consumer deduplicates by event id to get effectively-once processing.
 * Compile: javac --release 17 OutboxDemo.java
 */
public class OutboxDemo {

    /** Row in the outbox table. */
    record OutboxRow(long id, String aggregateId, String eventId, String eventType, String payload, boolean published) {
        OutboxRow markPublished() { return new OutboxRow(id, aggregateId, eventId, eventType, payload, true); }
    }

    record Order(String id, int amountCents, String status) { }

    /** Simulates a relational DB with two tables and atomic commits. */
    static final class OrderDatabase {
        private final List<Order> ordersTable = new ArrayList<>();
        private final List<OutboxRow> outboxTable = new ArrayList<>();
        private long nextOutboxId = 1;

        /** One local transaction: insert order + insert outbox row, or neither. */
        synchronized void placeOrder(Order order) {
            List<Order> snapshotOrders = new ArrayList<>(ordersTable);
            List<OutboxRow> snapshotOutbox = new ArrayList<>(outboxTable);
            try {
                ordersTable.add(order);
                outboxTable.add(new OutboxRow(nextOutboxId++, order.id(), UUID.randomUUID().toString(),
                        "OrderPlaced", "{\"orderId\":\"" + order.id() + "\",\"amount\":" + order.amountCents() + "}", false));
                if (order.amountCents() < 0) throw new IllegalArgumentException("negative amount");
            } catch (RuntimeException e) {
                // rollback
                ordersTable.clear(); ordersTable.addAll(snapshotOrders);
                outboxTable.clear(); outboxTable.addAll(snapshotOutbox);
                throw e;
            }
        }

        synchronized List<OutboxRow> unpublished(int batch) {
            return outboxTable.stream().filter(r -> !r.published()).limit(batch).toList();
        }

        synchronized void markPublished(long id) {
            for (int i = 0; i < outboxTable.size(); i++) {
                if (outboxTable.get(i).id() == id) {
                    outboxTable.set(i, outboxTable.get(i).markPublished());
                    return;
                }
            }
        }

        synchronized int ordersCount() { return ordersTable.size(); }
        synchronized long unpublishedCount() { return outboxTable.stream().filter(r -> !r.published()).count(); }
    }

    /** Stand-in for Kafka/RabbitMQ: append-only log that may receive duplicates. */
    static final class Broker {
        final List<OutboxRow> log = new ArrayList<>();
        void publish(OutboxRow row) { log.add(row); }
    }

    /** Relay poller: reads unpublished rows in id order and publishes them. */
    static final class OutboxRelay {
        private final OrderDatabase db;
        private final Broker broker;
        private boolean crashAfterPublishOnce;

        OutboxRelay(OrderDatabase db, Broker broker) { this.db = db; this.broker = broker; }

        void simulateCrashAfterPublishOnce() { crashAfterPublishOnce = true; }

        int pollOnce(int batch) {
            int sent = 0;
            for (OutboxRow row : db.unpublished(batch)) {
                broker.publish(row);
                if (crashAfterPublishOnce) {
                    // Crash between publish and mark -> row will be re-sent on next poll (at-least-once).
                    crashAfterPublishOnce = false;
                    System.out.println("  relay crashed after publishing outbox#" + row.id());
                    return sent;
                }
                db.markPublished(row.id());
                sent++;
            }
            return sent;
        }
    }

    /** Consumer with an inbox/dedupe set keyed by eventId makes redelivery harmless. */
    static final class InventoryConsumer {
        private final Set<String> processedEventIds = new HashSet<>();
        int applied = 0;

        void consume(OutboxRow row) {
            if (!processedEventIds.add(row.eventId())) {
                System.out.println("  duplicate ignored: " + row.eventId().substring(0, 8));
                return;
            }
            applied++;
        }
    }

    public static void main(String[] args) {
        OrderDatabase db = new OrderDatabase();
        Broker broker = new Broker();
        OutboxRelay relay = new OutboxRelay(db, broker);
        InventoryConsumer consumer = new InventoryConsumer();

        System.out.println("== 1. Atomic writes ==");
        db.placeOrder(new Order("o-1", 1500, "NEW"));
        db.placeOrder(new Order("o-2", 2500, "NEW"));
        try {
            db.placeOrder(new Order("o-bad", -1, "NEW"));
        } catch (IllegalArgumentException e) {
            System.out.println("rolled back: " + e.getMessage());
        }
        System.out.println("orders=" + db.ordersCount() + " unpublished outbox=" + db.unpublishedCount());

        System.out.println("== 2. Relay crashes mid-batch, then recovers ==");
        relay.simulateCrashAfterPublishOnce();
        relay.pollOnce(10);
        relay.pollOnce(10);
        System.out.println("broker log size=" + broker.log.size() + " (includes a duplicate)");

        System.out.println("== 3. Consumer dedupes ==");
        for (OutboxRow row : broker.log) consumer.consume(row);
        System.out.println("applied=" + consumer.applied + " unpublished left=" + db.unpublishedCount());
    }
}
