/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A class built through its constructor keeps what the constructor stored: a field that a parameter
 * initialized is not generated a second time, so a generated {@code false}, {@code 0} or {@code null}
 * stays. Each fixture also stores its argument in a final field, which generation never fills, so the
 * two can be compared for every seed.
 */
@DisplayName("ObjectGenerator — a field that a constructor parameter initialized")
class ObjectGeneratorConstructorFieldTest {

    private static final int SEEDS = 200;

    static final class Flagged {

        private boolean flag;
        private final boolean given;

        Flagged(boolean flag) {
            this.flag = flag;
            this.given = flag;
        }
    }

    static final class Labelled {

        private @Nullable String label;
        private @Nullable Integer rank;
        private Optional<String> note;
        private final @Nullable String givenLabel;
        private final @Nullable Integer givenRank;
        private final Optional<String> givenNote;

        Labelled(@Nullable String label, @Nullable Integer rank, Optional<String> note) {
            this.label = label;
            this.rank = rank;
            this.note = note;
            this.givenLabel = label;
            this.givenRank = rank;
            this.givenNote = note;
        }
    }

    /** The constructor drops its argument, so the field is still filled after construction. */
    static final class Dropped {

        private @Nullable String label;
        private int count;

        Dropped(String label, int count) {
            // Neither argument is stored.
        }
    }

    /** The field has the parameter's name and another type, so the parameter does not initialize it. */
    static final class Renamed {

        private @Nullable String code;
        private final int given;

        Renamed(int code) {
            this.given = code;
        }
    }

    static final class Preset {

        private @Nullable String label;
        private final @Nullable String given;

        Preset(@Nullable String label) {
            this.label = label;
            this.given = label;
        }
    }

    private static GeneratorConfig.Builder seeded(long seed) {
        return GeneratorConfig.builder().seed(seed);
    }

    @Test
    @DisplayName("a boolean keeps the constructor's argument, so it is true for about half of the seeds")
    void booleanFieldKeepsItsConstructorArgument() {
        int trueCount = 0;
        for (long seed = 0; seed < SEEDS; seed++) {
            Flagged value = new ObjectGenerator<>(Flagged.class, seeded(seed).build()).generate();

            assertEquals(value.given, value.flag, "seed " + seed);
            if (value.flag) {
                trueCount++;
            }
        }
        // Drawn once, a boolean is true for half of the seeds; drawn again where false, for three quarters.
        assertTrue(trueCount > SEEDS * 2 / 5 && trueCount < SEEDS * 3 / 5, "true for " + trueCount + " seeds");
    }

    @Test
    @DisplayName("a null argument stays null, so the null probability applies once")
    void nullArgumentIsNotGeneratedAgain() {
        int nullLabels = 0;
        int emptyNotes = 0;
        for (long seed = 0; seed < SEEDS; seed++) {
            GeneratorConfig config = seeded(seed)
                    .objectNullProbability(0.5)
                    .objectOptionalEmptyProbability(0.5)
                    .build();

            Labelled value = new ObjectGenerator<>(Labelled.class, config).generate();

            assertSame(value.givenLabel, value.label, "seed " + seed);
            assertSame(value.givenRank, value.rank, "seed " + seed);
            assertSame(value.givenNote, value.note, "seed " + seed);
            if (value.label == null) {
                nullLabels++;
            }
            if (value.note.isEmpty()) {
                emptyNotes++;
            }
        }
        assertTrue(nullLabels > SEEDS * 2 / 5 && nullLabels < SEEDS * 3 / 5, "null for " + nullLabels + " seeds");
        assertTrue(emptyNotes > SEEDS * 2 / 5 && emptyNotes < SEEDS * 3 / 5, "empty for " + emptyNotes + " seeds");
    }

    @Test
    @DisplayName("a field the constructor left unset is still generated")
    void fieldTheConstructorLeftUnsetIsGenerated() {
        Dropped value = new ObjectGenerator<>(Dropped.class, seeded(7L).build()).generate();

        assertNotNull(value.label);
        assertNotEquals(0, value.count);
    }

    @Test
    @DisplayName("a field of another type than the parameter of its name is still generated")
    void fieldOfAnotherTypeIsGenerated() {
        Renamed value = new ObjectGenerator<>(Renamed.class, seeded(7L).build()).generate();

        assertNotNull(value.code);
    }

    @Test
    @DisplayName("objectOverrideDefaultInitialization still generates every field after construction")
    void overrideDefaultInitializationGeneratesTheFieldAgain() {
        AtomicInteger calls = new AtomicInteger();
        GeneratorConfig config = seeded(7L)
                .objectOverride(String.class, () -> "value " + calls.incrementAndGet())
                .objectOverrideDefaultInitialization(true)
                .build();

        Preset value = new ObjectGenerator<>(Preset.class, config).generate();

        assertEquals("value 1", value.given);
        assertEquals("value 2", value.label);
    }

    @Test
    @DisplayName("a type override gives the argument and is not asked again for its field")
    void typeOverrideIsAskedOnceForAnArgumentAndItsField() {
        AtomicInteger calls = new AtomicInteger();
        GeneratorConfig config = seeded(7L)
                .objectOverride(String.class, () -> calls.incrementAndGet() == 1 ? null : "again")
                .build();

        Preset value = new ObjectGenerator<>(Preset.class, config).generate();

        assertNull(value.given);
        assertNull(value.label);
        assertEquals(1, calls.get());
    }

    @Test
    @DisplayName("a field predicate override still supplies a field whose argument was null")
    void fieldPredicateOverrideSuppliesTheField() {
        GeneratorConfig config = seeded(7L)
                .objectNullProbability(1.0)
                .objectOverride(field -> field.getName().equals("label"), () -> "by predicate")
                .build();

        Preset value = new ObjectGenerator<>(Preset.class, config).generate();

        assertNull(value.given);
        assertEquals("by predicate", value.label);
    }

    /** A node whose constructor stores a parent and children of its own type, and remembers what it got. */
    static final class Node {

        @Nullable Node parent;

        List<Node> children;

        @Nullable String label;

        private final @Nullable List<Node> givenChildren;

        Node(@Nullable Node parent, List<Node> children) {
            this.parent = parent;
            this.children = children;
            this.givenChildren = children;
        }
    }

    static final class Tree {

        @Nullable Node root;
    }

    @Test
    @DisplayName(
            "a constructor argument that a cycle leaves null or empty stays so, also when its field is generated again")
    void cycleArgumentsStayNullAndEmpty() {
        for (boolean generatedAgain : List.of(false, true)) {
            for (long seed = 0; seed < 20; seed++) {
                GeneratorConfig config = GeneratorConfig.builder()
                        .seed(seed)
                        .objectOverrideDefaultInitialization(generatedAgain)
                        .build();

                Node node = new ObjectGenerator<>(Node.class, config).generate();
                Node nested = new ObjectGenerator<>(Tree.class, config).generate().root;

                for (Node built : List.of(node, java.util.Objects.requireNonNull(nested))) {
                    // The node is being built while its arguments are, so the parent is null and the list empty.
                    assertNull(built.parent);
                    assertTrue(built.children.isEmpty());
                    assertNotNull(built.label);
                    if (!generatedAgain) {
                        // The field keeps the list the constructor stored, and no second list is generated.
                        assertSame(built.givenChildren, built.children);
                    }
                }
            }
        }
    }
}
