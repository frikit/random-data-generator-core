/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GenerationContext;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureContext;
import io.github.frikit.rdg.generator.failure.GenerationOperation;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Object generation: overrides and annotations that match nothing are not ignored")
class ObjectGeneratorOverrideMatchingTest {

    private static GeneratorConfig.Builder seeded() {
        return GeneratorConfig.builder().seed(3L);
    }

    @Nested
    @DisplayName("a by-name override of a subclass reaches the fields its superclasses declare")
    class InheritedMembers {

        @Test
        @DisplayName("an override for Derived of a field that Base declares sets it on a Derived")
        void subclassOverrideReachesAnInheritedField() {
            GeneratorConfig config =
                    seeded().objectOverride(Derived.class, "id", () -> 99L).build();

            Derived derived = new ObjectGenerator<>(Derived.class, config).generate();

            assertEquals(99L, derived.id);
            assertEquals(99L, new ObjectGenerator<>(SubDerived.class, config).generate().id, "and on its subclasses");
        }

        @Test
        @DisplayName("it leaves the superclass and a sibling subclass alone")
        void subclassOverrideStaysOnItsOwnBranch() {
            GeneratorConfig config =
                    seeded().objectOverride(Derived.class, "id", () -> 99L).build();

            assertNotEquals(99L, new ObjectGenerator<>(Base.class, config).generate().id);
            assertNotEquals(99L, new ObjectGenerator<>(Sibling.class, config).generate().id);
        }

        @Test
        @DisplayName("a contextual override does the same")
        void contextualOverrideReachesAnInheritedField() {
            GeneratorConfig config = seeded().objectOverride(
                            Derived.class, "id", (GenerationContext context) -> (long) context.getDepth() + 7)
                    .build();

            assertEquals(7L, new ObjectGenerator<>(Derived.class, config).generate().id);
        }

        @Test
        @DisplayName("an override for the declaring class still comes first, then the owner nearest the built type")
        void declaringClassFirstThenNearestOwner() {
            GeneratorConfig both = seeded().objectOverride(Base.class, "id", () -> 1L)
                    .objectOverride(Derived.class, "id", () -> 2L)
                    .build();
            assertEquals(1L, new ObjectGenerator<>(Derived.class, both).generate().id);

            GeneratorConfig subclasses = seeded().objectOverride(Derived.class, "id", () -> 2L)
                    .objectOverride(SubDerived.class, "id", () -> 3L)
                    .build();
            assertEquals(3L, new ObjectGenerator<>(SubDerived.class, subclasses).generate().id);
            assertEquals(2L, new ObjectGenerator<>(Derived.class, subclasses).generate().id);
        }

        @Test
        @DisplayName("a predicate override that matches the field comes before an override for a subclass")
        void predicateOverrideComesBeforeASubclassOverride() {
            GeneratorConfig config = seeded().objectOverride(Derived.class, "id", () -> 2L)
                    .objectOverride(field -> field.getName().equals("id"), () -> 5L)
                    .build();

            assertEquals(5L, new ObjectGenerator<>(Derived.class, config).generate().id);
        }

        @Test
        @DisplayName("a type override comes after an override for a subclass")
        void subclassOverrideComesBeforeATypeOverride() {
            GeneratorConfig config = seeded().objectOverride(Derived.class, "id", () -> 2L)
                    .objectOverride(Long.class, () -> 8L)
                    .objectOverride(long.class, () -> 8L)
                    .build();

            assertEquals(2L, new ObjectGenerator<>(Derived.class, config).generate().id);
        }

        @Test
        @DisplayName("an ObjectFaker rule still replaces an override for a subclass")
        void ruleStillWins() {
            GeneratorConfig config =
                    seeded().objectOverride(Derived.class, "id", () -> 2L).build();

            Derived derived = new ObjectFaker<>(Derived.class, config)
                    .ruleFor("id", () -> 4L)
                    .generate();

            assertEquals(4L, derived.id);
        }

