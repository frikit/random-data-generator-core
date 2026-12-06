/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.base;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.Objects;
import java.util.Random;
import java.util.random.RandomGenerator;

/**
 * Generates a random constant from an enum type.
 *
 * <pre>{@code
 *   EnumGenerator<Status> gen = new EnumGenerator<>(Status.class);
 *   Status s = gen.generate();
 *
 *   // Or through the facade, following a configuration's random source
 *   Status replayed = Generators.ofEnum(Status.class, config).generate();
 * }</pre>
 *
 * @param <E> the enum type
 */
public final class EnumGenerator<E extends Enum<E>> implements Generator<E> {

    private final E[] constants;
    private final RandomGenerator random;

    /**
     * Uses the default fast PRNG.
     *
     * @param enumClass the enum type; must not be {@code null} and must have a constant
     */
    public EnumGenerator(Class<E> enumClass) {
        this(enumClass, (Long) null);
    }

    /**
     * Uses a seeded {@link Random} for reproducible output.
     *
     * @param enumClass the enum type; must not be {@code null} and must have a constant
     * @param seed      the seed, or {@code null} for an unseeded generator; a literal {@code null}
     *                  argument needs a {@code (Long)} cast to choose this constructor
     */
    public EnumGenerator(Class<E> enumClass, @org.jspecify.annotations.Nullable Long seed) {
        this.constants = constantsOf(enumClass);
        this.random = seed != null ? new Random(seed) : new Random();
    }

    /**
     * Uses the configuration's random source, as the other base generators do: a seeded
     * configuration gives the values of a {@link Random} with that seed, and a configuration with
     * a caller-owned {@link Random} draws from it.
     *
     * @param enumClass the enum type; must not be {@code null} and must have a constant
     * @param config    generator configuration; must not be {@code null}
     */
    public EnumGenerator(Class<E> enumClass, GeneratorConfig config) {
        this.constants = constantsOf(enumClass);
        this.random = Objects.requireNonNull(config, "config must not be null").createRandom();
    }

    private static <E extends Enum<E>> E[] constantsOf(Class<E> enumClass) {
        Objects.requireNonNull(enumClass, "enumClass must not be null");
        E[] constants = enumClass.getEnumConstants();
        if (constants == null || constants.length == 0) {
            throw new IllegalArgumentException("Enum " + enumClass.getName() + " has no constants");
        }
        return constants;
    }

    @Override
    public E generate() {
        return constants[random.nextInt(constants.length)];
    }
}
