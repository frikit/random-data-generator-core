/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.base;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Generates random prime numbers within a specified range.
 *
 * <p>Uses a segmented Sieve of Eratosthenes to compute the primes of the range once, then
 * randomly selects from that set.
 *
 * <p>Default range: [2, 1000) — primes less than 1000.
 *
 * <pre>{@code
 *   int prime = new PrimeGenerator().generate();              // [2, 1000)
 *   int small = new PrimeGenerator(2, 100).generate();        // primes < 100
 *   int large = new PrimeGenerator(1000, 10000).generate();   // primes in [1000, 10000)
 * }</pre>
 *
 * <p><strong>Performance note:</strong> The sieve is computed once during construction, in time
 * about O(w log log max) and memory O(w + sqrt(max)), where w = max - min, plus a list of the primes
 * found. Subsequent {@link #generate()} calls are O(1) (random selection from the precomputed list).
 * {@link #generate(Integer, Integer)} with a range inside the constructor's selects from that list
 * too; a range that reaches outside it is sieved on every call, at the same cost as construction.
 *
 * <p><strong>Note:</strong> Construction throws {@link IllegalStateException} if no primes
 * exist in the specified range.
 */
public final class PrimeGenerator extends AbstractBoundedGenerator<Integer> {

    private final List<Integer> primes;

    public PrimeGenerator() {
        super(2, 1000);
        this.primes = computePrimesInRange(2, 1000);
        validatePrimes();
    }

    public PrimeGenerator(int min, int max) {
        super(min, max);
        validate(min, max);
        this.primes = computePrimesInRange(min, max);
        validatePrimes();
    }

    /**
     * Creates a generator over the default range {@code [2, 1000)} using the configuration's
     * random source.
     *
     * @param config generator configuration; must not be {@code null}
     */
    public PrimeGenerator(GeneratorConfig config) {
        this(2, 1000, config);
    }

    /**
     * Creates a generator over {@code [min, max)} using the configuration's random source.
     *
     * @param min    lower bound (inclusive)
     * @param max    upper bound (exclusive)
     * @param config generator configuration; must not be {@code null}
     * @throws IllegalStateException if no prime exists in the range
     */
    public PrimeGenerator(int min, int max, GeneratorConfig config) {
        super(min, max, config);
        validate(min, max);
        this.primes = computePrimesInRange(min, max);
        validatePrimes();
    }

    /**
     * Compute all prime numbers in the range [min, max) with a segmented Sieve of Eratosthenes: the
     * primes up to {@code sqrt(max - 1)} cross out their multiples in an array as long as the range.
     *
     * @param min lower bound (inclusive)
     * @param max upper bound (exclusive)
     * @return list of primes in range, in ascending order
     */
    private static List<Integer> computePrimesInRange(int min, int max) {
        int low = Math.max(2, min);
        List<Integer> primes = new ArrayList<>();
        if (low >= max) {
            return primes; // No primes below 2
        }
        int root = (int) Math.sqrt(max - 1.0);
        boolean[] smallComposite = new boolean[root + 1];
        boolean[] composite = new boolean[max - low];
        for (int p = 2; p <= root; p++) {
            if (smallComposite[p]) {
                continue;
            }
            for (int q = p * p; q <= root; q += p) {
                smallComposite[q] = true;
            }
            long first = Math.max((long) p * p, ((low + (long) p - 1) / p) * p);
            for (long q = first; q < max; q += p) {
                composite[(int) (q - low)] = true;
            }
        }
        for (int i = 0; i < composite.length; i++) {
            if (!composite[i]) {
                primes.add(low + i);
            }
        }
        return primes;
    }

    private void validatePrimes() {
        if (primes.isEmpty()) {
            throw noPrimes(getMin(), getMax());
        }
    }

    private static IllegalStateException noPrimes(int min, int max) {
        return new IllegalStateException("No prime numbers exist in range [" + min + ", " + max + ")");
    }

    /** The index of the first prime of {@code sorted} that is at least {@code value}. */
    private static int firstIndexAtLeast(List<Integer> sorted, int value) {
        int found = Collections.binarySearch(sorted, value);
        return found >= 0 ? found : -found - 1;
    }

    /**
     * Generate a random prime number in the configured range.
     *
     * @return a prime number
     */
    @Override
    public Integer generate() {
        return generate(getMin(), getMax());
    }

    /**
     * Generate a random prime number in the specified range [{@code min}, {@code max}).
     *
     * <p>Each prime of the range is equally likely, and one value is drawn from the random source.
     * A range inside the one given at construction selects from the precomputed list; any other
     * range is sieved on each call, in time and memory proportional to {@code max - min}.
     *
     * @param min lower bound (inclusive)
     * @param max upper bound (exclusive)
     * @return a prime number in the range
     * @throws IllegalArgumentException if {@code min >= max}
     * @throws IllegalStateException    if no prime exists in the range
     */
    @Override
    public Integer generate(Integer min, Integer max) {
        validate(min, max);
        if (min >= getMin() && max <= getMax()) {
            int from = firstIndexAtLeast(primes, min);
            int to = firstIndexAtLeast(primes, max);
            if (from == to) {
                throw noPrimes(min, max);
            }
            return primes.get(from + random.nextInt(to - from));
        }
        List<Integer> inRange = computePrimesInRange(min, max);
        if (inRange.isEmpty()) {
            throw noPrimes(min, max);
        }
        return inRange.get(random.nextInt(inRange.size()));
    }

    /**
     * Get the count of prime numbers in the configured range.
     *
     * @return number of primes available for generation
     */
    public int getPrimeCount() {
        return primes.size();
    }
}
