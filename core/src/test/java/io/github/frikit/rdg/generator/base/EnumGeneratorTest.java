/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Generators;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("EnumGenerator")
class EnumGeneratorTest {

    @Test
    @DisplayName("generate() returns a value from the enum constants")
    void generateReturnsEnumConstant() {
        EnumGenerator<Colour> gen = new EnumGenerator<>(Colour.class);
        Set<Colour> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) seen.add(gen.generate());
        // At least one value from the enum must appear
        assertFalse(seen.isEmpty());
        seen.forEach(v -> assertNotNull(v));
    }

    @Test
    @DisplayName("generate() covers all constants over many samples")
    void generateCoversAllConstants() {
        EnumGenerator<Colour> gen = new EnumGenerator<>(Colour.class);
        Set<Colour> seen = new HashSet<>();
        for (int i = 0; i < 300; i++) seen.add(gen.generate());
        assertEquals(Set.of(Colour.values()), seen);
    }

    @Test
    @DisplayName("seeded constructor produces identical sequences")
    void seededReproducibility() {
        EnumGenerator<Colour> a = new EnumGenerator<>(Colour.class, 7L);
        EnumGenerator<Colour> b = new EnumGenerator<>(Colour.class, 7L);
        for (int i = 0; i < 50; i++) {
            assertEquals(a.generate(), b.generate());
        }
    }

    @Test
    @DisplayName("null enum class throws NullPointerException")
    void nullClassThrows() {
        assertThrows(NullPointerException.class, () -> new EnumGenerator<>(null));
    }

    @Test
    @DisplayName("empty enum (no constants) throws IllegalArgumentException")
    void emptyEnumThrows() {
        assertThrows(IllegalArgumentException.class, () -> new EnumGenerator<>(Empty.class));
    }

    @Test
    @DisplayName("non-enum class (getEnumConstants returns null) throws IllegalArgumentException")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void nonEnumClassThrows() {
        Class nonEnum = String.class;
        assertThrows(IllegalArgumentException.class, () -> new EnumGenerator<>(nonEnum));
    }

    @Test
    @DisplayName("a generator from a seeded configuration repeats, and draws as a Random with that seed")
    void seededConfigurationRepeats() {
        GeneratorConfig config = GeneratorConfig.builder().seed(7L).build();
        EnumGenerator<Colour> a = new EnumGenerator<>(Colour.class, config);
        EnumGenerator<Colour> b = new EnumGenerator<>(Colour.class, config);
        EnumGenerator<Colour> fromSeed = new EnumGenerator<>(Colour.class, 7L);

        List<Colour> values = a.generateList(30);

        assertEquals(values, b.generateList(30));
        assertEquals(values, fromSeed.generateList(30));
        assertEquals(List.of(Colour.GREEN, Colour.BLUE, Colour.RED, Colour.GREEN, Colour.GREEN), values.subList(0, 5));
    }

    @Test
    @DisplayName("a generator from a configuration with a caller-owned Random draws from that Random")
    void callerOwnedRandomIsUsed() {
        Random owned = new Random(11L);
        EnumGenerator<Colour> generator = new EnumGenerator<>(
                Colour.class, GeneratorConfig.builder().random(owned).build());

        List<Colour> values = generator.generateList(5);

        Random expected = new Random(11L);
        List<Colour> want = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            want.add(Colour.values()[expected.nextInt(3)]);
        }
        assertEquals(want, values);
        assertEquals(expected.nextLong(), owned.nextLong());
    }

    @Test
    @DisplayName("a child stream of a configuration gives the values of that child's seed")
    void childStreamIsFollowed() {
        GeneratorConfig parent = GeneratorConfig.builder().seed(42L).build();
        GeneratorConfig child = parent.forChildStream("status");

        assertEquals(
                new EnumGenerator<>(Colour.class, child.getSeed().getAsLong()).generateList(20),
                new EnumGenerator<>(Colour.class, child).generateList(20));
    }

    @Test
    @DisplayName("the configuration constructor rejects a null class or configuration")
    void configurationConstructorRejectsNull() {
        GeneratorConfig config = GeneratorConfig.defaults();
        assertThrows(NullPointerException.class, () -> new EnumGenerator<Colour>(null, config));
        NullPointerException noConfig = assertThrows(
                NullPointerException.class, () -> new EnumGenerator<>(Colour.class, (GeneratorConfig) null));
        assertEquals("config must not be null", noConfig.getMessage());
        assertThrows(IllegalArgumentException.class, () -> new EnumGenerator<>(Empty.class, config));
    }

    @Test
    @DisplayName("Generators.ofEnum builds the same generators as the constructors")
    void facadeFactories() {
        GeneratorConfig config = GeneratorConfig.builder().seed(3L).build();

        assertEquals(
                new EnumGenerator<>(Colour.class, config).generateList(20),
                Generators.ofEnum(Colour.class, config).generateList(20));
        Set<Colour> seen = new HashSet<>(Generators.ofEnum(Colour.class).generateList(300));
        assertEquals(Set.of(Colour.values()), seen);
    }

    private enum Colour {
        RED,
        GREEN,
        BLUE
    }

    /**
     * An enum with no constants — triggers the length == 0 guard.
     */
    private enum Empty {}
}
