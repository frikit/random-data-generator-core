/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.frikit.rdg.generator.ContextualGenerator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureDiagnostic;
import io.github.frikit.rdg.generator.failure.GenerationOperation;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@code generate()} never returns {@code null}: a type override that fails for the root fails generation,
 * also with {@code objectIgnoreErrors(true)}, which has no member to leave at its default there. A member
 * whose override fails is still passed over.
 */
@DisplayName("ObjectGenerator — a type override that fails for the root")
class ObjectGeneratorRootFactoryFailureTest {

    interface Payment {}

    record Card(String number) implements Payment {}

    record Order(String reference, @Nullable Payment payment) {}

    private final List<GenerationFailureDiagnostic> diagnostics = new ArrayList<>();

    private GeneratorConfig.Builder lenient() {
        return GeneratorConfig.builder().seed(3L).objectIgnoreErrors(true).generationFailureListener(diagnostics::add);
    }

    private void assertRootFailure(Supplier<?> generation, Class<?> root, Class<? extends Throwable> cause) {
        ObjectGenerationException failure = assertThrows(ObjectGenerationException.class, generation::get);

        assertEquals(
                GenerationFailureCategory.CUSTOM_GENERATOR,
                failure.getContext().orElseThrow().category());
        assertEquals(
                GenerationOperation.CONSTRUCT,
                failure.getContext().orElseThrow().operation());
        assertEquals(root.getSimpleName(), failure.getContext().orElseThrow().path());
        assertInstanceOf(cause, failure.getCause());
        assertEquals(1, diagnostics.size(), diagnostics.toString());
        assertEquals(failure.getContext().orElseThrow(), diagnostics.get(0).context());
    }

    @Test
    @DisplayName("an override that returns null fails generation with objectIgnoreErrors, and the listener hears of it")
    void nullFromRootOverrideFailsLenientGeneration() {
        GeneratorConfig config =
                lenient().objectOverride(Card.class, () -> null).build();

        assertRootFailure(
                () -> new ObjectGenerator<>(Card.class, config).generate(), Card.class, IllegalStateException.class);
    }

