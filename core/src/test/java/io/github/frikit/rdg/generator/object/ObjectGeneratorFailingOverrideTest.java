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
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GenerationContext;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureContext;
import io.github.frikit.rdg.generator.failure.GenerationFailureDiagnostic;
import io.github.frikit.rdg.generator.failure.GenerationOperation;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import io.github.frikit.rdg.generator.report.GenerationDecision;
import io.github.frikit.rdg.generator.report.GenerationReportEntry;
import io.github.frikit.rdg.generator.report.GenerationStep;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Object generation: an override or @FakeRange that fails is reported at its member's path")
class ObjectGeneratorFailingOverrideTest {

    private static GeneratorConfig.Builder seeded() {
        return GeneratorConfig.builder().seed(1L);
    }

    private static <T> T boom() {
        throw new IllegalStateException("boom");
    }

    private static GenerationFailureContext failureOf(Class<?> type, GeneratorConfig config) {
        ObjectGenerationException error =
                assertThrows(ObjectGenerationException.class, () -> new ObjectGenerator<>(type, config).generate());
        return error.getContext().orElseThrow();
    }

    @Test
    @DisplayName("a field override that throws fails with the member's path and keeps its cause")
    void fieldOverrideFailureNamesTheMember() {
        GeneratorConfig config = seeded().objectOverride(Holder.class, "name", ObjectGeneratorFailingOverrideTest::boom)
                .build();

        ObjectGenerationException error = assertThrows(
                ObjectGenerationException.class, () -> new ObjectGenerator<>(Holder.class, config).generate());

        GenerationFailureContext context = error.getContext().orElseThrow();
        assertEquals(GenerationFailureCategory.CUSTOM_GENERATOR, context.category());
        assertEquals(GenerationOperation.GENERATE, context.operation());
        assertEquals("Holder.name", context.path());
        assertEquals(Holder.class, context.ownerType());
        assertEquals("java.lang.String", context.declaredType());
        assertEquals(
                "Could not generate the override at 'Holder.name' (declared type java.lang.String, depth 0)",
                error.getMessage().lines().findFirst().orElseThrow());
        assertInstanceOf(IllegalStateException.class, error.getCause());
        assertEquals("boom", error.getCause().getMessage());
    }

    @Test
    @DisplayName("a type override, a contextual override and a predicate override fail the same way")
    void everyKindOfOverrideFailsWithItsPath() {
        assertEquals(
                "Holder.name",
                failureOf(
                                Holder.class,
                                seeded().objectOverride(String.class, ObjectGeneratorFailingOverrideTest::boom)
                                        .build())
                        .path());
        assertEquals(
                "Holder.count",
                failureOf(
                                Holder.class,
                                seeded().objectOverride(Holder.class, "count", (GenerationContext context) -> boom())
                                        .build())
                        .path());
        assertEquals(
                "Holder.tags",
                failureOf(
                                Holder.class,
                                seeded().objectOverride(
                                                field -> field.getName().equals("tags"),
                                                ObjectGeneratorFailingOverrideTest::boom)
                                        .build())
                        .path());
        assertEquals(
                GenerationFailureCategory.CUSTOM_GENERATOR,
                failureOf(
                                Nested.class,
                                seeded().objectOverride(Holder.class, "name", ObjectGeneratorFailingOverrideTest::boom)
                                        .build())
                        .category());
        assertEquals(
                "Nested.holder.name",
                failureOf(
                                Nested.class,
                                seeded().objectOverride(Holder.class, "name", ObjectGeneratorFailingOverrideTest::boom)
                                        .build())
                        .path());
    }

    @Test
    @DisplayName("an override of an element type fails at the element")
    void elementOverrideFailsAtTheElement() {
        GenerationFailureContext context = failureOf(
                Tags.class,
                seeded().collectionSize(2, 2)
                        .objectOverride(Integer.class, ObjectGeneratorFailingOverrideTest::boom)
                        .build());

        assertEquals(GenerationFailureCategory.CUSTOM_GENERATOR, context.category());
        assertTrue(context.path().startsWith("Tags.numbers"), context.path());
    }

