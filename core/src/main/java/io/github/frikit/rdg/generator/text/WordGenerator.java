/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.text;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Generates natural-looking pseudo-words with Chance.js-style syllable and length controls.
 */
public final class WordGenerator implements Generator<String> {

    static {
        io.github.frikit.rdg.internal.Reseeding.register(WordGenerator.class, WordGenerator::reseedTo);
    }

    /**
     * Reseeds this generator and its syllable stream, which then give what ones built from its configuration
     * with this seed give.
     */
    void reseedTo(long seed) {
        random.setSeed(seed);
        syllableGenerator.reseedTo(io.github.frikit.rdg.generator.GenerationRecipe.deriveChildSeed(seed, "syllable"));
    }

    /** The most syllables, words or characters one call gives. */
    private static final int MAX_SIZE = 1_000_000;

    private final Random random;
    private final Locale locale;
    private final SyllableGenerator syllableGenerator;

    /**
     * Creates a generator with default configuration.
     */
    public WordGenerator() {
        this(GeneratorConfig.defaults());
    }

    /**
     * Creates a generator with explicit configuration.
     *
     * @param config generator configuration; must not be null
     */
    public WordGenerator(GeneratorConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        this.locale = config.getLocale();
        this.random = config.createRandom();
        this.syllableGenerator = new SyllableGenerator(config.forChildStream("syllable"));
    }

    /**
     * Checks a number of syllables, words or characters: positive, and no more than the stated maximum, past
     * which a request is a mistake that would otherwise end in an overflowing size or an exhausted heap.
     */
    private static void requireSize(int size, String name) {
        if (size <= 0) {
            throw new IllegalArgumentException(name + " must be positive, got: " + size);
        }
        if (size > MAX_SIZE) {
            throw new IllegalArgumentException(name + " must be at most " + MAX_SIZE + ", got: " + size);
        }
    }

    /**
     * Generates a random pseudo-word using 2-4 syllables.
     */
    @Override
    public String generate() {
        return generate(random.nextInt(3) + 2);
    }

    /**
     * Generates a pseudo-word using exactly {@code syllables} generated syllables.
     *
     * @param syllables number of syllables; from 1 to 1,000,000
     * @return generated lowercase word
     * @throws IllegalArgumentException if {@code syllables} is outside that range
     */
    public String generate(int syllables) {
        requireSize(syllables, "syllables");
        StringBuilder sb = new StringBuilder(syllables * 4);
        for (int i = 0; i < syllables; i++) {
            sb.append(syllableGenerator.generate());
        }
        return sb.toString();
    }

    /**
     * Generates a space-separated sequence of pseudo-words with fixed count.
     *
     * @param count number of words; from 1 to 1,000,000
     * @return words separated by single spaces
     * @throws IllegalArgumentException if {@code count} is outside that range
     */
    public String generateWords(int count) {
        requireSize(count, "count");
        List<String> words = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            words.add(generate());
        }
        return String.join(" ", words);
    }

    /**
     * Generates a space-separated sequence of pseudo-words where the word count is sampled
     * from the inclusive range [{@code minWords}, {@code maxWords}].
     *
     * @param minWords minimum number of words (inclusive), must be positive
     * @param maxWords maximum number of words (inclusive), must be >= minWords and at most 1,000,000
     * @return words separated by single spaces
     * @throws IllegalArgumentException if the bounds are outside those ranges
     */
    public String generateWords(int minWords, int maxWords) {
        if (minWords <= 0) {
            throw new IllegalArgumentException("minWords must be positive, got: " + minWords);
        }
        if (maxWords < minWords) {
            throw new IllegalArgumentException("maxWords must be >= minWords, got: " + maxWords + " < " + minWords);
        }
        requireSize(maxWords, "maxWords");
        int count = minWords + random.nextInt(maxWords - minWords + 1);
        return generateWords(count);
    }

    /**
     * Generates a pseudo-word with exact character {@code length}.
     *
     * @param length desired word length; from 1 to 1,000,000
     * @return generated lowercase word with exact length
     * @throws IllegalArgumentException if {@code length} is outside that range
     */
    public String generateByLength(int length) {
        requireSize(length, "length");
        StringBuilder sb = new StringBuilder(length + 4);
        while (sb.length() < length) {
            sb.append(syllableGenerator.generate());
        }
        if (sb.length() > length) {
            sb.setLength(length);
        }
        return sb.toString();
    }

    /**
     * Generates a word with an option bag similar to Chance.js {@code word({syllables, length})}.
     *
     * <p>If both options are provided, {@code length} takes precedence.
     *
     * @param options option bag; must not be null
     * @return generated lowercase word
     */
    public String generate(WordOptions options) {
        Objects.requireNonNull(options, "options must not be null");
        if (options.length() != null) {
            return generateByLength(options.length());
        }
        if (options.syllables() != null) {
            return generate(options.syllables());
        }
        return generate();
    }

    /**
     * Generates a word.
     * Alias for {@link #generate()}.
     *
     * @return generated word
     */
    public String generateWord() {
        return generate();
    }

    /**
     * Returns the locale this generator is configured with.
     */
    public Locale getLocale() {
        return locale;
    }

    /**
     * Option bag for {@link #generate(WordOptions)}.
     *
     * @param syllables optional syllable count (from 1 to 1,000,000)
     * @param length    optional exact character length (from 1 to 1,000,000)
     */
    public record WordOptions(
            @org.jspecify.annotations.Nullable Integer syllables,
            @org.jspecify.annotations.Nullable Integer length) {

        public WordOptions {
            if (syllables != null) {
                requireSize(syllables, "syllables");
            }
            if (length != null) {
                requireSize(length, "length");
            }
        }

        /**
         * Creates options with only syllable control.
         */
        public static WordOptions withSyllables(int syllables) {
            return new WordOptions(syllables, null);
        }

        /**
         * Creates options with only length control.
         */
        public static WordOptions withLength(int length) {
            return new WordOptions(null, length);
        }
    }
}
