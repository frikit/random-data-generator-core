/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureContext;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.SortedMap;
import java.util.SortedSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Object generation: a sorted container orders by text only where the text is certain")
class SortedContainerTextOrderTest {

    private static GeneratorConfig seeded(long seed) {
        return GeneratorConfig.builder().seed(seed).collectionSize(3, 3).build();
    }

    private static void assertUnordered(Class<?> type, String path, String elementType) {
        ObjectGenerationException error =
                assertThrows(ObjectGenerationException.class, () -> new ObjectGenerator<>(type, seeded(1L)).generate());

        GenerationFailureContext context = error.getContext().orElseThrow();
        assertEquals(GenerationFailureCategory.UNSUPPORTED_TYPE, context.category());
        assertEquals(path, context.path());
        assertTrue(
                error.getCause().getMessage().startsWith("A sorted container needs an order for " + elementType),
                error.getCause().getMessage());
    }

    @Test
    @DisplayName("a record that holds an array is not ordered by its text, which holds the array's identity")
    void recordWithArrayFails() {
        assertUnordered(Blobs.class, "Blobs.blobs", Blob.class.getName());
        assertUnordered(BlobKeys.class, "BlobKeys.byBlob", Blob.class.getName());
        assertUnordered(BlobQueue.class, "BlobQueue.blobs", Blob.class.getName());
    }

    @Test
    @DisplayName("a class with its own toString is not ordered by it, as the library cannot vouch for that text")
    void ownToStringFails() {
        assertUnordered(Labels.class, "Labels.labels", Label.class.getName());
        assertUnordered(Wrapped.class, "Wrapped.items", Wrapper.class.getName());
    }

    @Test
    @DisplayName("a record is ordered by its text only where every component's text is certain")
    void recordComponentsMustQualify() {
        assertUnordered(LabelledSet.class, "LabelledSet.items", Labelled.class.getName());
        assertUnordered(PlainSet.class, "PlainSet.items", Holding.class.getName());
        assertUnordered(BagSet.class, "BagSet.items", Bag.class.getName());
        assertUnordered(LooseSet.class, "LooseSet.items", Loosely.class.getName());
        assertUnordered(ShoutSet.class, "ShoutSet.items", Shouting.class.getName());
    }

    @Test
    @DisplayName("a generic record and a record that holds its own type are ordered by their text")
    void genericAndRecursiveRecordsAreOrdered() {
        TaggedSet tagged = new ObjectGenerator<>(TaggedSet.class, seeded(6L)).generate();
        ChainSet chains = new ObjectGenerator<>(ChainSet.class, seeded(6L)).generate();

        assertNotNull(tagged.items().comparator());
        assertNotNull(chains.items().comparator());
        assertEquals(3, tagged.items().size());
    }

    @Test
    @DisplayName("a record of values whose text is certain is ordered by its text, the same way for a seed")
    void recordOfValuesIsOrdered() {
        for (long seed = 0; seed < 10; seed++) {
            Places first = new ObjectGenerator<>(Places.class, seeded(seed)).generate();
            Places again = new ObjectGenerator<>(Places.class, seeded(seed)).generate();

            assertNotNull(first.places().comparator());
            assertEquals(new ArrayList<>(first.places()), new ArrayList<>(again.places()));
            List<String> texts = first.places().stream().map(String::valueOf).toList();
            assertEquals(texts.stream().sorted().toList(), texts);
        }
    }

    @Test
    @DisplayName("a JDK value with no natural order, such as a Locale, is ordered by its text")
    void jdkValueIsOrdered() {
        Locales locales = new ObjectGenerator<>(Locales.class, seeded(2L)).generate();

        List<String> texts = locales.locales().stream().map(String::valueOf).toList();
        assertEquals(texts.stream().sorted().toList(), texts);
    }

    @Test
    @DisplayName("a Comparable element keeps its natural order, whatever its text")
    void comparableKeepsNaturalOrder() {
        Ranked ranked = new ObjectGenerator<>(Ranked.class, seeded(3L)).generate();

        assertNull(ranked.ranks().comparator());
    }

    @Test
    @DisplayName("ignored errors leave such a container null")
    void lenientLeavesNull() {
        GeneratorConfig lenient =
                seeded(1L).toBuilder().objectIgnoreErrors(true).build();

        assertNull(new ObjectGenerator<>(Blobs.class, lenient).generate().blobs());
    }

    /** Java writes this record's text with the array's identity hash code. */
    record Blob(int[] bytes) {}

    record Blobs(SortedSet<Blob> blobs) {}

    record BlobKeys(SortedMap<Blob, Integer> byBlob) {}

    record BlobQueue(PriorityQueue<Blob> blobs) {}

    static final class Label {
        String text;

        @Override
        public String toString() {
            return "label";
        }
    }

    record Labels(SortedSet<Label> labels) {}

    /** A record that writes its own text. */
    record Wrapper(String value) {
        @Override
        public String toString() {
            return value;
        }
    }

    record Wrapped(SortedSet<Wrapper> items) {}

    enum Kind {
        HOME,
        WORK
    }

    record Place(String name, int floor, Kind kind, Locale locale, Optional<String> note, List<Integer> rooms) {}

    record Places(SortedSet<Place> places) {}

    record Locales(SortedSet<Locale> locales) {}

    record Labelled(Label label) {}

    record LabelledSet(SortedSet<Labelled> items) {}

    /** Inherits Object's text, which is its identity. */
    static final class Plain {
        int value;
    }

    record Holding(Plain plain) {}

    record PlainSet(SortedSet<Holding> items) {}

    record Bag(List<Blob> blobs) {}

    record BagSet(SortedSet<Bag> items) {}

    record Loosely(List<?> anything) {}

    record LooseSet(SortedSet<Loosely> items) {}

    enum Shout {
        HEY;

        @Override
        public String toString() {
            return "!";
        }
    }

    record Shouting(Shout shout) {}

    record ShoutSet(SortedSet<Shouting> items) {}

    record Tagged<T>(T value, String tag) {}

    record TaggedSet(SortedSet<Tagged<Integer>> items) {}

    record Chain(int value, Chain next) {}

    record ChainSet(SortedSet<Chain> items) {}

    record Rank(int value) implements Comparable<Rank> {
        @Override
        public int compareTo(Rank other) {
            return Integer.compare(value, other.value);
        }
    }

    record Ranked(SortedSet<Rank> ranks, Map<String, Integer> unrelated) {}
}