    @Test
    @DisplayName("an override of the subclass chosen for a sealed member fails at the member")
    void sealedChoiceOverrideFailsAtTheMember() {
        GenerationFailureContext context = failureOf(
                HasShape.class,
                seeded().objectOverride(Circle.class, ObjectGeneratorFailingOverrideTest::boom)
                        .build());

        assertEquals(GenerationFailureCategory.CUSTOM_GENERATOR, context.category());
        assertEquals("HasShape.shape", context.path());
    }

    @Test
    @DisplayName("lenient generation leaves the member at its default and tells the listener")
    void lenientGenerationFallsBack() {
        List<GenerationFailureDiagnostic> diagnostics = new ArrayList<>();
        List<GenerationReportEntry> entries = new ArrayList<>();
        GeneratorConfig config = seeded().objectIgnoreErrors(true)
                .generationFailureListener(diagnostics::add)
                .generationReportListener(entries::add)
                .objectOverride(Holder.class, "name", ObjectGeneratorFailingOverrideTest::boom)
                .objectOverride(Holder.class, "count", ObjectGeneratorFailingOverrideTest::boom)
                .build();

        Holder holder = new ObjectGenerator<>(Holder.class, config).generate();

        assertNull(holder.name());
        assertEquals(0, holder.count());
        assertNotNull(holder.tags());
        assertEquals(
                List.of("Holder.name", "Holder.count"),
                diagnostics.stream()
                        .map(diagnostic -> diagnostic.context().path())
                        .toList());
        assertEquals("java.lang.IllegalStateException", diagnostics.get(0).causeType());
        GenerationReportEntry name = entries.stream()
                .filter(entry -> entry.path().equals("Holder.name"))
                .findFirst()
                .orElseThrow();
        assertEquals(GenerationStep.DEFAULT, name.step());
        assertEquals(List.of(GenerationDecision.FAILURE_FALLBACK), name.decisions());
    }

    @Test
    @DisplayName("a failure that already names where it happened passes through unchanged")
    void contextualFailurePassesThrough() {
        ObjectGenerator<Unsupported> inner = new ObjectGenerator<>(Unsupported.class, seeded().build());
        ObjectGenerationException innerFailure = assertThrows(ObjectGenerationException.class, inner::generate);
        GeneratorConfig config =
                seeded().objectOverride(Wrapper.class, "value", inner::generate).build();

        ObjectGenerationException error = assertThrows(
                ObjectGenerationException.class, () -> new ObjectGenerator<>(Wrapper.class, config).generate());

        assertEquals(
                innerFailure.getContext().orElseThrow().path(),
                error.getContext().orElseThrow().path());
        assertEquals(
                GenerationFailureCategory.UNSUPPORTED_TYPE,
                error.getContext().orElseThrow().category());
    }

    @Test
    @DisplayName("an ObjectGenerationException without a context gains the member's, and its own text is dropped")
    void failureWithoutContextIsWrapped() {
        ObjectGenerationException bare =
                new ObjectGenerationException("personal-looking-value", new IllegalStateException("boom"));
        GeneratorConfig config = seeded().objectOverride(Holder.class, "name", () -> {
                    throw bare;
                })
                .build();

        ObjectGenerationException error = assertThrows(
                ObjectGenerationException.class, () -> new ObjectGenerator<>(Holder.class, config).generate());

        assertEquals("Holder.name", error.getContext().orElseThrow().path());
        assertInstanceOf(IllegalStateException.class, error.getCause());
        assertFalse(error.getMessage().contains("personal-looking-value"), error.getMessage());
    }

