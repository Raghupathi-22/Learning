/**
 * Two threads print 1..20 alternately: odd thread prints odds, even thread prints evens.
 * Implemented with wait/notifyAll on a shared monitor (guarded blocks).
 * Run: java OddEvenPrinter
 */
public class OddEvenPrinter {

    private static final int MAX = 20;
    private static final Object LOCK = new Object();
    private static int next = 1;

    public static void main(String[] args) throws InterruptedException {
        Thread odd = new Thread(() -> print(true), "odd");
        Thread even = new Thread(() -> print(false), "even");
        odd.start();
        even.start();
        odd.join();
        even.join();
        System.out.println();
    }

    private static void print(boolean isOdd) {
        synchronized (LOCK) {
            while (next <= MAX) {
                // guarded wait: re-check the condition after every wake-up (spurious wakeups)
                while (next <= MAX && (next % 2 == 1) != isOdd) {
                    try {
                        LOCK.wait();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (next <= MAX) {
                    System.out.print(next + " ");
                    next++;
                    LOCK.notifyAll();
                }
            }
        }
    }
}
