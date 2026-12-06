/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureContext;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Object generation: required contents and minimum sizes hold")
class ObjectGeneratorRequiredContentTest {

    private static GeneratorConfig alwaysEmpty(long seed) {
        return GeneratorConfig.builder()
                .seed(seed)
                .objectOptionalEmptyProbability(1.0)
                .build();
    }

    @Nested
    @DisplayName("an optional whose content is required")
    class RequiredOptionalContent {

        @Test
        @DisplayName("is never empty, whatever the probability of an empty optional")
        void requiredContentIsPresent() {
            for (long seed = 0; seed < 10; seed++) {
                Maybe maybe = new ObjectGenerator<>(Maybe.class, alwaysEmpty(seed)).generate();

                assertTrue(maybe.code().isPresent(), "seed " + seed);
                assertTrue(maybe.tag().isPresent(), "seed " + seed);
            }
        }

        @Test
        @DisplayName("contradicting constraints on the content fail with the member's context")
        void contradictingContentConstraintsFailWithContext() {
            GeneratorConfig present = GeneratorConfig.builder().seed(1L).build();

            ObjectGenerationException error = assertThrows(
                    ObjectGenerationException.class,
                    () -> new ObjectGenerator<>(Contradicting.class, present).generate());

            GenerationFailureContext context = error.getContext().orElseThrow();
            assertEquals(GenerationFailureCategory.CONSTRAINT_CONFLICT, context.category());
            assertTrue(context.path().startsWith("Contradicting.code"), context.path());
        }

        @Test
        @DisplayName("a constraint on the optional itself, or none, keeps the empty draw")
        void wrapperConstraintKeepsEmpty() {
            Wrapped wrapped = new ObjectGenerator<>(Wrapped.class, alwaysEmpty(1L)).generate();

            assertEquals(Optional.empty(), wrapped.code());
            assertEquals(Optional.empty(), wrapped.free());
        }
    }

    @Nested
    @DisplayName("a required enum with no constants")
    class RequiredEmptyEnum {

        @Test
        @DisplayName("fails as a constraint conflict at the member's path")
        void failsAsConstraintConflict() {
            ObjectGenerationException error = assertThrows(
                    ObjectGenerationException.class,
                    () -> new ObjectGenerator<>(
                                    NeedsState.class,
                                    GeneratorConfig.builder().seed(1L).build())
                            .generate());

            GenerationFailureContext context = error.getContext().orElseThrow();
            assertEquals(GenerationFailureCategory.CONSTRAINT_CONFLICT, context.category());
            assertEquals("NeedsState.state", context.path());
            assertEquals(
                    Nothing.class.getName() + " has no constants, so no value meets the member's required constraint",
                    error.getCause().getMessage());
        }

        @Test
        @DisplayName("is left null when errors are ignored, as one that is not required always is")
        void nullWhenLenientOrNotRequired() {
            GeneratorConfig lenient =
                    GeneratorConfig.builder().seed(1L).objectIgnoreErrors(true).build();

            assertNull(
                    new ObjectGenerator<>(NeedsState.class, lenient).generate().state());
            assertNull(new ObjectGenerator<>(
                            MayHaveState.class,
                            GeneratorConfig.builder().seed(1L).build())
                    .generate()
                    .state());
        }
    }

    @Nested
    @DisplayName("a concrete sorted set")
    class ConcreteSortedSet {

        private GeneratorConfig priorities(int... values) {
            AtomicInteger next = new AtomicInteger();
            return GeneratorConfig.builder()
                    .seed(3L)
                    .collectionSize(2, 2)
                    .objectOverride(
                            Job.class, "priority", () -> values[Math.min(next.getAndIncrement(), values.length - 1)])
                    .build();
        }

        @Test
        @DisplayName("is topped up in its own order, so elements it treats as equal do not shrink it")
        void toppedUpInItsOwnOrder() {
            // The first two jobs differ but share a priority, so the set keeps one; the third fills it.
            Loose loose = new ObjectGenerator<>(Loose.class, priorities(1, 1, 2)).generate();
            Sized sized = new ObjectGenerator<>(Sized.class, priorities(1, 1, 2)).generate();

            assertEquals(2, loose.jobs().size(), String.valueOf(loose.jobs()));
            assertEquals(2, sized.jobs().size(), String.valueOf(sized.jobs()));
        }

        @Test
        @DisplayName("that cannot reach its declared minimum fails as a constraint conflict")
        void belowMinimumFails() {
            ObjectGenerationException error = assertThrows(
                    ObjectGenerationException.class,
                    () -> new ObjectGenerator<>(Sized.class, priorities(1)).generate());

            GenerationFailureContext context = error.getContext().orElseThrow();
            assertEquals(GenerationFailureCategory.CONSTRAINT_CONFLICT, context.category());
            assertEquals("Sized.jobs", context.path());
        }

        @Test
        @DisplayName("gives the same elements for the same seed")
        void sameElementsForTheSameSeed() {
            Loose first = new ObjectGenerator<>(
                            Loose.class, GeneratorConfig.builder().seed(8L).build())
                    .generate();
            Loose again = new ObjectGenerator<>(
                            Loose.class, GeneratorConfig.builder().seed(8L).build())
                    .generate();

            assertEquals(String.valueOf(first), String.valueOf(again));
        }
    }

    record Maybe(Optional<@NotNull String> code, Optional<@NotEmpty String> tag) {}

    record Wrapped(@NotNull Optional<String> code, Optional<String> free) {}

    record Contradicting(Optional<@Null @NotNull String> code) {}

    enum Nothing {}

    record NeedsState(@NotNull Nothing state) {}

    record MayHaveState(Nothing state) {}

    record Job(int priority, String description) implements Comparable<Job> {
        @Override
        public int compareTo(Job other) {
            return Integer.compare(priority, other.priority);
        }
    }

    record Loose(ConcurrentSkipListSet<Job> jobs) {}

    record Sized(@Size(min = 2) ConcurrentSkipListSet<Job> jobs) {}
}
