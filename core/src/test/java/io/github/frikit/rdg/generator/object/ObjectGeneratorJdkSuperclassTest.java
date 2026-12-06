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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationOperation;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EventObject;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A class that extends a JDK class is generated: its own fields and those of its other superclasses are
 * filled, and the fields that the JDK class declares stay as the constructor left them, since the engine
 * cannot open a JDK package. A root that is itself a JDK type is not an object to fill, and says what to
 * use instead.
 */
@DisplayName("ObjectGenerator — classes that extend a JDK class, and JDK roots")
class ObjectGeneratorJdkSuperclassTest {

    static class Changed extends EventObject {

        private static final long serialVersionUID = 1L;

        String label;
        int revision;

        Changed() {
            super("the source");
        }
    }

    static final class Renamed extends Changed {

        private static final long serialVersionUID = 1L;

        String newName;
    }

    static final class Rejected extends IllegalStateException {

        private static final long serialVersionUID = 1L;

        String code;
    }

    static final class Worker extends Thread {

        String queue;
    }

    record Notice(Changed change) {}

    private static final GeneratorConfig CONFIG =
            GeneratorConfig.builder().seed(11L).build();

    @Test
    @DisplayName("a subclass of a JDK class has its own fields filled and the JDK's left as constructed")
    void subclassOfJdkClassIsGenerated() {
        Changed change = new ObjectGenerator<>(Changed.class, CONFIG).generate();

        assertNotNull(change.label);
        assertTrue(change.revision != 0);
        assertEquals("the source", change.getSource());
    }

    @Test
    @DisplayName("fields between the generated class and the JDK class are filled too")
    void fieldsOfEveryClassBelowTheJdkClassAreFilled() {
        Renamed renamed = new ObjectGenerator<>(Renamed.class, CONFIG).generate();

        assertNotNull(renamed.newName);
        assertNotNull(renamed.label);
        assertEquals("the source", renamed.getSource());
    }

    @Test
    @DisplayName("an exception class and a thread class are generated")
    void exceptionAndThreadSubclassesAreGenerated() {
        assertNotNull(new ObjectGenerator<>(Rejected.class, CONFIG).generate().code);
        assertNotNull(new ObjectGenerator<>(Worker.class, CONFIG).generate().queue);
    }

    @Test
    @DisplayName("a member whose class extends a JDK class is generated")
    void memberOfSuchAClassIsGenerated() {
        Notice notice = new ObjectGenerator<>(Notice.class, CONFIG).generate();

        assertNotNull(notice.change().label);
    }

    @Test
    @DisplayName("an existing instance of such a class is populated")
    void existingInstanceIsPopulated() {
        Changed change = new Changed();

        assertSame(change, new ObjectGenerator<>(Changed.class, CONFIG).populate(change));

        assertNotNull(change.label);
        assertEquals("the source", change.getSource());
    }

    @Test
    @DisplayName("a JDK root says to use Generators or a type override, and names no opens directive")
    void jdkRootPointsToGeneratorsAndTypeOverride() {
        for (Class<?> type : List.of(String.class, LocalDate.class, Thread.class, ArrayList.class)) {
            ObjectGenerationException failure =
                    assertThrows(ObjectGenerationException.class, () -> new ObjectGenerator<>(type, CONFIG).generate());

            assertJdkRootFailure(failure, type);
        }
    }

    @Test
    @DisplayName("populating an instance of a JDK type fails the same way")
    void populatingJdkInstanceFailsTheSameWay() {
        ObjectGenerationException failure = assertThrows(
                ObjectGenerationException.class,
                () -> new ObjectGenerator<>(Thread.class, CONFIG).populate(new Thread()));

        assertJdkRootFailure(failure, Thread.class);
    }

    @Test
    @DisplayName("a type override still supplies a JDK root")
    void typeOverrideSuppliesJdkRoot() {
        GeneratorConfig config = CONFIG.toBuilder()
                .objectOverride(String.class, () -> "supplied")
                .build();

        assertEquals("supplied", new ObjectGenerator<>(String.class, config).generate());
    }

