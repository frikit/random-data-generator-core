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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import io.github.frikit.rdg.generator.report.GenerationDecision;
import io.github.frikit.rdg.generator.report.GenerationReportEntry;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("ObjectGenerator: a type already being built on the path is not built again")
class ObjectGeneratorCyclicGraphTest {

    private static GeneratorConfig threeElements(long seed) {
        return GeneratorConfig.builder().seed(seed).collectionSize(3, 3).build();
    }

    @ParameterizedTest
    @ValueSource(longs = {1L, 2L, 3L, 42L})
    @DisplayName("an order's lines are generated, and each line's order, the root's type, is null")
    void backReferenceToTheRootIsNull(long seed) {
        Order order = new ObjectGenerator<>(Order.class, threeElements(seed)).generate();

        assertEquals(3, order.lines.size());
        for (Line line : order.lines) {
            assertNotNull(line, "a line is a new type on the path, so it is generated");
            assertNotNull(line.sku);
            assertNull(line.order, "an Order is being built, so the line gets none");
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {1L, 2L, 3L, 42L})
    @DisplayName("a member of the type being built is null, never an earlier element of the same list")
    void selfTypedMemberOfAnElementIsNullForEveryElement(long seed) {
        Team team = new ObjectGenerator<>(Team.class, threeElements(seed)).generate();

        assertEquals(3, team.members().size());
        for (Member member : team.members()) {
            assertNotNull(member.name);
            assertNull(member.mentor, "a Member is being built, so it gets no Member");
        }
    }

    @Test
    @DisplayName("a tree's root has no parent and no children: both are of the root's type")
    void treeRootHasNeitherParentNorChildren() {
        Category category = new ObjectGenerator<>(Category.class, threeElements(1L)).generate();

        assertNotNull(category.label);
        assertNull(category.parent);
        assertEquals(List.of(), category.children, "an empty list, not null");
    }

    @Test
    @DisplayName("a set, map, array, optional, queue and sorted set of the type being built are empty")
    void everyContainerOfTheTypeBeingBuiltIsEmpty() {
        Person person = new ObjectGenerator<>(Person.class, threeElements(1L)).generate();

        assertNull(person.spouse);
        assertEquals(Set.of(), person.friends);
        assertEquals(Map.of(), person.byRole);
        assertEquals(Map.of(), person.roles);
        assertEquals(0, person.relatives.length);
        assertEquals(Optional.empty(), person.best);
        assertTrue(person.waiting.isEmpty());
        assertInstanceOf(ArrayDeque.class, person.waiting);
        assertTrue(person.ranked.isEmpty());
        assertTrue(person.byName.isEmpty());
        assertInstanceOf(TreeMap.class, person.byName);
        assertEquals(List.of(), person.groups.get(0), "a list of lists holds empty lists");
        assertEquals(3, person.groups.size());
    }

    @Test
    @DisplayName("a cut collection is empty whatever its constraints, as a cut member is null whatever its own")
    void constraintsDoNotBringACutTypeBack() {
        Required required = new ObjectGenerator<>(Required.class, threeElements(1L)).generate();

        assertNull(required.self);
        assertEquals(List.of(), required.sized);
        assertEquals(Set.of(), required.notEmpty);
    }

    @Test
    @DisplayName("mutually recursive records stop at the first repeated type")
    void mutualRecursionStopsAtTheFirstRepeat() {
        Ping ping = new ObjectGenerator<>(Ping.class, threeElements(1L)).generate();

        assertNotNull(ping.pong());
        assertNull(ping.pong().ping());
    }

    @Test
    @DisplayName("each generate() call starts a new path, and no object is shared between calls or members")
    void nothingIsSharedBetweenCallsOrMembers() {
        ObjectGenerator<Team> generator = new ObjectGenerator<>(Team.class, threeElements(1L));

        Team first = generator.generate();
        Team second = generator.generate();

        List<Member> all = new ArrayList<>(first.members());
        all.addAll(second.members());
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                assertTrue(all.get(i) != all.get(j), "every member is its own object");
            }
        }
    }

    @Test
    @DisplayName("a type left when its object is done can be built again beside it")
    void aTypeIsOpenAgainOnceItsObjectIsDone() {
        Pair pair = new ObjectGenerator<>(Pair.class, threeElements(1L)).generate();

        assertNotNull(pair.left());
        assertNotNull(pair.right());
        assertTrue(pair.left() != pair.right());
        assertNull(pair.left().mentor);
        assertNull(pair.right().mentor);
    }

    @Test
    @DisplayName("an override of the element still supplies the elements of a collection of the type being built")
    void elementOverrideWinsOverTheCut() {
        Category fixed = new Category();
        GeneratorConfig config = threeElements(1L).toBuilder()
                .objectOverride(Category.class, "children[]", () -> fixed)
                .build();

        Category category = new ObjectGenerator<>(Category.class, config).generate();

        assertEquals(3, category.children.size());
        category.children.forEach(child -> assertSame(fixed, child));
    }

    @Test
    @DisplayName("populate(existing) counts the given object's type as being built")
    void populatedRootCountsAsBeingBuilt() {
        Order order =
                new ObjectGenerator<>(Order.class, ObjectGeneratorConfig.from(threeElements(1L))).populate(new Order());

        assertEquals(3, order.lines.size());
        order.lines.forEach(line -> assertNull(line.order));
    }

    @Test
    @DisplayName("a root mapped to a subtype counts as that subtype, and a member of the mapped type is null")
    void mappedRootCountsAsItsSubtype() {
        GeneratorConfig config = threeElements(1L).toBuilder()
                .objectSubtype(Shape.class, Group.class)
                .build();

        Shape shape = new ObjectGenerator<>(Shape.class, config).generate();

        Group group = assertInstanceOf(Group.class, shape);
        assertNull(group.first, "a Shape here is a Group, which is being built");
        assertEquals(List.of(), group.rest);
        assertNull(group.self);
    }

    @Test
    @DisplayName("the report tells a cut element as a cycle cut")
    void cutElementIsReported() {
        List<GenerationReportEntry> entries = new ArrayList<>();
        GeneratorConfig config = threeElements(1L).toBuilder()
                .generationReportListener(entries::add)
                .build();

        new ObjectGenerator<>(Category.class, config).generate();

        GenerationReportEntry element = entries.stream()
                .filter(entry -> entry.path().equals("Category.children[]"))
                .findFirst()
                .orElseThrow();
        assertEquals(List.of(GenerationDecision.CYCLE_CUT), element.decisions());
        assertEquals(
                1,
                entries.stream()
                        .filter(entry -> entry.path().equals("Category.children[]"))
                        .count(),
                "the first cut element ends the collection");
    }

    // ── A collection or map type that contains itself ────────────────────────

    @Test
    @DisplayName("a list type whose elements are of its own type is generated empty")
    void selfTypedListIsEmpty() {
        HoldsTree holder = new ObjectGenerator<>(HoldsTree.class, threeElements(5L)).generate();

        assertNotNull(holder.tree());
        assertTrue(holder.tree().isEmpty());
    }

    @Test
    @DisplayName("a map type whose values are of its own type is generated empty")
    void selfTypedMapIsEmpty() {
        HoldsJson holder = new ObjectGenerator<>(HoldsJson.class, threeElements(5L)).generate();

        assertNotNull(holder.json());
        assertTrue(holder.json().isEmpty());
    }

    @Test
    @DisplayName("a set type whose elements are of its own type is generated empty")
    void selfTypedSetIsEmpty() {
        HoldsBag holder = new ObjectGenerator<>(HoldsBag.class, threeElements(5L)).generate();

        assertNotNull(holder.bag());
        assertTrue(holder.bag().isEmpty());
    }

    @Test
    @DisplayName("a self-typed list inside a list of another type is empty, and the outer list is filled")
    void selfTypedListInsideAnotherList() {
        HoldsTrees holder = new ObjectGenerator<>(HoldsTrees.class, threeElements(5L)).generate();

        assertEquals(3, holder.trees().size());
        holder.trees().forEach(tree -> assertTrue(tree.isEmpty()));
    }

    @Test
    @DisplayName("a self-typed list interface fails as a collection that cannot be built, not as a stack overflow")
    void selfTypedListInterfaceFailsWithItsPath() {
        ObjectGenerationException error = assertThrows(
                ObjectGenerationException.class,
                () -> new ObjectGenerator<>(HoldsNodes.class, threeElements(5L)).generate());

        assertEquals(
                GenerationFailureCategory.CONSTRUCTION,
                error.getContext().orElseThrow().category());
    }

    @Test
    @DisplayName("the depth limit does not matter to a self-typed collection")
    void selfTypedListIsEmptyAtAnyDepthLimit() {
        GeneratorConfig limit = threeElements(5L).toBuilder().objectMaxDepth(1).build();

        assertTrue(
                new ObjectGenerator<>(HoldsTree.class, limit).generate().tree().isEmpty());
    }

    // ── Fixtures ──────────────────────────────────────────────────────────────

    static class Order {
        String number;
        List<Line> lines;
    }

    static class Line {
        String sku;
        Order order;
    }

    record Team(List<Member> members) {}

    static class Member {
        String name;
        Member mentor;
    }

    record Pair(Member left, Member right) {}

    static class Category {
        String label;
        Category parent;
        List<Category> children;
    }

    static class Person implements Comparable<Person> {
        String label;
        Person spouse;
        Set<Person> friends;
        Map<String, Person> byRole;
        Map<Person, String> roles;
        Person[] relatives;
        Optional<Person> best;
        Queue<Person> waiting;
        SortedSet<Person> ranked;
        TreeMap<Person, String> byName;
        List<List<Person>> groups;

        @Override
        public int compareTo(Person other) {
            return label.compareTo(other.label);
        }
    }

    static class Required {
        @NotNull Required self;

        @Size(min = 2) List<Required> sized;

        @NotEmpty Set<@NotNull Required> notEmpty;
    }

    record Ping(Pong pong) {}

    record Pong(Ping ping) {}

    interface Shape {}

    static class Group implements Shape {
        Shape first;
        List<Shape> rest;
        Group self;
    }

    static class Tree extends ArrayList<Tree> {
        private static final long serialVersionUID = 1L;
    }

    record HoldsTree(Tree tree) {}

    record HoldsTrees(List<Tree> trees) {}

    static class Json extends LinkedHashMap<String, Json> {
        private static final long serialVersionUID = 1L;
    }

    record HoldsJson(Json json) {}

    static class Bag extends java.util.LinkedHashSet<Bag> {
        private static final long serialVersionUID = 1L;
    }

    record HoldsBag(Bag bag) {}

    interface Nodes extends List<Nodes> {}

    record HoldsNodes(Nodes nodes) {}
}