    @Test
    @DisplayName("an override that throws fails generation with objectIgnoreErrors")
    void throwingRootOverrideFailsLenientGeneration() {
        GeneratorConfig config = lenient()
                .objectOverride(Card.class, () -> {
                    throw new UnsupportedOperationException("no card");
                })
                .build();

        assertRootFailure(
                () -> new ObjectGenerator<>(Card.class, config).generate(),
                Card.class,
                UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("a contextual override that fails for the root fails generation with objectIgnoreErrors")
    void contextualRootOverrideFailsLenientGeneration() {
        GeneratorConfig config = lenient()
                .objectOverride(Card.class, (ContextualGenerator<Card>) context -> null)
                .build();

        assertRootFailure(
                () -> new ObjectGenerator<>(Card.class, config).generate(), Card.class, IllegalStateException.class);
    }

    @Test
    @DisplayName("a list of roots and an ObjectFaker root fail the same way")
    void listAndFakerRootsFail() {
        GeneratorConfig config =
                lenient().objectOverride(Card.class, () -> null).build();

        assertRootFailure(
                () -> new ObjectGenerator<>(Card.class, config).generateList(2),
                Card.class,
                IllegalStateException.class);
        diagnostics.clear();
        assertRootFailure(
                () -> new ObjectFaker<>(Card.class, config).generate(), Card.class, IllegalStateException.class);
    }

    @Test
    @DisplayName("a root that is generated as a mapped class whose override fails, fails")
    void mappedRootWhoseOverrideFailsFails() {
        GeneratorConfig config = lenient()
                .objectSubtype(Payment.class, Card.class)
                .objectOverride(Card.class, () -> null)
                .build();

        assertRootFailure(
                () -> new ObjectGenerator<>(Payment.class, config).generate(),
                Payment.class,
                IllegalStateException.class);
    }

    @Test
    @DisplayName("a member whose override fails is still left null with objectIgnoreErrors")
    void memberWhoseOverrideFailsIsPassedOver() {
        GeneratorConfig direct =
                lenient().objectOverride(Payment.class, () -> null).build();
        GeneratorConfig mapped = lenient()
                .objectSubtype(Payment.class, Card.class)
                .objectOverride(Card.class, () -> {
                    throw new UnsupportedOperationException("no card");
                })
                .build();

        Order first = new ObjectGenerator<>(Order.class, direct).generate();
        int directDiagnostics = diagnostics.size();
        Order second = new ObjectGenerator<>(Order.class, mapped).generate();

        assertNotNull(first.reference());
        assertNull(first.payment());
        assertNotNull(second.reference());
        assertNull(second.payment());
        // A null from a member's own override is its value; the mapped class's override is the failure.
        assertEquals(0, directDiagnostics);
        assertEquals(1, diagnostics.size());
        assertEquals("Order.payment", diagnostics.get(0).context().path());
    }

    @Test
    @DisplayName("without objectIgnoreErrors a member whose class override fails, fails generation")
    void memberWhoseClassOverrideFailsFailsStrictGeneration() {
        GeneratorConfig strict = GeneratorConfig.builder()
                .seed(3L)
                .generationFailureListener(diagnostics::add)
                .objectSubtype(Payment.class, Card.class)
                .objectOverride(Card.class, () -> null)
                .build();

        ObjectGenerationException failure = assertThrows(
                ObjectGenerationException.class, () -> new ObjectGenerator<>(Order.class, strict).generate());

        assertEquals("Order.payment", failure.getContext().orElseThrow().path());
        assertEquals("Order.payment", diagnostics.get(0).context().path());
    }

    record Tag(String name) {}

    static final class Label {

        @Nullable Tag tag;

        @Nullable String text;
    }

    static final class Shelf {

        @Nullable Label label;
    }

    private GeneratorConfig.Builder failingTag(GeneratorConfig.Builder builder) {
        return builder.objectOverride(Tag.class, () -> {
            throw new IllegalStateException("no tag");
        });
    }

    @Test
    @DisplayName("a failing type override is told at its own path for a root, a member and a member of a member")
    void failingOverrideIsReportedAtItsPathAtEveryLevel() {
        GeneratorConfig lenient = failingTag(lenient()).build();

        // The root fails generation, as a construction of the type.
        assertRootFailure(
                () -> new ObjectGenerator<>(Tag.class, lenient).generate(), Tag.class, IllegalStateException.class);
        diagnostics.clear();

        // A member, and a member of a member, stay null, and the listener hears of each once, at its own path.
        Label label = new ObjectGenerator<>(Label.class, lenient).generate();
        Shelf shelf = new ObjectGenerator<>(Shelf.class, lenient).generate();

        assertNull(label.tag);
        assertNotNull(label.text);
        assertNull(java.util.Objects.requireNonNull(shelf.label).tag);
        assertEquals(
                List.of("Label.tag", "Shelf.label.tag"),
                diagnostics.stream()
                        .map(diagnostic -> diagnostic.context().path())
                        .toList());
        for (GenerationFailureDiagnostic diagnostic : diagnostics) {
            assertEquals(
                    GenerationFailureCategory.CUSTOM_GENERATOR,
                    diagnostic.context().category());
            assertEquals(GenerationOperation.GENERATE, diagnostic.context().operation());
        }

        // Without objectIgnoreErrors the member of a member fails generation at its own path, which is the path
        // of every diagnostic the listener hears.
        diagnostics.clear();
        GeneratorConfig strict = failingTag(
                        GeneratorConfig.builder().seed(3L).generationFailureListener(diagnostics::add))
                .build();
        ObjectGenerationException failure = assertThrows(
                ObjectGenerationException.class, () -> new ObjectGenerator<>(Shelf.class, strict).generate());

        assertEquals("Shelf.label.tag", failure.getContext().orElseThrow().path());
        assertEquals(
                GenerationFailureCategory.CUSTOM_GENERATOR,
                failure.getContext().orElseThrow().category());
        assertInstanceOf(IllegalStateException.class, failure.getCause());
        assertFalse(diagnostics.isEmpty());
        for (GenerationFailureDiagnostic diagnostic : diagnostics) {
            assertEquals("Shelf.label.tag", diagnostic.context().path());
            assertEquals(
                    GenerationFailureCategory.CUSTOM_GENERATOR,
                    diagnostic.context().category());
        }
    }
}