        @Test
        @DisplayName("a nested object of a subclass takes it too")
        void nestedSubclassTakesIt() {
            GeneratorConfig config =
                    seeded().objectOverride(Derived.class, "id", () -> 99L).build();

            HoldsDerived holder = new ObjectGenerator<>(HoldsDerived.class, config).generate();

            assertEquals(99L, holder.derived.id);
            assertNotEquals(99L, holder.base.id);
        }

        @Test
        @DisplayName("the coherence pass leaves an inherited field that a subclass override set")
        void coherencePassKeepsTheOverriddenValue() {
            GeneratorConfig config = seeded().objectOverride(Customer.class, "fullName", () -> "Fixed Name")
                    .build();

            assertEquals("Fixed Name", new ObjectGenerator<>(Customer.class, config).generate().fullName);
        }

        @Test
        @DisplayName("it replaces an inherited field's initializer, as an override of the declaring class does")
        void subclassOverrideReplacesAnInitializer() {
            GeneratorConfig config = seeded().objectOverride(Labelled.class, "label", () -> "over")
                    .build();

            assertEquals("over", new ObjectGenerator<>(Labelled.class, config).generate().label);
            assertEquals("initial", new ObjectGenerator<>(Initialized.class, config).generate().label);
        }

        @Test
        @DisplayName("a subclass constructor whose parameters name other members leaves the inherited field to it")
        void constructorWithOtherParametersLeavesTheField() {
            GeneratorConfig config =
                    seeded().objectOverride(Titled.class, "id", () -> 99L).build();

            Titled titled = new ObjectGenerator<>(Titled.class, config).generate();

            assertEquals(99L, titled.id);
            assertEquals(String.class, titled.title.getClass());
        }

        @Test
        @DisplayName("a constructor argument and the inherited field it fills ask the override once")
        void constructorArgumentAndFieldAskOnce() {
            AtomicInteger calls = new AtomicInteger();
            GeneratorConfig config = seeded().objectOverride(ConstructedDerived.class, "id", () -> {
                        calls.incrementAndGet();
                        return 42L;
                    })
                    .build();

            ConstructedDerived derived = new ObjectGenerator<>(ConstructedDerived.class, config).generate();

            assertEquals(42L, derived.id);
            assertEquals(1, calls.get());
        }
    }

    @Nested
    @DisplayName("an override whose name matches no member fails when its type is first generated")
    class UnknownNames {

        @Test
        @DisplayName("a misspelled name fails, naming the type and the name")
        void misspelledNameFails() {
            GeneratorConfig config =
                    seeded().objectOverride(User.class, "nmae", () -> "x").build();
            ObjectGenerator<User> generator = new ObjectGenerator<>(User.class, config);

            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, generator::generate);

            assertEquals(
                    "objectOverride(" + User.class.getName() + ", \"nmae\") matches no member of "
                            + User.class.getName()
                            + ": name a field it declares or inherits, a record component or a constructor parameter",
                    error.getMessage());
        }

        @Test
        @DisplayName("a contextual override fails the same way")
        void contextualMisspelledNameFails() {
            GeneratorConfig config = seeded().objectOverride(User.class, "nmae", (GenerationContext context) -> "x")
                    .build();

            assertThrows(IllegalArgumentException.class, () -> new ObjectGenerator<>(User.class, config).generate());
        }

        @Test
        @DisplayName("a nested type's misspelled name fails even when errors are ignored")
        void nestedMisspelledNameFailsWhenLenient() {
            GeneratorConfig config = seeded().objectIgnoreErrors(true)
                    .objectOverride(User.class, "nmae", () -> "x")
                    .build();

            IllegalArgumentException error = assertThrows(
                    IllegalArgumentException.class, () -> new ObjectGenerator<>(Team.class, config).generate());
            assertTrue(error.getMessage().contains("\"nmae\""), error.getMessage());
            assertThrows(
                    IllegalArgumentException.class,
                    () -> new ObjectGenerator<>(Roster.class, config).generate(),
                    "an element type too");
        }

