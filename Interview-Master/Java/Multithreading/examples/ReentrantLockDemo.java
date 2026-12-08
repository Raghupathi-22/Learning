import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Demonstrates tryLock with timeout, fair lock ordering, and Condition-based signalling.
 * Run: java ReentrantLockDemo
 */
public class ReentrantLockDemo {

    /** Bounded single-slot mailbox using two Conditions on one lock. */
    static class Mailbox {
        private final ReentrantLock lock = new ReentrantLock(true);   // fair
        private final Condition notEmpty = lock.newCondition();
        private final Condition notFull = lock.newCondition();
        private String value;

        void put(String v) throws InterruptedException {
            lock.lock();
            try {
                while (value != null) notFull.await();
                value = v;
                notEmpty.signal();
            } finally {
                lock.unlock();
            }
        }

        String take() throws InterruptedException {
            lock.lock();
            try {
                while (value == null) notEmpty.await();
                String v = value;
                value = null;
                notFull.signal();
                return v;
            } finally {
                lock.unlock();
            }
        }
    }

    public static void main(String[] args) throws Exception {
        // 1. tryLock with timeout avoids indefinite blocking
        ReentrantLock lock = new ReentrantLock();
        Thread holder = new Thread(() -> {
            lock.lock();
            try {
                TimeUnit.MILLISECONDS.sleep(500);
            } catch (InterruptedException ignored) {
            } finally {
                lock.unlock();
            }
        });
        holder.start();
        Thread.sleep(50);
        boolean got = lock.tryLock(100, TimeUnit.MILLISECONDS);
        System.out.println("tryLock acquired while held by other thread? " + got);
        if (got) lock.unlock();
        holder.join();

        // 2. Condition-based mailbox
        Mailbox mb = new Mailbox();
        Thread producer = new Thread(() -> {
            try {
                for (int i = 1; i <= 5; i++) mb.put("msg-" + i);
            } catch (InterruptedException ignored) {
            }
        });
        producer.start();
        for (int i = 0; i < 5; i++) System.out.println("took " + mb.take());
        producer.join();
    }
}
