/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.BoundedGenerator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("PrimeGenerator")
class PrimeGeneratorTest {

    // Helper method to check if a number is prime
    private boolean isPrime(int n) {
        if (n < 2) return false;
        if (n == 2) return true;
        if (n % 2 == 0) return false;
        for (int i = 3; i * i <= n; i += 2) {
            if (n % i == 0) return false;
        }
        return true;
    }

    @Nested
    @DisplayName("Default Range")
    class DefaultRange {

        @Test
        @DisplayName("should use range [2, 1000) by default")
        void shouldUseDefaultRange() {
            PrimeGenerator generator = new PrimeGenerator();
            assertEquals(2, generator.getMin());
            assertEquals(1000, generator.getMax());
        }

        @Test
        @DisplayName("should generate only prime numbers")
        void shouldGenerateOnlyPrimes() {
            PrimeGenerator generator = new PrimeGenerator();
            for (int i = 0; i < 100; i++) {
                int value = generator.generate();
                assertTrue(isPrime(value), "Value should be prime, got: " + value);
                assertTrue(value >= 2 && value < 1000);
            }
        }

        @Test
        @DisplayName("should have 168 primes in default range")
        void shouldHaveCorrectPrimeCount() {
            PrimeGenerator generator = new PrimeGenerator();
            assertEquals(168, generator.getPrimeCount(), "There are 168 primes less than 1000");
        }
    }

    @Nested
    @DisplayName("Custom Range")
    class CustomRange {

        @Test
        @DisplayName("should generate primes in range [2, 20)")
        void shouldGeneratePrimesInSmallRange() {
            PrimeGenerator generator = new PrimeGenerator(2, 20);
            Set<Integer> expected = Set.of(2, 3, 5, 7, 11, 13, 17, 19);
            Set<Integer> generated = new HashSet<>();

            for (int i = 0; i < 100; i++) {
                int value = generator.generate();
                assertTrue(expected.contains(value), "Value should be in {2,3,5,7,11,13,17,19}, got: " + value);
                generated.add(value);
            }

            assertTrue(generated.size() >= 6, "Should generate most of the available primes");
        }

        @Test
        @DisplayName("should generate primes in range [10, 30)")
        void shouldGeneratePrimesInMidRange() {
            PrimeGenerator generator = new PrimeGenerator(10, 30);
            Set<Integer> expected = Set.of(11, 13, 17, 19, 23, 29);

            for (int i = 0; i < 50; i++) {
                int value = generator.generate();
                assertTrue(expected.contains(value), "Value should be in {11,13,17,19,23,29}, got: " + value);
            }

            assertEquals(6, generator.getPrimeCount());
        }

        @Test
        @DisplayName("should generate large primes in range [1000, 2000)")
        void shouldGenerateLargePrimes() {
            PrimeGenerator generator = new PrimeGenerator(1000, 2000);
            for (int i = 0; i < 50; i++) {
                int value = generator.generate();
                assertTrue(isPrime(value), "Value should be prime, got: " + value);
                assertTrue(value >= 1000 && value < 2000);
            }

            assertEquals(135, generator.getPrimeCount(), "There are 135 primes in [1000, 2000)");
        }
    }

    @Nested
    @DisplayName("Edge Cases")
    class EdgeCases {

        @Test
        @DisplayName("should throw when no primes exist in range")
        void shouldThrowWhenNoPrimesExist() {
            assertThrows(IllegalStateException.class, () -> new PrimeGenerator(0, 2), "No primes in [0, 2)");
        }

        @Test
        @DisplayName("should throw when range is [1, 2)")
        void shouldThrowForRangeOne() {
            assertThrows(IllegalStateException.class, () -> new PrimeGenerator(1, 2));
        }

        @Test
        @DisplayName("should handle range with single prime")
        void shouldHandleSinglePrime() {
            PrimeGenerator generator = new PrimeGenerator(2, 3);
            for (int i = 0; i < 20; i++) {
                assertEquals(2, generator.generate(), "Should always generate 2");
            }
            assertEquals(1, generator.getPrimeCount());
        }

