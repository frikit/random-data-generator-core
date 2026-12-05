/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.nullness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureContext;
import io.github.frikit.rdg.generator.failure.GenerationFailureDiagnostic;
import io.github.frikit.rdg.generator.failure.GenerationFailureListener;
import io.github.frikit.rdg.generator.failure.GenerationOperation;
import io.github.frikit.rdg.generator.object.ObjectGenerator;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import io.github.frikit.rdg.generator.text.ParagraphGenerator;
import io.github.frikit.rdg.generator.text.ParagraphGenerator.ParagraphOptions;
import io.github.frikit.rdg.generator.text.SentenceGenerator;
import io.github.frikit.rdg.generator.text.SentenceGenerator.SentenceOptions;
import io.github.frikit.rdg.generator.user.FullNameGenerator;
import io.github.frikit.rdg.generator.user.FullNameGenerator.NameOptions;
import io.github.frikit.rdg.generator.user.Gender;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Null-marked consumer code over the option records, whose optional components are {@code null} when the
 * caller leaves the choice to the generator, and over the failure diagnostics, whose owner and declared
 * type are {@code null} where they do not apply. NullAway checks this source, so it compiles only while
 * the API types those values as nullable.
 */
@NullMarked
@DisplayName("Option records and failure diagnostics have nullable optional values")
class NullableOptionsAndFailuresTest {

    /** A type that object generation cannot build, so that generating it reports a failure. */
    interface Unbuildable {}

    record Holder(Unbuildable member) {}

    private static GeneratorConfig seeded() {
        return GeneratorConfig.builder().seed(42L).build();
    }

    @Test
    @DisplayName("a name option leaves the gender and the nationality to the generator with null")
    void nameOptionsTakeNullGenderAndNationality() {
        NameOptions options = new NameOptions(false, false, true, false, false, null, null);
        @Nullable Gender gender = options.gender();
        @Nullable String nationality = options.nationality();

        assertNull(gender);
        assertNull(nationality);
        assertFalse(new FullNameGenerator(seeded()).generate(options).isBlank());
        assertEquals(Gender.FEMALE, new NameOptions(false, false, false, false, false, Gender.FEMALE, "it").gender());
    }

    @Test
    @DisplayName("a sentence option leaves the word count to the generator with null")
    void sentenceOptionsTakeNullWords() {
        SentenceOptions options = new SentenceOptions(null);
        @Nullable Integer words = options.words();

        assertNull(words);
        assertFalse(new SentenceGenerator(seeded()).generate(options).isBlank());
        assertEquals(3, SentenceOptions.withWords(3).words());
    }

    @Test
    @DisplayName("a paragraph option leaves the sentence count to the generator with null")
    void paragraphOptionsTakeNullSentences() {
        ParagraphOptions options = new ParagraphOptions(null);
        @Nullable Integer sentences = options.sentences();

        assertNull(sentences);
        assertFalse(new ParagraphGenerator(seeded()).generate(options).isBlank());
        assertEquals(2, ParagraphOptions.withSentences(2).sentences());
    }

    @Test
    @DisplayName("a failure context takes a null owner and declared type, and keeps its path")
    void failureContextTakesNullOwnerAndDeclaredType() {
        GenerationFailureContext context = new GenerationFailureContext(
                GenerationFailureCategory.SCHEMA_VALUE, GenerationOperation.GENERATE, "name", null, null, -1, 0);
        @Nullable Class<?> ownerType = context.ownerType();
        @Nullable String declaredType = context.declaredType();
        String path = context.path();

        assertNull(ownerType);
        assertNull(declaredType);
        assertEquals("name", path);
    }

    @Test
    @DisplayName("a failure listener reads a diagnostic's non-null parts without a null check")
    void failureListenerReadsADiagnostic() {
        List<GenerationFailureDiagnostic> seen = new ArrayList<>();
        GenerationFailureListener listener = seen::add;
        GeneratorConfig config = GeneratorConfig.builder()
                .seed(42L)
                .generationFailureListener(listener)
                .build();

        assertThrows(ObjectGenerationException.class, () -> new ObjectGenerator<>(Holder.class, config).generate());

        assertFalse(seen.isEmpty());
        GenerationFailureDiagnostic diagnostic = seen.get(0);
        GenerationFailureContext context = diagnostic.context();
        String causeType = diagnostic.causeType();
        Optional<String> replayIdentity = diagnostic.replayIdentity();
        @Nullable Class<?> ownerType = context.ownerType();

        assertFalse(causeType.isBlank());
        assertTrue(context.path().contains("member"));
        assertTrue(replayIdentity.isEmpty() || !replayIdentity.get().isBlank());
        assertTrue(ownerType == null || ownerType == Holder.class);
    }
}
