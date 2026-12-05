/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.datetime;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Seedable;
import java.time.Year;
import java.util.Objects;
import java.util.Random;

/**
 * Generates random {@link Year} values.
 */
public final class YearGenerator implements Generator<Year>, Seedable {

    private static final int DEFAULT_MIN_YEAR = 1970;
    private static final int DEFAULT_MAX_YEAR = 2100;

    private final Random random;
    private final int minYear;
    private final int maxYear;

    public YearGenerator() {
        this(DEFAULT_MIN_YEAR, DEFAULT_MAX_YEAR, GeneratorConfig.defaults());
    }

    public YearGenerator(GeneratorConfig config) {
        this(DEFAULT_MIN_YEAR, DEFAULT_MAX_YEAR, config);
    }

    /**
     * Creates a year generator over {@code [minYear, maxYear]}; unlike the numeric generators, both
     * bounds are inclusive.
     *
     * @param minYear lowest year (inclusive)
     * @param maxYear highest year (inclusive)
     * @throws IllegalArgumentException if {@code minYear > maxYear}
     */
    public YearGenerator(int minYear, int maxYear) {
        this(minYear, maxYear, GeneratorConfig.defaults());
    }

    /**
     * Creates a year generator over {@code [minYear, maxYear]} using the configuration's random
     * source.
     *
     * @param minYear lowest year (inclusive), from {@link Year#MIN_VALUE} to {@link Year#MAX_VALUE}
     * @param maxYear highest year (inclusive), from {@code minYear} to {@link Year#MAX_VALUE}
     * @param config  generator configuration; must not be {@code null}
     * @throws IllegalArgumentException if {@code minYear > maxYear}, or either is a year {@link Year} cannot
     *                                  represent
     */
    public YearGenerator(int minYear, int maxYear, GeneratorConfig config) {
        if (minYear > maxYear) {
            throw new IllegalArgumentException("minYear must be <= maxYear");
        }
        if (minYear < Year.MIN_VALUE || maxYear > Year.MAX_VALUE) {
            throw new IllegalArgumentException("minYear and maxYear must be between " + Year.MIN_VALUE + " and "
                    + Year.MAX_VALUE + ", got: [" + minYear + ", " + maxYear + "]");
        }
        this.minYear = minYear;
        this.maxYear = maxYear;
        this.random = Objects.requireNonNull(config, "config must not be null").createRandom();
    }

    @Override
    public Year generate() {
        return Year.of(random.nextInt(minYear, maxYear + 1));
    }

    @Override
    public void reseed(long seed) {
        random.setSeed(seed);
    }
}
