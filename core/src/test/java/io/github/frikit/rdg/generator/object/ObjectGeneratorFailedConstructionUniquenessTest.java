/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A unique value belongs to the object that holds it. When an object cannot be built, no object holds
 * the values it took, so the generator gives them back and a later object can take them.
 */
@DisplayName("ObjectGenerator — unique values of an object whose construction failed")
class ObjectGeneratorFailedConstructionUniquenessTest {

    /** A record whose constructor fails while {@link #failures} is positive. */
    record Ticket(int serial) {

        static int failures;

        Ticket {
            if (failures > 0) {
                failures--;
                throw new IllegalStateException("temporary failure");
            }
        }
    }

    record Batch(int batchNumber, @Nullable Ticket ticket) {}

    record Pair(int serial, Blocked blocked) {}

    /** A class no construction policy can build: two constructors. */
    static final class Blocked {

        Blocked(int first) {}

        Blocked(String first) {}
    }

    /** A mutable class whose second field, by name, cannot be built. */
    static final class Holder {

        int serial;

        @Nullable Blocked unbuildable;
    }

    @BeforeEach
    void reset() {
        Ticket.failures = 0;
    }

    /** Every serial is 42 and is tried once, so a second object fails unless the first gave 42 back. */
    private static GeneratorConfig.Builder serialsOnce() {
        return GeneratorConfig.builder()
                .seed(42L)
                .objectUniqueField("serial")
                .objectUniquenessMaxAttempts(1)
                .objectOverride(Ticket.class, "serial", () -> 42)
                .objectOverride(Pair.class, "serial", () -> 42)
                .objectOverride(Holder.class, "serial", () -> 42);
    }

    @Test
    @DisplayName("the value a failed root took is free for the next object")
    void failedRootGivesItsValueBack() {
        ObjectGenerator<Ticket> tickets =
                new ObjectGenerator<>(Ticket.class, serialsOnce().build());
        Ticket.failures = 1;

        assertThrows(ObjectGenerationException.class, tickets::generate);

        assertEquals(new Ticket(42), tickets.generate());
    }

    @Test
    @DisplayName("a value that a returned object holds stays taken")
    void returnedObjectKeepsItsValue() {
        ObjectGenerator<Ticket> tickets =
                new ObjectGenerator<>(Ticket.class, serialsOnce().build());

        assertEquals(new Ticket(42), tickets.generate());

        assertThrows(ObjectGenerationException.class, tickets::generate);
    }

    @Test
    @DisplayName("a root that fails after a member took a value gives that value back")
    void rootFailingOnALaterMemberGivesEarlierValuesBack() {
        ObjectGenerator<Pair> pairs =
                new ObjectGenerator<>(Pair.class, serialsOnce().build());

        assertThrows(ObjectGenerationException.class, pairs::generate);
        ObjectGenerationException second = assertThrows(ObjectGenerationException.class, pairs::generate);

        // The second attempt fails on the member that cannot be built, not on a serial that ran out.
        assertEquals("Pair.blocked", second.getContext().orElseThrow().path());
    }

    @Test
    @DisplayName("a nested object that lenient generation leaves null gives its value back")
    void failedNestedObjectGivesItsValueBack() {
        GeneratorConfig config = serialsOnce().objectIgnoreErrors(true).build();
        ObjectGenerator<Batch> batches = new ObjectGenerator<>(Batch.class, config);
        Ticket.failures = 1;

        assertNull(batches.generate().ticket());

        assertEquals(new Ticket(42), batches.generate().ticket());
    }

    @Test
    @DisplayName("an existing instance keeps the value it was given before population failed")
    void populatedInstanceKeepsItsValue() {
        ObjectGenerator<Holder> holders =
                new ObjectGenerator<>(Holder.class, serialsOnce().build());
        Holder first = new Holder();

        ObjectGenerationException failure =
                assertThrows(ObjectGenerationException.class, () -> holders.populate(first));
        ObjectGenerationException second =
                assertThrows(ObjectGenerationException.class, () -> holders.populate(new Holder()));

        assertEquals("Holder.unbuildable", failure.getContext().orElseThrow().path());
        assertEquals(42, first.serial);
        // The first instance holds 42, so the second finds no serial left.
        assertEquals("Holder.serial", second.getContext().orElseThrow().path());
    }

