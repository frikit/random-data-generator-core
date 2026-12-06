/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.object.exception.FixtureRuleException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A construction adapter marks members that its language declares non-null as requiring a value, through
 * {@link ObjectConstructionAdapter#requiresValue}; {@code objectNullProbability} then never leaves them
 * {@code null}. The stand-in {@link TestObjectConstructionAdapter} marks the members that carry {@link Marked}.
 */
@DisplayName("Object generation: a member that a construction adapter marks required takes no null probability")
class ObjectConstructionAdapterRequiredMemberTest {

    private static GeneratorConfig always(long seed) {
        return GeneratorConfig.builder().seed(seed).objectNullProbability(1.0).build();
    }

    @Test
    @DisplayName("a constructor parameter that the adapter builds through the context and marks keeps a value")
    void markedConstructorParameterKeepsAValue() {
        for (long seed = 0; seed < 20; seed++) {
            AdapterBuiltAddress address = new ObjectGenerator<>(AdapterBuiltAddress.class, always(seed)).generate();

            assertNotNull(address.street, "a semantic name, seed " + seed);
            assertNotNull(address.label, "a plain name, seed " + seed);
            assertNull(address.note, "an unmarked parameter, seed " + seed);
        }
    }

    @Test
    @DisplayName("a field that core fills in a class no adapter builds, and a record component, keep a value")
    void markedFieldAndComponentKeepAValue() {
        for (long seed = 0; seed < 20; seed++) {
            FilledAddress address = new ObjectGenerator<>(FilledAddress.class, always(seed)).generate();
            AddressRecord record = new ObjectGenerator<>(AddressRecord.class, always(seed)).generate();

            assertNotNull(address.street, "a semantic name, seed " + seed);
            assertNotNull(address.label, "a plain name, seed " + seed);
            assertNull(address.note, "an unmarked field, seed " + seed);
            assertNotNull(record.street(), "a marked component, seed " + seed);
            assertNull(record.note(), "an unmarked component, seed " + seed);
        }
    }

    @Test
    @DisplayName("an override that gives null still gives null to a marked member")
    void overrideThatGivesNullStillGivesNull() {
        GeneratorConfig config = GeneratorConfig.builder()
                .seed(3L)
                .objectNullProbability(1.0)
                .objectOverride(AdapterBuiltAddress.class, "street", () -> null)
                .objectOverride(FilledAddress.class, "street", () -> null)
                .build();

        AdapterBuiltAddress built = new ObjectGenerator<>(AdapterBuiltAddress.class, config).generate();
        FilledAddress filled = new ObjectGenerator<>(FilledAddress.class, config).generate();

        assertNull(built.street);
        assertNotNull(built.label);
        assertNull(filled.street);
        assertNotNull(filled.label);
    }

    @Test
    @DisplayName("marking changes only a value that the null draw left null; every other value stays as it was")
    void markingChangesOnlyTheMembersTheDrawLeftNull() {
        int flipped = 0;
        for (long seed = 0; seed < 40; seed++) {
            GeneratorConfig half = GeneratorConfig.builder()
                    .seed(seed)
                    .objectNullProbability(0.5)
                    .build();
            FilledAddress unmarkedField = unmarked(() -> new ObjectGenerator<>(FilledAddress.class, half).generate());
            FilledAddress markedField = new ObjectGenerator<>(FilledAddress.class, half).generate();
            AdapterBuiltAddress unmarkedBuilt =
                    unmarked(() -> new ObjectGenerator<>(AdapterBuiltAddress.class, half).generate());
            AdapterBuiltAddress markedBuilt = new ObjectGenerator<>(AdapterBuiltAddress.class, half).generate();

            flipped += compare(unmarkedField.street, markedField.street, seed);
            flipped += compare(unmarkedField.label, markedField.label, seed);
            assertEquals(unmarkedField.note, markedField.note, "seed " + seed);
            flipped += compare(unmarkedBuilt.street, markedBuilt.street, seed);
            flipped += compare(unmarkedBuilt.label, markedBuilt.label, seed);
            assertEquals(unmarkedBuilt.note, markedBuilt.note, "seed " + seed);
        }
        assertTrue(flipped > 20, "the draw left a marked member null " + flipped + " times");
    }

    @Test
    @DisplayName("probability 0 gives the values it gave before marked members existed")
    void probabilityZeroKeepsItsSeededValues() {
        GeneratorConfig zero = GeneratorConfig.builder().seed(42L).build();

        AdapterBuiltAddress built = new ObjectGenerator<>(AdapterBuiltAddress.class, zero).generate();
        FilledAddress filled = new ObjectGenerator<>(FilledAddress.class, zero).generate();
        AddressRecord record = new ObjectGenerator<>(AddressRecord.class, zero).generate();

        assertEquals(
                List.of("7414 Sycamore Xing", "uzFyTYLsdiAKauWial", "PzCIkpdWdCzRSKsrjuUN"),
                List.of(built.street, built.label, built.note));
        assertEquals(
                List.of("217 Washington Pike", "fBbtFQivMcaNZtEpCdl", "OpIcIcFdK"),
                List.of(filled.street, filled.label, filled.note));
        assertEquals(new AddressRecord("217 Washington Pike", "TvTrpTMOAAlhggmFtfvQ"), record);
    }

    @Test
    @DisplayName("strict rules follow a marked member that probability 1.0 would otherwise leave null")
    void strictRulesFollowAMarkedMember() {
        GeneratorConfig absent =
                GeneratorConfig.builder().objectNullProbability(1.0).build();
        Function<ObjectFaker<Holder>, List<FixtureRuleProblem>> problems = faker -> {
            try {
                faker.assertConfigurationIsValid();
                return List.of();
            } catch (FixtureRuleException failure) {
                return failure.getProblems();
            }
        };

        List<FixtureRuleProblem> marked =
                problems.apply(new ObjectFaker<>(Holder.class, absent).ruleFor("id", () -> "x"));
        List<FixtureRuleProblem> unmarked =
                unmarked(() -> problems.apply(new ObjectFaker<>(Holder.class, absent).ruleFor("id", () -> "x")));

        assertEquals(1, marked.size(), marked.toString());
        assertTrue(
                marked.get(0).reason().endsWith("applies at 'entry.id'"),
                marked.get(0).reason());
        assertEquals(List.of(), unmarked);
        Holder holder = new ObjectGenerator<>(Holder.class, always(1L)).generate();
        assertNotNull(holder.entry);
        assertNull(holder.loose);
    }

    @Test
    @DisplayName("an adapter that does not override requiresValue marks no member")
    void defaultMarksNoMember() throws NoSuchFieldException {
        ObjectConstructionAdapter adapter = new ObjectConstructionAdapter() {
            @Override
            public boolean supports(Class<?> type) {
                return false;
            }

            @Override
            public Object construct(ObjectConstructionContext<?> context) {
                throw new UnsupportedOperationException();
            }
        };

        assertFalse(
                adapter.requiresValue(FilledAddress.class, "street", FilledAddress.class.getDeclaredField("street")));
    }

    /** Counts a marked member that the draw left null, and checks that a value it gave is kept. */
    private static int compare(String unmarked, String marked, long seed) {
        assertNotNull(marked, "seed " + seed);
        if (unmarked == null) {
            return 1;
        }
        assertEquals(unmarked, marked, "seed " + seed);
        return 0;
    }

    private static <T> T unmarked(Supplier<T> generation) {
        TestObjectConstructionAdapter.markRequired.set(false);
        try {
            return generation.get();
        } finally {
            TestObjectConstructionAdapter.markRequired.remove();
        }
    }

    /** A member that the stand-in adapter marks as requiring a value. */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface Marked {}

    /** Built by the stand-in adapter, which resolves each argument through the context. */
    static final class AdapterBuiltAddress {
        @Marked
        final String street;

        @Marked
        final String label;

        final String note;

        AdapterBuiltAddress(String street, String label, String note) {
            this.street = street;
            this.label = label;
            this.note = note;
        }
    }

    /** Built by core, which fills its fields: no adapter supports it. */
    static final class FilledAddress {
        @Marked
        String street;

        @Marked
        String label;

        String note;
    }

    record AddressRecord(@Marked String street, String note) {}

    static class Entry {
        String id;
    }

    static final class Holder extends Entry {
        @Marked
        Entry entry;

        Entry loose;
    }
}
