import java.util.concurrent.TimeUnit;

/**
 * Shows the Thread.State transitions: NEW -> RUNNABLE -> TIMED_WAITING -> TERMINATED,
 * and BLOCKED when contending for a monitor.
 * Run: javac --release 17 LifecycleDemo.java && java LifecycleDemo
 */
public class LifecycleDemo {

    private static final Object LOCK = new Object();

    public static void main(String[] args) throws Exception {
        Thread worker = new Thread(() -> {
            try {
                TimeUnit.MILLISECONDS.sleep(200);          // TIMED_WAITING
                synchronized (LOCK) {                      // may be BLOCKED if main holds LOCK
                    TimeUnit.MILLISECONDS.sleep(50);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "worker");

        System.out.println("after construction: " + worker.getState());   // NEW
        worker.start();
        System.out.println("after start():      " + worker.getState());   // RUNNABLE
        Thread.sleep(50);
        System.out.println("while sleeping:     " + worker.getState());   // TIMED_WAITING

        synchronized (LOCK) {                // hold the monitor so the worker blocks
            Thread.sleep(300);
            System.out.println("worker contending:  " + worker.getState()); // BLOCKED
        }
        worker.join();
        System.out.println("after join():       " + worker.getState());   // TERMINATED
    }
}
