/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.datetime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("TimezoneGenerator")
class TimezoneGeneratorTest {

    @Test
    @DisplayName("generate returns a valid zone id")
    void generate() {
        String zone = new TimezoneGenerator().generate();
        assertDoesNotThrow(() -> ZoneId.of(zone));
    }

    @Test
    @DisplayName("locale-aware generation prefers locale country zones")
    void localeAware() {
        TimezoneGenerator us = new TimezoneGenerator(Locale.US);
        assertTrue(us.localeZones().contains(us.generate()));

        TimezoneGenerator de = new TimezoneGenerator(Locale.GERMANY);
        assertTrue(de.localeZones().contains(de.generate()));
    }

    @Test
    @DisplayName("localeZones lists a country's zones in a fixed order")
    void localeZonesInAFixedOrder() {
        assertEquals(
                List.of("America/New_York", "America/Chicago", "America/Denver", "America/Los_Angeles"),
                new ArrayList<>(new TimezoneGenerator(Locale.US).localeZones()));
        assertEquals(
                List.of("Australia/Sydney", "Australia/Melbourne", "Australia/Perth"),
                new ArrayList<>(new TimezoneGenerator(new Locale("en", "AU")).localeZones()));
        assertEquals(
                List.of("America/Sao_Paulo", "America/Manaus"),
                new ArrayList<>(new TimezoneGenerator(new Locale("pt", "BR")).localeZones()));
        assertEquals(List.of("Europe/Berlin"), new ArrayList<>(new TimezoneGenerator(Locale.GERMANY).localeZones()));
    }

    @Test
    @DisplayName("localeZones cannot be changed")
    void localeZonesIsUnmodifiable() {
        Set<String> zones = new TimezoneGenerator(Locale.US).localeZones();
        assertThrows(UnsupportedOperationException.class, () -> zones.add("Europe/London"));
        assertThrows(UnsupportedOperationException.class, () -> zones.remove("America/Denver"));
        Set<String> none = new TimezoneGenerator(Locale.ENGLISH).localeZones();
        assertThrows(UnsupportedOperationException.class, () -> none.add("Europe/London"));
    }

    @Test
    @DisplayName("locale with no country falls back to global zones and empty locale zones")
    void localeWithoutCountryFallback() {
        TimezoneGenerator languageOnly = new TimezoneGenerator(Locale.ENGLISH);
        assertTrue(languageOnly.localeZones().isEmpty());
        assertDoesNotThrow(() -> ZoneId.of(languageOnly.generate()));
    }

    @Test
    @DisplayName("generateOffset returns offset id")
    void offset() {
        String offset = new TimezoneGenerator(Locale.UK).generateOffset();
        assertTrue(offset.equals("Z") || offset.matches("[+-]\\d{2}:\\d{2}"));
    }

    @Test
    @DisplayName("generateOffset uses configured clock instant")
    void offsetUsesConfiguredClock() {
        Clock summer = Clock.fixed(Instant.parse("2026-06-04T12:00:00Z"), ZoneId.of("UTC"));
        GeneratorConfig config =
                GeneratorConfig.builder().locale(Locale.UK).clock(summer).build();

        assertEquals("+01:00", new TimezoneGenerator(config).generateOffset());
    }

    @Test
    @DisplayName("timezone aliases delegate to core methods")
    void aliases() {
        GeneratorConfig config =
                GeneratorConfig.builder().seed(11L).locale(Locale.US).build();
        TimezoneGenerator alias = new TimezoneGenerator(config);
        TimezoneGenerator core = new TimezoneGenerator(config);
        assertEquals(core.generate(), alias.generateTimezone());
        assertEquals(core.generateOffset(), alias.generateUtcOffset());
    }

    @Test
    @DisplayName("seeded generation is reproducible")
    void seeded() {
        GeneratorConfig config =
                GeneratorConfig.builder().seed(77L).locale(Locale.US).build();
        TimezoneGenerator a = new TimezoneGenerator(config);
        TimezoneGenerator b = new TimezoneGenerator(config);
        assertEquals(a.generate(), b.generate());
    }

    @Test
    @DisplayName("null config is rejected")
    void nullConfig() {
        assertThrows(NullPointerException.class, () -> new TimezoneGenerator((GeneratorConfig) null));
    }
}
