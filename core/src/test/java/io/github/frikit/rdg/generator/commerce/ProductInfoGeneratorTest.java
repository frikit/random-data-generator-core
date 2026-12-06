/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.commerce;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Generators;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ProductInfoGenerator")
class ProductInfoGeneratorTest {

    @Test
    @DisplayName("generates a coherent structured product payload")
    void generateProductInfo() {
        ProductInfo info = new ProductInfoGenerator(Locale.US).generate();

        assertNotNull(info);
        assertTrue(!info.name().isBlank());
        assertTrue(!info.description().isBlank());
        assertTrue(!info.category().isBlank());
        assertTrue(!info.material().isBlank());
        assertTrue(info.upc().matches("\\d{12}"));
        assertTrue(info.isbn().matches("\\d{13}"));
    }

    @Test
    @DisplayName("names, describes and lists the material of one product")
    void nameDescriptionAndMaterialAreOfOneProduct() {
        ProductInfoGenerator generator = new ProductInfoGenerator(
                GeneratorConfig.builder().locale(Locale.US).seed(42L).build());
        Set<String> names = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            ProductInfo info = generator.generate();
            // The English name is "adjective material product", one word each.
            String[] words = info.name().split(" ");
            assertEquals(3, words.length, info.name());
            assertEquals(words[1], info.material(), info.toString());
            assertTrue(info.description().matches(words[0] + " " + words[2] + " in [a-z]+\\."), info.toString());
            names.add(info.name());
        }
        assertTrue(names.size() > 50, "the products should vary: " + names);
    }

    @Test
    @DisplayName("keeps one product across name, description and material in other locales")
    void oneProductInOtherLocales() {
        for (Locale locale :
                List.of(Locale.GERMANY, Locale.FRANCE, Locale.JAPAN, Locale.ITALY, new Locale("pt", "BR"))) {
            CommerceDataProvider vocabulary = CommerceDataRegistry.forLocale(locale);
            assertNotNull(vocabulary, locale.toString());
            ProductInfoGenerator generator = new ProductInfoGenerator(
                    GeneratorConfig.builder().locale(locale).seed(7L).build());
            for (int i = 0; i < 100; i++) {
                ProductInfo info = generator.generate();
                assertTrue(info.name().contains(info.material()), locale + " " + info);
                assertTrue(
                        vocabulary.getProducts().stream()
                                .anyMatch(product -> info.name().contains(product)
                                        && info.description().contains(product)),
                        locale + " " + info);
                assertTrue(
                        vocabulary.getAdjectives().stream()
                                .anyMatch(adjective -> info.name().contains(adjective)
                                        && info.description().contains(adjective)),
                        locale + " " + info);
            }
        }
    }

    @Test
    @DisplayName("seeded product payloads keep their values")
    void seededProductInfo() {
        ProductInfoGenerator generator = new ProductInfoGenerator(
                GeneratorConfig.builder().locale(Locale.US).seed(42L).build());
        ProductInfo first = generator.generate();
        assertEquals("Sleek Steel Table", first.name());
        assertEquals("Sleek Table in black.", first.description());
        assertEquals("Outdoors", first.category());
        assertEquals("Steel", first.material());

        ProductInfo second = generator.generate();
        assertEquals("Premium Granite Shoes", second.name());
        assertEquals("Premium Shoes in silver.", second.description());
        assertEquals("Electronics", second.category());
        assertEquals("Granite", second.material());
    }

    @Test
    @DisplayName("seeded generation is reproducible")
    void seededGeneration() {
        GeneratorConfig config =
                GeneratorConfig.builder().locale(Locale.GERMANY).seed(42L).build();

        ProductInfoGenerator one = new ProductInfoGenerator(config);
        ProductInfoGenerator two = new ProductInfoGenerator(config);

        assertEquals(one.generate(), two.generate());
    }

    @Test
    @DisplayName("constructors and factories reject nulls and expose locale")
    void constructorValidation() {
        assertThrows(NullPointerException.class, () -> new ProductInfoGenerator((Locale) null));
        assertThrows(NullPointerException.class, () -> new ProductInfoGenerator((GeneratorConfig) null));
        assertEquals(Locale.US, new ProductInfoGenerator(Locale.US).getLocale());
        assertNotNull(Generators.ofProductInfo().generate());
        assertNotNull(Generators.ofProductInfo(Locale.US).generate());
        assertNotNull(Generators.ofProductInfo(GeneratorConfig.defaults()).generate());
    }
}