    @Test
    @DisplayName("an override of a requested unique name that throws fails the same way")
    void requestedUniqueOverrideFailsWithItsPath() {
        GenerationFailureContext context = failureOf(
                Holder.class,
                seeded().objectUniqueField("name")
                        .objectOverride(Holder.class, "name", ObjectGeneratorFailingOverrideTest::boom)
                        .build());

        assertEquals(GenerationFailureCategory.CUSTOM_GENERATOR, context.category());
        assertEquals("Holder.name", context.path());
    }

    @Test
    @DisplayName("an ObjectFaker rule that throws fails with the member's path")
    void ruleFailureNamesTheMember() {
        ObjectFaker<Holder> faker = new ObjectFaker<>(Holder.class, seeded().build())
                .ruleFor("name", ObjectGeneratorFailingOverrideTest::boom);

        ObjectGenerationException error = assertThrows(ObjectGenerationException.class, faker::generate);

        assertEquals("Holder.name", error.getContext().orElseThrow().path());
        assertEquals(
                GenerationFailureCategory.CUSTOM_GENERATOR,
                error.getContext().orElseThrow().category());
    }

    @Test
    @DisplayName("a @FakeRange with no value of the member's type fails with the member's path")
    void emptyFakeRangeNamesTheMember() {
        ObjectGenerationException error = assertThrows(
                ObjectGenerationException.class,
                () -> new ObjectGenerator<>(EmptyIntRange.class, seeded().build()).generate());

        GenerationFailureContext context = error.getContext().orElseThrow();
        assertEquals(GenerationFailureCategory.CUSTOM_GENERATOR, context.category());
        assertEquals(GenerationOperation.CONSTRUCT, context.operation());
        assertEquals("EmptyIntRange.value", context.path());
        assertEquals(
                "Could not apply @FakeRange at 'EmptyIntRange.value' (declared type int, depth 0)",
                error.getMessage().lines().findFirst().orElseThrow());
        assertEquals(
                "@FakeRange(min = 5, max = 5) has no int values",
                error.getCause().getMessage());

        assertEquals(
                "EmptyDoubleRange.value",
                failureOf(EmptyDoubleRange.class, seeded().build()).path());
        assertEquals(
                "EmptyFloatRange.value",
                failureOf(EmptyFloatRange.class, seeded().build()).path());
        assertEquals(
                "EmptyLongRange.value",
                failureOf(EmptyLongRange.class, seeded().build()).path());
    }

    @Test
    @DisplayName("lenient generation leaves a member with an empty @FakeRange at its default")
    void emptyFakeRangeFallsBackWhenLenient() {
        List<GenerationFailureDiagnostic> diagnostics = new ArrayList<>();
        GeneratorConfig config = seeded().objectIgnoreErrors(true)
                .generationFailureListener(diagnostics::add)
                .build();

        assertEquals(new EmptyIntRange(0, null), new ObjectGenerator<>(EmptyIntRange.class, config).generate());
        assertEquals(
                List.of("EmptyIntRange.value", "EmptyIntRange.boxed"),
                diagnostics.stream()
                        .map(diagnostic -> diagnostic.context().path())
                        .toList());
        assertEquals(
                0.0,
                new ObjectGenerator<>(EmptyDoubleRange.class, config).generate().value());
    }

    record Holder(String name, int count, List<String> tags) {}

    record Nested(Holder holder) {}

    record Tags(List<Integer> numbers) {}

    sealed interface Shape permits Circle {}

    record Circle(int radius) implements Shape {}

    record HasShape(Shape shape) {}

    record Unsupported(Thread thread) {}

    record Wrapper(Object value) {}

    record EmptyIntRange(
            @FakeRange(min = 5, max = 5) int value,
            @FakeRange(min = 9, max = 2) Integer boxed) {}

    record EmptyDoubleRange(@FakeRange(min = 0, max = 0) double value) {}

    record EmptyFloatRange(@FakeRange(min = 3, max = 3) float value) {}

    record EmptyLongRange(@FakeRange(min = 3, max = 3) long value) {}
}
