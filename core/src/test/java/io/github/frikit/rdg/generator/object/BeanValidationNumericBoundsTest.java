/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import org.hibernate.validator.HibernateValidator;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Numbers at the edge of their bounds: a {@code float} whose decimal bound is not a {@code float}, a
 * {@code Number} whose bounds hold no whole number, and a {@code long} that reaches {@link Long#MAX_VALUE}.
 * Hibernate Validator is the oracle for what a bound allows.
 */
@DisplayName("Bean Validation — numeric values at the edge of their bounds")
class BeanValidationNumericBoundsTest {

    private static final int SEEDS = 200;

    private static final Validator VALIDATOR = Validation.byProvider(HibernateValidator.class)
            .configure()
            .messageInterpolator(new ParameterMessageInterpolator())
            .buildValidatorFactory()
            .getValidator();

    record NarrowRatio(
            @DecimalMin("0.099999994") @DecimalMax("0.1") float ratio) {}

    record UpperRatio(@DecimalMin("0.05") @DecimalMax("0.1") float ratio) {}

    record LowerRatio(
            @DecimalMin("0.7") @DecimalMax("0.70000005") Float ratio) {}

    record OpenRatio(
            @DecimalMin(value = "0.5", inclusive = false) @DecimalMax(value = "0.75", inclusive = false) float ratio) {}

    /** Exclusive bounds that are no float value: the floats nearest them, 0.1f above and 0.7f below, lie inside. */
    record InsideRatio(
            @DecimalMin(value = "0.1", inclusive = false) @DecimalMax(value = "0.7", inclusive = false) float ratio) {}

    record NoRatio(@DecimalMin("0.1") @DecimalMax("0.1") float ratio) {}

    record WholeFloat(@Min(3) @Max(3) float count) {}

    record Fraction(@DecimalMin("0.1") @DecimalMax("0.2") Number value) {}

    record WholeNumber(@DecimalMin("0.5") @DecimalMax("3.5") Number value) {}

    record HugeNumber(@DecimalMin("1e30") Number value) {}

    record LastTickets(@Min(Long.MAX_VALUE - 1) long ticket) {}

    record TopTicket(@Min(Long.MAX_VALUE) long ticket) {}

    record PositiveId(@Positive long id) {}

    record Count(@PositiveOrZero long count) {}

    record Offset(@Min(-5) Long offset) {}

    record AnyFromMinimum(@Min(Long.MIN_VALUE) long value) {}

    private static GeneratorConfig seeded(long seed) {
        return GeneratorConfig.builder().seed(seed).build();
    }

    private static <T> T generate(Class<T> type, long seed) {
        return new ObjectGenerator<>(type, seeded(seed)).generate();
    }

    private static <T> void assertValidForEverySeed(Class<T> type) {
        for (long seed = 0; seed < SEEDS; seed++) {
            T value = generate(type, seed);

            assertTrue(VALIDATOR.validate(value).isEmpty(), "seed " + seed + ": " + value);
        }
    }

    @Test
    @DisplayName("a float stays within a decimal bound that is no float value")
    void floatStaysWithinDecimalBounds() {
        assertValidForEverySeed(NarrowRatio.class);
        assertValidForEverySeed(UpperRatio.class);
        assertValidForEverySeed(LowerRatio.class);
        assertValidForEverySeed(OpenRatio.class);
        assertValidForEverySeed(InsideRatio.class);
    }

    @Test
    @DisplayName("the float below 0.1 is the only one between 0.099999994 and 0.1")
    void narrowFloatIntervalHoldsOneValue() {
        assertEquals(Math.nextDown(0.1f), generate(NarrowRatio.class, 1L).ratio());
    }

    @Test
    @DisplayName("a decimal interval that holds no float is a constraint conflict")
    void intervalWithoutFloatIsAConflict() {
        ObjectGenerationException failure =
                assertThrows(ObjectGenerationException.class, () -> generate(NoRatio.class, 1L));

        assertInstanceOf(BeanValidationSupport.ConstraintConflictException.class, failure.getCause());
    }

    @Test
    @DisplayName("a whole bound that is a float value is still reached")
    void wholeFloatBoundIsReached() {
        assertEquals(3f, generate(WholeFloat.class, 1L).count());
    }

    @Test
    @DisplayName("a Number between fractional bounds is a decimal within them")
    void numberBetweenFractionalBoundsIsDecimal() {
        for (long seed = 0; seed < SEEDS; seed++) {
            Fraction fraction = generate(Fraction.class, seed);

            BigDecimal value = assertInstanceOf(BigDecimal.class, fraction.value());
            assertTrue(value.compareTo(new BigDecimal("0.1")) >= 0 && value.compareTo(new BigDecimal("0.2")) <= 0);
            assertTrue(VALIDATOR.validate(fraction).isEmpty(), "seed " + seed + ": " + fraction);
        }
    }

    @Test
    @DisplayName("a Number beyond the long range is a decimal")
    void numberBeyondLongRangeIsDecimal() {
        HugeNumber huge = generate(HugeNumber.class, 1L);

        assertInstanceOf(BigDecimal.class, huge.value());
        assertTrue(VALIDATOR.validate(huge).isEmpty());
    }

    @Test
    @DisplayName("a Number whose bounds hold a whole number stays a long")
    void numberWithWholeValueStaysLong() {
        Set<Number> values = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            values.add(generate(WholeNumber.class, seed).value());
        }

        assertEquals(Set.of(1L, 2L, 3L), values);
    }

    @Test
    @DisplayName("a long bounded only from below reaches Long.MAX_VALUE")
    void longReachesItsMaximum() {
        Set<Long> tickets = new HashSet<>();
        for (long seed = 0; seed < SEEDS; seed++) {
            tickets.add(generate(LastTickets.class, seed).ticket());
        }

        assertEquals(Set.of(Long.MAX_VALUE - 1, Long.MAX_VALUE), tickets);
    }

    @Test
    @DisplayName("two unique values exist from Long.MAX_VALUE - 1")
    void twoUniqueValuesAtTheTopOfTheLongRange() {
        ObjectGenerator<LastTickets> tickets = new ObjectGenerator<>(
                LastTickets.class,
                GeneratorConfig.builder().seed(42L).objectUniqueFields("ticket").build());

        assertEquals(
                Set.of(Long.MAX_VALUE - 1, Long.MAX_VALUE),
                Set.of(tickets.generate().ticket(), tickets.generate().ticket()));
    }

    /**
     * The draw for a lower bound that leaves the top of the range open is the one a positive, a zero and a
     * negative minimum made before {@link Long#MAX_VALUE} could be drawn, for every draw but the one that
     * gives the maximum itself.
     */
    @Test
    @DisplayName("a long bounded only from below keeps the values of its draw")
    void lowerBoundedLongKeepsItsDraw() {
        for (long seed = 0; seed < SEEDS; seed++) {
            long positive = (long) BeanValidationSupport.constraintGeneratorFor(
                            component(PositiveId.class), long.class, new Random(seed))
                    .generate();
            long zero = (long)
                    BeanValidationSupport.constraintGeneratorFor(component(Count.class), long.class, new Random(seed))
                            .generate();
            long negative = (Long)
                    BeanValidationSupport.constraintGeneratorFor(component(Offset.class), Long.class, new Random(seed))
                            .generate();
            long any = (long) BeanValidationSupport.constraintGeneratorFor(
                            component(AnyFromMinimum.class), long.class, new Random(seed))
                    .generate();

            assertEquals(new Random(seed).nextLong(1, Long.MAX_VALUE), positive, "seed " + seed);
            assertEquals(new Random(seed).nextLong(0, Long.MAX_VALUE), zero, "seed " + seed);
            assertEquals(new Random(seed).nextLong(-5, Long.MAX_VALUE), negative, "seed " + seed);
            assertEquals(new Random(seed).nextLong(), any, "seed " + seed);
        }
    }

    /** A random whose {@code nextLong()} gives the scripted values in turn, and fails when they run out. */
    static final class ScriptedRandom extends Random {

        private static final long serialVersionUID = 1L;

        private final long[] values;
        private int next;

        ScriptedRandom(long... values) {
            this.values = values;
        }

        @Override
        public long nextLong() {
            return values[next++];
        }
    }

    private static long drawn(Class<?> recordType, long... script) {
        Class<?> type = component(recordType).getType();
        return ((Number) BeanValidationSupport.constraintGeneratorFor(
                                component(recordType), type, new ScriptedRandom(script))
                        .generate())
                .longValue();
    }

    @Test
    @DisplayName("each kind of lower bound reaches Long.MAX_VALUE and its own minimum")
    void lowerBoundedLongCoversItsWholeRange() {
        // A positive minimum: the 63 high bits of the draw, from the minimum up.
        assertEquals(Long.MAX_VALUE, drawn(PositiveId.class, -4L));
        assertEquals(1L, drawn(PositiveId.class, 0L));
        // The one draw in 2^63 that lies beyond the range is made again.
        assertEquals(3L, drawn(PositiveId.class, -1L, 4L));
        // A minimum of zero: the 63 high bits of the draw.
        assertEquals(Long.MAX_VALUE, drawn(Count.class, -1L));
        assertEquals(0L, drawn(Count.class, 1L));
        assertEquals(1L << 62, drawn(Count.class, Long.MIN_VALUE));
        // A negative minimum: the first draw that is not below it.
        assertEquals(Long.MAX_VALUE, drawn(Offset.class, Long.MAX_VALUE));
        assertEquals(-5L, drawn(Offset.class, -6L, Long.MIN_VALUE, -5L));
        assertEquals(Long.MIN_VALUE, drawn(AnyFromMinimum.class, Long.MIN_VALUE));
        assertEquals(Long.MAX_VALUE, drawn(AnyFromMinimum.class, Long.MAX_VALUE));
    }

    @Test
    @DisplayName("a range of one value draws nothing")
    void singleValueDrawsNothing() {
        assertEquals(Long.MAX_VALUE, drawn(TopTicket.class));
    }

    private static java.lang.reflect.RecordComponent component(Class<?> recordType) {
        return recordType.getRecordComponents()[0];
    }

    static final class OptionalRatio {

        @DecimalMin("0.1") @DecimalMax("0.2") Number ratio;
    }

    static final class RequiredRatio {

        @NotNull @DecimalMin("0.1") @DecimalMax("0.2") Number ratio;
    }

    static final class TopIdentifier {

        @Min(Long.MAX_VALUE - 1) Long id;
    }

    static final class RequiredTopIdentifier {

        @NotNull @Min(Long.MAX_VALUE - 1) Long id;
    }

    static final class TopValues {

        @Size(min = 2, max = 2) SortedSet<@Min(Long.MAX_VALUE - 1) Long> values;
    }

    static final class NarrowShares {

        @Size(min = 3, max = 3) TreeSet<@DecimalMin("0.0999") @DecimalMax("0.1") Float> shares;
    }

    @Test
    @DisplayName("objectNullProbability leaves no member null whose bounds give its value")
    void nullProbabilityKeepsBoundedMembers() {
        GeneratorConfig absent =
                GeneratorConfig.builder().seed(5L).objectNullProbability(1.0).build();

        // A constraint that gives the value comes before the null decision, with or without @NotNull.
        for (Class<?> type : List.of(OptionalRatio.class, RequiredRatio.class)) {
            Object value = new ObjectGenerator<>(type, absent).generate();

            assertTrue(VALIDATOR.validate(value).isEmpty(), value.toString());
        }
        assertInstanceOf(BigDecimal.class, new ObjectGenerator<>(OptionalRatio.class, absent).generate().ratio);
        assertTrue(new ObjectGenerator<>(TopIdentifier.class, absent).generate().id >= Long.MAX_VALUE - 1);
    }

    @Test
    @DisplayName("an id bounded at the top of the range repeats as a default name and runs out as a requested one")
    void topBoundedIdUnderBothKindsOfUniqueness() {
        for (long seed = 0; seed < 20; seed++) {
            // A constraint's value may repeat under a name that is unique only by default.
            new ObjectGenerator<>(RequiredTopIdentifier.class, seeded(seed))
                    .generateList(5)
                    .forEach(value -> assertTrue(value.id >= Long.MAX_VALUE - 1));

            ObjectGenerator<RequiredTopIdentifier> requested = new ObjectGenerator<>(
                    RequiredTopIdentifier.class,
                    GeneratorConfig.builder().seed(seed).objectUniqueField("id").build());
            Set<Long> ids = new HashSet<>(List.of(requested.generate().id, requested.generate().id));
            ObjectGenerationException exhausted = assertThrows(ObjectGenerationException.class, requested::generate);

            assertEquals(Set.of(Long.MAX_VALUE - 1, Long.MAX_VALUE), ids, "seed " + seed);
            assertEquals(
                    GenerationFailureCategory.UNIQUENESS_EXHAUSTED,
                    exhausted.getContext().orElseThrow().category());
        }
    }

    @Test
    @DisplayName("a sorted set holds the elements at the edges of their bounds")
    void sortedSetsHoldEdgeElements() {
        assertValidForEverySeed(NarrowShares.class);
        for (long seed = 0; seed < 20; seed++) {
            assertEquals(
                    new TreeSet<>(Set.of(Long.MAX_VALUE - 1, Long.MAX_VALUE)), generate(TopValues.class, seed).values);
            generate(NarrowShares.class, seed).shares.forEach(share -> assertTrue(share.doubleValue() <= 0.1));
        }
    }
}
