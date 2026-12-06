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
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.hibernate.validator.HibernateValidator;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A property's constraints can be declared in more than one place: on the field and on its getter, on a
 * getter of the generated subclass, on a getter's type arguments, and on the parameter of a record's
 * explicit canonical constructor. Generation meets all of them. Hibernate Validator is the oracle.
 */
@DisplayName("Bean Validation — constraints declared on getters and canonical constructor parameters")
class BeanValidationPropertyDeclarationsTest {

    private static final int SEEDS = 50;

    private static final Validator VALIDATOR = Validation.byProvider(HibernateValidator.class)
            .configure()
            .messageInterpolator(new ParameterMessageInterpolator())
            .buildValidatorFactory()
            .getValidator();

    static class FieldAndGetter {

        @Size(min = 2) String label;

        @Size(max = 3) public String getLabel() {
            return label;
        }
    }

    static class Stock {

        int quantity;
    }

    static class Item extends Stock {

        @Min(5) @Max(5) public int getQuantity() {
            return quantity;
        }
    }

    static class GetterElements {

        List<String> codes;

        public List<@Pattern(regexp = "ABC") String> getCodes() {
            return codes;
        }
    }

    record Canonical(int quantity) {

        Canonical(@Min(100) @Max(100) int quantity) {
            this.quantity = quantity;
        }
    }

    /** The subclass has a field of its own with the name, so its getter is that field's, not the inherited one's. */
    static class Shadowing extends Stock {

        int quantity;

        @Min(7) @Max(7) public int getQuantity() {
            return quantity;
        }
    }

    /** A static field of the name hides nothing that is generated, so the getter is the inherited field's. */
    static class StaticShadow extends Stock {

        static int quantity = 1;

        @Min(9) @Max(9) public int getQuantity() {
            return super.quantity;
        }
    }

    interface Priced {

        @Max(4) long getPrice();
    }

    static class Offer implements Priced {

        @Min(3) long price;

        @Override
        public long getPrice() {
            return price;
        }
    }

    static class SpecialOffer extends Offer {

        @Min(4) @Override
        public long getPrice() {
            return price;
        }
    }

    static class Contact {

        @Email String address;

        @Email(regexp = ".*@example\\.org") public String getAddress() {
            return address;
        }
    }

    static class Repeated {

        @Size(min = 2) @Size(max = 3) String label;

        @Min(2) @Min(6) @Max(9) @Max(7) int level;
    }

    static class Ratio {

        @DecimalMin("0.25") float share;

        @DecimalMax("0.5") public float getShare() {
            return share;
        }
    }

    /** The getter's return type is another type than the field's, so its element constraints are not the field's. */
    static class OtherGetterType {

        List<String> tags;

        public Collection<@Size(min = 30, max = 30) String> getTags() {
            return tags;
        }
    }

    record Tagged(List<String> tags) {

        Tagged(List<@Pattern(regexp = "XY") String> tags) {
            this.tags = tags;
        }

        /** A second constructor, which is not the canonical one. */
        Tagged() {
            this(List.of());
        }
    }

    /** Only this test reads these two classes, so nothing has asked for their constraints before it. */
    static class Counted {

        int count;
    }

    static final class CountedOnce extends Counted {

        CountedOnce(int count) {
            this.count = count;
        }

        @Min(5) @Max(5) public int getCount() {
            return count;
        }
    }

    private static <T> T generate(Class<T> type, long seed) {
        GeneratorConfig config =
                GeneratorConfig.builder().seed(seed).collectionSize(2, 2).build();
        return new ObjectGenerator<>(type, config).generate();
    }

    private static <T> void assertValidForEverySeed(Class<T> type) {
        for (long seed = 0; seed < SEEDS; seed++) {
            T value = generate(type, seed);

            assertTrue(VALIDATOR.validate(value).isEmpty(), "seed " + seed + ": " + VALIDATOR.validate(value));
        }
    }

    @Test
    @DisplayName("a field and its getter that declare the same constraint are both met")
    void fieldAndGetterConstraintsAreBothMet() {
        assertValidForEverySeed(FieldAndGetter.class);
        for (long seed = 0; seed < SEEDS; seed++) {
            int length = generate(FieldAndGetter.class, seed).label.length();

            assertTrue(length == 2 || length == 3, "length " + length);
        }
    }

