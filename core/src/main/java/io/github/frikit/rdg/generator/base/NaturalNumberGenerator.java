/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.base;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.HashSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Generates random natural numbers (non-negative integers).
 *
 * <p>Default range: [0, {@code Integer.MAX_VALUE}) — all non-negative 32-bit integers.
 *
 * <p>Supports value exclusion via {@link #excluding(int...)} to prevent specific values
 * from being generated:
 *
 * <pre>{@code
 *   int natural     = new NaturalNumberGenerator().generate();           // [0, Integer.MAX_VALUE)
 *   int zeroToHun   = new NaturalNumberGenerator(0, 100).generate();     // [0, 100)
 *   int noFive      = new NaturalNumberGenerator(0, 10).excluding(5).generate();
 *   int noMultiple  = new NaturalNumberGenerator(0, 20).excluding(5, 10, 15).generate();
 * }</pre>
 *
 * <p><strong>Exclusion behavior:</strong>
 * <ul>
 *   <li>Excluded values are never generated, even if in range</li>
 *   <li>Exclusions outside the range are silently ignored</li>
 *   <li>Throws {@link IllegalStateException} if all possible values are excluded</li>
 *   <li>Uses retry logic with max attempts to prevent infinite loops</li>
 * </ul>
 */
public final class NaturalNumberGenerator extends AbstractBoundedGenerator<Integer> {

    private static final int MAX_RETRY_ATTEMPTS = 10000;

    private final Set<Integer> excludedValues;
    /**
     * Most recent seed from the configuration or {@link #reseed(long)}; {@code null} when unseeded.
     */
    private @Nullable Long seed;
    /** Configuration whose random source an unseeded generator with exclusions keeps; may be {@code null}. */
    private final @Nullable GeneratorConfig config;

    public NaturalNumberGenerator() {
        super(0, Integer.MAX_VALUE);
        this.excludedValues = new HashSet<>();
        this.config = null;
    }

    public NaturalNumberGenerator(int min, int max) {
        super(min, max);
        this.excludedValues = new HashSet<>();
        this.config = null;
    }

    /**
     * Creates a generator over the default range using the configuration's random source.
     *
     * @param config generator configuration; must not be {@code null}
     */
    public NaturalNumberGenerator(GeneratorConfig config) {
        this(0, Integer.MAX_VALUE, config);
    }

    /**
     * Creates a generator over {@code [min, max)} using the configuration's random source, which
     * {@link #excluding(int...)} keeps.
     *
     * @param min    lower bound (inclusive)
     * @param max    upper bound (exclusive)
     * @param config generator configuration; must not be {@code null}
     */
    public NaturalNumberGenerator(int min, int max, GeneratorConfig config) {
        this(min, max, config, new HashSet<>());
    }

    private NaturalNumberGenerator(int min, int max, @Nullable Long seed, Set<Integer> excludedValues) {
        super(min, max);
        this.excludedValues = excludedValues;
        this.config = null;
        if (seed != null) {
            reseed(seed);
        }
    }

    private NaturalNumberGenerator(int min, int max, GeneratorConfig config, Set<Integer> excludedValues) {
        super(min, max, config);
        this.excludedValues = excludedValues;
        this.seed = config.getSeed().isPresent() ? config.getSeed().getAsLong() : null;
        this.config = config;
    }

    /**
     * Exclude specific values from generation.
     *
     * <p>Returns a new generator with the exclusion list applied. The original generator
     * is not modified.
     *
     * <p>The new generator keeps this generator's seed: it is seeded with the configuration seed or,
     * after {@link #reseed(long)}, with the most recent reseed value, and starts from that seed's
     * initial state, whatever this generator has drawn. A generator created from an unseeded
     * configuration keeps that configuration's random source, so a caller-owned
     * {@link java.util.Random} is shared with this generator; any other unseeded generator produces
     * an unseeded generator with exclusions.
     *
     * @param values values to exclude (can be outside range, will be ignored)
     * @return new generator with exclusions
     */
    public NaturalNumberGenerator excluding(int... values) {
        Set<Integer> newExclusions = new HashSet<>(this.excludedValues);
        for (int value : values) {
            newExclusions.add(value);
        }
        if (seed == null && config != null) {
            return new NaturalNumberGenerator(getMin(), getMax(), config, newExclusions);
        }
        return new NaturalNumberGenerator(getMin(), getMax(), seed, newExclusions);
    }

    /**
     * Reseeds this generator and records the seed for {@link #excluding(int...)}.
     *
     * @param seed new seed
     */
    @Override
    public void reseed(long seed) {
        super.reseed(seed);
        this.seed = seed;
    }

    /**
     * Generate a natural number in the half-open range [{@code min}, {@code max}).
     *
     * <p>Excluded values within the range will be skipped.
     *
     * @throws IllegalArgumentException if {@code min >= max}
     * @throws IllegalStateException    if all values in range are excluded
     */
    @Override
    public Integer generate(Integer min, Integer max) {
        validate(min, max);

        // If no exclusions, use simple generation
        if (excludedValues.isEmpty()) {
            return random.nextInt(min, max);
        }

        // Count how many values in range are excluded
        long rangeSize = (long) max - min;
        long excludedInRange =
                excludedValues.stream().filter(v -> v >= min && v < max).count();

        if (excludedInRange >= rangeSize) {
            throw new IllegalStateException("All values in range [" + min + ", " + max + ") are excluded");
        }

        // Generate with retry for excluded values
        int attempts = 0;
        while (attempts < MAX_RETRY_ATTEMPTS) {
            int value = random.nextInt(min, max);
            if (!excludedValues.contains(value)) {
                return value;
            }
            attempts++;
        }

        throw new IllegalStateException(
                "Failed to generate non-excluded value after " + MAX_RETRY_ATTEMPTS + " attempts");
    }
}
