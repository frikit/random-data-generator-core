/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Generators;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("BigDecimalGenerator")
class BigDecimalGeneratorTest {

    private static final int SAMPLES = 50;

    @Nested
    @DisplayName("Default construction")
    class DefaultTest {

        @Test
        @DisplayName("generate() returns non-null")
        void notNull() {
            assertNotNull(new BigDecimalGenerator().generate());
        }

        @Test
        @DisplayName("generated value has scale 2")
        void scaleIsTwo() {
            for (int i = 0; i < SAMPLES; i++) {
                assertEquals(2, new BigDecimalGenerator().generate().scale());
            }
        }

        @Test
        @DisplayName("generated value is in [0, 1_000_000]")
        void inDefaultRange() {
            BigDecimal lo = BigDecimal.ZERO;
            BigDecimal hi = new BigDecimal("1000000");
            for (int i = 0; i < SAMPLES; i++) {
                BigDecimal v = new BigDecimalGenerator().generate();
                assertTrue(v.compareTo(lo) >= 0 && v.compareTo(hi) <= 0, "Expected [0, 1000000], got: " + v);
            }
        }
    }

    @Nested
    @DisplayName("Custom range")
    class CustomRangeTest {

        @Test
        @DisplayName("generated value is in [0.01, 9.99]")
        void customRange() {
            BigDecimal lo = new BigDecimal("0.01");
            BigDecimal hi = new BigDecimal("9.99");
            BigDecimalGenerator gen = new BigDecimalGenerator(lo, hi);
            for (int i = 0; i < SAMPLES; i++) {
                BigDecimal v = gen.generate();
                assertTrue(v.compareTo(lo) >= 0 && v.compareTo(hi) <= 0, "Expected [0.01, 9.99], got: " + v);
            }
        }

        @Test
        @DisplayName("3-arg constructor (min, max, scale) uses custom scale")
        void threeArgConstructorCustomScale() {
            BigDecimal lo = BigDecimal.ZERO;
            BigDecimal hi = new BigDecimal("100");
            BigDecimalGenerator gen = new BigDecimalGenerator(lo, hi, 4);
            for (int i = 0; i < SAMPLES; i++) {
                BigDecimal v = gen.generate();
                assertEquals(4, v.scale(), "Expected scale 4");
                assertTrue(v.compareTo(lo) >= 0 && v.compareTo(hi) <= 0, "Expected [0, 100], got: " + v);
            }
        }

        @Test
        @DisplayName("seeded generator is reproducible")
        void seededReproducibility() {
            BigDecimal lo = BigDecimal.ZERO;
            BigDecimal hi = new BigDecimal("100");
            BigDecimalGenerator a = new BigDecimalGenerator(lo, hi, 2, seeded(42L));
            BigDecimalGenerator b = new BigDecimalGenerator(lo, hi, 2, seeded(42L));
            for (int i = 0; i < SAMPLES; i++) {
                assertEquals(a.generate(), b.generate());
            }
        }
    }

    @Nested
    @DisplayName("Generators factory")
    class GeneratorsFactoryTest {

        @Test
        @DisplayName("Generators.ofBigDecimal() returns non-null value")
        void ofBigDecimalDefault() {
            assertNotNull(Generators.ofBigDecimal().generate());
        }

        @Test
        @DisplayName("Generators.ofBigDecimal(min, max) stays in range")
        void ofBigDecimalRange() {
            BigDecimal lo = new BigDecimal("1.00");
            BigDecimal hi = new BigDecimal("5.00");
            BigDecimal v = Generators.ofBigDecimal(lo, hi).generate();
            assertNotNull(v);
            assertTrue(v.compareTo(lo) >= 0 && v.compareTo(hi) <= 0);
        }
    }

    @Nested
    @DisplayName("Validation")
    class ValidationTest {

        @Test
        @DisplayName("min >= max throws IllegalArgumentException")
        void minGteMaxThrows() {
            BigDecimal v = new BigDecimal("5");
            assertThrows(IllegalArgumentException.class, () -> new BigDecimalGenerator(v, v));
        }

        @Test
        @DisplayName("negative scale throws IllegalArgumentException")
        void negativeScaleThrows() {
            assertThrows(
                    IllegalArgumentException.class, () -> new BigDecimalGenerator(BigDecimal.ZERO, BigDecimal.TEN, -1));
        }

        @Test
        @DisplayName("bound that overflows long when scaled throws IllegalArgumentException")
        void scaledBoundOverflowThrows() {
            // 1e30 scaled by 10^0 exceeds Long.MAX_VALUE — previously narrowed silently via longValue().
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new BigDecimalGenerator(BigDecimal.ZERO, new BigDecimal("1E30"), 0));
        }

