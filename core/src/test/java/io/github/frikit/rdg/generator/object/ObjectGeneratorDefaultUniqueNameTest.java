/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureDiagnostic;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Object generation: a name unique only by default repeats once its values run out")
class ObjectGeneratorDefaultUniqueNameTest {

    private static GeneratorConfig.Builder seeded() {
        return GeneratorConfig.builder().seed(42L);
    }

    @Test
    @DisplayName("a boolean id gives both values first, then repeats them without failing")
    void builtInValueRepeatsAfterItsValuesRunOut() {
        List<GenerationFailureDiagnostic> told = new ArrayList<>();
        ObjectGenerator<BooleanId> generator = new ObjectGenerator<>(
                BooleanId.class, seeded().generationFailureListener(told::add).build());

        Set<Boolean> first = new HashSet<>();
        first.add(generator.generate().id());
        first.add(generator.generate().id());
        assertEquals(Set.of(true, false), first, "the two values are unique while they can be");

        List<BooleanId> more = generator.generateList(50);
        assertEquals(50, more.size());
        assertEquals(
                Set.of(true, false),
                Set.copyOf(more.stream().map(BooleanId::id).toList()),
                "once repeating, the field is drawn as any other, so both values keep coming");
        assertEquals(List.of(), told, "a repeat of a default name is no failure");
    }

    @Test
    @DisplayName("an enum id gives every constant first, then repeats them")
    void enumValueRepeatsAfterItsConstantsRunOut() {
        ObjectGenerator<TierId> generator = new ObjectGenerator<>(TierId.class, seeded().build());

        Set<Tier> first = new HashSet<>();
        for (int i = 0; i < Tier.values().length; i++) {
            first.add(generator.generate().id());
        }
        assertEquals(Set.of(Tier.values()), first);

        assertEquals(
                Set.of(Tier.values()),
                Set.copyOf(generator.generateList(60).stream().map(TierId::id).toList()));
    }

    @Test
    @DisplayName("the values after the repeat begins are the same for the same seed")
    void repeatingValuesAreSeeded() {
        List<Tier> first = new ObjectGenerator<>(TierId.class, seeded().build())
                .generateList(40).stream().map(TierId::id).toList();
        List<Tier> second = new ObjectGenerator<>(TierId.class, seeded().build())
                .generateList(40).stream().map(TierId::id).toList();

        assertEquals(first, second);
    }

    @Test
    @DisplayName("a semantic alias of a default name repeats the same way")
    void semanticAliasRepeatsAfterItsValuesRunOut() {
        GeneratorConfig config = seeded().objectUniqueFields("active").build();
        GeneratorConfig defaults = seeded().build();

        // The requested name itself fails; its alias `enabled`, which was not requested, repeats.
        ObjectGenerator<Active> requested = new ObjectGenerator<>(Active.class, config);
        requested.generateList(2);
        assertEquals(
                GenerationFailureCategory.UNIQUENESS_EXHAUSTED,
                assertThrows(ObjectGenerationException.class, requested::generate)
                        .getContext()
                        .orElseThrow()
                        .category());
        assertEquals(
                10,
                new ObjectGenerator<>(Enabled.class, config).generateList(10).size());
        assertEquals(
                10,
                new ObjectGenerator<>(Enabled.class, defaults).generateList(10).size());
    }

    @Test
    @DisplayName("a name requested with objectUniqueField still fails when its values run out")
    void requestedNameStillFails() {
        ObjectGenerator<BooleanId> generator = new ObjectGenerator<>(
                BooleanId.class, seeded().objectUniqueField("id").build());
        generator.generateList(2);

        ObjectGenerationException error = assertThrows(ObjectGenerationException.class, generator::generate);

        assertEquals(
                GenerationFailureCategory.UNIQUENESS_EXHAUSTED,
                error.getContext().orElseThrow().category());
        assertEquals("BooleanId.id", error.getContext().orElseThrow().path());
    }

    @Test
    @DisplayName("a name requested with objectUniqueFields still fails, and the default names it replaced repeat")
    void requestedNamesStillFail() {
        GeneratorConfig config = seeded().objectUniqueFields("id").build();
        ObjectGenerator<TierId> generator = new ObjectGenerator<>(TierId.class, config);
        generator.generateList(Tier.values().length);

        assertThrows(ObjectGenerationException.class, generator::generate);
    }

    @Test
    @DisplayName("each field repeats on its own: one that ran out does not stop another being unique")
    void fieldsRepeatApart() {
        ObjectGenerator<IdAndUuid> generator = new ObjectGenerator<>(IdAndUuid.class, seeded().build());

        List<IdAndUuid> values = generator.generateList(40);

        assertEquals(
                40,
                values.stream().map(IdAndUuid::uuid).distinct().count(),
                "uuid has values left, so it stays unique");
        assertTrue(values.stream().map(IdAndUuid::id).distinct().count() <= 2);
    }

    record BooleanId(boolean id) {}

    enum Tier {
        FREE,
        PRO,
        TEAM
    }

    record TierId(Tier id) {}

    record Active(boolean active) {}

    record Enabled(boolean enabled) {}

    record IdAndUuid(boolean id, java.util.UUID uuid) {}
}