    @Test
    @DisplayName("an ObjectFaker leaves the JDK superclass's fields out of its paths, includes and checks")
    void objectFakerLeavesJdkFieldsOut() {
        Changed included =
                new ObjectFaker<>(Changed.class, CONFIG).include("label").generate();
        Changed checked = new ObjectFaker<>(Changed.class, CONFIG)
                .ruleFor("label", () -> "ruled")
                .ruleFor("revision", () -> 3)
                .strict()
                .generate();
        Changed existing = new Changed();
        new ObjectFaker<>(Changed.class, CONFIG).populate(existing);

        assertNotNull(included.label);
        assertEquals(0, included.revision);
        assertEquals("the source", included.getSource());
        assertEquals("ruled", checked.label);
        assertEquals(3, checked.revision);
        assertNotNull(existing.label);
        IllegalArgumentException unknown = assertThrows(
                IllegalArgumentException.class,
                () -> new ObjectFaker<>(Changed.class, CONFIG).ruleFor("source", () -> "other"));
        assertTrue(unknown.getMessage().contains("Unknown field 'source'"), unknown.getMessage());
    }

    private static void assertJdkRootFailure(ObjectGenerationException failure, Class<?> type) {
        assertEquals(
                GenerationFailureCategory.UNSUPPORTED_TYPE,
                failure.getContext().orElseThrow().category());
        assertEquals(
                GenerationOperation.GENERATE, failure.getContext().orElseThrow().operation());
        assertSame(type, failure.getContext().orElseThrow().ownerType());
        assertTrue(failure.getMessage().contains("Generators"), failure.getMessage());
        assertTrue(failure.getMessage().contains("objectOverride"), failure.getMessage());
        assertFalse(failure.getMessage().contains("opens"), failure.getMessage());
    }

    record Part(String name) {}

    static class Tagged extends EventObject {

        private static final long serialVersionUID = 1L;

        Collection<String> tags;

        Iterable<Part> parts;

        String label;

        Tagged() {
            super("the source");
        }
    }

    @Test
    @DisplayName(
            "an ObjectFaker includes and checks the Collection and Iterable members of a class that extends a JDK class")
    void objectFakerFollowsListMembersBelowAJdkSuperclass() {
        Tagged included =
                new ObjectFaker<>(Tagged.class, CONFIG).include("tags").generate();
        ObjectFaker<Tagged> checked = new ObjectFaker<>(Tagged.class, CONFIG)
                .ruleFor("label", () -> "ruled")
                .ruleFor("tags", () -> new ArrayList<>(List.of("a")))
                .ruleFor("parts", () -> List.of(new Part("p")));

        assertInstanceOf(ArrayList.class, included.tags);
        assertFalse(included.tags.isEmpty());
        assertNull(included.parts);
        assertNull(included.label);
        assertEquals("the source", included.getSource());
        checked.assertConfigurationIsValid();
        Tagged strict = checked.strict().generate();
        assertEquals(List.of("a"), strict.tags);
        assertEquals("the source", strict.getSource());
        // Generation fills both list members and leaves the JDK class's field as the constructor set it.
        Tagged generated = new ObjectGenerator<>(Tagged.class, CONFIG).generate();
        assertInstanceOf(ArrayList.class, generated.parts);
        generated.parts.forEach(part -> assertNotNull(part.name()));
    }

    interface Listening {}

    @Test
    @DisplayName("a by-name override of a field that the JDK superclass declares matches no member")
    void byNameOverrideOfJdkFieldIsRejected() {
        for (Class<?> owner : List.of(Changed.class, EventObject.class)) {
            GeneratorConfig config = CONFIG.toBuilder()
                    .objectOverride(owner, "source", () -> "other")
                    .build();

            IllegalArgumentException unknown = assertThrows(
                    IllegalArgumentException.class, () -> new ObjectGenerator<>(Changed.class, config).generate());
            assertTrue(unknown.getMessage().contains("\"source\""), unknown.getMessage());
        }
        // An interface, which has no superclass to stop at, is still checked.
        GeneratorConfig misspelt = CONFIG.toBuilder()
                .objectOverride(Listening.class, "nmae", () -> "x")
                .build();
        assertThrows(IllegalArgumentException.class, () -> new ObjectGenerator<>(Listening.class, misspelt).generate());
        // A field of the class itself is still a member.
        GeneratorConfig labelled = CONFIG.toBuilder()
                .objectOverride(Changed.class, "label", () -> "named")
                .build();
        assertEquals("named", new ObjectGenerator<>(Changed.class, labelled).generate().label);
    }
}