    @Test
    @DisplayName("a getter of the generated subclass constrains the field it inherits")
    void subclassGetterConstrainsInheritedField() {
        assertValidForEverySeed(Item.class);
        assertEquals(5, generate(Item.class, 1L).quantity);
    }

    @Test
    @DisplayName("a getter's type-argument constraints reach the elements of its field")
    void getterTypeArgumentConstraintsReachElements() {
        assertValidForEverySeed(GetterElements.class);
        assertEquals(List.of("ABC", "ABC"), generate(GetterElements.class, 1L).codes);
    }

    @Test
    @DisplayName("a record component meets the constraints of its explicit canonical constructor parameter")
    void canonicalConstructorParameterConstraintsAreMet() throws NoSuchMethodException {
        Constructor<Canonical> constructor = Canonical.class.getDeclaredConstructor(int.class);
        for (long seed = 0; seed < SEEDS; seed++) {
            Canonical value = generate(Canonical.class, seed);

            assertEquals(100, value.quantity());
            assertTrue(VALIDATOR
                    .forExecutables()
                    .validateConstructorParameters(constructor, new Object[] {value.quantity()})
                    .isEmpty());
        }
    }

    @Test
    @DisplayName("the class that declares the field, generated itself, is not bound by a subclass's getter")
    void declaringClassIsNotBoundBySubclassGetter() {
        Set<Integer> quantities = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            // Generated between the two, the subclass still reads its own getter.
            quantities.add(generate(Stock.class, seed).quantity);
            assertEquals(5, generate(Item.class, seed).quantity);
        }

