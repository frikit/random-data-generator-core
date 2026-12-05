/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.base;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.Random;

/**
 * Generates random {@link BigDecimal} values.
 *
 * <p>Default range: [0, 1&nbsp;000&nbsp;000] with scale 2 (i.e. two decimal places).
 *
 * <p>Both bounds are inclusive, unlike the half-open ranges of the primitive number generators. Every
 * value has exactly the scale's decimal places and lies inside the bounds. A bound with more decimal
 * places than the scale is rounded into the range, {@code min} up and {@code max} down, so
 * [0.005, 0.035] at scale 2 gives 0.01, 0.02 or 0.03; a range that holds no value of the scale, such as
 * [1.001, 1.009] at scale 2, is rejected.
 *
 * <pre>{@code
 *   BigDecimal price  = new BigDecimalGenerator().generate();           // 0.00 – 1000000.00
 *   BigDecimal amount = new BigDecimalGenerator(
 *                           new BigDecimal("0.01"),
 *                           new BigDecimal("9.99")).generate();
 * }</pre>
 */
public final class BigDecimalGenerator implements Generator<BigDecimal> {

    private static final BigDecimal DEFAULT_MIN = BigDecimal.ZERO;
    private static final BigDecimal DEFAULT_MAX = new BigDecimal("1000000");
    private static final int DEFAULT_SCALE = 2;

    private final int scale;
    private final long originInclusive;
    private final long boundExclusive;
    private final Random random;

    /**
     * Default range [0, 1&nbsp;000&nbsp;000] with scale 2.
     */
    public BigDecimalGenerator() {
        this(DEFAULT_MIN, DEFAULT_MAX, DEFAULT_SCALE, new Random());
    }

    /**
     * Default range [0, 1&nbsp;000&nbsp;000] with scale 2, using the configuration's random source.
     *
     * @param config generator configuration; must not be {@code null}
     */
    public BigDecimalGenerator(GeneratorConfig config) {
        this(DEFAULT_MIN, DEFAULT_MAX, DEFAULT_SCALE, config);
    }

    /**
     * Custom range with default scale 2.
     *
     * @param min lower bound (inclusive); must not be {@code null} and must be &lt; {@code max}
     * @param max upper bound (inclusive); must not be {@code null} and must be &gt; {@code min}
     * @throws IllegalArgumentException if {@code min >= max}, or no value with two decimal places lies in
     *     [{@code min}, {@code max}]
     */
    public BigDecimalGenerator(BigDecimal min, BigDecimal max) {
        this(min, max, DEFAULT_SCALE, new Random());
    }

    /**
     * Custom range and scale.
     *
     * @param min   lower bound (inclusive)
     * @param max   upper bound (inclusive)
     * @param scale number of decimal places (must be &gt;= 0)
     * @throws IllegalArgumentException if {@code min >= max}, {@code scale} is negative, or no value with
     *     {@code scale} decimal places lies in [{@code min}, {@code max}]
     */
    public BigDecimalGenerator(BigDecimal min, BigDecimal max, int scale) {
        this(min, max, scale, new Random());
    }

    /**
     * Custom range and scale using the configuration's random source.
     *
     * @param min    lower bound (inclusive)
     * @param max    upper bound (inclusive)
     * @param scale  number of decimal places (must be &gt;= 0)
     * @param config generator configuration; must not be {@code null}
     * @throws IllegalArgumentException if {@code min >= max}, {@code scale} is negative, or no value with
     *     {@code scale} decimal places lies in [{@code min}, {@code max}]
     */
    public BigDecimalGenerator(BigDecimal min, BigDecimal max, int scale, GeneratorConfig config) {
        this(
                min,
                max,
                scale,
                Objects.requireNonNull(config, "config must not be null").createRandom());
    }

    private BigDecimalGenerator(BigDecimal min, BigDecimal max, int scale, Random random) {
        Objects.requireNonNull(min, "min must not be null");
        Objects.requireNonNull(max, "max must not be null");
        if (min.compareTo(max) >= 0) {
            throw new IllegalArgumentException("min must be < max, got min=" + min + " max=" + max);
        }
        if (scale < 0) {
            throw new IllegalArgumentException("scale must be >= 0, was: " + scale);
        }
        this.scale = scale;
        // Pre-scale the bounds to the integer domain used by generate(), failing fast (at
        // construction) if either bound overflows long once scaled. A bound finer than the scale
        // is rounded into the range, so that no generated value lies outside it.
        long first = scaledBound(min, RoundingMode.CEILING);
        long last = scaledBound(max, RoundingMode.FLOOR);
        if (first > last) {
            throw new IllegalArgumentException(
                    "no value with " + scale + " decimal places lies in [" + min + ", " + max + "]");
        }
        this.originInclusive = first;
        this.boundExclusive = boundExclusive(last);
        this.random = random;
    }

    private long scaledBound(BigDecimal value, RoundingMode inward) {
        // setScale() rounds any precision finer than the configured scale toward the inside of the
        // range; longValueExact() then rejects only genuine magnitude overflow.
        try {
            return value.setScale(scale, inward).unscaledValue().longValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(
                    "bound " + value + " scaled by 10^" + scale + " exceeds the supported long range", e);
        }
    }

    private static long boundExclusive(long scaledMax) {
        try {
            return Math.addExact(scaledMax, 1L);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(
                    "max bound scaled by 10^scale is too close to Long.MAX_VALUE to represent an exclusive bound", e);
        }
    }

    /**
     * {@inheritDoc}
     *
     * <p>Scales both bounds by {@code 10^scale}, rounding a finer bound into the range, picks a uniform
     * random integer in that range, then converts back to a {@link BigDecimal} with the configured scale.
     *
     * @return a random {@link BigDecimal} in [min, max] with the configured scale; never {@code null}
     */
    @Override
    public BigDecimal generate() {
        long v = random.nextLong(originInclusive, boundExclusive);
        return BigDecimal.valueOf(v, scale);
    }
}
