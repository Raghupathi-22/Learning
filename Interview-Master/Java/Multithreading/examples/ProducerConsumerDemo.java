import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * Bounded producer-consumer using BlockingQueue, with a poison pill for shutdown.
 * Run: java ProducerConsumerDemo
 */
public class ProducerConsumerDemo {

    private static final String POISON = "__STOP__";

    public static void main(String[] args) throws InterruptedException {
        BlockingQueue<String> queue = new ArrayBlockingQueue<>(5);   // bounded: back-pressure

        Thread producer = new Thread(() -> {
            try {
                for (int i = 1; i <= 10; i++) queue.put("item-" + i);  // blocks when full
                queue.put(POISON);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "producer");

        Thread consumer = new Thread(() -> {
            try {
                while (true) {
                    String item = queue.take();                        // blocks when empty
                    if (POISON.equals(item)) break;
                    System.out.println(Thread.currentThread().getName() + " consumed " + item);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "consumer");

        producer.start();
        consumer.start();
        producer.join();
        consumer.join();
        System.out.println("done, queue empty=" + queue.isEmpty());
    }
}
