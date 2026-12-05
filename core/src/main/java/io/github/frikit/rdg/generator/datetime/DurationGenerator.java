/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.datetime;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import java.time.Duration;
import java.util.Objects;
import java.util.Random;

/**
 * Generates random {@link Duration} values.
 */
public final class DurationGenerator implements Generator<Duration> {

    private static final long DEFAULT_MIN_SECONDS = 1;
    private static final long DEFAULT_MAX_SECONDS = 31_536_000L; // 365 days

    private final Random random;

    public DurationGenerator() {
        this(GeneratorConfig.defaults());
    }

    public DurationGenerator(GeneratorConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        this.random = config.createRandom();
    }

    @Override
    public Duration generate() {
        return betweenSeconds(DEFAULT_MIN_SECONDS, DEFAULT_MAX_SECONDS);
    }

    /**
     * Generates a duration of whole seconds sampled from an inclusive range bounded by two {@link Duration} values.
     *
     * <p>Sampling is at second precision. A bound with a fraction of a second is first rounded inward, the
     * lower bound up and the upper bound down to a whole second, so the duration never leaves
     * {@code [min, max]}: {@code between(1.5 s, 3.9 s)} gives 2 or 3 seconds.
     *
     * @param min the shortest duration; must not be {@code null} or negative
     * @param max the longest duration; must not be {@code null} or shorter than {@code min}
     * @return a duration of whole seconds; never {@code null}
     * @throws NullPointerException     if {@code min} or {@code max} is {@code null}
     * @throws IllegalArgumentException if {@code min} is negative, {@code max} is shorter than {@code min}, or
     *                                  no whole second lies between them, as in {@code [1.5 s, 1.9 s]}
     */
    public Duration between(Duration min, Duration max) {
        Objects.requireNonNull(min, "min must not be null");
        Objects.requireNonNull(max, "max must not be null");
        if (min.isNegative()) {
            throw new IllegalArgumentException("min must be >= 0, got: " + min);
        }
        if (max.compareTo(min) < 0) {
            throw new IllegalArgumentException("max must be >= min, got: " + max + " < " + min);
        }
        // Both are non-negative, so the seconds of max are max rounded down.
        long maxSeconds = max.getSeconds();
        boolean fractionalMin = min.getNano() != 0;
        // A fractional min rounds up to the next second, which must still be at most maxSeconds. Checking
        // before adding one also keeps the addition from overflowing at Long.MAX_VALUE seconds.
        if (fractionalMin && min.getSeconds() >= maxSeconds) {
            throw new IllegalArgumentException("[" + min + ", " + max + "] holds no whole second");
        }
        long minSeconds = fractionalMin ? min.getSeconds() + 1 : min.getSeconds();
        return betweenSeconds(minSeconds, maxSeconds);
    }

    /**
     * Generates a duration with seconds sampled from an inclusive range.
     */
    public Duration betweenSeconds(long minSeconds, long maxSeconds) {
        if (minSeconds < 0) {
            throw new IllegalArgumentException("minSeconds must be >= 0, got: " + minSeconds);
        }
        if (maxSeconds < minSeconds) {
            throw new IllegalArgumentException(
                    "maxSeconds must be >= minSeconds, got: " + maxSeconds + " < " + minSeconds);
        }
        if (maxSeconds == minSeconds) {
            return Duration.ofSeconds(minSeconds);
        }
        long width = maxSeconds - minSeconds;
        // With minSeconds >= 0 the width never overflows; only the inclusive bound width + 1 can,
        // and only for the full range [0, Long.MAX_VALUE], whose 2^63 values an unsigned shift of
        // one random long covers uniformly.
        long sample = width == Long.MAX_VALUE ? random.nextLong() >>> 1 : minSeconds + random.nextLong(width + 1);
        return Duration.ofSeconds(sample);
    }
}
