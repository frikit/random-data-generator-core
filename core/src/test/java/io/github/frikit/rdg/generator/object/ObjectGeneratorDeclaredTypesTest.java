/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.locale.SupportedLocale;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Object generation: common declared types and the containers it returns")
class ObjectGeneratorDeclaredTypesTest {

    private static GeneratorConfig seeded(long seed) {
        return GeneratorConfig.builder().seed(seed).collectionSize(2, 4).build();
    }

    @Test
    @DisplayName("a Collection<T> and an Iterable<T> member are generated as a mutable List")
    void collectionAndIterableAreLists() {
        for (long seed = 0; seed < 10; seed++) {
            Relations relations = new ObjectGenerator<>(Relations.class, seeded(seed)).generate();

            assertInstanceOf(ArrayList.class, relations.tags());
            assertInstanceOf(ArrayList.class, relations.codes());
            assertTrue(relations.tags().size() >= 2 && relations.tags().size() <= 4);
            relations.tags().forEach(tag -> assertInstanceOf(Integer.class, tag));
            relations.codes().forEach(code -> assertInstanceOf(String.class, code));
            relations.tags().add(1);
        }
    }

    @Test
    @DisplayName("a raw Collection is unsupported, and the failure says to give it an override")
    void rawCollectionNamesObjectOverride() {
        ObjectGenerationException error = assertThrows(
                ObjectGenerationException.class,
                () -> new ObjectGenerator<>(RawCollection.class, seeded(1L)).generate());

        assertEquals("RawCollection.items", error.getContext().orElseThrow().path());
        assertEquals(
                "No generator is registered for the declared type; give the member a value with"
                        + " objectOverride(RawCollection.class, \"items\", generator), or every member of its type with"
                        + " objectOverride(Collection.class, generator)",
                error.getCause().getMessage());
    }

    @Test
    @DisplayName("a Locale member takes one of the supported locales, and a Currency one a real currency")
    void localeAndCurrencyAreBuiltIn() {
        Set<Locale> supported = Arrays.stream(SupportedLocale.values())
                .map(SupportedLocale::locale)
                .collect(Collectors.toSet());
        for (long seed = 0; seed < 20; seed++) {
            Settings settings = new ObjectGenerator<>(Settings.class, seeded(seed)).generate();

            assertTrue(supported.contains(settings.language()), String.valueOf(settings.language()));
            assertNotNull(settings.money());
            assertEquals(settings.money(), Currency.getInstance(settings.money().getCurrencyCode()));
            assertTrue(settings.locales().stream().allMatch(supported::contains));
        }
    }

    @Test
    @DisplayName("Locale and Currency values repeat for the same seed")
    void localeAndCurrencyAreSeeded() {
        assertEquals(
                new ObjectGenerator<>(Settings.class, seeded(5L)).generateList(5),
                new ObjectGenerator<>(Settings.class, seeded(5L)).generateList(5));
        assertTrue(
                new ObjectGenerator<>(Settings.class, seeded(5L))
                                .generateList(30).stream()
                                        .map(Settings::language)
                                        .distinct()
                                        .count()
                        > 1,
                "the locale varies");
    }

    @Test
    @DisplayName("an unseeded generator gives a Locale and a Currency too")
    void unseededLocaleAndCurrency() {
        Settings settings = new ObjectGenerator<>(Settings.class).generate();

        assertNotNull(settings.language());
        assertNotNull(settings.money());
    }

    @Test
    @DisplayName("a List, Set and Map member are mutable: an ArrayList, a LinkedHashSet and a LinkedHashMap")
    void listSetAndMapAreMutable() {
        Containers containers = new ObjectGenerator<>(Containers.class, seeded(3L)).generate();

        assertInstanceOf(ArrayList.class, containers.names());
        assertInstanceOf(LinkedHashSet.class, containers.ids());
        assertInstanceOf(LinkedHashMap.class, containers.scores());
        containers.names().add("added");
        containers.ids().add(-1L);
        containers.scores().put("added", 1);
    }

    @Test
    @DisplayName("an empty List or Map member is mutable too")
    void emptyContainersAreMutable() {
        GeneratorConfig empty =
                GeneratorConfig.builder().seed(3L).collectionSize(0, 0).build();

        Containers containers = new ObjectGenerator<>(Containers.class, empty).generate();

        containers.names().add("added");
        containers.scores().put("added", 1);
        assertEquals(List.of("added"), containers.names());
    }

    record Relations(Collection<Integer> tags, Iterable<String> codes) {}

    @SuppressWarnings("rawtypes")
    record RawCollection(Collection items) {}

    record Settings(Locale language, Currency money, List<Locale> locales) {}

    record Containers(List<String> names, Set<Long> ids, Map<String, Integer> scores) {}
}
