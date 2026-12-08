import java.io.Closeable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Five classic leak patterns, each with a bounded "leaky" and "fixed" variant.
 * Everything is capped (tens of MB max) so the demo is safe to run.
 *
 * Run: javac --release 17 MemoryLeakDemo.java && java -Xmx256m MemoryLeakDemo
 */
public class MemoryLeakDemo {

    // Pattern 1: static collection that only grows
    static final List<byte[]> STATIC_LEAKY = new ArrayList<>();

    // Pattern 2: ThreadLocal value left behind on a pooled thread
    static final ThreadLocal<byte[]> REQUEST_BUFFER = new ThreadLocal<>();

    // Pattern 3: listener registry with no unsubscribe path
    interface Listener {
        void onEvent(String event);
    }

    static final List<Listener> LISTENERS = new ArrayList<>();

    // Pattern 4: resources that are never closed
    static int openResources = 0;

    static final class Resource implements Closeable {
        private final byte[] buffer = new byte[4096];

        Resource() {
            openResources++;
        }

        @Override
        public void close() {
            openResources--;
        }
    }

    // Fixed pattern 1: bounded LRU cache
    static final class BoundedCache extends LinkedHashMap<Integer, byte[]> {
        private final int max;

        BoundedCache(int max) {
            super(16, 0.75f, true);
            this.max = max;
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, byte[]> eldest) {
            return size() > max;
        }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("== 1. Static collection ==");
        for (int i = 0; i < 10_000; i++) {
            STATIC_LEAKY.add(new byte[1024]);
        }
        System.out.println("leaky entries: " + STATIC_LEAKY.size() + " (never removed => leak)");
        BoundedCache bounded = new BoundedCache(100);
        for (int i = 0; i < 10_000; i++) {
            bounded.put(i, new byte[1024]);
        }
        System.out.println("bounded cache entries: " + bounded.size());
        STATIC_LEAKY.clear();

        System.out.println("\n== 2. ThreadLocal on pooled thread ==");
        ExecutorService pool = Executors.newFixedThreadPool(1);
        try {
            AtomicReference<WeakReference<byte[]>> leakedRef = new AtomicReference<>();
            pool.submit(() -> {
                byte[] buf = new byte[10 << 20];
                REQUEST_BUFFER.set(buf);            // BUG: never removed
                leakedRef.set(new WeakReference<>(buf));
                return null;
            }).get();
            System.gc();
            Thread.sleep(100);
            System.out.println("buffer still reachable after GC (leak): " + (leakedRef.get().get() != null));

            AtomicReference<WeakReference<byte[]>> fixedRef = new AtomicReference<>();
            pool.submit(() -> {
                try {
                    byte[] buf = new byte[10 << 20];
                    REQUEST_BUFFER.set(buf);
                    fixedRef.set(new WeakReference<>(buf));
                } finally {
                    REQUEST_BUFFER.remove();        // FIX: always remove in finally
                }
                return null;
            }).get();
            System.gc();
            Thread.sleep(100);
            System.out.println("buffer still reachable after GC (fixed): " + (fixedRef.get().get() != null));
        } finally {
            pool.shutdown();
        }

        System.out.println("\n== 3. Listener registry ==");
        for (int i = 0; i < 1_000; i++) {
            final byte[] heavy = new byte[1024];
            LISTENERS.add(event -> System.out.print(heavy.length > 0 ? "" : event));
        }
        System.out.println("listeners registered (leak if never removed): " + LISTENERS.size());
        Listener first = LISTENERS.get(0);
        LISTENERS.remove(first);
        System.out.println("after explicit unsubscribe: " + LISTENERS.size());
        LISTENERS.clear();

        System.out.println("\n== 4. Unclosed resources ==");
        for (int i = 0; i < 1_000; i++) {
            new Resource();                          // BUG: never closed
        }
        System.out.println("open resources (leaky): " + openResources);
        openResources = 0;
        for (int i = 0; i < 1_000; i++) {
            try (Resource r = new Resource()) {      // FIX: try-with-resources
                // use r
            }
        }
        System.out.println("open resources after fixed loop: " + openResources);

        System.out.println("\n== 5. Lambda capturing a whole object instead of a field ==");
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 1_000; i++) {
            Resource heavyContext = new Resource();
            String label = "task-" + i;
            // BUG: captures heavyContext (4 KB buffer) just to read a String
            tasks.add(() -> System.out.print(heavyContext == null ? "" : ""));
            // FIX: copy only what is needed; the Resource can be collected
            tasks.add(() -> System.out.print(label.isEmpty() ? "" : ""));
            heavyContext.close();
        }
        System.out.println("tasks queued: " + tasks.size() + " (prefer capturing only what is needed)");
        openResources = 0;
        System.out.println("\nDone. Use jcmd <pid> GC.class_histogram or a heap dump to see the leaked objects.");
    }
}
