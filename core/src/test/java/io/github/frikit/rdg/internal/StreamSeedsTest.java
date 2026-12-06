/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.github.frikit.rdg.generator.GenerationRecipe;
import io.github.frikit.rdg.generator.GeneratorConfig;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.SplittableRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("StreamSeeds derives what GenerationRecipe.deriveChildSeed and GeneratorConfig.deriveSeed give")
class StreamSeedsTest {

    /** The increment SplittableRandom adds to its state before it finalizes it into a value. */
    private static final long SPLITTABLE_RANDOM_GAMMA = 0x9e3779b97f4a7c15L;

    private static final List<String> NAMES =
            List.of("", "x", "orderId", "straße", "名前", "a|b:c", "😀", "\uD800", "lone \uDC00 low", "trailing \uD83D");

    @Test
    @DisplayName("a schema value's identity folded in steps gives the seed that deriveChildSeed gives")
    void foldedIdentityEqualsDerivedSeed() {
        Random random = new Random(11L);
        int[] indexes = {0, 1, 9, 10, 99, 100, 249, 1_000_000, Integer.MAX_VALUE, -1, -10, Integer.MIN_VALUE};
        for (long seed : new long[] {0L, 7L, -1L, Long.MIN_VALUE, random.nextLong()}) {
            long prefix = StreamSeeds.fold(StreamSeeds.start(seed), "schema|record=".getBytes(StandardCharsets.UTF_8));
            for (String name : NAMES) {
                byte[] suffix = ("|field=" + name.length() + ':' + name).getBytes(StandardCharsets.UTF_8);
                for (int index : indexes) {
                    assertFolds(seed, prefix, suffix, index, name);
                }
                for (int i = 0; i < 200; i++) {
                    assertFolds(seed, prefix, suffix, random.nextInt(), name);
                }
            }
        }
    }

    @Test
    @DisplayName("any identity folded in parts and finished once gives the seed that deriveChildSeed gives")
    void identityInPartsEqualsDerivedSeed() {
        Random random = new Random(29L);
        List<String> identities = new ArrayList<>(List.of(
                "x",
                "item10",
                "straße",
                "名前",
                "😀😀",
                "a\uD800b",
                "schema|member=4:name",
                "built-in:java.lang.String"));
        identities.add("long-" + "abcdefghij".repeat(1_000));
        identities.add("名前😀".repeat(500));
        for (int i = 0; i < 300; i++) {
            identities.add(randomIdentity(random));
        }
        for (long seed : new long[] {0L, 1L, -1L, Long.MIN_VALUE, Long.MAX_VALUE, random.nextLong()}) {
            for (String identity : identities) {
                long expected = GenerationRecipe.deriveChildSeed(seed, identity);
                assertEquals(expected, StreamSeeds.finish(StreamSeeds.fold(StreamSeeds.start(seed), utf8(identity))));
                // Split at every code point boundary, an empty first or last part included.
                int[] boundaries = boundaries(identity, random);
                for (int boundary : boundaries) {
                    long folded = StreamSeeds.fold(
                            StreamSeeds.fold(StreamSeeds.start(seed), utf8(identity.substring(0, boundary))),
                            utf8(identity.substring(boundary)));
                    assertEquals(expected, StreamSeeds.finish(folded), identity + " split at " + boundary);
                }
            }
        }
    }

    @Test
    @DisplayName("the finalizer is SplitMix64's, which SplittableRandom applies to its state")
    void finishIsTheSplitMix64Finalizer() {
        Random random = new Random(31L);
        long[] states = new long[1_000 + 5];
        states[0] = 0L;
        states[1] = -1L;
        states[2] = Long.MIN_VALUE;
        states[3] = Long.MAX_VALUE;
        states[4] = 1L;
        for (int i = 5; i < states.length; i++) {
            states[i] = random.nextLong();
        }
        for (long state : states) {
            assertEquals(
                    new SplittableRandom(state - SPLITTABLE_RANDOM_GAMMA).nextLong(),
                    StreamSeeds.finish(state),
                    Long.toHexString(state));
        }
        // The first two outputs of splitmix64.c started from state 0, whose states are one and two increments.
        assertEquals(0L, StreamSeeds.finish(0L));
        assertEquals(0xe220a8397b1dcdafL, StreamSeeds.finish(SPLITTABLE_RANDOM_GAMMA));
        assertEquals(0x6e789e6aa1b965f4L, StreamSeeds.finish(2 * SPLITTABLE_RANDOM_GAMMA));
    }

    @Test
    @DisplayName("a text's seed is its UTF-8 bytes hashed from the start and finished once")
    void textSeedEqualsDeriveSeed() {
        Random random = new Random(37L);
        List<String> texts =
                new ArrayList<>(List.of("1", "42", "seed", "straße", "名前", "😀", "a\uD800", "x".repeat(5_000)));
        for (int i = 0; i < 300; i++) {
            String text = randomIdentity(random);
            if (!text.isBlank()) {
                texts.add(text);
            }
        }
        for (String text : texts) {
            assertEquals(GeneratorConfig.deriveSeed(text), StreamSeeds.textSeed(utf8(text)), text);
        }
        // A text's seed and a child seed are different derivations: no parent seed precedes the text.
        assertNotEquals(GeneratorConfig.deriveSeed("orders"), GenerationRecipe.deriveChildSeed(0L, "orders"));
    }

    private static void assertFolds(long seed, long prefix, byte[] suffix, int index, String name) {
        String identity = "schema|record=" + index + "|field=" + name.length() + ':' + name;
        assertEquals(
                GenerationRecipe.deriveChildSeed(seed, identity),
                StreamSeeds.finish(StreamSeeds.fold(StreamSeeds.foldDecimal(prefix, index), suffix)),
                identity);
    }

    /** A non-blank identity of up to 40 code points from ASCII, Latin, CJK and emoji, with no line break. */
    private static String randomIdentity(Random random) {
        int[][] ranges = {{0x21, 0x7e}, {0xa1, 0x24f}, {0x4e00, 0x9fff}, {0x1f600, 0x1f64f}};
        StringBuilder text = new StringBuilder("k");
        int length = random.nextInt(40);
        for (int i = 0; i < length; i++) {
            int[] range = ranges[random.nextInt(ranges.length)];
            text.appendCodePoint(range[0] + random.nextInt(range[1] - range[0] + 1));
        }
        return text.toString();
    }

    /** Every code point boundary of a short identity, or 50 of them of a long one, both ends included. */
    private static int[] boundaries(String identity, Random random) {
        int codePoints = identity.codePointCount(0, identity.length());
        if (codePoints <= 50) {
            int[] all = new int[codePoints + 1];
            for (int i = 0; i <= codePoints; i++) {
                all[i] = identity.offsetByCodePoints(0, i);
            }
            return all;
        }
        int[] some = new int[52];
        some[0] = 0;
        some[1] = identity.length();
        for (int i = 2; i < some.length; i++) {
            some[i] = identity.offsetByCodePoints(0, random.nextInt(codePoints + 1));
        }
        return some;
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
