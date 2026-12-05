/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.datetime;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Seedable;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Generates random dates and date components.
 *
 * <p>This generator produces dates in various formats and provides methods
 * to generate individual date components like year, month, day, etc.
 *
 * <p><strong>Basic Usage:</strong>
 * <pre>{@code
 * DateGenerator gen = new DateGenerator();
 * LocalDate date = gen.generate();  // Random date
 * String dateStr = gen.generateString();  // "2078-05-27"
 * }</pre>
 *
 * <p><strong>Date Formatting:</strong>
 * <pre>{@code
 * DateGenerator gen = new DateGenerator();
 * String american = gen.generateAmerican();  // "05/27/2078" (MM/DD/YYYY)
 * String european = gen.generateEuropean();  // "27/05/2078" (DD/MM/YYYY)
 * }</pre>
 *
 * <p><strong>Date Components:</strong>
 * <pre>{@code
 * DateGenerator gen = new DateGenerator();
 * int year = gen.generateYear();        // Random year
 * int month = gen.generateMonth();      // 1-12
 * String monthName = gen.generateMonthName();  // "October"
 * }</pre>
 *
 * <p><strong>Timestamps:</strong>
 * <pre>{@code
 * DateGenerator gen = new DateGenerator();
 * long timestamp = gen.generateTimestamp();  // Unix timestamp in seconds, midnight UTC of a date
 * }</pre>
 *
 * <p><strong>Constrained Dates:</strong>
 * <pre>{@code
 * DateGenerator gen = new DateGenerator();
 * LocalDate date2020 = gen.generateWithYear(2020);  // Date in year 2020
 * LocalDate dateInMay = gen.generateWithMonth(5);   // Date in May
 * LocalDate date15th = gen.generateWithDay(15);     // Date on the 15th
 * }</pre>
 *
 * <p><strong>A Date Range:</strong>
 * <pre>{@code
 * DateGenerator gen = new DateGenerator(LocalDate.of(2023, 2, 1), LocalDate.of(2023, 2, 28));
 * LocalDate date = gen.generate();  // A day of February 2023
 * }</pre>
 * The range of {@link #DateGenerator(LocalDate, LocalDate)} applies to {@link #generate()} and to the
 * methods that give that date in another form: {@link #generateString()}, {@link #generateAmerican()},
 * {@link #generateEuropean()}, {@link #generateDateTime()}, {@link #generateDateTimeString()},
 * {@link #generateTimestamp()} and {@link #generateUnixTime()}. The other methods do not read it. Those
 * that take or give a component ({@link #generateWithYear(int)}, {@link #generateWithMonth(int)},
 * {@link #generateWithDay(int)}, {@link #generateYear()}, {@link #generateMonth()},
 * {@link #generateMonthName()}) draw from 1970 to 2100 as without a range, {@link #past()} and
 * {@link #future()} count from the clock's day, and {@link #between(LocalDate, LocalDate)} takes its own
 * bounds.
 *
 * <p><strong>Seeded Generation:</strong>
 * <pre>{@code
 * GeneratorConfig config = GeneratorConfig.builder().seed(12345L).build();
 * DateGenerator gen = new DateGenerator(config);
 * LocalDate date = gen.generate();  // Reproducible output
 * }</pre>
 *
 * <p><strong>Thread Safety:</strong>
 * This generator holds a single mutable PRNG. Concurrent calls are memory-safe but interleave the
 * random sequence (destroying reproducibility) and contend on the PRNG, so an instance is <em>not</em>
 * safe to share across threads. Confine one instance per thread, or wrap construction with
 * {@code Generators.threadLocal(...)} for deterministic concurrent use.
 *
 * @see TimeGenerator for time component generation
 */
public final class DateGenerator implements Generator<LocalDate>, Seedable {

    static {
        // Its reseed already leaves it as a new build with that seed would be: a seeded source is its only state.
        io.github.frikit.rdg.internal.Reseeding.register(DateGenerator.class, DateGenerator::reseed);
    }

    private static final int MIN_YEAR = 1970;
    private static final int MAX_YEAR = 2100;
    private final GeneratorConfig config;
    private final Random random;
    private final Clock clock;
    /**
     * Non-null only when constructed via the bounded constructor.
     */
    private final @org.jspecify.annotations.Nullable LocalDate rangeMin;

    private final @org.jspecify.annotations.Nullable LocalDate rangeMax;

    /**
     * Creates a date generator with default configuration.
     */
    public DateGenerator() {
        this(GeneratorConfig.defaults());
    }

    /**
     * Creates a date generator with the specified configuration.
     *
     * @param config the generator configuration; must not be {@code null}
     * @throws NullPointerException if {@code config} is {@code null}
     */
    public DateGenerator(GeneratorConfig config) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.random = config.createRandom();
        this.clock = config.getClock();
        this.rangeMin = null;
        this.rangeMax = null;
    }

    /**
     * Creates a date generator restricted to the given date range, with the default configuration and an
     * unseeded random source; {@link #reseed(long)} makes its dates repeat.
     *
     * <p>The range applies to {@link #generate()} and to the methods that give that date in another form;
     * the class description lists them, and the methods that do not read the range.
     *
     * @param min earliest date (inclusive); must not be {@code null}
     * @param max latest date (inclusive); must not be {@code null} or before {@code min}
     * @throws NullPointerException     if {@code min} or {@code max} is {@code null}
     * @throws IllegalArgumentException if {@code min} is after {@code max}
     */
    public DateGenerator(LocalDate min, LocalDate max) {
        Objects.requireNonNull(min, "min must not be null");
        Objects.requireNonNull(max, "max must not be null");
        if (min.isAfter(max)) {
            throw new IllegalArgumentException("min must be <= max, got: " + min + " > " + max);
        }
        this.config = GeneratorConfig.defaults();
        this.random = new Random();
        this.clock = this.config.getClock();
        this.rangeMin = min;
        this.rangeMax = max;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Generates a random date between 1970 and 2100, or within the range of
     * {@link #DateGenerator(LocalDate, LocalDate)} when the generator was built with one.
     *
     * @return a random date; never {@code null}
     */
    @Override
    public LocalDate generate() {
        if (rangeMin != null) {
            long lo = rangeMin.toEpochDay();
            long hi = Objects.requireNonNull(rangeMax).toEpochDay();
            return LocalDate.ofEpochDay(lo + random.nextLong(hi - lo + 1));
        }
        int year = generateYear();
        int month = generateMonth();
        int day = generateValidDay(year, month);
        return LocalDate.of(year, month, day);
    }

    /**
     * Generates a random date with the specified year.
     *
     * @param year the year (1-9999)
     * @return a random date in the specified year; never {@code null}
     */
    public LocalDate generateWithYear(int year) {
        int month = generateMonth();
        int day = generateValidDay(year, month);
        return LocalDate.of(year, month, day);
    }

    /**
     * Generates a random date with the specified month.
     *
     * @param month the month (1-12)
     * @return a random date in the specified month; never {@code null}
     */
    public LocalDate generateWithMonth(int month) {
        int year = generateYear();
        int day = generateValidDay(year, month);
        return LocalDate.of(year, month, day);
    }

    /**
     * Generates a random date with the specified day of month.
     *
     * <p>The year and the month are drawn first. In a month that is shorter than {@code day}, the date is
     * the month's last day: {@code generateWithDay(31)} gives April 30 and, in a common year, February 28.
     * Days 1 to 28 are in every month.
     *
     * @param day the day of month, from 1 to 31
     * @return a random date on the specified day, or on the last day of a shorter month; never {@code null}
     * @throws IllegalArgumentException if {@code day} is not between 1 and 31
     */
    public LocalDate generateWithDay(int day) {
        if (day < 1 || day > 31) {
            throw new IllegalArgumentException("day must be between 1 and 31, got: " + day);
        }
        int year = generateYear();
        int month = generateMonth();
        // The last day of a month that is shorter than the requested day.
        int maxDay = LocalDate.of(year, month, 1).lengthOfMonth();
        int actualDay = Math.min(day, maxDay);
        return LocalDate.of(year, month, actualDay);
    }

    /**
     * Generates a date as a string in ISO format (YYYY-MM-DD).
     *
     * @return a date string; never {@code null}
     */
    public String generateString() {
        return generate().toString();
    }

    /**
     * Generates a date in American format (MM/DD/YYYY).
     *
     * @return a date string in American format; never {@code null}
     */
    public String generateAmerican() {
        LocalDate date = generate();
        return String.format(Locale.ROOT, "%02d/%02d/%04d", date.getMonthValue(), date.getDayOfMonth(), date.getYear());
    }

    /**
     * Generates a date in European format (DD/MM/YYYY).
     *
     * @return a date string in European format; never {@code null}
     */
    public String generateEuropean() {
        LocalDate date = generate();
        return String.format(Locale.ROOT, "%02d/%02d/%04d", date.getDayOfMonth(), date.getMonthValue(), date.getYear());
    }

    /**
     * Generates a random year between 1970 and 2100.
     *
     * @return a year
     */
    public int generateYear() {
        return MIN_YEAR + random.nextInt(MAX_YEAR - MIN_YEAR + 1);
    }

    /**
     * Generates a random year within the specified range.
     *
     * @param min minimum year (inclusive)
     * @param max maximum year (inclusive)
     * @return a year
     * @throws IllegalArgumentException if {@code max < min}
     */
    public int generateYear(int min, int max) {
        if (max < min) {
            throw new IllegalArgumentException("max must be >= min, got: " + max + " < " + min);
        }
        long width = (long) max - min;
        // Ranges of at most Integer.MAX_VALUE values keep the legacy draw; wider ones would overflow.
        return width < Integer.MAX_VALUE
                ? min + random.nextInt((int) width + 1)
                : (int) random.nextLong(min, (long) max + 1);
    }

    /**
     * Generates a random month (1-12).
     *
     * @return a month
     */
    public int generateMonth() {
        return 1 + random.nextInt(12);
    }

    /**
     * Generates a random month name.
     *
     * @return a month name; never {@code null}
     */
    public String generateMonthName() {
        return generateMonthName(config.getLocale());
    }

    /**
     * Generates a random month name in the provided locale.
     *
     * @param locale locale for month display names; must not be {@code null}
     * @return a localized month name; never {@code null}
     */
    public String generateMonthName(Locale locale) {
        Objects.requireNonNull(locale, "locale must not be null");
        return Month.of(generateMonth()).getDisplayName(TextStyle.FULL, locale);
    }

    /**
     * Generates a random Unix timestamp in seconds: midnight UTC of a generated date.
     *
     * <p>The date is converted in UTC, never in the configured clock's zone or the JVM's default time zone,
     * so the same seed gives the same timestamp wherever it runs.
     *
     * <p>Range: {@code 0} (January 1, 1970) to {@code 4133894400} (December 31, 2100), in steps of one
     * day. A generator built with {@link #DateGenerator(LocalDate, LocalDate)} gives the midnights of its
     * own range, which are negative before 1970.
     *
     * @return a Unix timestamp
     */
    public long generateTimestamp() {
        return generate().atStartOfDay(ZoneOffset.UTC).toEpochSecond();
    }

    /**
     * Alias for {@link #generateTimestamp()} to match Faker-style unix-time naming.
     *
     * @return Unix timestamp in seconds, midnight UTC of a generated date
     */
    public long generateUnixTime() {
        return generateTimestamp();
    }

    /**
     * Generates a date-time value at start-of-day for a generated date.
     *
     * @return local date-time
     */
    public LocalDateTime generateDateTime() {
        return generate().atStartOfDay();
    }

    /**
     * Generates a date-time string in ISO local-date-time format.
     *
     * @return date-time string
     */
    public String generateDateTimeString() {
        return generateDateTime().toString();
    }

    /**
     * Generates a future date in the range [tomorrow, today + 3650 days], about ten years.
     *
     * @return a future date; never {@code null}
     * @see #future(int)
     */
    public LocalDate future() {
        return future(3650);
    }

    /**
     * Generates a future date in the range [tomorrow, today + maxDaysAhead], both inclusive.
     *
     * <p>Today is the configured clock's date. The limit counts from today, so {@code future(1)} is
     * always tomorrow and {@code future(7)} is one of the next seven days.
     *
     * @param maxDaysAhead how many days after today the latest date is; must be {@code > 0}
     * @return a future date; never {@code null}
     * @throws IllegalArgumentException if {@code maxDaysAhead <= 0}
     */
    public LocalDate future(int maxDaysAhead) {
        if (maxDaysAhead <= 0) {
            throw new IllegalArgumentException("maxDaysAhead must be > 0, got: " + maxDaysAhead);
        }
        LocalDate today = LocalDate.now(clock);
        return between(today.plusDays(1), today.plusDays(maxDaysAhead));
    }

    /**
     * Generates a past date in the range [today - 3650 days, yesterday], about ten years.
     *
     * @return a past date; never {@code null}
     * @see #past(int)
     */
    public LocalDate past() {
        return past(3650);
    }

    /**
     * Generates a past date in the range [today - maxDaysBack, yesterday], both inclusive.
     *
     * <p>Today is the configured clock's date. The limit counts from today, so {@code past(1)} is
     * always yesterday and {@code past(7)} is one of the last seven days.
     *
     * @param maxDaysBack how many days before today the earliest date is; must be {@code > 0}
     * @return a past date; never {@code null}
     * @throws IllegalArgumentException if {@code maxDaysBack <= 0}
     */
    public LocalDate past(int maxDaysBack) {
        if (maxDaysBack <= 0) {
            throw new IllegalArgumentException("maxDaysBack must be > 0, got: " + maxDaysBack);
        }
        LocalDate today = LocalDate.now(clock);
        return between(today.minusDays(maxDaysBack), today.minusDays(1));
    }

    /**
     * Generates a date between the given bounds (inclusive).
     *
     * @param fromInclusive lower bound (inclusive)
     * @param toInclusive   upper bound (inclusive)
     * @return a date in the provided range; never {@code null}
     * @throws NullPointerException     if either bound is {@code null}
     * @throws IllegalArgumentException if {@code fromInclusive} is after {@code toInclusive}
     */
    public LocalDate between(LocalDate fromInclusive, LocalDate toInclusive) {
        Objects.requireNonNull(fromInclusive, "fromInclusive must not be null");
        Objects.requireNonNull(toInclusive, "toInclusive must not be null");
        if (fromInclusive.isAfter(toInclusive)) {
            throw new IllegalArgumentException(
                    "fromInclusive must be <= toInclusive, got: " + fromInclusive + " > " + toInclusive);
        }

        long days = ChronoUnit.DAYS.between(fromInclusive, toInclusive);
        if (days == 0) {
            return fromInclusive;
        }
        long offset = random.nextLong(days + 1);
        return fromInclusive.plusDays(offset);
    }

    /**
     * Generates a valid day for the given year and month.
     *
     * @param year  the year
     * @param month the month
     * @return a valid day
     */
    private int generateValidDay(int year, int month) {
        int maxDay = LocalDate.of(year, month, 1).lengthOfMonth();
        return 1 + random.nextInt(maxDay);
    }

    /**
     * Reseeds this generator's owned random source for deterministic replay.
     */
    @Override
    public void reseed(long seed) {
        random.setSeed(seed);
    }
}
