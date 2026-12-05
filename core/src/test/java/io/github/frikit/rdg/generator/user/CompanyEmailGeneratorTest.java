/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.DataRegistryContext;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.locale.LocaleDataBundle;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import org.hibernate.validator.HibernateValidator;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CompanyEmailGenerator")
class CompanyEmailGeneratorTest {

    private static final Validator VALIDATOR = Validation.byProvider(HibernateValidator.class)
            .configure()
            .messageInterpolator(new ParameterMessageInterpolator())
            .buildValidatorFactory()
            .getValidator();

    @Test
    @DisplayName("generate returns company-style email")
    void generate() {
        String email = new CompanyEmailGenerator(Locale.US).generate();
        assertTrue(email.matches("[a-z0-9.]+@[a-z0-9]+\\.[a-z]{2,}"));
    }

    @Test
    @DisplayName("generate with fixed company name uses normalized label")
    void generateWithCompany() {
        CompanyEmailGenerator gen = new CompanyEmailGenerator(Locale.GERMANY);
        String email = gen.generate("Muller & Sohne GmbH");
        assertTrue(email.contains("@mullersohnegmbh."));
    }

    @Test
    @DisplayName("a company name longer than a domain label gives a label of 63 characters that @Email accepts")
    void longCompanyNameKeepsTheLabelLimit() {
        CompanyEmailGenerator gen = new CompanyEmailGenerator(
                GeneratorConfig.builder().seed(42L).locale(Locale.US).build());

        for (String companyName : List.of("a".repeat(64), "Ab ".repeat(40), "x".repeat(500))) {
            String email = gen.generate(companyName);
            String domain = email.substring(email.indexOf('@') + 1);
            String label = domain.substring(0, domain.lastIndexOf('.'));

            assertEquals(63, label.length(), email);
            assertTrue(VALIDATOR.validate(new Address(email)).isEmpty(), email);
        }
        String exact = gen.generate("b".repeat(63));
        assertTrue(exact.endsWith("@" + "b".repeat(63) + ".test"), exact);
    }

    @Test
    @DisplayName("registered names longer than a local part give one of 64 characters that @Email accepts")
    void longRegisteredNamesKeepTheLocalPartLimit() {
        String first = "a".repeat(63);
        String last = "b".repeat(70);
        DataRegistryContext context = DataRegistryContext.builder()
                .registerLocaleData(LocaleDataBundle.builder(Locale.US)
                        .firstNames(new String[] {first}, new String[] {first})
                        .lastNames(last)
                        .build())
                .build();
        CompanyEmailGenerator gen = new CompanyEmailGenerator(GeneratorConfig.builder()
                .seed(42L)
                .locale(Locale.US)
                .registryContext(context)
                .build());

        Set<String> localParts = new TreeSet<>();
        for (int i = 0; i < 60; i++) {
            String email = gen.generate("Acme");
            assertTrue(VALIDATOR.validate(new Address(email)).isEmpty(), email);
            localParts.add(email.substring(0, email.indexOf('@')));
        }
        // first.last loses the dot the cut would leave at its end; initial + last and first + last keep 64.
        assertEquals(Set.of(first, "a" + "b".repeat(63), first + "b"), localParts);
    }

    @Test
    @DisplayName("blank company name falls back to generated domain")
    void blankCompanyName() {
        CompanyEmailGenerator gen = new CompanyEmailGenerator();
        String email = gen.generate("___");
        assertTrue(email.contains("@"));
        assertFalse(email.substring(email.indexOf('@') + 1).startsWith("."));
    }

    @Test
    @DisplayName("seeded generation is reproducible")
    void seeded() {
        GeneratorConfig cfg =
                GeneratorConfig.builder().seed(99L).locale(Locale.US).build();
        CompanyEmailGenerator a = new CompanyEmailGenerator(cfg);
        CompanyEmailGenerator b = new CompanyEmailGenerator(cfg);
        assertEquals(a.generate(), b.generate());
    }

    @Test
    @DisplayName("null inputs are rejected")
    void nullValidation() {
        CompanyEmailGenerator gen = new CompanyEmailGenerator();
        assertThrows(NullPointerException.class, () -> new CompanyEmailGenerator((GeneratorConfig) null));
        assertThrows(NullPointerException.class, () -> gen.generate(null));
    }

    @Test
    @DisplayName("local-part generator supports concatenated first+last branch")
    void localPartDefaultBranch() throws Exception {
        CompanyEmailGenerator gen = new CompanyEmailGenerator(
                GeneratorConfig.builder().seed(12L).locale(Locale.US).build());
        Field randomField = CompanyEmailGenerator.class.getDeclaredField("random");
        randomField.setAccessible(true);
        randomField.set(gen, new Random() {

            @Override
            public int nextInt(int bound) {
                if (bound == 3) {
                    return 2;
                }
                return super.nextInt(bound);
            }
        });

        String email = gen.generate("Acme");
        String localPart = email.substring(0, email.indexOf('@'));
        assertFalse(localPart.contains("."));
        assertTrue(localPart.matches("[a-z0-9]+"));
    }

    @Test
    @DisplayName("local-part generator supports dotted first.last branch")
    void localPartDottedBranch() throws Exception {
        CompanyEmailGenerator gen = new CompanyEmailGenerator(
                GeneratorConfig.builder().seed(12L).locale(Locale.US).build());
        Field randomField = CompanyEmailGenerator.class.getDeclaredField("random");
        randomField.setAccessible(true);
        randomField.set(gen, new Random() {

            @Override
            public int nextInt(int bound) {
                if (bound == 3) {
                    return 0;
                }
                return super.nextInt(bound);
            }
        });

        String email = gen.generate("Acme");
        String localPart = email.substring(0, email.indexOf('@'));
        assertTrue(localPart.contains("."));
        assertTrue(localPart.matches("[a-z0-9]+\\.[a-z0-9]+"));
    }

    @Test
    @DisplayName("non-latin names fall back to employee/user local-part defaults")
    void localPartBlankFallback() {
        CompanyEmailGenerator gen = new CompanyEmailGenerator(Locale.JAPAN);
        String email = gen.generate("Acme");
        String localPart = email.substring(0, email.indexOf('@'));
        assertTrue(localPart.contains("employee") || localPart.contains("user"));
    }

    /** A consumer's bean, so that Hibernate Validator checks the address as it would in an application. */
    private static final class Address {

        @Email private final String value;

        Address(String value) {
            this.value = value;
        }
    }
}
