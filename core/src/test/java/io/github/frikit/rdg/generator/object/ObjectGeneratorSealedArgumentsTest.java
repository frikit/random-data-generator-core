/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureContext;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Object generation: a sealed member takes only a class that matches its type arguments")
class ObjectGeneratorSealedArgumentsTest {

    /** Generates the one class that would need an argument where a member gives none. */
    private static final GeneratorConfig ECHOES = GeneratorConfig.builder()
            .objectOverride(Echo.class, () -> new Echo<>(1))
            .build();

    private static GeneratorConfig seeded(long seed) {
        return GeneratorConfig.builder().seed(seed).collectionSize(3, 3).build();
    }

    private static <T> Set<Class<?>> chosenClasses(Class<T> type, Function<T, Object> member) {
        return chosenClasses(type, member, GeneratorConfig.builder().build());
    }

    private static <T> Set<Class<?>> chosenClasses(Class<T> type, Function<T, Object> member, GeneratorConfig base) {
        Set<Class<?>> chosen = new HashSet<>();
        for (long seed = 0; seed < 60; seed++) {
            GeneratorConfig config =
                    base.toBuilder().seed(seed).collectionSize(3, 3).build();
            chosen.add(
                    member.apply(new ObjectGenerator<>(type, config).generate()).getClass());
        }
        return chosen;
    }

    @Test
    @DisplayName("an Answer<Integer> member is never a class that is an Answer<String>")
    void mismatchedClassIsNeverChosen() {
        for (long seed = 0; seed < 60; seed++) {
            IntegerForm form = new ObjectGenerator<>(IntegerForm.class, seeded(seed)).generate();

            Integer value = form.answer().value();
            assertInstanceOf(Integer.class, value);
        }
        // Loose implements the raw Answer, so no argument of it can be proved wrong, and it stays.
        assertEquals(
                Set.of(Count.class, Echo.class, Loose.class), chosenClasses(IntegerForm.class, IntegerForm::answer));
        assertEquals(
                Set.of(Words.class, Echo.class, Deep.class, Loose.class),
                chosenClasses(TextForm.class, TextForm::answer));
    }

    @Test
    @DisplayName("an argument must match exactly, as Java's generics are invariant")
    void argumentsAreInvariant() {
        assertEquals(Set.of(Echo.class, Loose.class), chosenClasses(NumberForm.class, NumberForm::answer));
    }

    @Test
    @DisplayName("a bounded wildcard takes a class within its bound")
    void wildcardTakesClassesWithinItsBound() {
        assertEquals(
                Set.of(Count.class, Echo.class, Loose.class),
                chosenClasses(WildcardForm.class, WildcardForm::answer, ECHOES));
        assertEquals(
                Set.of(Count.class, Echo.class, Loose.class),
                chosenClasses(SuperForm.class, SuperForm::answer, ECHOES));
    }

    @Test
    @DisplayName("a class whose argument is parameterized is matched by its raw type, then its own arguments")
    void parameterizedArgumentsAreMatched() {
        assertEquals(Set.of(Box.class), chosenClasses(ListShape.class, ListShape::shape));
        assertEquals(Set.of(Box.class, Ints.class), chosenClasses(IntListShape.class, IntListShape::shape));
        assertEquals(Set.of(Pile.class), chosenClasses(TextShape.class, TextShape::shape));
        assertEquals(Set.of(Box.class, Ints.class), chosenClasses(RawListShape.class, RawListShape::shape));
    }

    @Test
    @DisplayName("a variable that the object does not bind, read as its bound, keeps every class")
    @SuppressWarnings({"rawtypes", "unchecked"})
    void unboundVariableKeepsEveryClass() {
        // A raw root binds no variable, so its T is read as its bound, which says nothing of the argument.
        assertEquals(
                Set.of(Words.class, Count.class, Echo.class, Deep.class, Loose.class),
                chosenClasses(Bounded.class, bounded -> bounded.answer(), ECHOES));
    }