        @Test
        @DisplayName("a name that only a subclass declares fails for the superclass")
        void subclassMemberFailsForTheSuperclass() {
            GeneratorConfig config =
                    seeded().objectOverride(Base.class, "extra", () -> "x").build();

            assertThrows(IllegalArgumentException.class, () -> new ObjectGenerator<>(Derived.class, config).generate());
        }

        @Test
        @DisplayName("an override for a type that is not generated is not checked")
        void typeNotGeneratedIsNotChecked() {
            GeneratorConfig config =
                    seeded().objectOverride(Team.class, "nope", () -> "x").build();

            assertEquals(
                    String.class,
                    new ObjectGenerator<>(User.class, config).generate().name.getClass());
        }

        @Test
        @DisplayName("every kind of member is a valid name")
        void everyKindOfMemberIsValid() {
            GeneratorConfig config = seeded().objectOverride(Derived.class, "id", () -> 1L)
                    .objectOverride(Derived.class, "extra", () -> "e")
                    .objectOverride(Derived.class, "COUNT", () -> 3)
                    .objectOverride(User.class, "name", () -> "n")
                    .objectOverride(ConstructedDerived.class, "id", () -> 1L)
                    .objectOverride(ConstructedDerived.class, "constructorArg0", () -> 1L)
                    .objectOverride(Point.class, "x", () -> 2)
                    .build();

            assertEquals("e", new ObjectGenerator<>(Derived.class, config).generate().extra);
            assertEquals("n", new ObjectGenerator<>(User.class, config).generate().name);
            assertEquals(1L, new ObjectGenerator<>(ConstructedDerived.class, config).generate().id);
            assertEquals(
                    2, new ObjectGenerator<>(Point.class, config).generate().x());
        }

        @Test
        @DisplayName("an element override names the member whose elements it gives")
        void elementOverrideNamesItsMember() {
            GeneratorConfig valid = seeded().collectionSize(1, 1)
                    .objectOverride(Roster.class, "users[]", User::new)
                    .build();
            assertEquals(
                    1,
                    new ObjectGenerator<>(Roster.class, valid).generate().users.size());

            GeneratorConfig misspelled =
                    seeded().objectOverride(Roster.class, "usres[]", User::new).build();
            assertThrows(
                    IllegalArgumentException.class, () -> new ObjectGenerator<>(Roster.class, misspelled).generate());

            GeneratorConfig optionalValue = seeded().objectOptionalEmptyProbability(0.0)
                    .objectOverride(Nickname.class, "nick.value", () -> "n")
                    .build();
            assertEquals(
                    Optional.of("n"),
                    new ObjectGenerator<>(Nickname.class, optionalValue)
                            .generate()
                            .nick());
        }

        @Test
        @DisplayName("a type that a construction adapter builds names its own members, so it is not checked")
        void adapterBuiltTypeIsNotChecked() {
            GeneratorConfig adapterBuilt = seeded().objectOverride(
                            ObjectConstructionPolicyTest.AdapterFixture.class, "notAMember", () -> "x")
                    .build();
            assertEquals(
                    ObjectConstructionPolicyTest.AdapterFixture.class,
                    new ObjectGenerator<>(ObjectConstructionPolicyTest.AdapterFixture.class, adapterBuilt)
                            .generate()
                            .getClass());

            // A Kotlin class without its adapter fails for that reason, not for the override's name.
            GeneratorConfig kotlin = seeded().objectOverride(
                            ObjectConstructionPolicyTest.MissingKotlinAdapterFixture.class, "notAMember", () -> "x")
                    .build();
            assertThrows(
                    ObjectGenerationException.class,
                    () -> new ObjectGenerator<>(ObjectConstructionPolicyTest.MissingKotlinAdapterFixture.class, kotlin)
                            .generate());
        }

