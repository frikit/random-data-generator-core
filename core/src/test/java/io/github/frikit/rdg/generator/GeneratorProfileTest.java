/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("GeneratorProfile")
class GeneratorProfileTest {

    @Test
    @DisplayName("STRICT preset creates deterministic tight config")
    void strictPreset() {
        GeneratorConfig config = GeneratorProfile.STRICT.createConfig(Locale.GERMANY);
        assertEquals(Locale.GERMANY, config.getLocale());
        assertTrue(config.getSeed().isPresent());
        assertEquals(1L, config.getSeed().getAsLong());
        assertEquals(3, config.getMinStringLength());
        assertEquals(12, config.getMaxStringLength());
        assertEquals(1, config.getMinCollectionSize());
        assertEquals(6, config.getMaxCollectionSize());
    }

    @Test
    @DisplayName("REALISTIC preset keeps unset seed and broader ranges")
    void realisticPreset() {
        GeneratorConfig config = GeneratorProfile.REALISTIC.createConfig();
        assertTrue(config.getSeed().isEmpty());
        assertEquals(5, config.getMinStringLength());
        assertEquals(24, config.getMaxStringLength());
        assertEquals(1, config.getMinCollectionSize());
        assertEquals(12, config.getMaxCollectionSize());
    }

    @Test
    @DisplayName("FAST preset derives from a seeded base config, keeps its seed and overrides the ranges")
    void fastApplyToBase() {
        GeneratorConfig base = GeneratorConfig.builder()
                .locale(Locale.ITALY)
                .seed(99L)
                .stringLength(20, 40)
                .collectionSize(5, 15)
                .build();

        GeneratorConfig derived = GeneratorProfile.FAST.applyTo(base);
        assertEquals(Locale.ITALY, derived.getLocale());
        assertTrue(derived.getSeed().isPresent());
        assertEquals(99L, derived.getSeed().getAsLong());
        assertEquals(3, derived.getMinStringLength());
        assertEquals(10, derived.getMaxStringLength());
        assertEquals(0, derived.getMinCollectionSize());
        assertEquals(5, derived.getMaxCollectionSize());
        assertEquals("FAST", derived.getGenerationProfile());
    }

    @Test
    @DisplayName("applyTo keeps a base config's textual seed")
    void applyToKeepsATextualSeed() {
        GeneratorConfig base = GeneratorConfig.builder().seed("orders").build();

        GeneratorConfig strict = GeneratorProfile.STRICT.applyTo(base);

        assertEquals(Optional.of("orders"), strict.getStringSeed());
        assertEquals(base.getSeed(), strict.getSeed());
        assertEquals(12, strict.getMaxStringLength());
        assertEquals("STRICT", strict.getGenerationProfile());
    }

    @Test
    @DisplayName("applyTo keeps a base config's caller-owned Random, random factory or secure mode")
    void applyToKeepsACallerOwnedSource() {
        Random owned = new Random(7L);
        AtomicInteger calls = new AtomicInteger();

        GeneratorConfig withRandom = GeneratorProfile.STRICT.applyTo(
                GeneratorConfig.builder().random(owned).build());
        GeneratorConfig withFactory = GeneratorProfile.FAST.applyTo(GeneratorConfig.builder()
                .randomFactory(() -> {
                    calls.incrementAndGet();
                    return new Random(11L);
                })
                .build());
        GeneratorConfig secure = GeneratorProfile.FAST.applyTo(
                GeneratorConfig.builder().secureRandom().build());

        assertSame(owned, withRandom.createRandom());
        assertTrue(withRandom.getSeed().isEmpty());
        assertEquals(12, withRandom.getMaxStringLength());
        assertEquals(new Random(11L).nextLong(), withFactory.createRandom().nextLong());
        assertEquals(1, calls.get());
        assertTrue(withFactory.getSeed().isEmpty());
        assertEquals(10, withFactory.getMaxStringLength());
        assertTrue(secure.isSecureRandom());
        assertTrue(secure.createRandom() instanceof SecureRandom);
        assertTrue(secure.getSeed().isEmpty());
        assertEquals(5, secure.getMaxCollectionSize());
    }

    @Test
    @DisplayName("applyTo gives a base config without a random source the profile's seed")
    void applyToSeedsAnUnseededBase() {
        GeneratorConfig base = GeneratorConfig.builder().locale(Locale.ITALY).build();

        assertEquals(OptionalLong.of(1L), GeneratorProfile.STRICT.applyTo(base).getSeed());
        assertEquals(OptionalLong.of(0L), GeneratorProfile.FAST.applyTo(base).getSeed());
        assertEquals(
                OptionalLong.empty(), GeneratorProfile.REALISTIC.applyTo(base).getSeed());
        assertEquals(
                OptionalLong.of(99L),
                GeneratorProfile.REALISTIC
                        .applyTo(GeneratorConfig.builder().seed(99L).build())
                        .getSeed());
        assertEquals(Locale.ITALY, GeneratorProfile.STRICT.applyTo(base).getLocale());
    }

    @Test
    @DisplayName("applyToBuilder sets the profile's seed, which replaces the builder's random source")
    void applyToBuilderReplacesTheSource() {
        GeneratorConfig strict = GeneratorProfile.STRICT
                .applyToBuilder(GeneratorConfig.builder().seed(5L))
                .build();
        GeneratorConfig fast = GeneratorProfile.FAST
                .applyToBuilder(GeneratorConfig.builder().random(new Random(7L)))
                .build();
        GeneratorConfig realistic = GeneratorProfile.REALISTIC
                .applyToBuilder(GeneratorConfig.builder().seed(5L))
                .build();
        GeneratorConfig.Builder builder = GeneratorConfig.builder();

        assertEquals(OptionalLong.of(1L), strict.getSeed());
        assertEquals(6, strict.getMaxCollectionSize());
        assertEquals(OptionalLong.of(0L), fast.getSeed());
        assertTrue(fast.getRandom().isEmpty());
        assertEquals(OptionalLong.of(5L), realistic.getSeed());
        assertEquals(24, realistic.getMaxStringLength());
        assertSame(builder, GeneratorProfile.FAST.applyToBuilder(builder));
        assertEquals(
                OptionalLong.of(9L),
                GeneratorProfile.STRICT
                        .applyToBuilder(GeneratorConfig.builder())
                        .seed(9L)
                        .build()
                        .getSeed());
    }

    @Test
    @DisplayName("profile methods validate null arguments")
    void nullValidation() {
        assertThrows(NullPointerException.class, () -> GeneratorProfile.STRICT.applyToBuilder(null));
        assertThrows(NullPointerException.class, () -> GeneratorProfile.REALISTIC.applyTo(null));
    }
}