        @Test
        @DisplayName("max scaled to Long.MAX_VALUE throws (no room for exclusive bound)")
        void exclusiveBoundOverflowThrows() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new BigDecimalGenerator(BigDecimal.ZERO, new BigDecimal(Long.MAX_VALUE), 0));
        }
    }

    @Nested
    @DisplayName("Bounds finer than the scale")
    class FinerBoundsTest {

        @Test
        @DisplayName("seeded values of bounds at the scale, or coarser, are the pinned ones")
        void seededValuesOfBoundsAtTheScale() {
            assertEquals(
                    List.of("8.75", "7.13", "5.82", "8.69", "7.33"),
                    draws(new BigDecimalGenerator(new BigDecimal("0.01"), new BigDecimal("9.99"), 2, seeded(42L)), 5));
            assertEquals(
                    List.of("2.735", "-3.559", "5.483", "3.586", "5.091"),
                    draws(new BigDecimalGenerator(new BigDecimal("-5"), new BigDecimal("5.5"), 3, seeded(7L)), 5));
            assertEquals(
                    List.of("612954.84", "175352.83", "813618.90"), draws(new BigDecimalGenerator(seeded(42L)), 3));
        }

        @Test
        @DisplayName("a positive range between two steps of the scale gives its only value")
        void positiveRangeWithOneValue() {
            BigDecimalGenerator generator =
                    new BigDecimalGenerator(new BigDecimal("0.005"), new BigDecimal("0.015"), 2, seeded(1L));
            for (int i = 0; i < SAMPLES; i++) {
                assertEquals(new BigDecimal("0.01"), generator.generate());
            }
        }

        @Test
        @DisplayName("a negative range between two steps of the scale gives its only value")
        void negativeRangeWithOneValue() {
            BigDecimalGenerator generator =
                    new BigDecimalGenerator(new BigDecimal("-0.015"), new BigDecimal("-0.005"), 2, seeded(1L));
            for (int i = 0; i < SAMPLES; i++) {
                assertEquals(new BigDecimal("-0.01"), generator.generate());
            }
        }

        @Test
        @DisplayName("a range around one step of the scale gives that step")
        void rangeAroundOneStep() {
            BigDecimalGenerator generator =
                    new BigDecimalGenerator(new BigDecimal("1.999"), new BigDecimal("2.001"), 2, seeded(1L));
            for (int i = 0; i < SAMPLES; i++) {
                assertEquals(new BigDecimal("2.00"), generator.generate());
            }
        }

        @Test
        @DisplayName("finer bounds are rounded into the range, and both ends of it are reached")
        void finerBoundsAreRoundedInward() {
            BigDecimalGenerator generator =
                    new BigDecimalGenerator(new BigDecimal("-0.035"), new BigDecimal("0.035"), 2, seeded(3L));
            Set<BigDecimal> seen = new TreeSet<>();
            for (int i = 0; i < 400; i++) {
                seen.add(generator.generate());
            }
            assertEquals(
                    List.of("-0.03", "-0.02", "-0.01", "0.00", "0.01", "0.02", "0.03"),
                    seen.stream().map(BigDecimal::toPlainString).toList());

            BigDecimalGenerator positive =
                    new BigDecimalGenerator(new BigDecimal("0.005"), new BigDecimal("0.035"), 2, seeded(3L));
            BigDecimalGenerator negative =
                    new BigDecimalGenerator(new BigDecimal("-0.035"), new BigDecimal("-0.005"), 2, seeded(3L));
            Set<BigDecimal> above = new TreeSet<>();
            Set<BigDecimal> below = new TreeSet<>();
            for (int i = 0; i < 200; i++) {
                above.add(positive.generate());
                below.add(negative.generate());
            }
            assertEquals(
                    List.of("0.01", "0.02", "0.03"),
                    above.stream().map(BigDecimal::toPlainString).toList());
            assertEquals(
                    List.of("-0.03", "-0.02", "-0.01"),
                    below.stream().map(BigDecimal::toPlainString).toList());
        }

        @Test
        @DisplayName("a range that holds no value of the scale is rejected")
        void rangeWithoutAValueIsRejected() {
            IllegalArgumentException positive = assertThrows(
                    IllegalArgumentException.class,
                    () -> new BigDecimalGenerator(new BigDecimal("1.001"), new BigDecimal("1.009"), 2));
            assertEquals("no value with 2 decimal places lies in [1.001, 1.009]", positive.getMessage());
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new BigDecimalGenerator(new BigDecimal("-1.009"), new BigDecimal("-1.001"), 2));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> Generators.ofBigDecimal(new BigDecimal("0.001"), new BigDecimal("0.009")));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new BigDecimalGenerator(new BigDecimal("0.1"), new BigDecimal("0.9"), 0, seeded(1L)));
        }

        @Test
        @DisplayName("every value lies inside its bounds at its scale, for bounds drawn from a fixed seed")
        void everyValueLiesInsideItsBounds() {
            Random cases = new Random(20261205L);
            int generators = 0;
            for (int i = 0; i < 2_000; i++) {
                BigDecimal first = BigDecimal.valueOf(cases.nextInt(4_001) - 2_000, cases.nextInt(5));
                BigDecimal second = BigDecimal.valueOf(cases.nextInt(4_001) - 2_000, cases.nextInt(5));
                if (first.compareTo(second) == 0) {
                    continue;
                }
                BigDecimal min = first.min(second);
                BigDecimal max = first.max(second);
                int scale = cases.nextInt(4);
                boolean holdsAValue =
                        min.setScale(scale, RoundingMode.CEILING).compareTo(max.setScale(scale, RoundingMode.FLOOR))
                                <= 0;
                if (!holdsAValue) {
                    assertThrows(
                            IllegalArgumentException.class,
                            () -> new BigDecimalGenerator(min, max, scale, seeded(1L)),
                            () -> "[" + min + ", " + max + "] scale " + scale);
                    continue;
                }
                generators++;
                BigDecimalGenerator generator = new BigDecimalGenerator(min, max, scale, seeded(i));
                for (int draw = 0; draw < 20; draw++) {
                    BigDecimal value = generator.generate();
                    assertEquals(scale, value.scale());
                    assertTrue(
                            value.compareTo(min) >= 0 && value.compareTo(max) <= 0,
                            () -> value + " outside [" + min + ", " + max + "] scale " + scale);
                }
            }
            assertTrue(generators > 1_000, "cases with a value: " + generators);
        }

        private static List<String> draws(BigDecimalGenerator generator, int count) {
            return generator.generateList(count).stream()
                    .map(BigDecimal::toPlainString)
                    .toList();
        }
    }

    private static GeneratorConfig seeded(long seed) {
        return GeneratorConfig.builder().seed(seed).build();
    }
}
