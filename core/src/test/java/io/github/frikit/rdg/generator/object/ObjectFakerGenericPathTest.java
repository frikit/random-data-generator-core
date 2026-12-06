/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.frikit.rdg.generator.GeneratorConfig;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A rule path that passes through a generic member follows the type the member resolves to, as generation
 * does: {@code box.payload.city} on an {@code Envelope} with a {@code Box<Address>} reaches the
 * {@code city} of an {@code Address}, not of the erased {@code Object}.
 */
@DisplayName("ObjectFaker — rule paths through generic members")
class ObjectFakerGenericPathTest {

    record Address(String city, String street) {}

    record Box<T>(T payload, String label) {}

    record Envelope(Box<Address> box) {}

    @SuppressWarnings("rawtypes")
    record Wrapped(Box raw) {}

    static class Crate<T> {

        T content;
        String tag;
    }

    static final class AddressCrate extends Crate<Address> {}

    static final class Shipment {

        Crate<Address> crate;
        AddressCrate sealedCrate;
    }

    record Pair<A, B>(A first, B second) {}

    record Swapped<X>(Pair<String, X> pair) {}

    record Nested(Swapped<Address> swapped) {}

    private static final GeneratorConfig CONFIG =
            GeneratorConfig.builder().seed(42L).objectMaxDepth(4).build();

    @Test
    @DisplayName("a typed path through a generic record component sets the nested value")
    void typedPathThroughGenericRecordComponent() {
        Envelope envelope = new ObjectFaker<>(Envelope.class, CONFIG)
                .ruleFor(
                        PropertyPath.of(Envelope::box)
                                .then(Box<Address>::payload)
                                .then(Address::city),
                        () -> "York")
                .generate();

        assertEquals("York", envelope.box().payload().city());
        assertNotNull(envelope.box().payload().street());
        assertNotNull(envelope.box().label());
    }

    @Test
    @DisplayName("a path by name through a generic field sets the nested value")
    void namedPathThroughGenericField() {
        Shipment shipment = new ObjectFaker<>(Shipment.class, CONFIG)
                .ruleFor("crate.content.city", () -> "York")
                .ruleFor("sealedCrate.content.city", () -> "Leeds")
                .generate();

        assertEquals("York", shipment.crate.content.city());
        assertEquals("Leeds", shipment.sealedCrate.content.city());
    }

    @Test
    @DisplayName("a variable bound through an outer generic type is followed")
    void variableBoundByAnOuterTypeIsFollowed() {
        Nested nested = new ObjectFaker<>(Nested.class, CONFIG)
                .ruleFor("swapped.pair.second.city", () -> "York")
                .generate();

        assertEquals("York", nested.swapped().pair().second().city());
        assertNotNull(nested.swapped().pair().first());
    }

    @Test
    @DisplayName("a generic parent that generation left null is built with its type arguments")
    void missingGenericParentIsBuiltWithItsArguments() {
        // The override leaves the box null, so the rule builds it as a root of its own, as a Box<Address>.
        GeneratorConfig empty = CONFIG.toBuilder()
                .objectOverride(Envelope.class, "box", () -> null)
                .build();

        ObjectFaker<Envelope> faker =
                new ObjectFaker<>(Envelope.class, empty).ruleFor("box.payload.city", () -> "York");

        // The check follows the parent it builds as a Box<Address> too, and finds nothing wrong.
        faker.assertConfigurationIsValid();
        Envelope envelope = faker.strict().generate();

        assertEquals("York", envelope.box().payload().city());
        // Generated with the box, not built by the rule: the payload's other members are filled.
        assertNotNull(envelope.box().payload().street());
        assertNotNull(envelope.box().label());
    }

    @Test
    @DisplayName("a member of a raw type is followed as its erasure")
    @SuppressWarnings("rawtypes")
    void rawMemberIsFollowedAsItsErasure() {
        // Generation has no type for a raw Box's payload, so the override supplies the box.
        GeneratorConfig supplied = CONFIG.toBuilder()
                .objectOverride(Wrapped.class, "raw", () -> new Box<>(1, "unnamed"))
                .build();

        Wrapped wrapped = new ObjectFaker<>(Wrapped.class, supplied)
                .ruleFor("raw.payload", () -> "anything")
                .ruleFor("raw.label", () -> "named")
                .generate();

        assertEquals("anything", wrapped.raw().payload());
        assertEquals("named", wrapped.raw().label());
    }

    @Test
    @DisplayName("an ignore through a generic member clears the nested value")
    void ignoreThroughGenericMember() {
        Envelope envelope = new ObjectFaker<>(Envelope.class, CONFIG)
                .ignore(PropertyPath.of(Envelope::box)
                        .then(Box<Address>::payload)
                        .then(Address::city))
                .generate();

        assertNull(envelope.box().payload().city());
        assertNotNull(envelope.box().payload().street());
    }

    @Test
    @DisplayName("a contextual rule through a generic member is told the member's owner")
    void contextualRuleThroughGenericMember() {
        Envelope envelope = new ObjectFaker<>(Envelope.class, CONFIG)
                .ruleForContext(
                        "box.payload.city",
                        context -> context.getOwnerType().getSimpleName() + "." + context.getFieldName())
                .generate();

        assertEquals("Address.city", envelope.box().payload().city());
    }

    record Link<T>(
            T payload, @Nullable Link<T> next, @Nullable Link<String> other) {}

    record Chain(@Nullable Link<Address> link) {}

    @Test
    @DisplayName("a generic parent that a rule builds is being built with its type arguments, as a cycle counts them")
    void builtGenericParentCutsItsOwnTypeOnly() {
        // The override leaves the link null, so the rule builds it as a root of its own, a Link<Address>.
        GeneratorConfig empty = CONFIG.toBuilder()
                .objectOverride(Chain.class, "link", () -> null)
                .build();
        ObjectFaker<Chain> faker = new ObjectFaker<>(Chain.class, empty).ruleFor("link.payload.city", () -> "York");

        faker.assertConfigurationIsValid();
        Link<Address> link =
                java.util.Objects.requireNonNull(faker.strict().generate().link());

        assertEquals("York", link.payload().city());
        // A member of the type being built is a cycle and stays null; a Link<String> is another type.
        assertNull(link.next());
        Link<String> other = java.util.Objects.requireNonNull(link.other());
        assertNotNull(other.payload());
        assertNull(other.next());
        assertNull(other.other());
        // Generation without the override builds the same shape.
        Link<Address> generated = java.util.Objects.requireNonNull(
                new ObjectGenerator<>(Chain.class, CONFIG).generate().link());
        assertNull(generated.next());
        assertNotNull(generated.other());
    }
}
