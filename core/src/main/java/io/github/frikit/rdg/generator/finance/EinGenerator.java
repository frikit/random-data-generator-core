/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.finance;

import io.github.frikit.rdg.generator.BusinessTaxIdentifierSafetyPolicy;
import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Generates US EIN (Employer Identification Number) values: a prefix the IRS assigns and seven random
 * digits. An EIN has no check digit.
 */
public final class EinGenerator implements Generator<String> {

    /**
     * The prefixes the IRS assigns: those of its campuses, of online applications and of the Small Business
     * Administration. It assigns none of 00, 07, 08, 09, 17, 18, 19, 28, 29, 49, 69, 70, 78, 79, 89, 96 and
     * 97. Source: IRS, "How EINs are assigned and valid EIN prefixes".
     */
    private static final int[] PREFIXES = {
        1, 2, 3, 4, 5, 6, 10, 11, 12, 13, 14, 15, 16, 20, 21, 22, 23, 24, 25, 26, 27, 30, 31, 32, 33, 34, 35, 36, 37,
        38, 39, 40, 41, 42, 43, 44, 45, 46, 47, 48, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66,
        67, 68, 71, 72, 73, 74, 75, 76, 77, 80, 81, 82, 83, 84, 85, 86, 87, 88, 90, 91, 92, 93, 94, 95, 98, 99
    };

    private final Random random;
    private final BusinessTaxIdentifierSafetyPolicy safetyPolicy;

    /**
     * Creates a generator from explicit configuration.
     *
     * @param config the generator configuration; must not be {@code null}
     */
    public EinGenerator(GeneratorConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        this.random = config.createRandom();
        this.safetyPolicy = config.getBusinessTaxIdentifierSafetyPolicy();
    }

    /**
     * Generates formatted EIN value ({@code NN-NNNNNNN}).
     */
    @Override
    public String generate() {
        requireRealisticOutput();
        int prefix = PREFIXES[random.nextInt(PREFIXES.length)];
        int suffix = random.nextInt(10_000_000);
        return String.format(Locale.ROOT, "%02d-%07d", prefix, suffix);
    }

    /**
     * Generates EIN digits without separator.
     */
    public String generateUnformatted() {
        return generate().replace("-", "");
    }

    private void requireRealisticOutput() {
        if (safetyPolicy == BusinessTaxIdentifierSafetyPolicy.DISABLED) {
            throw new IllegalStateException("Business tax-identifier generation is disabled by default; select "
                    + "businessTaxIdentifierSafetyPolicy(REALISTIC_UNCLASSIFIED) only for isolated fixtures");
        }
    }
}
