import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * Bounded, safe OutOfMemoryError reproducers. Every mode has a hard ceiling so it cannot take down the machine.
 *
 * Usage:
 *   java -Xmx64m OomDemo heap      -> "java.lang.OutOfMemoryError: Java heap space"
 *   java OomDemo threads           -> thread creation until the cap; OS/JVM may throw
 *                                     "unable to create native thread" on constrained hosts
 *   java OomDemo array             -> "Requested array size exceeds VM limit"
 *
 * Metaspace OOM ("Metaspace") needs class generation; reproduce it with:
 *   java -XX:MaxMetaspaceSize=32m -cp <your-app-that-generates-classes> ...
 * (Not included here to keep this demo free of bytecode generators.)
 */
public class OomDemo {

    static final int MAX_HEAP_MB = 512;   // ceiling so "heap" mode never exhausts the host
    static final int MAX_THREADS = 2_000; // ceiling for "threads" mode

    public static void main(String[] args) throws InterruptedException {
        String mode = args.length > 0 ? args[0] : "heap";
        switch (mode) {
            case "heap":
                heap();
                break;
            case "threads":
                threads();
                break;
            case "array":
                hugeArray();
                break;
            default:
                System.out.println("usage: OomDemo heap | threads | array");
        }
    }

    static void heap() {
        List<byte[]> retained = new ArrayList<>();
        int mb = 0;
        try {
            while (mb < MAX_HEAP_MB) {
                retained.add(new byte[1 << 20]);   // 1 MB, retained => live set grows
                mb++;
            }
            System.out.println("No OOM; reached cap of " + mb + " MB. Re-run with -Xmx64m to observe OOM.");
        } catch (OutOfMemoryError e) {
            System.out.println("OOM after ~" + mb + " MB: " + e.getMessage());
        } finally {
            retained.clear();
        }
    }

    static void threads() throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        List<Thread> started = new ArrayList<>();
        try {
            for (int i = 0; i < MAX_THREADS; i++) {
                Thread t = new Thread(() -> {
                    try {
                        release.await();
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                });
                t.setDaemon(true);
                t.start();
                started.add(t);
            }
            System.out.println("Started " + started.size() + " parked threads (no OOM).");
        } catch (OutOfMemoryError e) {
            System.out.println("OOM after " + started.size() + " threads: " + e.getMessage());
        } finally {
            release.countDown();
            for (Thread t : started) {
                t.join(1_000);
            }
        }
    }

    static void hugeArray() {
        try {
            // Integer.MAX_VALUE elements exceeds the HotSpot array length limit; fails immediately, no zeroing.
            int[] big = new int[Integer.MAX_VALUE];
            System.out.println("allocated " + big.length);
        } catch (OutOfMemoryError e) {
            System.out.println("OOM: " + e.getMessage());
        }
    }
}
