/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Object generation: a generic member whose argument uses the owner's type variable")
class ObjectGeneratorNestedArgumentsTest {

    private static GeneratorConfig seeded(long seed, int maxDepth) {
        return GeneratorConfig.builder()
                .seed(seed)
                .collectionSize(1, 1)
                .objectMaxDepth(maxDepth)
                .build();
    }

    @Test
    @DisplayName("Grow<List<T>> inside a Grow<String> is a Grow<List<String>>, at every level")
    void parameterizedArgumentIsBound() {
        HoldsGrow holder = new ObjectGenerator<>(HoldsGrow.class, seeded(1L, 4)).generate();

        Grow<String> first = holder.grow();
        assertInstanceOf(String.class, first.value());
        Grow<List<String>> second = first.inner();
        assertInstanceOf(String.class, second.value().get(0));
        Grow<List<List<String>>> third = second.inner();
        assertInstanceOf(String.class, third.value().get(0).get(0));
        // The depth limit ends the chain.
        assertNull(third.inner().inner());
    }

    @Test
    @DisplayName("an argument with several variables, swapped or nested in a map, is bound too")
    void severalVariablesAreBound() {
        HoldsPair holder = new ObjectGenerator<>(HoldsPair.class, seeded(2L, 3)).generate();

        Pair<String, Integer> pair = holder.pair();
        assertInstanceOf(String.class, pair.left());
        Pair<Map<Integer, String>, Integer> next = pair.next();
        assertNotNull(next);
        Map.Entry<Integer, String> entry = next.left().entrySet().iterator().next();
        assertInstanceOf(Integer.class, entry.getKey());
        assertInstanceOf(String.class, entry.getValue());
        assertInstanceOf(Integer.class, next.right());
    }

    @Test
    @DisplayName("the values repeat for the same seed")
    void sameValuesForTheSameSeed() {
        assertEquals(
                new ObjectGenerator<>(HoldsGrow.class, seeded(5L, 4)).generate(),
                new ObjectGenerator<>(HoldsGrow.class, seeded(5L, 4)).generate());
    }

    @Test
    @DisplayName("a substituted type reads as the JDK writes it, and keeps its raw type and owner")
    void substitutedTypeReadsAsTheJdkWritesIt() {
        Type declared = Grow.class.getRecordComponents()[1].getGenericType();

        ParameterizedType substituted = (ParameterizedType)
                FieldGeneratorResolver.substitute(declared, Map.of(Grow.class.getTypeParameters()[0], String.class));

        assertEquals(Grow.class.getTypeName() + "<java.util.List<java.lang.String>>", substituted.getTypeName());
        assertEquals(Grow.class, substituted.getRawType());
        assertEquals(ObjectGeneratorNestedArgumentsTest.class, substituted.getOwnerType());
        assertEquals("java.util.List<java.lang.String>", substituted.getActualTypeArguments()[0].getTypeName());
    }

    record Grow<T>(T value, Grow<List<T>> inner) {}

    record HoldsGrow(Grow<String> grow) {}

    record Pair<A, B>(A left, B right, Pair<Map<B, A>, B> next) {}

    record HoldsPair(Pair<String, Integer> pair) {}
}
