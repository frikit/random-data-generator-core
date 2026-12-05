/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.network;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.internal.EmailLocalParts;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Generates URL-friendly slug values.
 */
public final class SlugGenerator implements Generator<String> {

    private static final String[] WORDS = {
        "quick",
        "brown",
        "fox",
        "lazy",
        "dog",
        "modern",
        "cloud",
        "data",
        "api",
        "user",
        "profile",
        "settings",
        "secure",
        "simple",
        "smart",
        "alpha",
        "beta",
        "release",
        "guide",
        "tutorial",
        "platform",
        "service",
        "digital",
        "network",
        "system"
    };

    private final Random random;

    /**
     * Creates a slug generator with default configuration.
     */
    public SlugGenerator() {
        this(GeneratorConfig.defaults());
    }

    /**
     * Creates a slug generator with the specified configuration.
     */
    public SlugGenerator(GeneratorConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        this.random = config.createRandom();
    }

    /**
     * Generates a slug with 2 to 4 words separated by '-'.
     */
    @Override
    public String generate() {
        int parts = 2 + random.nextInt(3);
        StringBuilder slug = new StringBuilder();
        for (int i = 0; i < parts; i++) {
            if (i > 0) {
                slug.append('-');
            }
            slug.append(WORDS[random.nextInt(WORDS.length)]);
        }
        return slug.toString();
    }

    /**
     * Converts arbitrary text into a lowercase ASCII slug of letters and digits joined by single hyphens.
     *
     * <p>A Latin letter is written in ASCII: it loses its diacritics ({@code Héllo Wörld} gives
     * {@code hello-world}), and {@code ß}, {@code æ}, {@code œ}, {@code ø}, {@code ł}, {@code đ}, {@code ð},
     * {@code þ} and {@code ı} become {@code ss}, {@code ae}, {@code oe}, {@code o}, {@code l}, {@code d},
     * {@code d}, {@code th} and {@code i}. Every run of other characters becomes one hyphen: spaces,
     * punctuation, and the letters of scripts that are not transliterated, such as Cyrillic, Greek or
     * Japanese. A text that leaves no letter or digit gives {@code n-a}.
     *
     * @param input the text; must not be {@code null}
     * @return the slug; never empty
     * @throws NullPointerException if {@code input} is {@code null}
     */
    public String slugify(String input) {
        Objects.requireNonNull(input, "input must not be null");
        String normalized = EmailLocalParts.foldLatin(input.trim().toLowerCase(Locale.ROOT));
        normalized = normalized.replaceAll("[^a-z0-9]+", "-");
        normalized = normalized.replaceAll("^-+|-+$", "");
        return normalized.isEmpty() ? "n-a" : normalized;
    }
}
