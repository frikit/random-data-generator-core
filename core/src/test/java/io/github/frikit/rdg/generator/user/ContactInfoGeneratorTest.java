/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.DataRegistryContext;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Generators;
import io.github.frikit.rdg.generator.Vocabulary;
import io.github.frikit.rdg.generator.locale.LocaleDataBundle;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ContactInfoGenerator")
class ContactInfoGeneratorTest {

    @Test
    @DisplayName("generates a coherent structured contact payload")
    void generateContactInfo() {
        ContactInfo info = new ContactInfoGenerator(Locale.US).generate();

        assertNotNull(info);
        assertEquals(info.firstName() + " " + info.lastName(), info.name());
        assertTrue(info.age() >= 18 && info.age() <= 90);
        assertTrue(info.phone().matches("\\d+"));
        assertEquals(info.phone(), info.phoneFormatted().replaceAll("\\D", ""));
        assertTrue(info.email().contains("@"));
        assertFalse(info.gender().isBlank());

        String localPart = info.email().substring(0, info.email().indexOf('@'));
        assertTrue(localPart.contains(normalize(info.lastName())));
    }

    @Test
    @DisplayName("seeded generation is reproducible")
    void seededGeneration() {
        GeneratorConfig config =
                GeneratorConfig.builder().locale(Locale.US).seed(42L).build();

        ContactInfoGenerator one = new ContactInfoGenerator(config);
        ContactInfoGenerator two = new ContactInfoGenerator(config);

        assertEquals(one.generate(), two.generate());
    }

    @Test
    @DisplayName("non latin locales fall back to generated email local parts")
    void nonLatinEmailFallback() {
        ContactInfo info = new ContactInfoGenerator(
                        GeneratorConfig.builder().locale(Locale.JAPAN).seed(9L).build())
                .generate();

        assertTrue(info.email().contains("@"));
        assertFalse(info.email().substring(0, info.email().indexOf('@')).isBlank());
    }

    @Test
    @DisplayName("blank normalized name segments fall back to the generated email")
    void blankNormalizedNameSegmentsFallBackToGeneratedEmail() {
        DataRegistryContext context = DataRegistryContext.builder()
                .register(Vocabulary.FIRST_NAME, new FirstNameDataProvider() {
                    @Override
                    public Locale getLocale() {
                        return Locale.US;
                    }

                    @Override
                    public String[] getMaleFirstNames() {
                        return new String[] {"???"};
                    }

                    @Override
                    public String[] getFemaleFirstNames() {
                        return new String[] {"???"};
                    }
                })
                .register(Vocabulary.LAST_NAME, new LastNameDataProvider() {
                    @Override
                    public Locale getLocale() {
                        return Locale.US;
                    }

                    @Override
                    public String[] getLastNames() {
                        return new String[] {"Valid"};
                    }
                })
                .register(Vocabulary.GENDER, new GenderDataProvider() {
                    @Override
                    public Locale getLocale() {
                        return Locale.US;
                    }

                    @Override
                    public String getMaleLabel() {
                        return "Male";
                    }

                    @Override
                    public String getFemaleLabel() {
                        return "Female";
                    }
                })
                .build();

        ContactInfo info = new ContactInfoGenerator(GeneratorConfig.builder()
                        .locale(Locale.US)
                        .registryContext(context)
                        .seed(5L)
                        .build())
                .generate();

        assertTrue(info.email().contains("@"));
        assertFalse(info.email().substring(0, info.email().indexOf('@')).isBlank());
    }

    @Test
    @DisplayName("blank normalized last names also fall back to the generated email")
    void blankNormalizedLastNameFallsBackToGeneratedEmail() {
        DataRegistryContext context = DataRegistryContext.builder()
                .register(Vocabulary.FIRST_NAME, new FirstNameDataProvider() {
                    @Override
                    public Locale getLocale() {
                        return Locale.US;
                    }

                    @Override
                    public String[] getMaleFirstNames() {
                        return new String[] {"Valid"};
                    }

                    @Override
                    public String[] getFemaleFirstNames() {
                        return new String[] {"Valid"};
                    }
                })
                .register(Vocabulary.LAST_NAME, new LastNameDataProvider() {
                    @Override
                    public Locale getLocale() {
                        return Locale.US;
                    }

                    @Override
                    public String[] getLastNames() {
                        return new String[] {"???"};
                    }
                })
                .register(Vocabulary.GENDER, new GenderDataProvider() {
                    @Override
                    public Locale getLocale() {
                        return Locale.US;
                    }

                    @Override
                    public String getMaleLabel() {
                        return "Male";
                    }

                    @Override
                    public String getFemaleLabel() {
                        return "Female";
                    }
                })
                .build();

        ContactInfo info = new ContactInfoGenerator(GeneratorConfig.builder()
                        .locale(Locale.US)
                        .registryContext(context)
                        .seed(6L)
                        .build())
                .generate();

        assertTrue(info.email().contains("@"));
        assertFalse(info.email().substring(0, info.email().indexOf('@')).isBlank());
    }

    @Test
    @DisplayName("email formats eventually cover dotted local parts")
    void dottedEmailFormatAppears() {
        ContactInfoGenerator generator = new ContactInfoGenerator(
                GeneratorConfig.builder().locale(Locale.US).seed(12L).build());

        boolean sawDotted = false;
        for (int i = 0; i < 200 && !sawDotted; i++) {
            ContactInfo info = generator.generate();
            String localPart = info.email().substring(0, info.email().indexOf('@'));
            sawDotted |= localPart.contains(".");
        }

        assertTrue(sawDotted);
    }

    @Test
    @DisplayName("registered names longer than a local part give an email local part of at most 64 characters")
    void longRegisteredNamesKeepTheLocalPartLimit() {
        String first = "a".repeat(63);
        String last = "b".repeat(70);
        DataRegistryContext context = DataRegistryContext.builder()
                .registerLocaleData(LocaleDataBundle.builder(Locale.US)
                        .firstNames(new String[] {first}, new String[] {first})
                        .lastNames(last)
                        .build())
                .build();
        ContactInfoGenerator gen = new ContactInfoGenerator(GeneratorConfig.builder()
                .seed(42L)
                .locale(Locale.US)
                .registryContext(context)
                .build());

        Set<String> localParts = new TreeSet<>();
        for (int i = 0; i < 80; i++) {
            ContactInfo info = gen.generate();
            assertEquals(first, info.firstName());
            assertEquals(last, info.lastName());
            localParts.add(info.email().substring(0, info.email().indexOf('@')));
        }
        // first.last and first_last lose the separator the cut would leave at their end.
        assertEquals(Set.of(first, first + "b", "a" + "b".repeat(63)), localParts);
    }

    @Test
    @DisplayName("constructors and factories reject nulls and expose locale")
    void constructorValidation() {
        assertThrows(NullPointerException.class, () -> new ContactInfoGenerator((Locale) null));
        assertThrows(NullPointerException.class, () -> new ContactInfoGenerator((GeneratorConfig) null));
        assertEquals(Locale.US, new ContactInfoGenerator(Locale.US).getLocale());
        assertNotNull(Generators.ofContactInfo().generate());
        assertNotNull(Generators.ofContactInfo(Locale.US).generate());
        assertNotNull(Generators.ofContactInfo(GeneratorConfig.defaults()).generate());
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }
}