        @Test
        @DisplayName("min > max is rejected instead of swapped")
        void shouldHandleReversedBounds() {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> new PrimeGenerator(20, 2));
            assertTrue(ex.getMessage().contains("min must be less than max"), ex.getMessage());
        }
    }

    @Nested
    @DisplayName("Seeded Generation")
    class SeededGeneration {

        @Test
        @DisplayName("should produce identical sequences with same seed")
        void shouldProduceIdenticalSequences() {
            PrimeGenerator gen1 = new PrimeGenerator(2, 100, seeded(42L));
            PrimeGenerator gen2 = new PrimeGenerator(2, 100, seeded(42L));

            for (int i = 0; i < 50; i++) {
                assertEquals(
                        gen1.generate(), gen2.generate(), "Generators with same seed should produce identical values");
            }
        }

        @Test
        @DisplayName("should produce different sequences with different seeds")
        void shouldProduceDifferentSequences() {
            PrimeGenerator gen1 = new PrimeGenerator(2, 100, seeded(42L));
            PrimeGenerator gen2 = new PrimeGenerator(2, 100, seeded(99L));

            Set<Integer> seq1 = new HashSet<>();
            Set<Integer> seq2 = new HashSet<>();

            for (int i = 0; i < 20; i++) {
                seq1.add(gen1.generate());
                seq2.add(gen2.generate());
            }

            // Different seeds should produce different distributions
            // (not necessarily different sets, but likely)
            assertTrue(seq1.size() > 5 && seq2.size() > 5);
        }
    }

    @Nested
    @DisplayName("List Generation")
    class ListGeneration {

        @Test
        @DisplayName("should generate list of prime numbers")
        void shouldGenerateListOfPrimes() {
            PrimeGenerator generator = new PrimeGenerator(2, 50);
            var list = generator.generateList(20);

            assertEquals(20, list.size());
            for (int prime : list) {
                assertTrue(isPrime(prime), "All values should be prime");
                assertTrue(prime >= 2 && prime < 50);
            }
        }
    }

    @Nested
    @DisplayName("Explicit range of generate(min, max)")
    class ExplicitRange {

        @Test
        @DisplayName("a range inside the constructor's gives primes of that range only")
        void rangeInsideTheConstructorRange() {
            BoundedGenerator<Integer> generator = new PrimeGenerator(seeded(42L));

            assertEquals(17, generator.generate(17, 18));
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < 200; i++) {
                int value = generator.generate(100, 130);
                assertTrue(isPrime(value) && value >= 100 && value < 130, "got " + value);
                seen.add(value);
            }
            assertEquals(Set.of(101, 103, 107, 109, 113, 127), seen);
        }

        @Test
        @DisplayName("a range outside the constructor's gives primes of that range")
        void rangeOutsideTheConstructorRange() {
            BoundedGenerator<Integer> generator = new PrimeGenerator(2, 20, seeded(42L));

            for (int i = 0; i < 100; i++) {
                int value = generator.generate(1_000, 1_100);
                assertTrue(isPrime(value) && value >= 1_000 && value < 1_100, "got " + value);
                int low = generator.generate(0, 3);
                assertEquals(2, low);
            }
            assertEquals(1_009, generator.generate(1_000, 1_010));
        }

        @Test
        @DisplayName("a range that overlaps the constructor's gives primes of that range")
        void rangeOverlappingTheConstructorRange() {
            BoundedGenerator<Integer> generator = new PrimeGenerator(10, 30, seeded(42L));
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < 300; i++) {
                seen.add(generator.generate(2, 14));
            }
            assertEquals(Set.of(2, 3, 5, 7, 11, 13), seen);
        }

        @Test
        @DisplayName("a reversed or empty range is rejected, and a range without a prime fails as the constructor does")
        void invalidRanges() {
            BoundedGenerator<Integer> generator = new PrimeGenerator(seeded(42L));

            assertThrows(IllegalArgumentException.class, () -> generator.generate(20, 10));
            assertThrows(IllegalArgumentException.class, () -> generator.generate(20, 20));
            IllegalStateException inside = assertThrows(IllegalStateException.class, () -> generator.generate(24, 29));
            assertEquals("No prime numbers exist in range [24, 29)", inside.getMessage());
            IllegalStateException outside =
                    assertThrows(IllegalStateException.class, () -> generator.generate(1_130, 1_151));
            assertEquals("No prime numbers exist in range [1130, 1151)", outside.getMessage());
            assertThrows(IllegalStateException.class, () -> generator.generate(-10, 2));
        }

        @Test
        @DisplayName("generate() draws from the constructor's range as before, for the same seed")
        void noArgumentGenerateIsUnchanged() {
            PrimeGenerator generator = new PrimeGenerator(seeded(42L));
            PrimeGenerator explicit = new PrimeGenerator(seeded(42L));

            assertEquals(List.of(233, 383, 227, 977, 797, 601, 619, 167), generator.generateList(8));
            for (int i = 0; i < 50; i++) {
                assertEquals(new PrimeGenerator(seeded(i)).generate(), new PrimeGenerator(seeded(i)).generate(2, 1000));
            }
            assertEquals(new PrimeGenerator(seeded(42L)).generateList(20), explicitList(explicit, 20));
        }

        @Test
        @DisplayName("a range near the largest int is computed without an array as long as its maximum")
        void rangeNearTheLargestInt() {
            PrimeGenerator generator = new PrimeGenerator(Integer.MAX_VALUE - 100, Integer.MAX_VALUE, seeded(42L));

            assertEquals(
                    List.of(
                            Integer.MAX_VALUE - 98,
                            Integer.MAX_VALUE - 84,
                            Integer.MAX_VALUE - 68,
                            Integer.MAX_VALUE - 60,
                            Integer.MAX_VALUE - 18),
                    sortedPrimes(generator));
            int value = new PrimeGenerator(seeded(42L)).generate(Integer.MAX_VALUE - 20, Integer.MAX_VALUE);
            assertEquals(Integer.MAX_VALUE - 18, value);
        }

        private List<Integer> explicitList(PrimeGenerator generator, int size) {
            List<Integer> values = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                values.add(generator.generate(generator.getMin(), generator.getMax()));
            }
            return values;
        }

        private List<Integer> sortedPrimes(PrimeGenerator generator) {
            Set<Integer> seen = new TreeSet<>();
            for (int i = 0; i < 200; i++) {
                seen.add(generator.generate());
            }
            assertEquals(seen.size(), generator.getPrimeCount());
            return new ArrayList<>(seen);
        }
    }

    private static GeneratorConfig seeded(long seed) {
        return GeneratorConfig.builder().seed(seed).build();
    }
}
