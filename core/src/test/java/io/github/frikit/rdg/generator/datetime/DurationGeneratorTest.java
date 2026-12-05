/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.datetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DurationGenerator")
class DurationGeneratorTest {

    @Test
    @DisplayName("generate() returns positive duration")
    void generateDefault() {
        Duration d = new DurationGenerator().generate();
        assertNotNull(d);
        assertTrue(d.getSeconds() >= 1);
    }

    @Test
    @DisplayName("betweenSeconds(min,max) respects inclusive range")
    void betweenSeconds() {
        DurationGenerator gen =
                new DurationGenerator(GeneratorConfig.builder().seed(41L).build());
        for (int i = 0; i < 30; i++) {
            Duration d = gen.betweenSeconds(10, 20);
            assertTrue(d.getSeconds() >= 10 && d.getSeconds() <= 20);
        }
        assertEquals(Duration.ofSeconds(15), gen.betweenSeconds(15, 15));
    }

    @Test
    @DisplayName("betweenSeconds validates range")
    void betweenSecondsValidation() {
        DurationGenerator gen = new DurationGenerator();
        assertThrows(IllegalArgumentException.class, () -> gen.betweenSeconds(-1, 10));
        assertThrows(IllegalArgumentException.class, () -> gen.betweenSeconds(10, 9));
    }

    @Test
    @DisplayName("seeded generators are reproducible")
    void seededReproducibility() {
        GeneratorConfig cfg = GeneratorConfig.builder().seed(123L).build();
        DurationGenerator a = new DurationGenerator(cfg);
        DurationGenerator b = new DurationGenerator(cfg);
        for (int i = 0; i < 20; i++) {
            assertEquals(a.generate(), b.generate());
        }
    }

    @Test
    @DisplayName("null config throws NullPointerException")
    void nullConfig() {
        assertThrows(NullPointerException.class, () -> new DurationGenerator(null));
    }

    @Test
    @DisplayName("between(Duration,Duration) respects inclusive range")
    void betweenDuration() {
        DurationGenerator gen =
                new DurationGenerator(GeneratorConfig.builder().seed(7L).build());
        Duration min = Duration.ofMinutes(5);
        Duration max = Duration.ofMinutes(15);
        for (int i = 0; i < 30; i++) {
            Duration d = gen.between(min, max);
            assertTrue(d.compareTo(min) >= 0 && d.compareTo(max) <= 0);
        }
        assertEquals(Duration.ofMinutes(10), gen.between(Duration.ofMinutes(10), Duration.ofMinutes(10)));
    }

    @Test
    @DisplayName("between(Duration,Duration) rounds the lower bound up and the upper bound down to whole seconds")
    void betweenDurationRoundsBoundsInward() {
        DurationGenerator gen =
                new DurationGenerator(GeneratorConfig.builder().seed(42L).build());
        Duration min = Duration.ofSeconds(5).plusNanos(900_000_000);
        Duration max = Duration.ofSeconds(6).plusNanos(100_000_000);
        for (int i = 0; i < 100; i++) {
            assertEquals(Duration.ofSeconds(6), gen.between(min, max));
            Duration d = gen.between(Duration.ofMillis(1_500), Duration.ofMillis(3_900));
            assertTrue(d.equals(Duration.ofSeconds(2)) || d.equals(Duration.ofSeconds(3)), d.toString());
        }
        assertEquals(Duration.ofSeconds(7), gen.between(Duration.ofMillis(6_001), Duration.ofSeconds(7)));
        assertEquals(Duration.ofSeconds(7), gen.between(Duration.ofSeconds(7), Duration.ofMillis(7_999)));
    }

