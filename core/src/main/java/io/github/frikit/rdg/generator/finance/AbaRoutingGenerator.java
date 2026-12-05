/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.finance;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.Objects;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * Generates US ABA routing transit numbers: nine digits whose first two are a prefix the Federal Reserve
 * uses and whose last is the valid check digit. The seven digits between are random, so a number is not
 * necessarily one that is assigned.
 *
 * <p>Use an explicit {@link GeneratorConfig} and select
 * {@link BankingSafetyPolicy#REALISTIC_UNCLASSIFIED} only for isolated compatibility fixtures.
 * The default configured policy is {@link BankingSafetyPolicy#DISABLED}.
 */
public final class AbaRoutingGenerator implements Generator<String> {

    /**
     * The first two digits a routing number can have: 00 for the United States Government, 01 to 12 for the
     * twelve Federal Reserve districts, 21 to 32 for thrift institutions and 61 to 72 for electronic
     * transactions (the district plus 20 and plus 60), and 80 for traveler's checks. Source: the American
     * Bankers Association's Routing Number Policy, and the routing number guide of Regulation CC (12 CFR
     * Part 229, Appendix A).
     */
    private static final int[] PREFIXES = IntStream.concat(
                    IntStream.concat(IntStream.rangeClosed(0, 12), IntStream.rangeClosed(21, 32)),
                    IntStream.concat(IntStream.rangeClosed(61, 72), IntStream.of(80)))
            .toArray();

    private final Random random;
    private final BankingSafetyPolicy bankingSafetyPolicy;

    public AbaRoutingGenerator(GeneratorConfig config) {
        GeneratorConfig effective = Objects.requireNonNull(config, "config must not be null");
        this.random = effective.createRandom();
        this.bankingSafetyPolicy = effective.getBankingSafetyPolicy();
    }

    @Override
    public String generate() {
        bankingSafetyPolicy.requireRealisticOutput();
        int[] digits = new int[9];
        int prefix = PREFIXES[random.nextInt(PREFIXES.length)];
        digits[0] = prefix / 10;
        digits[1] = prefix % 10;
        for (int i = 2; i < 8; i++) {
            digits[i] = random.nextInt(10);
        }
        int checksum = (10
                        - (3 * (digits[0] + digits[3] + digits[6])
                                        + 7 * (digits[1] + digits[4] + digits[7])
                                        + (digits[2] + digits[5]))
                                % 10)
                % 10;
        digits[8] = checksum;
        StringBuilder out = new StringBuilder(9);
        for (int digit : digits) {
            out.append(digit);
        }
        return out.toString();
    }
}
