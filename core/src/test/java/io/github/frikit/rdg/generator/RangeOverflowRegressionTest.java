/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.datetime.DateGenerator;
import io.github.frikit.rdg.generator.datetime.SqlTimestampGenerator;
import io.github.frikit.rdg.generator.datetime.UtilDateGenerator;
import io.github.frikit.rdg.generator.datetime.YearGenerator;
import io.github.frikit.rdg.generator.user.AgeGenerator;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Range widths that exceed int or long never overflow")
class RangeOverflowRegressionTest {

    private static final LocalDate FAR_PAST = LocalDate.of(-200_000_000, 1, 1);
    private static final LocalDate FAR_FUTURE = LocalDate.of(200_000_000, 12, 31);

    @Test
    @DisplayName("generateYear samples full int ranges, rejects reversed bounds, and keeps legacy values")
    void generateYearHandlesEveryIntRange() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().seed(21L).build());
        Random reference = new Random(21L);

        assertEquals(1990 + reference.nextInt(31), generator.generateYear(1990, 2020));
        for (int i = 0; i < 1_000; i++) {
            int any = generator.generateYear(Integer.MIN_VALUE, Integer.MAX_VALUE);
            int nonNegative = generator.generateYear(0, Integer.MAX_VALUE);
            assertTrue(nonNegative >= 0, Integer.toString(nonNegative));
            assertTrue(any >= Integer.MIN_VALUE);
        }
        assertEquals(7, generator.generateYear(7, 7));
        IllegalArgumentException reversed = assertThrows(
                IllegalArgumentException.class, () -> generator.generateYear(Integer.MAX_VALUE, Integer.MIN_VALUE));
        assertTrue(reversed.getMessage().contains("max"), reversed.getMessage());
    }

    @Test
    @DisplayName("an age range starting at zero may end at Integer.MAX_VALUE")
    void ageGeneratorSamplesTheFullNonNegativeIntRange() {
        AgeGenerator generator = new AgeGenerator(
                0, Integer.MAX_VALUE, GeneratorConfig.builder().seed(5L).build());

        for (int i = 0; i < 1_000; i++) {
            int age = generator.generate();
            assertTrue(age >= 0, Integer.toString(age));
        }
        Random reference = new Random(5L);
        assertEquals(
                18 + reference.nextInt(48),
                new AgeGenerator(18, 65, GeneratorConfig.builder().seed(5L).build()).generate());
    }

    @Test
    @DisplayName("legacy java.util.Date and Timestamp ranges wider than Long.MAX_VALUE milliseconds do not overflow")
    void legacyDateRangesWiderThanALongDoNotOverflow() {
        long lo = FAR_PAST.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        long hiExclusive =
                FAR_FUTURE.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        UtilDateGenerator dates = new UtilDateGenerator(FAR_PAST, FAR_FUTURE);
        SqlTimestampGenerator timestamps = new SqlTimestampGenerator(FAR_PAST, FAR_FUTURE);

        for (int i = 0; i < 200; i++) {
            long date = dates.generate().getTime();
            long timestamp = timestamps.generate().getTime();
            assertTrue(date >= lo && date < hiExclusive, Long.toString(date));
            assertTrue(timestamp >= lo && timestamp < hiExclusive, Long.toString(timestamp));
        }
    }

    @Test
    @DisplayName("a legacy date range beyond the milliseconds a long holds is rejected when the generator is built")
    void legacyDateRangesBeyondALongAreRejected() {
        // The first and last days whose every millisecond is a long of epoch milliseconds.
        LocalDate lastWholeDay = LocalDate.of(292_278_994, 8, 16);
        LocalDate firstWholeDay = LocalDate.of(-292_275_055, 5, 17);
        for (LocalDate[] range : new LocalDate[][] {
            {LocalDate.MIN, LocalDate.MAX},
            {LocalDate.of(2000, 1, 1), LocalDate.MAX},
            {LocalDate.MIN, LocalDate.of(2000, 1, 1)},
            {LocalDate.of(2000, 1, 1), lastWholeDay.plusDays(1)},
            {firstWholeDay.minusDays(1), LocalDate.of(2000, 1, 1)}
        }) {
            String expected = "[" + range[0] + ", " + range[1]
                    + "] holds days outside the epoch milliseconds that a long can hold";
            assertEquals(
                    expected,
                    assertThrows(IllegalArgumentException.class, () -> new UtilDateGenerator(range[0], range[1]))
                            .getMessage());
            assertEquals(
                    expected,
                    assertThrows(IllegalArgumentException.class, () -> new SqlTimestampGenerator(range[0], range[1]))
                            .getMessage());
        }
    }

    @Test
    @DisplayName("a legacy date range up to the last whole day a long holds generates within it")
    void legacyDateRangesUpToTheLimitGenerate() {
        LocalDate first = LocalDate.of(-292_275_055, 5, 17);
        LocalDate last = LocalDate.of(292_278_994, 8, 16);
        long lo = first.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        long hiExclusive =
                last.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        UtilDateGenerator dates = new UtilDateGenerator(first, last);
        SqlTimestampGenerator timestamps = new SqlTimestampGenerator(first, last);
        dates.reseed(3L);
        timestamps.reseed(3L);
        for (int i = 0; i < 200; i++) {
            long date = dates.generate().getTime();
            long timestamp = timestamps.generate().getTime();
            assertTrue(date >= lo && date < hiExclusive, Long.toString(date));
            assertTrue(timestamp >= lo && timestamp < hiExclusive, Long.toString(timestamp));
        }
        long onFirst = new UtilDateGenerator(first, first).generate().getTime();
        assertTrue(onFirst >= lo && onFirst < lo + 86_400_000L, Long.toString(onFirst));
        long onLast = new SqlTimestampGenerator(last, last).generate().getTime();
        assertTrue(onLast >= hiExclusive - 86_400_000L && onLast < hiExclusive, Long.toString(onLast));
    }

    @Test
    @DisplayName("a year range must hold years that java.time.Year can represent")
    void yearRangesBeyondYearAreRejected() {
        for (int[] range : new int[][] {
            {Integer.MIN_VALUE, Integer.MAX_VALUE},
            {0, Integer.MAX_VALUE},
            {Year.MIN_VALUE - 1, 0},
            {0, Year.MAX_VALUE + 1}
        }) {
            IllegalArgumentException failure =
                    assertThrows(IllegalArgumentException.class, () -> new YearGenerator(range[0], range[1]));
            assertEquals(
                    "minYear and maxYear must be between " + Year.MIN_VALUE + " and " + Year.MAX_VALUE + ", got: ["
                            + range[0] + ", " + range[1] + "]",
                    failure.getMessage());
        }
    }

    @Test
    @DisplayName("a year range may span every year java.time.Year represents")
    void yearRangeSpansEveryYear() {
        YearGenerator every = new YearGenerator(
                Year.MIN_VALUE,
                Year.MAX_VALUE,
                GeneratorConfig.builder().seed(9L).build());
        for (int i = 0; i < 1_000; i++) {
            int year = every.generate().getValue();
            assertTrue(year >= Year.MIN_VALUE && year <= Year.MAX_VALUE, Integer.toString(year));
        }
        assertEquals(Year.of(Year.MAX_VALUE), new YearGenerator(Year.MAX_VALUE, Year.MAX_VALUE).generate());
        assertEquals(Year.of(Year.MIN_VALUE), new YearGenerator(Year.MIN_VALUE, Year.MIN_VALUE).generate());
        Random reference = new Random(9L);
        assertEquals(
                Year.of(1990 + reference.nextInt(31)),
                new YearGenerator(1990, 2020, GeneratorConfig.builder().seed(9L).build()).generate());
    }
}
