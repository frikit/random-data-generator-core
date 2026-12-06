/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DateGeneratorTest {

    @Test
    void testDefaultConstructor() {
        DateGenerator generator = new DateGenerator();
        assertNotNull(generator);
    }

    @Test
    void testConfigConstructor() {
        GeneratorConfig config = GeneratorConfig.builder().seed(12345L).build();
        DateGenerator generator = new DateGenerator(config);
        assertNotNull(generator);
    }

    @Test
    void testNullConfigThrowsException() {
        assertThrows(NullPointerException.class, () -> new DateGenerator(null));
    }

    @Test
    void testGenerateNotNull() {
        DateGenerator generator = new DateGenerator();
        LocalDate date = generator.generate();
        assertNotNull(date);
    }

    @Test
    void testGenerateInValidRange() {
        DateGenerator generator = new DateGenerator();
        for (int i = 0; i < 100; i++) {
            LocalDate date = generator.generate();
            assertTrue(date.getYear() >= 1970 && date.getYear() <= 2100, "Year out of range: " + date.getYear());
        }
    }

    @Test
    void testGenerateWithYear() {
        DateGenerator generator = new DateGenerator();
        LocalDate date = generator.generateWithYear(2020);
        assertEquals(2020, date.getYear());
    }

    @Test
    void testGenerateWithMonth() {
        DateGenerator generator = new DateGenerator();
        LocalDate date = generator.generateWithMonth(5);
        assertEquals(5, date.getMonthValue());
    }

    @Test
    void testGenerateWithDay() {
        DateGenerator generator = new DateGenerator();
        LocalDate date = generator.generateWithDay(15);
        assertEquals(15, date.getDayOfMonth());
    }

    @Test
    void testGenerateWithDayGivesTheLastDayOfAShorterMonth() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().seed(42L).build());
        Set<Integer> days = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            LocalDate date = generator.generateWithDay(30);
            assertEquals(Math.min(30, date.lengthOfMonth()), date.getDayOfMonth(), date.toString());
            days.add(date.getDayOfMonth());
        }
        // The thirtieth, and the last day of a February in a common and in a leap year.
        assertEquals(Set.of(28, 29, 30), days);
    }

    @Test
    void testSeededGenerateWithDayOfTheThirtyFirst() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().seed(42L).build());
        assertEquals(LocalDate.of(1995, 4, 30), generator.generateWithDay(31));
        assertEquals(LocalDate.of(2083, 9, 30), generator.generateWithDay(31));
        assertEquals(LocalDate.of(2031, 2, 28), generator.generateWithDay(31));
        assertEquals(LocalDate.of(2087, 3, 31), generator.generateWithDay(31));
        assertEquals(LocalDate.of(2032, 6, 30), generator.generateWithDay(31));
        assertEquals(LocalDate.of(1986, 3, 31), generator.generateWithDay(31));
    }

    @Test
    void testGenerateWithDayAcceptsTheFirstAndTheThirtyFirst() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().seed(7L).build());
        for (int i = 0; i < 100; i++) {
            assertEquals(1, generator.generateWithDay(1).getDayOfMonth());
            LocalDate last = generator.generateWithDay(31);
            assertEquals(last.lengthOfMonth(), last.getDayOfMonth(), last.toString());
        }
    }

    @Test
    void testGenerateWithDayRejectsADayNoMonthHas() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().seed(42L).build());
        for (int day : new int[] {Integer.MIN_VALUE, -1, 0, 32, 99, Integer.MAX_VALUE}) {
            IllegalArgumentException failure =
                    assertThrows(IllegalArgumentException.class, () -> generator.generateWithDay(day));
            assertEquals("day must be between 1 and 31, got: " + day, failure.getMessage());
        }
        // A rejected day draws nothing: the next date is the first of the seed.
        assertEquals(LocalDate.of(1995, 4, 30), generator.generateWithDay(31));
    }

    @Test
    void testRangeConstructorRejectsMissingBounds() {
        LocalDate day = LocalDate.of(2023, 2, 1);
        assertEquals(
                "min must not be null",
                assertThrows(NullPointerException.class, () -> new DateGenerator(null, day))
                        .getMessage());
        assertEquals(
                "max must not be null",
                assertThrows(NullPointerException.class, () -> new DateGenerator(day, null))
                        .getMessage());
        assertThrows(NullPointerException.class, () -> new DateGenerator((LocalDate) null, (LocalDate) null));
    }

    @Test
    void testRangeConstructorRejectsAnEmptyRange() {
        LocalDate day = LocalDate.of(2023, 2, 1);
        IllegalArgumentException failure =
                assertThrows(IllegalArgumentException.class, () -> new DateGenerator(day, day.minusDays(1)));
        assertEquals("min must be <= max, got: 2023-02-01 > 2023-01-31", failure.getMessage());
    }

    @Test
    void testRangeConstructorAcceptsASingleDay() {
        LocalDate day = LocalDate.of(2023, 2, 1);
        DateGenerator generator = new DateGenerator(day, day);
        for (int i = 0; i < 20; i++) {
            assertEquals(day, generator.generate());
        }
    }

    @Test
    void testRangeAppliesToTheGeneratedDateAndItsOtherForms() {
        LocalDate min = LocalDate.of(2023, 2, 1);
        LocalDate max = LocalDate.of(2023, 2, 3);
        DateGenerator generator = new DateGenerator(min, max);
        generator.reseed(42L);
        Set<LocalDate> dates = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            dates.add(generator.generate());
            assertTrue(generator.generateString().matches("2023-02-0[123]"));
            assertTrue(generator.generateAmerican().matches("02/0[123]/2023"));
            assertTrue(generator.generateEuropean().matches("0[123]/02/2023"));
            assertTrue(generator.generateDateTimeString().matches("2023-02-0[123]T00:00"));
            assertEquals(
                    LocalDate.of(2023, 2, 1),
                    generator.generateDateTime().toLocalDate().withDayOfMonth(1));
            long timestamp = generator.generateTimestamp();
            assertTrue(timestamp >= 1_675_209_600L && timestamp <= 1_675_382_400L, "timestamp " + timestamp);
            long unixTime = generator.generateUnixTime();
            assertTrue(unixTime >= 1_675_209_600L && unixTime <= 1_675_382_400L, "unix time " + unixTime);
        }
        assertEquals(Set.of(min, min.plusDays(1), max), dates);
    }

    @Test
    void testRangeDoesNotApplyToTheMethodsThatTakeOrGiveAComponent() {
        LocalDate min = LocalDate.of(2023, 2, 1);
        LocalDate max = LocalDate.of(2023, 2, 28);
        DateGenerator ranged = new DateGenerator(min, max);
        ranged.reseed(42L);
        DateGenerator unranged = new DateGenerator(GeneratorConfig.defaults());
        unranged.reseed(42L);

        // The same draws as a generator without a range, and so dates and years outside it.
        assertEquals(unranged.generateWithYear(2020), ranged.generateWithYear(2020));
        assertEquals(unranged.generateWithMonth(3), ranged.generateWithMonth(3));
        assertEquals(unranged.generateWithDay(15), ranged.generateWithDay(15));
        assertEquals(unranged.generateYear(), ranged.generateYear());
        assertEquals(unranged.generateMonth(), ranged.generateMonth());
        assertEquals(unranged.generateMonthName(Locale.US), ranged.generateMonthName(Locale.US));
        assertEquals(
                unranged.between(LocalDate.of(2000, 1, 1), LocalDate.of(2000, 12, 31)),
                ranged.between(LocalDate.of(2000, 1, 1), LocalDate.of(2000, 12, 31)));
        assertEquals(2020, ranged.generateWithYear(2020).getYear());
        assertEquals(3, ranged.generateWithMonth(3).getMonthValue());
    }

    @Test
    void testGenerateString() {
        DateGenerator generator = new DateGenerator();
        String dateStr = generator.generateString();
        assertNotNull(dateStr);
        assertTrue(dateStr.matches("\\d{4}-\\d{2}-\\d{2}"), "Expected ISO format: " + dateStr);
    }

    @Test
    void testGenerateAmerican() {
        DateGenerator generator = new DateGenerator();
        String dateStr = generator.generateAmerican();
        assertNotNull(dateStr);
        assertTrue(dateStr.matches("\\d{2}/\\d{2}/\\d{4}"), "Expected MM/DD/YYYY format: " + dateStr);
    }

    @Test
    void testGenerateEuropean() {
        DateGenerator generator = new DateGenerator();
        String dateStr = generator.generateEuropean();
        assertNotNull(dateStr);
        assertTrue(dateStr.matches("\\d{2}/\\d{2}/\\d{4}"), "Expected DD/MM/YYYY format: " + dateStr);
    }

    @Test
    void testAmericanVsEuropeanFormat() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().seed(123L).build());
        LocalDate date = generator.generate();

        String american = String.format("%02d/%02d/%04d", date.getMonthValue(), date.getDayOfMonth(), date.getYear());
        String european = String.format("%02d/%02d/%04d", date.getDayOfMonth(), date.getMonthValue(), date.getYear());

        // Verify month and day positions are swapped
        String[] americanParts = american.split("/");
        String[] europeanParts = european.split("/");

        assertEquals(americanParts[0], europeanParts[1], "Month should be first in American");
        assertEquals(americanParts[1], europeanParts[0], "Day should be first in European");
    }

    @Test
    void testGenerateYear() {
        DateGenerator generator = new DateGenerator();
        int year = generator.generateYear();
        assertTrue(year >= 1970 && year <= 2100, "Year out of range: " + year);
    }

    @Test
    void testGenerateYearWithRange() {
        DateGenerator generator = new DateGenerator();
        int year = generator.generateYear(2000, 2010);
        assertTrue(year >= 2000 && year <= 2010, "Year out of range: " + year);
    }

    @Test
    void testGenerateMonth() {
        DateGenerator generator = new DateGenerator();
        int month = generator.generateMonth();
        assertTrue(month >= 1 && month <= 12, "Month out of range: " + month);
    }

    @Test
    void testGenerateMonthName() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().locale(Locale.US).build());
        String monthName = generator.generateMonthName();
        assertNotNull(monthName);
        assertTrue(
                monthName.matches(
                        "January|February|March|April|May|June|July|August|September|October|November|December"),
                "Invalid month name: " + monthName);
    }

    @Test
    void testGenerateMonthNameWithLocale() {
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(123L).locale(Locale.US).build());
        DateGenerator sameSeed = new DateGenerator(
                GeneratorConfig.builder().seed(123L).locale(Locale.US).build());
        String usName = generator.generateMonthName(Locale.US);
        String frName = sameSeed.generateMonthName(Locale.FRANCE);

        assertNotNull(usName);
        assertNotNull(frName);
        assertNotEquals(usName, frName, "Same month should render differently across locales");
    }

    @Test
    void testGenerateMonthNameWithNullLocaleThrows() {
        DateGenerator generator = new DateGenerator();
        assertThrows(NullPointerException.class, () -> generator.generateMonthName(null));
    }

    @Test
    void testGenerateTimestamp() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().seed(42L).build());
        long lastDay = LocalDate.of(2100, 12, 31).atStartOfDay(ZoneOffset.UTC).toEpochSecond();
        assertEquals(4_133_894_400L, lastDay);
        for (int i = 0; i < 1_000; i++) {
            long timestamp = generator.generateTimestamp();
            assertTrue(timestamp >= 0 && timestamp <= lastDay, "Timestamp out of range: " + timestamp);
            assertEquals(0, timestamp % 86_400, "Timestamp should be a midnight in UTC: " + timestamp);
        }
    }

    @Test
    void testGenerateUnixTimeAlias() {
        DateGenerator timestampGenerator =
                new DateGenerator(GeneratorConfig.builder().seed(800L).build());
        DateGenerator unixGenerator =
                new DateGenerator(GeneratorConfig.builder().seed(800L).build());
        assertEquals(timestampGenerator.generateTimestamp(), unixGenerator.generateUnixTime());
    }

    @Test
    void testGenerateDateTimeAliases() {
        DateGenerator a = new DateGenerator(GeneratorConfig.builder().seed(700L).build());
        DateGenerator b = new DateGenerator(GeneratorConfig.builder().seed(700L).build());
        assertEquals(a.generateDateTime(), b.generate().atStartOfDay());
        assertEquals(a.generateDateTime().toString(), b.generateDateTimeString());
    }

    @Test
    void testSeededGeneratorProducesSameResults() {
        DateGenerator gen1 =
                new DateGenerator(GeneratorConfig.builder().seed(42L).build());
        DateGenerator gen2 =
                new DateGenerator(GeneratorConfig.builder().seed(42L).build());

        assertEquals(gen1.generate(), gen2.generate());
        assertEquals(gen1.generate(), gen2.generate());
        assertEquals(gen1.generate(), gen2.generate());
    }

    @Test
    void testSeededYearProducesSameResults() {
        DateGenerator gen1 =
                new DateGenerator(GeneratorConfig.builder().seed(999L).build());
        DateGenerator gen2 =
                new DateGenerator(GeneratorConfig.builder().seed(999L).build());

        assertEquals(gen1.generateYear(), gen2.generateYear());
        assertEquals(gen1.generateYear(), gen2.generateYear());
    }

    @Test
    void testSeededMonthProducesSameResults() {
        DateGenerator gen1 =
                new DateGenerator(GeneratorConfig.builder().seed(777L).build());
        DateGenerator gen2 =
                new DateGenerator(GeneratorConfig.builder().seed(777L).build());

        assertEquals(gen1.generateMonth(), gen2.generateMonth());
        assertEquals(gen1.generateMonth(), gen2.generateMonth());
    }

    @Test
    void testDifferentSeedsProduceDifferentResults() {
        DateGenerator gen1 =
                new DateGenerator(GeneratorConfig.builder().seed(100L).build());
        DateGenerator gen2 =
                new DateGenerator(GeneratorConfig.builder().seed(200L).build());

        assertNotEquals(gen1.generate(), gen2.generate());
    }

    @Test
    void testGenerateMultipleDates() {
        DateGenerator generator = new DateGenerator();
        Set<LocalDate> dates = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            dates.add(generator.generate());
        }
        assertTrue(dates.size() > 50, "Should generate diverse dates");
    }

    @Test
    void testGenerateMultipleYears() {
        DateGenerator generator = new DateGenerator();
        Set<Integer> years = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            years.add(generator.generateYear());
        }
        assertTrue(years.size() > 50, "Should generate diverse years");
    }

    @Test
    void testGenerateAllMonths() {
        DateGenerator generator = new DateGenerator();
        Set<Integer> months = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            months.add(generator.generateMonth());
        }
        assertTrue(months.size() == 12, "Should eventually generate all 12 months");
    }

    @Test
    void testGenerateAllMonthNames() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().locale(Locale.US).build());
        Set<String> monthNames = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            monthNames.add(generator.generateMonthName());
        }
        assertTrue(monthNames.size() == 12, "Should eventually generate all 12 month names");
    }

    @Test
    void testDateComponentsInValidRange() {
        DateGenerator generator = new DateGenerator();
        for (int i = 0; i < 100; i++) {
            LocalDate date = generator.generate();

            assertTrue(date.getYear() >= 1970 && date.getYear() <= 2100);
            assertTrue(date.getMonthValue() >= 1 && date.getMonthValue() <= 12);
            assertTrue(date.getDayOfMonth() >= 1 && date.getDayOfMonth() <= 31);
        }
    }

    @Test
    void testGenerateWithYearProducesDifferentDates() {
        DateGenerator generator = new DateGenerator();
        Set<LocalDate> dates = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            dates.add(generator.generateWithYear(2020));
        }
        assertTrue(dates.size() > 20, "Should generate different dates in same year");
    }

    @Test
    void testGenerateWithMonthProducesDifferentDates() {
        DateGenerator generator = new DateGenerator();
        Set<LocalDate> dates = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            dates.add(generator.generateWithMonth(5));
        }
        assertTrue(dates.size() > 20, "Should generate different dates in same month");
    }

    @Test
    void testTimestampIsReproducible() {
        DateGenerator gen1 =
                new DateGenerator(GeneratorConfig.builder().seed(555L).build());
        DateGenerator gen2 =
                new DateGenerator(GeneratorConfig.builder().seed(555L).build());

        assertEquals(gen1.generateTimestamp(), gen2.generateTimestamp());
    }

    @Test
    void testTimestampIsMidnightUtcOfTheDateInEveryClockZone() {
        for (String zone : new String[] {"UTC", "Pacific/Kiritimati", "America/Los_Angeles", "Asia/Kathmandu"}) {
            Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of(zone));
            GeneratorConfig config =
                    GeneratorConfig.builder().seed(42L).clock(clock).build();
            LocalDate generatedDate = new DateGenerator(config).generate();

            assertEquals(LocalDate.of(1995, 4, 19), generatedDate, zone);
            assertEquals(798_249_600L, new DateGenerator(config).generateTimestamp(), zone);
            assertEquals(798_249_600L, new DateGenerator(config).generateUnixTime(), zone);
            assertEquals(
                    generatedDate.atStartOfDay(ZoneOffset.UTC).toEpochSecond(),
                    new DateGenerator(config).generateTimestamp(),
                    zone);
        }
    }

    @Test
    void testTimestampOfARangeBeforeTheEpochIsNegative() {
        LocalDate lastDayOf1969 = LocalDate.of(1969, 12, 31);
        DateGenerator generator = new DateGenerator(lastDayOf1969, lastDayOf1969);

        assertEquals(-86_400L, generator.generateTimestamp());
        assertEquals(-86_400L, generator.generateUnixTime());
    }

    @Test
    void testYearRangeCoversEntireRange() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().seed(123L).build());
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;

        for (int i = 0; i < 1000; i++) {
            int year = generator.generateYear();
            min = Math.min(min, year);
            max = Math.max(max, year);
        }

        assertTrue(min <= 1980, "Should generate years near 1970");
        assertTrue(max >= 2090, "Should generate years near 2100");
    }

    @Test
    void testLeapYearHandling() {
        DateGenerator generator = new DateGenerator();
        // Generate dates in February of leap years
        for (int i = 0; i < 20; i++) {
            LocalDate date = generator.generateWithYear(2020); // Leap year
            if (date.getMonthValue() == 2) {
                assertTrue(date.getDayOfMonth() <= 29, "February in leap year should have <= 29 days");
            }
        }
    }

    @Test
    void testNonLeapYearHandling() {
        DateGenerator generator = new DateGenerator();
        // Generate dates in February of non-leap years
        for (int i = 0; i < 20; i++) {
            LocalDate date = generator.generateWithYear(2019); // Non-leap year
            if (date.getMonthValue() == 2) {
                assertTrue(date.getDayOfMonth() <= 28, "February in non-leap year should have <= 28 days");
            }
        }
    }

    @Test
    void testFutureProducesFutureDates() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(101L).clock(clock).build());
        LocalDate today = LocalDate.now(clock);
        for (int i = 0; i < 50; i++) {
            assertTrue(generator.future().isAfter(today));
        }
    }

    @Test
    void testFutureWithMaxDaysRange() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(202L).clock(clock).build());
        Set<LocalDate> dates = new HashSet<>();
        for (int i = 0; i < 2_000; i++) {
            dates.add(generator.future(30));
        }
        // Tomorrow to the thirtieth day after the clock's day: thirty dates, both ends drawn.
        assertEquals(30, dates.size());
        assertEquals(
                LocalDate.of(2026, 6, 5),
                dates.stream().min(LocalDate::compareTo).orElseThrow());
        assertEquals(
                LocalDate.of(2026, 7, 4),
                dates.stream().max(LocalDate::compareTo).orElseThrow());
    }

    @Test
    void testFutureOfOneDayIsTomorrow() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(202L).clock(clock).build());
        for (int i = 0; i < 200; i++) {
            assertEquals(LocalDate.of(2026, 6, 5), generator.future(1));
        }
    }

    @Test
    void testFutureWithoutLimitReachesTenYearsOfDays() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(101L).clock(clock).build());
        DateGenerator limited = new DateGenerator(
                GeneratorConfig.builder().seed(101L).clock(clock).build());
        LocalDate today = LocalDate.now(clock);
        for (int i = 0; i < 500; i++) {
            LocalDate date = generator.future();
            assertEquals(limited.future(3650), date);
            assertTrue(date.isAfter(today) && !date.isAfter(today.plusDays(3650)), date.toString());
        }
    }

    @Test
    void testPastProducesPastDates() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(303L).clock(clock).build());
        LocalDate today = LocalDate.now(clock);
        for (int i = 0; i < 50; i++) {
            assertTrue(generator.past().isBefore(today));
        }
    }

    @Test
    void testPastWithMaxDaysRange() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(404L).clock(clock).build());
        Set<LocalDate> dates = new HashSet<>();
        for (int i = 0; i < 2_000; i++) {
            dates.add(generator.past(30));
        }
        // The thirtieth day before the clock's day to yesterday: thirty dates, both ends drawn.
        assertEquals(30, dates.size());
        assertEquals(
                LocalDate.of(2026, 5, 5),
                dates.stream().min(LocalDate::compareTo).orElseThrow());
        assertEquals(
                LocalDate.of(2026, 6, 3),
                dates.stream().max(LocalDate::compareTo).orElseThrow());
    }

    @Test
    void testPastOfOneDayIsYesterday() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(404L).clock(clock).build());
        for (int i = 0; i < 200; i++) {
            assertEquals(LocalDate.of(2026, 6, 3), generator.past(1));
        }
    }

    @Test
    void testPastWithoutLimitReachesTenYearsOfDays() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(303L).clock(clock).build());
        DateGenerator limited = new DateGenerator(
                GeneratorConfig.builder().seed(303L).clock(clock).build());
        LocalDate today = LocalDate.now(clock);
        for (int i = 0; i < 500; i++) {
            LocalDate date = generator.past();
            assertEquals(limited.past(3650), date);
            assertTrue(date.isBefore(today) && !date.isBefore(today.minusDays(3650)), date.toString());
        }
    }

    @Test
    void testSeededPastAndFutureDates() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        GeneratorConfig config =
                GeneratorConfig.builder().seed(42L).clock(clock).build();

        DateGenerator future = new DateGenerator(config);
        assertEquals(LocalDate.of(2026, 6, 9), future.future(7));
        assertEquals(LocalDate.of(2026, 6, 6), future.future(7));
        assertEquals(LocalDate.of(2026, 6, 6), future.future(7));
        assertEquals(LocalDate.of(2026, 6, 5), future.future(7));
        assertEquals(LocalDate.of(2026, 6, 11), future.future(7));

        DateGenerator past = new DateGenerator(config);
        assertEquals(LocalDate.of(2026, 6, 1), past.past(7));
        assertEquals(LocalDate.of(2026, 5, 29), past.past(7));
        assertEquals(LocalDate.of(2026, 5, 29), past.past(7));
        assertEquals(LocalDate.of(2026, 5, 28), past.past(7));
        assertEquals(LocalDate.of(2026, 6, 3), past.past(7));

        assertEquals(LocalDate.of(2028, 9, 23), new DateGenerator(config).future());
        assertEquals(LocalDate.of(2018, 9, 25), new DateGenerator(config).past());
    }

    @Test
    void testPastAndFutureFollowTheClockZone() {
        // 23:30 UTC on June 4 is already June 5 in Auckland.
        Clock clock = Clock.fixed(Instant.parse("2026-06-04T23:30:00Z"), ZoneId.of("Pacific/Auckland"));
        DateGenerator generator = new DateGenerator(
                GeneratorConfig.builder().seed(505L).clock(clock).build());
        assertEquals(LocalDate.of(2026, 6, 4), generator.past(1));
        assertEquals(LocalDate.of(2026, 6, 6), generator.future(1));
    }

    @Test
    void testBetweenWithinBounds() {
        DateGenerator generator =
                new DateGenerator(GeneratorConfig.builder().seed(505L).build());
        LocalDate min = LocalDate.of(2020, 1, 1);
        LocalDate max = LocalDate.of(2020, 12, 31);
        for (int i = 0; i < 50; i++) {
            LocalDate date = generator.between(min, max);
            assertFalse(date.isBefore(min));
            assertFalse(date.isAfter(max));
        }
    }

    @Test
    void testBetweenSingleDayReturnsExactDate() {
        DateGenerator generator = new DateGenerator();
        LocalDate date = LocalDate.of(2024, 6, 15);
        assertEquals(date, generator.between(date, date));
    }

    @Test
    void testFuturePastAndBetweenValidation() {
        DateGenerator generator = new DateGenerator();
        assertThrows(IllegalArgumentException.class, () -> generator.future(0));
        assertThrows(IllegalArgumentException.class, () -> generator.past(0));
        assertThrows(NullPointerException.class, () -> generator.between(null, LocalDate.now()));
        assertThrows(NullPointerException.class, () -> generator.between(LocalDate.now(), null));
        assertThrows(
                IllegalArgumentException.class,
                () -> generator.between(LocalDate.of(2025, 1, 2), LocalDate.of(2025, 1, 1)));
    }
}
