import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;

/**
 * Creates a classic lock-ordering deadlock and detects it programmatically with ThreadMXBean.
 * The deadlocked threads are daemon threads, so the program exits after reporting.
 * Run: java DeadlockDemo
 */
public class DeadlockDemo {

    private static final Object A = new Object();
    private static final Object B = new Object();

    public static void main(String[] args) throws Exception {
        Thread t1 = new Thread(() -> lockInOrder(A, B), "thread-AB");
        Thread t2 = new Thread(() -> lockInOrder(B, A), "thread-BA");
        t1.setDaemon(true);
        t2.setDaemon(true);
        t1.start();
        t2.start();

        ThreadMXBean mx = ManagementFactory.getThreadMXBean();
        long deadline = System.currentTimeMillis() + 5_000;
        long[] ids = null;
        while (System.currentTimeMillis() < deadline) {
            ids = mx.findDeadlockedThreads();
            if (ids != null) break;
            Thread.sleep(100);
        }

        if (ids == null) {
            System.out.println("no deadlock detected");
            return;
        }
        System.out.println("deadlock detected among " + ids.length + " threads:");
        for (ThreadInfo info : mx.getThreadInfo(ids, true, true)) {
            System.out.println("  " + info.getThreadName() + " state=" + info.getThreadState()
                    + " waiting on " + info.getLockName() + " held by " + info.getLockOwnerName());
        }
        System.out.println("fix: always acquire locks in the same global order (A before B).");
    }

    private static void lockInOrder(Object first, Object second) {
        synchronized (first) {
            sleep(100);                       // widen the window so both threads hold one lock
            synchronized (second) {
                System.out.println(Thread.currentThread().getName() + " never gets here");
            }
        }
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