        assertTrue(quantities.size() > 1, quantities.toString());
    }

    @Test
    @DisplayName("a getter belongs to the nearest field of its name, and a static field is none")
    void getterBelongsToTheNearestInstanceField() {
        Set<Integer> inherited = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            Shadowing shadowing = generate(Shadowing.class, seed);

            assertEquals(7, shadowing.quantity);
            inherited.add(((Stock) shadowing).quantity);
            assertEquals(9, ((Stock) generate(StaticShadow.class, seed)).quantity);
        }

        assertTrue(inherited.size() > 1, inherited.toString());
    }

    @Test
    @DisplayName("the bounds of a field, its interface's getter and a subclass's getter hold together")
    void boundsOfEveryDeclarationHoldTogether() {
        Set<Long> prices = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            prices.add(generate(Offer.class, seed).price);
            assertEquals(4L, generate(SpecialOffer.class, seed).price);
        }

        assertEquals(Set.of(3L, 4L), prices);
        assertValidForEverySeed(Offer.class);
        assertValidForEverySeed(SpecialOffer.class);
    }

    @Test
    @DisplayName("an @Email on the field and one with a regexp on its getter are both met")
    void emailsOfFieldAndGetterAreBothMet() {
        assertValidForEverySeed(Contact.class);
        for (long seed = 0; seed < SEEDS; seed++) {
            String address = generate(Contact.class, seed).address;

            assertTrue(address.endsWith("@example.org"), address);
        }
    }

    @Test
    @DisplayName("a constraint repeated on one declaration counts each time")
    void repeatedConstraintsAllCount() {
        assertValidForEverySeed(Repeated.class);
        Set<Integer> levels = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            Repeated repeated = generate(Repeated.class, seed);

            assertTrue(repeated.label.length() == 2 || repeated.label.length() == 3, repeated.label);
            levels.add(repeated.level);
        }

        assertEquals(Set.of(6, 7), levels);
    }

    @Test
    @DisplayName("a float meets the decimal bounds of its field and of its getter")
    void floatMeetsBoundsOfFieldAndGetter() {
        assertValidForEverySeed(Ratio.class);
        for (long seed = 0; seed < SEEDS; seed++) {
            float share = generate(Ratio.class, seed).share;

            assertTrue(share >= 0.25f && share <= 0.5f, "share " + share);
        }
    }

    @Test
    @DisplayName("a getter of another type than its field adds no element constraints")
    void getterOfAnotherTypeAddsNoElementConstraints() {
        for (String tag : generate(OtherGetterType.class, 1L).tags) {
            assertTrue(tag.length() < 30, tag);
        }
    }

    @Test
    @DisplayName("the elements of a record component meet the type-argument constraints of its canonical parameter")
    void canonicalParameterTypeArgumentConstraintsAreMet() {
        assertEquals(List.of("XY", "XY"), generate(Tagged.class, 1L).tags());
    }

    @Test
    @DisplayName("a field read while a class that is no subclass of its own is generated keeps its own getters")
    void unrelatedGeneratedClassAddsNoGetters() throws NoSuchFieldException {
        Field quantity = Stock.class.getDeclaredField("quantity");

        BeanValidationSupport.ConstraintModel model = BeanValidationSupport.whileGenerating(
                Runnable.class, () -> BeanValidationSupport.constraintModelFor(quantity, int.class));

        assertNull(model.numeric());
    }

    @Test
    @DisplayName("a constructor argument reads its subclass's getter wherever its constraints are first asked for")
    void constructorArgumentReadsTheSameConstraintsEverywhere() throws NoSuchMethodException {
        java.lang.reflect.Parameter count =
                CountedOnce.class.getDeclaredConstructor(int.class).getParameters()[0];

        // Asked outside generation first, as the strict check of an ObjectFaker asks.
        BeanValidationSupport.ConstraintModel model = BeanValidationSupport.constraintModelFor(count, int.class);

        assertEquals(new BigDecimal("5"), model.numeric().lower().value());
        for (long seed = 0; seed < SEEDS; seed++) {
            assertEquals(5, generate(CountedOnce.class, seed).count);
        }
    }

    /** Members that are generated as lists, constrained on their getters. */
    static class Shelf {

        Collection<String> labels;

        Iterable<String> codes;

        List<String> tags;

        @Size(min = 2, max = 2) public Collection<@Pattern(regexp = "AB") String> getLabels() {
            return labels;
        }

        public Iterable<@Pattern(regexp = "CD") String> getCodes() {
            return codes;
        }

        @Size(min = 3, max = 3) public List<String> getTags() {
            return tags;
        }
    }

    @Test
    @DisplayName("the getters of Collection, Iterable and List members constrain the lists generated for them")
    void gettersConstrainListMembers() {
        assertValidForEverySeed(Shelf.class);
        for (long seed = 0; seed < SEEDS; seed++) {
            Shelf shelf = generate(Shelf.class, seed);

            assertEquals(List.of("AB", "AB"), shelf.labels);
            assertInstanceOf(ArrayList.class, shelf.labels);
            shelf.codes.forEach(code -> assertEquals("CD", code));
            assertEquals(3, shelf.tags.size());
            // A List member is mutable, and stays so with a constraint on its getter.
            shelf.tags.add("more");
        }
    }

    @Test
    @DisplayName(
            "a subclass's by-name override of an inherited field gives its value, as overrides do over constraints")
    void subclassOverrideOfInheritedFieldIsNotPostValidated() {
        GeneratorConfig config = GeneratorConfig.builder()
                .seed(1L)
                .objectOverride(Item.class, "quantity", () -> 9)
                .build();

        assertEquals(9, new ObjectGenerator<>(Item.class, config).generate().quantity);
        // Without the override the subclass getter's constraint applies to the same inherited field.
        assertEquals(5, generate(Item.class, 1L).quantity);
    }

    static class FakedCount {

        @Fake("email")
        int count;

        @Min(1) @Max(3) public int getCount() {
            return count;
        }
    }

    static class PlainFakedCount {

        @Fake("email")
        int count;
    }

    @Test
    @DisplayName(
            "an override that names no member, and an inapplicable @Fake, are rejected with or without constraints")
    void rejectedDeclarationsDoNotDependOnConstraints() {
        for (Class<?> type : List.of(FieldAndGetter.class, Stock.class)) {
            GeneratorConfig misspelt = GeneratorConfig.builder()
                    .objectOverride(type, "nmae", () -> "x")
                    .build();

            IllegalArgumentException unknown = assertThrows(
                    IllegalArgumentException.class, () -> new ObjectGenerator<>(type, misspelt).generate());
            assertTrue(unknown.getMessage().contains("nmae"), unknown.getMessage());
        }
        for (Class<?> type : List.of(FakedCount.class, PlainFakedCount.class)) {
            ObjectGenerationException inapplicable =
                    assertThrows(ObjectGenerationException.class, () -> generate(type, 1L));

            assertEquals(
                    GenerationFailureCategory.CUSTOM_GENERATOR,
                    inapplicable.getContext().orElseThrow().category());
            assertEquals(
                    type.getSimpleName() + ".count",
                    inapplicable.getContext().orElseThrow().path());
        }
    }
}