        @Test
        @DisplayName("a failed check fails each generation, not only the first")
        void checkFailsEveryTime() {
            GeneratorConfig config =
                    seeded().objectOverride(User.class, "nmae", () -> "x").build();
            ObjectGenerator<User> generator = new ObjectGenerator<>(User.class, config);

            assertThrows(IllegalArgumentException.class, generator::generate);
            assertThrows(IllegalArgumentException.class, generator::generate);
        }
    }

    @Nested
    @DisplayName("an annotation that cannot apply to its member fails at the member's path")
    class InapplicableAnnotations {

        private GenerationFailureContext failureOf(Class<?> type, GeneratorConfig config, String message) {
            ObjectGenerationException error =
                    assertThrows(ObjectGenerationException.class, () -> new ObjectGenerator<>(type, config).generate());
            assertEquals(message, error.getMessage().lines().findFirst().orElseThrow());
            assertInstanceOf(IllegalArgumentException.class, error.getCause());
            return error.getContext().orElseThrow();
        }

        @Test
        @DisplayName("@Fake with a key that names no semantic generator")
        void unknownFakeKeyFails() {
            GenerationFailureContext context = failureOf(
                    UnknownFake.class,
                    seeded().build(),
                    "Could not apply @Fake at 'UnknownFake.code' (declared type java.lang.String, depth 0)");

            assertEquals(GenerationFailureCategory.CUSTOM_GENERATOR, context.category());
            assertEquals(GenerationOperation.CONSTRUCT, context.operation());
            ObjectGenerationException error = assertThrows(
                    ObjectGenerationException.class,
                    () -> new ObjectGenerator<>(UnknownFake.class, seeded().build()).generate());
            assertEquals(
                    "@Fake(\"nonsense\") names no semantic generator",
                    error.getCause().getMessage());
        }

        @Test
        @DisplayName("@Fake whose generator does not give the member's type")
        void fakeOfAnotherTypeFails() {
            failureOf(
                    WrongTypeFake.class,
                    seeded().build(),
                    "Could not apply @Fake at 'WrongTypeFake.count' (declared type int, depth 0)");
            ObjectGenerationException error = assertThrows(
                    ObjectGenerationException.class,
                    () -> new ObjectGenerator<>(WrongTypeFake.class, seeded().build()).generate());
            assertEquals(
                    "@Fake(\"email\") gives no value of type int",
                    error.getCause().getMessage());
            failureOf(
                    FakeOnOptional.class,
                    seeded().build(),
                    "Could not apply @Fake at 'FakeOnOptional.email' (declared type java.util.Optional<java.lang.String>,"
                            + " depth 0)");
        }

        @Test
        @DisplayName("@FakeRange on a member that is not one of its numeric types")
        void fakeRangeOfAnotherTypeFails() {
            failureOf(
                    RangeOnText.class,
                    seeded().build(),
                    "Could not apply @FakeRange at 'RangeOnText.text' (declared type java.lang.String, depth 0)");
            ObjectGenerationException error = assertThrows(
                    ObjectGenerationException.class,
                    () -> new ObjectGenerator<>(RangeOnText.class, seeded().build()).generate());
            assertEquals(
                    "@FakeRange applies to no value of type java.lang.String",
                    error.getCause().getMessage());
            failureOf(
                    RangeOnDecimal.class,
                    seeded().build(),
                    "Could not apply @FakeRange at 'RangeOnDecimal.amount' (declared type java.math.BigDecimal, depth 0)");
        }

        @Test
        @DisplayName("lenient generation leaves the member at its default")
        void lenientGenerationLeavesTheDefault() {
            GeneratorConfig lenient = seeded().objectIgnoreErrors(true).build();

            assertNull(
                    new ObjectGenerator<>(UnknownFake.class, lenient).generate().code());
            assertEquals(
                    0,
                    new ObjectGenerator<>(WrongTypeFake.class, lenient)
                            .generate()
                            .count());
            assertNull(
                    new ObjectGenerator<>(RangeOnText.class, lenient).generate().text());
        }

        @Test
        @DisplayName("an override of the member comes first, so the annotation is never asked")
        void overrideComesFirst() {
            GeneratorConfig config = seeded().objectOverride(UnknownFake.class, "code", () -> "kept")
                    .build();

            assertEquals(
                    "kept",
                    new ObjectGenerator<>(UnknownFake.class, config).generate().code());
        }

        @Test
        @DisplayName("in STRICT mode a semantic name wins, so its annotation is never asked")
        void strictSemanticNameWins() {
            GeneratorConfig strict = seeded().objectSemanticMode(ObjectGenerationSemanticMode.STRICT)
                    .build();

            assertTrue(new ObjectGenerator<>(StrictEmail.class, strict)
                    .generate()
                    .email()
                    .contains("@"));
        }
    }

    @Nested
    @DisplayName("@Fake applies under STRUCTURAL_ONLY")
    class StructuralOnly {

        private final GeneratorConfig structural = seeded().objectSemanticMode(
                        ObjectGenerationSemanticMode.STRUCTURAL_ONLY)
                .build();

        @Test
        @DisplayName("an explicit @Fake gives its semantic value, while a semantic field name does not")
        void explicitFakeApplies() {
            Contact contact = new ObjectGenerator<>(Contact.class, structural).generate();

            assertTrue(contact.contact().contains("@"), contact.contact());
            assertTrue(contact.age() >= 18 && contact.age() <= 90, String.valueOf(contact.age()));
            assertTrue(!contact.email().contains("@"), contact.email());
        }

        @Test
        @DisplayName("seeded values repeat for the same seed")
        void seededValuesRepeat() {
            assertEquals(
                    new ObjectGenerator<>(Contact.class, structural).generateList(5),
                    new ObjectGenerator<>(Contact.class, structural).generateList(5));
        }

        @Test
        @DisplayName("an unseeded generator honours every @Fake too")
        void unseededGeneratorHonoursFake() {
            GeneratorConfig unseeded = GeneratorConfig.builder()
                    .objectSemanticMode(ObjectGenerationSemanticMode.STRUCTURAL_ONLY)
                    .build();

            Contact contact = new ObjectGenerator<>(Contact.class, unseeded).generate();

            assertTrue(contact.contact().contains("@"), contact.contact());
            assertTrue(contact.age() >= 18 && contact.age() <= 90, String.valueOf(contact.age()));
        }

        @Test
        @DisplayName("an @Fake that cannot apply fails there too")
        void inapplicableFakeFailsThere() {
            assertThrows(
                    ObjectGenerationException.class,
                    () -> new ObjectGenerator<>(UnknownFake.class, structural).generate());
        }
    }

    static class Base {
        long id;
    }

    static class Derived extends Base {
        static int COUNT;
        String extra;
    }

    static class SubDerived extends Derived {}

    static class Sibling extends Base {}

    static class HoldsDerived {
        Derived derived;
        Base base;
    }

    static class Person {
        String firstName;
        String lastName;
        String fullName;
    }

    static class Customer extends Person {}

    static class ConstructedDerived extends Base {
        ConstructedDerived(long id) {
            this.id = id;
        }
    }

    static class User {
        String name;
    }

    static class Initialized {
        String label = "initial";
    }

    static class Labelled extends Initialized {}

    static class Titled extends Base {
        final String title;

        Titled(String title) {
            this.title = title;
        }
    }

    record Nickname(Optional<String> nick) {}

    static class Team {
        User lead;
    }

    static class Roster {
        List<User> users;
    }

    record Point(int x, int y) {}

    record UnknownFake(@Fake("nonsense") String code) {}

    record WrongTypeFake(@Fake("email") int count) {}

    record FakeOnOptional(@Fake("email") Optional<String> email) {}

    record RangeOnText(@FakeRange(min = 1, max = 3) String text) {}

    record RangeOnDecimal(@FakeRange(min = 1, max = 3) BigDecimal amount) {}

    record StrictEmail(@Fake("nonsense") String email) {}

    record Contact(
            @Fake("email") String contact, @Fake("age") int age, String email) {}
}