    @Test
    @DisplayName("between(Duration,Duration) rejects a range that holds no whole second")
    void betweenDurationWithoutAWholeSecondIsRejected() {
        DurationGenerator gen = new DurationGenerator();
        Duration[][] ranges = {
            {Duration.ofMillis(1_500), Duration.ofMillis(1_900)},
            {Duration.ofMillis(900), Duration.ofMillis(950)},
            {Duration.ofMillis(1), Duration.ofMillis(1)},
            {Duration.ofSeconds(Long.MAX_VALUE, 1), Duration.ofSeconds(Long.MAX_VALUE, 999_999_999)}
        };
        for (Duration[] range : ranges) {
            IllegalArgumentException failure =
                    assertThrows(IllegalArgumentException.class, () -> gen.between(range[0], range[1]));
            assertEquals("[" + range[0] + ", " + range[1] + "] holds no whole second", failure.getMessage());
        }
    }

    @Test
    @DisplayName("between(Duration,Duration) reaches the largest whole second")
    void betweenDurationAtTheLargestSecond() {
        DurationGenerator gen = new DurationGenerator();
        Duration largest = Duration.ofSeconds(Long.MAX_VALUE);
        assertEquals(largest, gen.between(largest, Duration.ofSeconds(Long.MAX_VALUE, 999_999_999)));
        assertEquals(
                largest,
                gen.between(
                        Duration.ofSeconds(Long.MAX_VALUE - 1, 1), Duration.ofSeconds(Long.MAX_VALUE, 999_999_999)));
    }

    @Test
    @DisplayName("between(Duration,Duration) keeps the seeded values of whole-second bounds")
    void seededBetweenWholeSeconds() {
        DurationGenerator gen =
                new DurationGenerator(GeneratorConfig.builder().seed(42L).build());
        List<Duration> durations = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            durations.add(gen.between(Duration.ofMinutes(5), Duration.ofMinutes(15)));
        }
        assertEquals(
                List.of(
                        Duration.parse("PT10M4S"),
                        Duration.parse("PT7M17S"),
                        Duration.parse("PT7M36S"),
                        Duration.parse("PT6M8S"),
                        Duration.parse("PT9M56S")),
                durations);
    }

    @Test
    @DisplayName("between(Duration,Duration) validates arguments")
    void betweenDurationValidates() {
        DurationGenerator gen = new DurationGenerator();
        assertThrows(NullPointerException.class, () -> gen.between(null, Duration.ofSeconds(1)));
        assertThrows(NullPointerException.class, () -> gen.between(Duration.ofSeconds(1), null));
        assertThrows(IllegalArgumentException.class, () -> gen.between(Duration.ofSeconds(-1), Duration.ofSeconds(1)));
        assertThrows(IllegalArgumentException.class, () -> gen.between(Duration.ofSeconds(5), Duration.ofSeconds(1)));
    }

    @Test
    @DisplayName("the full non-negative second range samples without overflow")
    void fullSecondRangeDoesNotOverflow() {
        DurationGenerator gen =
                new DurationGenerator(GeneratorConfig.builder().seed(13L).build());

        for (int i = 0; i < 1_000; i++) {
            Duration duration = gen.betweenSeconds(0, Long.MAX_VALUE);
            assertTrue(!duration.isNegative(), duration.toString());
        }
        Duration full = new DurationGenerator(
                        GeneratorConfig.builder().seed(13L).build())
                .between(Duration.ZERO, Duration.ofSeconds(Long.MAX_VALUE));
        assertEquals(
                new DurationGenerator(GeneratorConfig.builder().seed(13L).build()).betweenSeconds(0, Long.MAX_VALUE),
                full);
    }

    @Test
    @DisplayName("ranges that fit keep their seeded values")
    void fittingRangesKeepSeededValues() {
        DurationGenerator gen =
                new DurationGenerator(GeneratorConfig.builder().seed(17L).build());
        java.util.Random reference = new java.util.Random(17L);

        assertEquals(Duration.ofSeconds(10 + reference.nextLong(91)), gen.betweenSeconds(10, 100));
        assertEquals(Duration.ofSeconds(1 + reference.nextLong(Long.MAX_VALUE)), gen.betweenSeconds(1, Long.MAX_VALUE));
    }
}
