/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.commerce;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Generators;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CommerceGenerator")
class CommerceGeneratorTest {

    private static Random fixedRandom(int value) {
        return new Random() {

            @Override
            public int nextInt(int bound) {
                return Math.min(value, bound - 1);
            }
        };
    }

    @Test
    @DisplayName("generates product fields and defaults")
    void basics() {
        CommerceGenerator generator = new CommerceGenerator();
        assertFalse(generator.generate().isBlank());
        assertFalse(generator.generateProductDescription().isBlank());
        assertFalse(generator.generateDepartment().isBlank());
        assertFalse(generator.generateCategory().isBlank());
        assertFalse(generator.generateMaterial().isBlank());
        assertFalse(generator.generateAdjective().isBlank());
        assertFalse(generator.generateColor().isBlank());
        assertFalse(generator.generateProduct().isBlank());
        assertTrue(generator.generatePrice().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(generator.generateUpc().matches("\\d{12}"));
        assertTrue(generator.generateEan8().matches("\\d{8}"));
        assertTrue(generator.generateEan13().matches("\\d{13}"));
        assertTrue(generator.generateIsbn13().matches("\\d{13}"));
        assertEquals(10, generator.generateIsbn10().length());
        assertFalse(generator.generateProductCode().isBlank());
        ProductInfo info = generator.generateProductInfo();
        assertFalse(info.name().isBlank());
        assertFalse(info.description().isBlank());
        assertFalse(info.category().isBlank());
        assertFalse(info.material().isBlank());
        assertTrue(info.upc().matches("\\d{12}"));
        assertTrue(info.isbn().matches("\\d{13}"));
    }

    @Test
    @DisplayName("the English description has no article, which no adjective or plural product would fit")
    void englishDescriptionHasNoArticle() {
        CommerceGenerator generator = new CommerceGenerator(
                GeneratorConfig.builder().locale(Locale.US).seed(42L).build());
        for (int i = 0; i < 100; i++) {
            String description = generator.generateProductDescription();
            assertTrue(description.matches("[A-Z][a-z]+ [A-Z][a-z]+ in [a-z]+\\."), description);
        }
    }

    @Test
    @DisplayName("generateProductInfo draws its name, description and material once, then the category")
    void productInfoDraws() {
        GeneratorConfig config =
                GeneratorConfig.builder().locale(Locale.US).seed(42L).build();
        CommerceGenerator parts = new CommerceGenerator(config);
        String adjective = parts.generateAdjective();
        String material = parts.generateMaterial();
        String product = parts.generateProduct();
        String color = parts.generateColor();
        String category = parts.generateCategory();

        ProductInfo info = new CommerceGenerator(config).generateProductInfo();

        assertEquals(adjective + " " + material + " " + product, info.name());
        assertEquals(adjective + " " + product + " in " + color + ".", info.description());
        assertEquals(category, info.category());
        assertEquals(material, info.material());
        assertEquals(new CommerceGenerator(config).generateUpc(), info.upc());
        assertEquals(new CommerceGenerator(config).generateIsbn13(), info.isbn());
    }

    @Test
    @DisplayName("locale affects generated vocabulary")
    void localeSupport() {
        CommerceGenerator en = new CommerceGenerator(
                GeneratorConfig.builder().seed(4L).locale(Locale.US).build());
        CommerceGenerator de = new CommerceGenerator(
                GeneratorConfig.builder().seed(4L).locale(Locale.GERMANY).build());
        assertNotEquals(en.generateProductName(), de.generateProductName());
        assertNotEquals(en.generateDepartment(), de.generateDepartment());
    }

    @Test
    @DisplayName("covers locale switch branches for vocabulary providers")
    void localeSwitchCoverage() {
        Locale[] locales = {Locale.US, Locale.GERMANY, Locale.FRANCE, new Locale("es", "ES"), Locale.ITALY};
        for (Locale locale : locales) {
            CommerceGenerator generator = new CommerceGenerator(
                    GeneratorConfig.builder().seed(10L).locale(locale).build());
            assertFalse(generator.generateAdjective().isBlank());
            assertFalse(generator.generateMaterial().isBlank());
            assertFalse(generator.generateProduct().isBlank());
            assertFalse(generator.generateDepartment().isBlank());
            assertFalse(generator.generateColor().isBlank());
        }
    }

    @Test
    @DisplayName("price helper validates range")
    void priceValidation() {
        CommerceGenerator generator = new CommerceGenerator(Locale.US);
        assertThrows(NullPointerException.class, () -> generator.generatePrice(null, BigDecimal.TEN));
        assertThrows(NullPointerException.class, () -> generator.generatePrice(BigDecimal.ONE, null));
        assertThrows(
                IllegalArgumentException.class, () -> generator.generatePrice(BigDecimal.valueOf(-1), BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> generator.generatePrice(BigDecimal.TEN, BigDecimal.ONE));
    }

    @Test
    @DisplayName("a price stays within bounds that have more than two decimal places")
    void priceStaysWithinBoundsWithMoreDecimals() {
        CommerceGenerator generator =
                new CommerceGenerator(GeneratorConfig.builder().seed(42L).build());
        for (int i = 0; i < 500; i++) {
            assertEquals(
                    new BigDecimal("1.01"), generator.generatePrice(new BigDecimal("1.005"), new BigDecimal("1.014")));
            BigDecimal price = generator.generatePrice(new BigDecimal("0.001"), new BigDecimal("0.029"));
            assertTrue(
                    price.compareTo(new BigDecimal("0.01")) >= 0 && price.compareTo(new BigDecimal("0.02")) <= 0,
                    price.toString());
            assertEquals(2, price.scale());
        }
        assertEquals(new BigDecimal("1.23"), generator.generatePrice(new BigDecimal("1.23"), new BigDecimal("1.23")));
        assertEquals(
                new BigDecimal("1.23"), generator.generatePrice(new BigDecimal("1.230000"), new BigDecimal("1.2300")));
        assertEquals(new BigDecimal("5.00"), generator.generatePrice(new BigDecimal("5"), new BigDecimal("5")));
    }

    @Test
    @DisplayName("a price range that holds no whole cent is rejected")
    void priceRangeWithoutAWholeCentIsRejected() {
        CommerceGenerator generator =
                new CommerceGenerator(GeneratorConfig.builder().seed(42L).build());
        for (String[] range :
                new String[][] {{"1.234", "1.234"}, {"1.235", "1.235"}, {"1.005", "1.006"}, {"0.001", "0.002"}}) {
            IllegalArgumentException failure = assertThrows(
                    IllegalArgumentException.class,
                    () -> generator.generatePrice(new BigDecimal(range[0]), new BigDecimal(range[1])));
            assertEquals(
                    "[" + range[0] + ", " + range[1] + "] holds no price with two decimal places",
                    failure.getMessage());
        }
    }

    @Test
    @DisplayName("prices between whole cents keep their seeded values")
    void seededPricesBetweenWholeCents() {
        CommerceGenerator defaults =
                new CommerceGenerator(GeneratorConfig.builder().seed(42L).build());
        List<BigDecimal> prices = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            prices.add(defaults.generatePrice());
        }
        assertEquals(
                List.of(
                        new BigDecimal("727.11"),
                        new BigDecimal("682.86"),
                        new BigDecimal("309.10"),
                        new BigDecimal("277.52"),
                        new BigDecimal("665.22")),
                prices);

        CommerceGenerator bounded =
                new CommerceGenerator(GeneratorConfig.builder().seed(42L).build());
        List<BigDecimal> boundedPrices = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            boundedPrices.add(bounded.generatePrice(new BigDecimal("10.00"), new BigDecimal("20.50")));
        }
        assertEquals(
                List.of(
                        new BigDecimal("17.64"),
                        new BigDecimal("17.17"),
                        new BigDecimal("13.24"),
                        new BigDecimal("12.91"),
                        new BigDecimal("16.99")),
                boundedPrices);
    }

    @Test
    @DisplayName("constructor and factory validations")
    void constructorAndFactory() {
        assertThrows(NullPointerException.class, () -> new CommerceGenerator((Locale) null));
        assertThrows(NullPointerException.class, () -> new CommerceGenerator((GeneratorConfig) null));
        assertEquals(Locale.US, new CommerceGenerator(Locale.US).getLocale());
        assertNotNull(Generators.ofCommerce().generateProductName());
    }

    @Test
    @DisplayName("generateProductCode covers all switch branches")
    void productCodeBranches() throws Exception {
        CommerceGenerator generator = new CommerceGenerator(Locale.US);
        Field randomField = CommerceGenerator.class.getDeclaredField("random");
        randomField.setAccessible(true);

        randomField.set(generator, fixedRandom(0));
        assertTrue(generator.generateProductCode().matches("\\d{12}"));

        randomField.set(generator, fixedRandom(1));
        assertTrue(generator.generateProductCode().matches("\\d{13}"));

        randomField.set(generator, fixedRandom(2));
        assertTrue(generator.generateProductCode().matches("\\d{13}"));
    }
}
