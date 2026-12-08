import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Java 8 parallel streams: fork/join splitting over the common ForkJoinPool.
 * Parallelism pays off for CPU-bound, large, splittable sources with cheap per-element work.
 */
public class ParallelStreamExample {

    public static void main(String[] args) throws Exception {
        simpleExample();
        intermediateExample();
        productionExample();
        interviewExample();
        performanceExample();
    }

    public static void simpleExample() {
        System.out.println("== simpleExample ==");
        long sum = IntStream.rangeClosed(1, 1_000_000).parallel().asLongStream().sum();
        System.out.println("Parallel sum 1..1e6 = " + sum);
        System.out.println("Common pool parallelism = " + ForkJoinPool.getCommonPoolParallelism());
    }

    public static void intermediateExample() {
        System.out.println("== intermediateExample ==");
        // map + reduce: the reduction operator must be associative so partial results can be combined
        int sumOfSquares = IntStream.rangeClosed(1, 100).parallel()
                .map(n -> n * n)
                .reduce(0, Integer::sum);
        System.out.println("Sum of squares 1..100 = " + sumOfSquares);

        // forEach on a parallel stream is unordered; forEachOrdered preserves encounter order
        List<Integer> ordered = Collections.synchronizedList(new ArrayList<>());
        IntStream.range(0, 5).parallel().forEachOrdered(ordered::add);
        System.out.println("forEachOrdered: " + ordered);

        // collect() gives each thread its own partial container and merges them safely
        List<Integer> evens = IntStream.range(0, 20).parallel()
                .filter(n -> n % 2 == 0)
                .boxed()
                .collect(Collectors.toList());
        System.out.println("Evens (order preserved by collect): " + evens);
    }

    public static void productionExample() throws Exception {
        System.out.println("== productionExample ==");
        // Run a parallel stream on a dedicated ForkJoinPool so it does not starve the common pool
        ForkJoinPool custom = new ForkJoinPool(4);
        try {
            long count = custom.submit(() ->
                    IntStream.range(0, 100_000).parallel().filter(n -> n % 7 == 0).count()).get();
            System.out.println("Multiples of 7 below 100000 (custom pool) = " + count);
        } finally {
            custom.shutdown();
        }
    }

    public static void interviewExample() {
        System.out.println("== interviewExample ==");
        // Caveat: blocking I/O inside a parallel stream blocks common-pool threads for ALL callers.
        // Caveat: shared mutable state inside the pipeline causes races (e.g. a plain ArrayList.add).
        // Correct approach: let collect() build partial results per thread.
        List<Integer> safe = IntStream.range(0, 1_000).parallel().boxed().collect(Collectors.toList());
        System.out.println("Collected size via collect(): " + safe.size());
        System.out.println("Parallel pipelines are only as safe as their side effects are free of shared state.");
    }

    public static void performanceExample() {
        System.out.println("== performanceExample ==");
        long start = System.nanoTime();
        long seq = IntStream.range(0, 5_000_000).mapToLong(n -> (long) n * n).sum();
        long seqMs = (System.nanoTime() - start) / 1_000_000;

        start = System.nanoTime();
        long par = IntStream.range(0, 5_000_000).parallel().mapToLong(n -> (long) n * n).sum();
        long parMs = (System.nanoTime() - start) / 1_000_000;

        System.out.println("sequential=" + seq + " (~" + seqMs + "ms), parallel=" + par + " (~" + parMs + "ms)");
        System.out.println("Indicative only: small inputs are often slower in parallel; benchmark with JMH.");
    }
}
