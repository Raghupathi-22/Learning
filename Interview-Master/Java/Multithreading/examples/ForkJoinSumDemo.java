import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;

/**
 * Parallel sum with RecursiveTask and work stealing in the common pool.
 * Run: java ForkJoinSumDemo
 */
public class ForkJoinSumDemo {

    static class SumTask extends RecursiveTask<Long> {
        private static final int THRESHOLD = 10_000;
        private final long[] data;
        private final int from, to;

        SumTask(long[] data, int from, int to) {
            this.data = data;
            this.from = from;
            this.to = to;
        }

        @Override
        protected Long compute() {
            if (to - from <= THRESHOLD) {               // small enough: compute sequentially
                long s = 0;
                for (int i = from; i < to; i++) s += data[i];
                return s;
            }
            int mid = (from + to) >>> 1;
            SumTask left = new SumTask(data, from, mid);
            SumTask right = new SumTask(data, mid, to);
            left.fork();                                // push left onto this worker's deque
            long r = right.compute();                   // work on right directly
            return left.join() + r;                     // join may steal/pop left
        }
    }

    public static void main(String[] args) {
        long[] data = new long[10_000_000];
        for (int i = 0; i < data.length; i++) data[i] = i % 100;

        long expected = 0;
        for (long v : data) expected += v;

        ForkJoinPool pool = ForkJoinPool.commonPool();
        long t0 = System.nanoTime();
        long result = pool.invoke(new SumTask(data, 0, data.length));
        System.out.printf("parallel=%d expected=%d parallelism=%d time=%d ms%n",
                result, expected, pool.getParallelism(), (System.nanoTime() - t0) / 1_000_000);
    }
}
