/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.datetime;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Seedable;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Random;

/**
 * Generates random {@link Timestamp} values.
 */
public final class SqlTimestampGenerator implements Generator<Timestamp>, Seedable {

    private static final LocalDate DEFAULT_MIN = LocalDate.of(1970, 1, 1);
    private static final LocalDate DEFAULT_MAX = LocalDate.of(2100, 12, 31);

    private final Random random;
    private final long minMillis;
    private final long maxExclusiveMillis;

    public SqlTimestampGenerator() {
        this(GeneratorConfig.defaults());
    }

    public SqlTimestampGenerator(GeneratorConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        this.random = config.createRandom();
        this.minMillis = startMillis(DEFAULT_MIN, DEFAULT_MIN, DEFAULT_MAX);
        this.maxExclusiveMillis = startMillis(DEFAULT_MAX.plusDays(1), DEFAULT_MIN, DEFAULT_MAX);
    }

    /**
     * Creates a generator of instants on the days from {@code min} to {@code max}, both inclusive, in UTC,
     * with an unseeded random source; {@link #reseed(long)} makes its values repeat.
     *
     * <p>Every millisecond of the range must be a {@code long} of epoch milliseconds, which holds the days
     * from {@code -292275055-05-17} to {@code +292278994-08-16}.
     *
     * @param min first day (inclusive); must not be {@code null}
     * @param max last day (inclusive); must not be {@code null} or before {@code min}
     * @throws NullPointerException     if {@code min} or {@code max} is {@code null}
     * @throws IllegalArgumentException if {@code min} is after {@code max}, or the range holds a day outside
     *                                  the epoch milliseconds that a {@code long} can hold
     */
    public SqlTimestampGenerator(LocalDate min, LocalDate max) {
        this.random = new Random();
        Objects.requireNonNull(min, "min must not be null");
        Objects.requireNonNull(max, "max must not be null");
        if (min.isAfter(max)) {
            throw new IllegalArgumentException("min must be <= max");
        }
        this.minMillis = startMillis(min, min, max);
        if (max.equals(LocalDate.MAX)) {
            throw outsideMillis(min, max);
        }
        this.maxExclusiveMillis = startMillis(max.plusDays(1), min, max);
    }

    @Override
    public Timestamp generate() {
        // The origin/bound form draws exactly like lo + nextLong(hiExclusive - lo) whenever that width
        // fits in a long, and still samples uniformly when it does not.
        return new Timestamp(random.nextLong(minMillis, maxExclusiveMillis));
    }

    /**
     * The epoch milliseconds of the start of {@code day} in UTC, or a failure that names the range.
     */
    private static long startMillis(LocalDate day, LocalDate min, LocalDate max) {
        try {
            return day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        } catch (ArithmeticException overflow) {
            throw outsideMillis(min, max);
        }
    }

    private static IllegalArgumentException outsideMillis(LocalDate min, LocalDate max) {
        return new IllegalArgumentException(
                "[" + min + ", " + max + "] holds days outside the epoch milliseconds that a long can hold");
    }

    /**
     * Reseeds this generator's owned random source for deterministic replay.
     */
    @Override
    public void reseed(long seed) {
        random.setSeed(seed);
    }
}
