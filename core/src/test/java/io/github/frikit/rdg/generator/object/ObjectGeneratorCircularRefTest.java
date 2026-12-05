/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.core.model.CircularNode;
import io.github.frikit.rdg.generator.failure.GenerationFailureContext;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import jakarta.validation.constraints.NotNull;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ObjectGenerator — circular reference handling")
class ObjectGeneratorCircularRefTest {

    private static Set<CircularNode> collectChainNodes(CircularNode root, int maxSteps) {
        Set<CircularNode> nodes = Collections.newSetFromMap(new IdentityHashMap<>());
        CircularNode current = root;
        int steps = 0;
        while (current != null && steps < maxSteps && nodes.add(current)) {
            current = current.getNext();
            steps++;
        }
        return nodes;
    }

    @Test
    @DisplayName("generating a self-referential type does not throw StackOverflowError")
    void doesNotStackOverflow() {
        assertDoesNotThrow(
                () -> new ObjectGenerator<>(CircularNode.class).generate(),
                "CircularNode must be generated without stack overflow");
    }

    @Test
    @DisplayName("generated CircularNode instance is non-null")
    void generatesNonNull() {
        CircularNode node = new ObjectGenerator<>(CircularNode.class).generate();
        assertNotNull(node, "root node must not be null");
    }

    @Test
    @DisplayName("name field on the root node is populated")
    void nameFieldPopulated() {
        CircularNode node = new ObjectGenerator<>(CircularNode.class).generate();
        assertNotNull(node.getName(), "name field must not be null");
        assertFalse(node.getName().isEmpty(), "name field must not be empty");
    }

    @Test
    @DisplayName("the next reference of the root is null: a node is being built, so its next node is not")
    void nextOfTheRootIsNull() {
        CircularNode node = new ObjectGenerator<>(CircularNode.class).generate();

        assertNull(node.getNext());
    }

    @Test
    @DisplayName("generateList produces N independent non-null instances without error")
    void generateListWorks() {
        var list = new ObjectGenerator<>(CircularNode.class).generateList(5);
        assertEquals(5, list.size());
        list.forEach(n -> assertNotNull(n, "each generated node must be non-null"));
    }

    @Test
    @DisplayName("reusing the same generator does not share node instances across calls")
    void repeatedGenerateDoesNotShareNodesAcrossCalls() {
        ObjectGenerator<CircularNode> generator = new ObjectGenerator<>(CircularNode.class);

        CircularNode first = generator.generate();
        CircularNode second = generator.generate();

        Set<CircularNode> firstNodes = collectChainNodes(first, 16);
        Set<CircularNode> secondNodes = collectChainNodes(second, 16);

        assertTrue(
                Collections.disjoint(firstNodes, secondNodes),
                "separate generate() calls must not share node identities");
    }

    @Test
    @DisplayName("a @NotNull self-typed member is cut by the cycle guard and stays null, whatever its constraints")
    void requiredSelfTypedMemberStaysNull() {
        RequiredNode root = new ObjectGenerator<>(RequiredNode.class).generate();

        assertNull(root.next, "the root is a RequiredNode that is being built");
    }

    @Test
    @DisplayName(
            "the cycle guard comes before the depth limit, so a @NotNull self-typed member at the limit stays null")
    void requiredSelfTypedMemberAtTheLimitStaysNull() {
        GeneratorConfig limit = GeneratorConfig.builder().objectMaxDepth(1).build();

        RequiredHolder holder = new ObjectGenerator<>(RequiredHolder.class, limit).generate();

        assertNotNull(holder.node, "the holder's node is below the limit, and no RequiredNode is being built");
        assertNull(holder.node.next, "at the limit a required member fails, but this one repeats its own type");
    }

    @Test
    @DisplayName("a required member of another type at the depth limit still fails")
    void requiredMemberOfAnotherTypeAtTheLimitFails() {
        GeneratorConfig limit = GeneratorConfig.builder().objectMaxDepth(1).build();

        ObjectGenerationException error = assertThrows(
                ObjectGenerationException.class, () -> new ObjectGenerator<>(LeafHolder.class, limit).generate());

        GenerationFailureContext context = error.getContext().orElseThrow();
        assertEquals("LeafHolder.branch.leaf", context.path());
        assertEquals(Branch.class, context.ownerType());
        assertEquals(1, context.depth());
        assertTrue(error.getCause().getMessage().contains("objectMaxDepth 1"));
    }

    @Test
    @DisplayName("an unannotated self-typed member is null at any depth limit")
    void nullableSelfTypedMemberStaysNull() {
        for (int depth : new int[] {1, 2, 5}) {
            GeneratorConfig limit =
                    GeneratorConfig.builder().objectMaxDepth(depth).build();

            CircularNode root = new ObjectGenerator<>(CircularNode.class, limit).generate();

            assertNotNull(root.getName());
            assertNull(root.getNext());
        }
    }

    @Test
    @DisplayName("a generic self-typed member is cut where it repeats its resolved type")
    void genericSelfTypedMemberIsCutAtItsResolvedType() {
        LinkedHolder holder = new ObjectGenerator<>(LinkedHolder.class).generate();

        assertNotNull(holder.list, "the first Linked<String> is generated");
        assertNull(holder.list.next, "its Linked<T> next is a Linked<String> again, so the cycle guard cuts it");
    }

    @Test
    @DisplayName("a recursive generic member with permuted arguments keeps them")
    void permutedRecursiveMemberKeepsItsArguments() {
        SwapHolder holder = new ObjectGenerator<>(SwapHolder.class).generate();

        assertInstanceOf(String.class, holder.swap.first);
        assertInstanceOf(Integer.class, holder.swap.second);
        assertInstanceOf(Integer.class, holder.swap.swapped.first, "Swap<B, A> reads B as Integer");
        assertInstanceOf(String.class, holder.swap.swapped.second, "and A as String");
        assertNull(holder.swap.swapped.swapped, "the next swap repeats Swap<String, Integer>, so the guard cuts it");
    }

    static class RequiredNode {
        @NotNull RequiredNode next;
    }

    static class RequiredHolder {
        RequiredNode node;
    }

    static class Leaf {
        String value;
    }

    static class Branch {
        @NotNull Leaf leaf;
    }

    static class LeafHolder {
        Branch branch;
    }

    static class Swap<A, B> {
        A first;
        B second;
        Swap<B, A> swapped;
    }

    static class SwapHolder {
        Swap<String, Integer> swap;
    }

    static class Linked<T> {
        T value;
        Linked<T> next;
    }

    static class LinkedHolder {
        Linked<String> list;
    }
}
