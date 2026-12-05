/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.base.BigDecimalGenerator;
import io.github.frikit.rdg.generator.base.BigIntegerGenerator;
import io.github.frikit.rdg.generator.datetime.SqlTimestampGenerator;
import io.github.frikit.rdg.generator.datetime.UtilDateGenerator;
import io.github.frikit.rdg.generator.datetime.YearGenerator;
import io.github.frikit.rdg.generator.datetime.YearMonthGenerator;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The bound convention that the {@link Generators} class documentation states: the numeric factories
 * never return {@code max}, and every other range includes it.
 */
@DisplayName("Bound convention of the factories and constructors")
class BoundConventionTest {

    private static final GeneratorConfig CONFIG =
            GeneratorConfig.builder().seed(42L).build();
    private static final LocalDate DAY = LocalDate.of(2024, 2, 29);

    @Test
    @DisplayName("the numeric factories draw from [min, max) and never return max")
    void numericFactoriesExcludeMax() {
        var ints = Generators.ofInt(1, 3, CONFIG);
        var longs = Generators.ofLong(1L, 3L, CONFIG);
        var bytes = Generators.ofByte((byte) 1, (byte) 3, CONFIG);
        var shorts = Generators.ofShort((short) 1, (short) 3, CONFIG);
        var naturals = Generators.ofNaturalNumber(1, 3, CONFIG);
        var atomicInts = Generators.ofAtomicInteger(1, 3, CONFIG);
        var atomicLongs = Generators.ofAtomicLong(1L, 3L, CONFIG);
        var primes = Generators.ofPrime(2, 4, CONFIG);

        assertEquals(Set.of(1, 2), seen(ints::generate));
        assertEquals(Set.of(1L, 2L), seen(longs::generate));
        assertEquals(Set.of((byte) 1, (byte) 2), seen(bytes::generate));
        assertEquals(Set.of((short) 1, (short) 2), seen(shorts::generate));
        assertEquals(Set.of(1, 2), seen(naturals::generate));
        assertEquals(Set.of(1, 2), seen(() -> atomicInts.generate().get()));
        assertEquals(Set.of(1L, 2L), seen(() -> atomicLongs.generate().get()));
        assertEquals(Set.of(2, 3), seen(primes::generate));
        for (double value : Generators.ofDouble(0.0, 1.0E-300, CONFIG).generateList(200)) {
            assertTrue(value >= 0.0 && value < 1.0E-300, "got " + value);
        }
        for (float value : Generators.ofFloat(1.0f, Math.nextUp(1.0f), CONFIG).generateList(200)) {
            assertEquals(1.0f, value);
        }
    }

    @Test
    @DisplayName("big numbers, years, dates and the session's intBetween include max")
    void otherRangesIncludeMax() {
        var bigIntegers = new BigIntegerGenerator(BigInteger.ONE, BigInteger.TWO, CONFIG);
        var bigDecimals = new BigDecimalGenerator(new BigDecimal("0.01"), new BigDecimal("0.02"), 2, CONFIG);
        var years = new YearGenerator(2000, 2001);
        var yearMonths = new YearMonthGenerator(2000, 2001);
        var session = RandomDataGenerator.of(CONFIG);

        assertEquals(Set.of(BigInteger.ONE, BigInteger.TWO), seen(bigIntegers::generate));
        assertEquals(Set.of(new BigDecimal("0.01"), new BigDecimal("0.02")), seen(bigDecimals::generate));
        assertEquals(Set.of(Year.of(2000), Year.of(2001)), seen(years::generate));
        assertEquals(Set.of(2000, 2001), seen(() -> yearMonths.generate().getYear()));
        assertEquals(Set.of(1, 2), seen(() -> session.intBetween(1, 2)));
    }

    @Test
    @DisplayName("a date range of one day gives that day, from its start through its end")
    void oneDayRangesGiveThatDay() {
        long start = DAY.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        long end = DAY.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        UtilDateGenerator dates = new UtilDateGenerator(DAY, DAY);
        SqlTimestampGenerator timestamps = new SqlTimestampGenerator(DAY, DAY);
        for (int i = 0; i < 200; i++) {
            long date = dates.generate().getTime();
            long timestamp = timestamps.generate().getTime();
            assertTrue(date >= start && date < end, "got " + date);
            assertTrue(timestamp >= start && timestamp < end, "got " + timestamp);
        }
        Calendar calendar = Generators.ofCalendar(DAY, DAY, CONFIG).generate();
        assertEquals(
                List.of(2024, Calendar.FEBRUARY, 29),
                List.of(
                        calendar.get(Calendar.YEAR),
                        calendar.get(Calendar.MONTH),
                        calendar.get(Calendar.DAY_OF_MONTH)));
    }

    private static <T extends Comparable<T>> Set<T> seen(Supplier<T> draw) {
        Set<T> values = new HashSet<>();
        for (int i = 0; i < 400; i++) {
            values.add(draw.get());
        }
        return new TreeSet<>(values);
    }
}
