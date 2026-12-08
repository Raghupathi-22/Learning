// Java 17 - Enhanced pseudo-random number generators (JEP 356, Java 17)
// Compile: javac --release 17 EnhancedPseudoRandomExample.java
// Run:     java EnhancedPseudoRandomExample

import java.util.List;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

public class EnhancedPseudoRandomExample {

    // Business logic depends on the RandomGenerator interface, not on a concrete algorithm.
    static List<Integer> rollDice(RandomGenerator rng, int count) {
        return rng.ints(count, 1, 7).boxed().toList();
    }

    public static void main(String[] args) {
        // 1. Default generator chosen by the platform (algorithm is not guaranteed to be stable).
        RandomGenerator defaults = RandomGenerator.getDefault();
        System.out.println("default dice: " + rollDice(defaults, 5));

        // 2. Named algorithm, e.g. a fast, high-quality generator from the JEP 356 catalogue.
        RandomGenerator fast = RandomGenerator.of("L64X128MixRandom");
        System.out.println("L64X128MixRandom dice: " + rollDice(fast, 5));

        // 3. Reproducible sequences for tests/simulations: same seed -> same sequence.
        RandomGeneratorFactory<RandomGenerator> factory = RandomGeneratorFactory.of("Xoshiro256PlusPlus");
        RandomGenerator seeded1 = factory.create(42L);
        RandomGenerator seeded2 = factory.create(42L);
        System.out.println("seeded sequences equal: "
                + rollDice(seeded1, 10).equals(rollDice(seeded2, 10)));

        // 4. Splittable generators: derive independent streams for parallel work.
        RandomGenerator.SplittableGenerator splittable = RandomGenerator.SplittableGenerator.of("SplittableRandom");
        RandomGenerator.SplittableGenerator child = splittable.split();
        System.out.println("split child produces: " + child.nextInt(100));

        // 5. Distribution helpers provided as default methods on RandomGenerator.
        System.out.printf("gaussian sample: %.4f%n", fast.nextGaussian());
        System.out.printf("exponential sample: %.4f%n", fast.nextExponential());

        // 6. Discover available algorithms and their properties.
        System.out.println("sample of available algorithms:");
        RandomGeneratorFactory.all()
                .map(RandomGeneratorFactory::name)
                .sorted()
                .limit(6)
                .forEach(name -> System.out.println("  " + name));
    }
}
