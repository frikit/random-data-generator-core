/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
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
}