    /** How many more times the override of {@link Account#trigger} fails. */
    static int failingTriggers;

    /** A requested unique code, a boolean id that is unique only by default, and a member that can fail. */
    static final class Account {

        @Min(1) @Max(3) int code;

        boolean id;

        @Nullable String trigger;
    }

    private static GeneratorConfig accounts(long seed, int count) {
        Cycling codes = new Cycling(count);
        return GeneratorConfig.builder()
                .seed(seed)
                .objectUniqueField("code")
                .objectOverride(Account.class, "code", codes::get)
                .objectOverride(Account.class, "trigger", () -> {
                    if (failingTriggers > 0) {
                        failingTriggers--;
                        throw new IllegalStateException("trigger failed");
                    }
                    return "ready";
                })
                .build();
    }

    /** Codes 1 to {@code count} in turn, so the override has exactly that many values. */
    static final class Cycling implements java.util.function.Supplier<Integer> {

        private final int count;

        private int next;

        Cycling(int count) {
            this.count = count;
        }

        @Override
        public Integer get() {
            next = next % count + 1;
            return next;
        }
    }

    @Test
    @DisplayName("an object whose later member failed gives back a requested and a default unique value")
    void failedObjectGivesBackBothKindsOfUniqueValue() {
        for (long seed = 0; seed < 20; seed++) {
            failingTriggers = 1;
            ObjectGenerator<Account> generator = new ObjectGenerator<>(Account.class, accounts(seed, 2));

            ObjectGenerationException failed = assertThrows(ObjectGenerationException.class, generator::generate);
            Account first = generator.generate();
            Account second = generator.generate();

            assertEquals("Account.trigger", failed.getContext().orElseThrow().path());
            assertEquals(
                    GenerationFailureCategory.CUSTOM_GENERATOR,
                    failed.getContext().orElseThrow().category());
            // Both codes and both ids were free again for the two objects that were built.
            assertEquals(Set.of(1, 2), Set.of(first.code, second.code), "seed " + seed);
            assertNotEquals(first.id, second.id, "seed " + seed);
            ObjectGenerationException exhausted = assertThrows(ObjectGenerationException.class, generator::generate);
            assertEquals("Account.code", exhausted.getContext().orElseThrow().path());
            assertEquals(
                    GenerationFailureCategory.UNIQUENESS_EXHAUSTED,
                    exhausted.getContext().orElseThrow().category());
        }
    }

    @Test
    @DisplayName("a default name that ran out in a failed object lets no requested value repeat")
    void defaultNameRunningOutInAFailedObjectKeepsRequestedValuesTaken() {
        for (long seed = 0; seed < 20; seed++) {
            ObjectGenerator<Account> generator = new ObjectGenerator<>(Account.class, accounts(seed, 3));
            Account first = generator.generate();
            Account second = generator.generate();
            failingTriggers = 1;

            // The id runs out here and repeats from then on; the code this object took is given back.
            assertThrows(ObjectGenerationException.class, generator::generate);
            Account third = generator.generate();

            assertNotEquals(first.id, second.id, "seed " + seed);
            assertEquals(Set.of(1, 2, 3), Set.of(first.code, second.code, third.code), "seed " + seed);
            // The three codes are held by three objects, so the code still runs out, once and again.
            for (int attempt = 0; attempt < 2; attempt++) {
                ObjectGenerationException exhausted =
                        assertThrows(ObjectGenerationException.class, generator::generate);
                assertEquals(
                        GenerationFailureCategory.UNIQUENESS_EXHAUSTED,
                        exhausted.getContext().orElseThrow().category());
            }
        }
    }
}
