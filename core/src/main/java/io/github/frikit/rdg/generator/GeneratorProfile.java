/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator;

import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Named configuration presets for common generation modes.
 *
 * <p>{@link #STRICT} and {@link #FAST} come with a fixed seed. {@link #createConfig()},
 * {@link #createConfig(Locale)} and {@link #applyToBuilder(GeneratorConfig.Builder)} set it, and as the
 * random source set last on a builder wins, it replaces a source the builder already had.
 * {@link #applyTo(GeneratorConfig)} keeps the random source of the configuration it is given, and sets the
 * profile's seed only where that configuration has none.
 */
public enum GeneratorProfile {

    /**
     * Deterministic (seed {@code 1}) and tighter default ranges.
     */
    STRICT(1L, 3, 12, 1, 6),

    /**
     * User-facing defaults with broader ranges and locale-first behavior. Sets no seed.
     */
    REALISTIC(null, 5, 24, 1, 12),

    /**
     * Performance-oriented defaults using inexpensive seeded PRNG (seed {@code 0}) and small payloads.
     */
    FAST(0L, 3, 10, 0, 5);

    private final @Nullable Long seed;
    private final int minStringLength;
    private final int maxStringLength;
    private final int minCollectionSize;
    private final int maxCollectionSize;

    GeneratorProfile(
            @Nullable Long seed,
            int minStringLength,
            int maxStringLength,
            int minCollectionSize,
            int maxCollectionSize) {
        this.seed = seed;
        this.minStringLength = minStringLength;
        this.maxStringLength = maxStringLength;
        this.minCollectionSize = minCollectionSize;
        this.maxCollectionSize = maxCollectionSize;
    }

    /**
     * Applies this profile template to an existing builder: its string-length and collection-size ranges
     * and, for a profile with a fixed seed, that seed, which replaces a random source the builder was
     * given before. Set a seed or another source after this call to keep it.
     *
     * @param builder builder to change
     * @return the same builder
     */
    public GeneratorConfig.Builder applyToBuilder(GeneratorConfig.Builder builder) {
        Objects.requireNonNull(builder, "builder");
        applyRanges(builder);
        if (seed != null) {
            builder.seed(seed);
        }
        return builder;
    }

    private GeneratorConfig.Builder applyRanges(GeneratorConfig.Builder builder) {
        return builder.stringLength(minStringLength, maxStringLength)
                .collectionSize(minCollectionSize, maxCollectionSize);
    }

    /**
     * Creates a new config for this profile with default locale.
     */
    public GeneratorConfig createConfig() {
        return applyToBuilder(GeneratorConfig.builder())
                .generationProfile(name())
                .build();
    }

    /**
     * Creates a new config for this profile and locale.
     */
    public GeneratorConfig createConfig(Locale locale) {
        return applyToBuilder(GeneratorConfig.builder().locale(locale))
                .generationProfile(name())
                .build();
    }

    /**
     * Derives a config from an existing base config using this profile: the base configuration with this
     * profile's string-length and collection-size ranges and its name.
     *
     * <p>The base configuration keeps its own random source: its numeric or textual seed, its caller-owned
     * {@link java.util.Random}, its random factory or its secure mode. Only a base configuration with none
     * of them takes the fixed seed of {@link #STRICT} or {@link #FAST}.
     *
     * @param baseConfig configuration to derive from
     * @return the derived configuration
     */
    public GeneratorConfig applyTo(GeneratorConfig baseConfig) {
        Objects.requireNonNull(baseConfig, "baseConfig");
        boolean hasRandomSource = baseConfig.getSeed().isPresent()
                || baseConfig.getRandom().isPresent()
                || baseConfig.getRandomFactory().isPresent()
                || baseConfig.isSecureRandom();
        GeneratorConfig.Builder builder = baseConfig.toBuilder();
        return (hasRandomSource ? applyRanges(builder) : applyToBuilder(builder))
                .generationProfile(name())
                .build();
    }
}
