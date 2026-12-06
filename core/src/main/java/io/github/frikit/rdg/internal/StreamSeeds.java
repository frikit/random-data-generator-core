/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.internal;

/**
 * The one derivation of seeds: the seed of a named child stream, which
 * {@code GenerationRecipe.deriveChildSeed(long, String)} gives, and the seed of a text, which
 * {@code GeneratorConfig.deriveSeed(String)} gives.
 *
 * <p>Both hash bytes with FNV-1a 64 and pass the hash through {@link #finish(long)}, a 64-bit finalizer, exactly
 * once, when the hash is handed out as a seed. FNV-1a alone ends with a multiplication, so two names that differ
 * only in their last character hash to values that differ in few low bits, and {@code java.util.Random} seeded
 * with them gives correlated first draws; the finalizer spreads every input bit over the whole seed.
 *
 * <p>A caller who derives many seeds that share a prefix folds the prefix once and builds no identity string:
 * {@code deriveChildSeed(seed, identity)} equals {@code finish(fold(start(seed), identity.getBytes(UTF_8)))} for
 * an identity that it accepts, one that is not blank and holds no line break. The states that {@link #start},
 * {@link #fold} and {@link #foldDecimal} return are hash states, never seeds: only {@link #finish} makes a seed,
 * and a child's children start from that finished seed. Folding the UTF-8 bytes of two strings one after the
 * other equals folding the bytes of their concatenation when no surrogate pair spans the join, as when the first
 * ends or the second starts with an ASCII character.
 *
 * <p>This package is not exported, so this is not public API.
 */
public final class StreamSeeds {

    private static final long FNV1A_64_OFFSET_BASIS = 0xcbf29ce484222325L;
    private static final long FNV1A_64_PRIME = 0x100000001b3L;

    private StreamSeeds() {}

    /**
     * The hash after a parent seed's eight bytes, lowest first, which every derived child seed starts with.
     *
     * @param parentSeed seed of the parent stream
     * @return hash state
     */
    public static long start(long parentSeed) {
        long hash = FNV1A_64_OFFSET_BASIS;
        for (int shift = 0; shift < Long.SIZE; shift += Byte.SIZE) {
            hash ^= (parentSeed >>> shift) & 0xffL;
            hash *= FNV1A_64_PRIME;
        }
        return hash;
    }

    /**
     * Folds bytes into a hash state.
     *
     * @param hash  hash state
     * @param bytes bytes to fold, in order
     * @return hash state
     */
    public static long fold(long hash, byte[] bytes) {
        for (byte value : bytes) {
            hash ^= value & 0xffL;
            hash *= FNV1A_64_PRIME;
        }
        return hash;
    }

    /**
     * Folds the characters of {@code Integer.toString(value)}, which are ASCII and so their own UTF-8 bytes.
     *
     * @param hash  hash state
     * @param value integer whose decimal text to fold
     * @return hash state
     */
    public static long foldDecimal(long hash, int value) {
        if (value < 0) {
            hash ^= '-';
            hash *= FNV1A_64_PRIME;
        }
        // The digits of the magnitude, most significant first; the negative range is one longer than the positive.
        long magnitude = Math.abs((long) value);
        long divisor = 1;
        while (divisor * 10 <= magnitude) {
            divisor *= 10;
        }
        for (; divisor > 0; divisor /= 10) {
            hash ^= '0' + (magnitude / divisor) % 10;
            hash *= FNV1A_64_PRIME;
        }
        return hash;
    }

    /**
     * The seed that a hash state gives: the state passed through a 64-bit avalanche finalizer.
     *
     * <p>The finalizer is the one SplitMix64 applies to its output (Guy L. Steele, Doug Lea and Christine H. Flood,
     * "Fast Splittable Pseudorandom Number Generators", OOPSLA 2014), with the shifts and multipliers of David
     * Stafford's "Mix13" variant ("Better Bit Mixing - Improving on MurmurHash3's 64-bit Finalizer", 2011), which
     * Sebastiano Vigna's public-domain {@code splitmix64.c} uses and {@code java.util.SplittableRandom} applies as
     * well. It is a bijection, so distinct hash states give distinct seeds.
     *
     * @param hash hash state
     * @return seed
     */
    public static long finish(long hash) {
        long z = hash;
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    /**
     * The seed of a text: its UTF-8 bytes folded from the start of the hash, with no parent seed, then finished.
     *
     * @param bytes UTF-8 bytes of the text
     * @return seed
     */
    public static long textSeed(byte[] bytes) {
        return finish(fold(FNV1A_64_OFFSET_BASIS, bytes));
    }
}
