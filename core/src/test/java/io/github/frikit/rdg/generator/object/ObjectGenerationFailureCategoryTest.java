/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureContext;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Object generation: the category of a failure names its reason")
class ObjectGenerationFailureCategoryTest {

    @Test
    @DisplayName("a requested unique field whose values ran out reports UNIQUENESS_EXHAUSTED")
    void exhaustedUniqueFieldHasItsOwnCategory() {
        ObjectGenerator<Seat> seats = new ObjectGenerator<>(
                Seat.class,
                GeneratorConfig.builder().seed(7L).objectUniqueField("number").build());
        seats.generateList(3);

        GenerationFailureContext context = failureOf(seats::generate);

        assertEquals(GenerationFailureCategory.UNIQUENESS_EXHAUSTED, context.category());
        assertEquals("Seat.number", context.path());
    }

    @Test
    @DisplayName("contradictory bounds report CONSTRAINT_CONFLICT")
    void contradictoryBoundsAreAConstraintConflict() {
        GenerationFailureContext context = failureOf(() -> new ObjectGenerator<>(Conflict.class).generate());

        assertEquals(GenerationFailureCategory.CONSTRAINT_CONFLICT, context.category());
        assertEquals("Conflict.value", context.path());
    }

    @Test
    @DisplayName("a required member that the depth limit would leave null reports CONSTRAINT_CONFLICT")
    void requiredMemberAtTheDepthLimitIsAConstraintConflict() {
        GeneratorConfig limit = GeneratorConfig.builder().objectMaxDepth(1).build();

        GenerationFailureContext context = failureOf(() -> new ObjectGenerator<>(Top.class, limit).generate());

        assertEquals(GenerationFailureCategory.CONSTRAINT_CONFLICT, context.category());
        assertEquals("Top.mid.leaf", context.path());
    }

    @Test
    @DisplayName("a member whose type has no generator still reports UNSUPPORTED_TYPE")
    void missingGeneratorStaysAnUnsupportedType() {
        GenerationFailureContext context = failureOf(() -> new ObjectGenerator<>(HoldsRunnable.class).generate());

        assertEquals(GenerationFailureCategory.UNSUPPORTED_TYPE, context.category());
        assertEquals("HoldsRunnable.task", context.path());
    }

    @Test
    @DisplayName("a lenient generator tells its listener the same categories")
    void lenientGenerationTellsTheListenerTheCategory() {
        List<GenerationFailureCategory> told = new ArrayList<>();
        GeneratorConfig lenient = GeneratorConfig.builder()
                .seed(7L)
                .objectIgnoreErrors(true)
                .objectUniqueField("number")
                .generationFailureListener(event -> told.add(event.context().category()))
                .build();
        ObjectGenerator<Seat> seats = new ObjectGenerator<>(Seat.class, lenient);
        seats.generateList(3);

        assertEquals(0, seats.generate().number(), "the lenient fallback of a primitive is its default");
        new ObjectGenerator<>(Conflict.class, lenient).generate();

        assertEquals(
                List.of(GenerationFailureCategory.UNIQUENESS_EXHAUSTED, GenerationFailureCategory.CONSTRAINT_CONFLICT),
                told);
    }

    private static GenerationFailureContext failureOf(Runnable generation) {
        return assertThrows(ObjectGenerationException.class, generation::run)
                .getContext()
                .orElseThrow();
    }

    record Seat(@Min(1) @Max(3) int number) {}

    record Conflict(@Min(5) @Max(4) int value) {}

    record Leaf(String value) {}

    record Mid(@NotNull Leaf leaf) {}

    record Top(Mid mid) {}

    record HoldsRunnable(Runnable task) {}
}