    @Test
    @DisplayName("a type argument that the owner binds is matched as bound")
    void ownerBoundArgumentIsMatched() {
        assertEquals(
                Set.of(Count.class, Echo.class, Loose.class),
                chosenClasses(UsesHolder.class, holder -> holder.holder().answer()));
    }

    @Test
    @DisplayName("an element of a list of a sealed type is matched the same way")
    void elementsAreMatched() {
        for (long seed = 0; seed < 20; seed++) {
            IntegerAnswers answers = new ObjectGenerator<>(IntegerAnswers.class, seeded(seed)).generate();

            answers.answers().forEach(answer -> assertInstanceOf(Integer.class, answer.value()));
            answers.answers()
                    .forEach(answer -> assertTrue(answer.getClass() != Words.class && answer.getClass() != Deep.class));
        }
    }

    @Test
    @DisplayName("a member that no permitted class matches fails at its path")
    void noMatchFailsAtThePath() {
        ObjectGenerationException error = assertThrows(
                ObjectGenerationException.class, () -> new ObjectGenerator<>(NoMatch.class, seeded(1L)).generate());

        GenerationFailureContext context = error.getContext().orElseThrow();
        assertEquals(GenerationFailureCategory.UNSUPPORTED_TYPE, context.category());
        assertEquals("NoMatch.only", context.path());
        assertEquals(
                "Of the classes " + Only.class.getName() + " permits, none is a " + Only.class.getTypeName()
                        + "<java.lang.Integer>; give the member a value with objectOverride(NoMatch.class, \"only\","
                        + " generator)",
                error.getCause().getMessage());
    }

    @Test
    @DisplayName("ignored errors leave a member that no permitted class matches null")
    void noMatchIsNullWhenErrorsAreIgnored() {
        GeneratorConfig lenient =
                seeded(1L).toBuilder().objectIgnoreErrors(true).build();

        assertNull(new ObjectGenerator<>(NoMatch.class, lenient).generate().only());
    }

    @Test
    @DisplayName("the classes a member takes repeat for the same seed")
    void choiceIsSeeded() {
        assertEquals(
                new ObjectGenerator<>(IntegerForm.class, seeded(4L)).generateList(10),
                new ObjectGenerator<>(IntegerForm.class, seeded(4L)).generateList(10));
    }

    sealed interface Answer<T> permits Words, Count, Echo, Middle, Loose {
        T value();
    }

    /** A sealed interface between the classes and Answer, whose own argument fills Answer's. */
    sealed interface Middle<X> extends Answer<X> permits Deep {}

    record Deep(String value) implements Middle<String> {}

    /** A raw implementation, whose argument no one can prove wrong. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    record Loose(Integer value) implements Answer {}

    record Holder<T>(Answer<T> answer) {}

    record Bounded<T extends Integer>(Answer<T> answer) {}

    record UsesHolder(Holder<Integer> holder) {}

    record Words(String value) implements Answer<String> {}

    record Count(Integer value) implements Answer<Integer> {}

    record Echo<T>(T value) implements Answer<T> {}

    record IntegerForm(Answer<Integer> answer) {}

    record TextForm(Answer<String> answer) {}

    record NumberForm(Answer<Number> answer) {}

    record WildcardForm(Answer<? extends Number> answer) {}

    record SuperForm(Answer<? super Integer> answer) {}

    record IntegerAnswers(List<Answer<Integer>> answers) {}

    sealed interface Shape<T> permits Box, Pile, Ints {}

    record Ints(int count) implements Shape<List<Integer>> {}

    record IntListShape(Shape<List<Integer>> shape) {}

    record Box<E>(int size) implements Shape<List<E>> {}

    record Pile(String top) implements Shape<String> {}

    record ListShape(Shape<List<String>> shape) {}

    record TextShape(Shape<String> shape) {}

    @SuppressWarnings("rawtypes")
    record RawListShape(Shape<List> shape) {}

    sealed interface Only<T> permits OnlyText {}

    record OnlyText(String text) implements Only<String> {}

    record NoMatch(Only<Integer> only) {}
}
