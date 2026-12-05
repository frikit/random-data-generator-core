/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.examples.jpms.openconsumer;

import io.github.frikit.rdg.generator.GenerationRecipe;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.datetime.SqlDateGenerator;
import io.github.frikit.rdg.generator.object.ObjectGenerator;
import java.time.LocalDate;

/**
 * Verifies reflective construction from a package opened to the random-data-generator-core module, that the
 * module knows its own version, and that a module which requires only it can use the {@code java.sql} values
 * its generators return.
 */
public final class OpenConsumer {

    private OpenConsumer() {}

    /**
     * Runs the executable consumer contract.
     *
     * @param args the version of random-data-generator-core that the build resolved
     */
    public static void main(String[] args) {
        verifyLibraryVersion(args[0]);
        verifySqlTypesAreReadable();

        GeneratorConfig config = GeneratorConfig.builder()
                .objectOverride(String.class, () -> "jpms-value")
                .build();

        PrivateFixture fixture = new ObjectGenerator<>(PrivateFixture.class, config).generate();
        if (!fixture.constructorRan
                || !"jpms-value".equals(fixture.constructorValue)
                || !"jpms-value".equals(fixture.mutableValue)) {
            throw new AssertionError("Qualified opens did not permit safe reflective construction");
        }
    }

    /**
     * This module does not require {@code java.sql} itself: it reads {@code java.sql.Date} because
     * {@code io.github.frikit.rdg} requires that module transitively.
     */
    private static void verifySqlTypesAreReadable() {
        LocalDate min = LocalDate.of(2020, 1, 1);
        LocalDate max = LocalDate.of(2020, 12, 31);
        LocalDate date = new SqlDateGenerator(min, max).generate().toLocalDate();
        if (date.isBefore(min) || date.isAfter(max)) {
            throw new AssertionError("A generated java.sql.Date is outside its range: " + date);
        }
    }

    /** A recipe names the release that wrote it; a named module has no manifest version to read it from. */
    private static void verifyLibraryVersion(String expected) {
        String current = GenerationRecipe.currentLibraryVersion();
        String recorded = GeneratorConfig.builder()
                .seed(42L)
                .build()
                .getGenerationRecipe()
                .orElseThrow()
                .getLibraryVersion();
        if (!expected.equals(current) || !expected.equals(recorded)) {
            throw new AssertionError("On the module path the library version is " + current + " and a recipe records "
                    + recorded + ", expected " + expected);
        }
    }

    static final class PrivateFixture {

        private final boolean constructorRan;
        private final String constructorValue;
        private String mutableValue;

        private PrivateFixture(String constructorValue) {
            this.constructorRan = true;
            this.constructorValue = constructorValue;
        }
    }
}
