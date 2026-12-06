/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import java.lang.reflect.AnnotatedElement;
import java.util.List;
import java.util.Optional;

/**
 * Extension point for constructing object shapes that Java reflection alone cannot model safely.
 *
 * <p>Adapters are discovered through {@link java.util.ServiceLoader}. They receive the existing
 * object-generation resolver through {@link ObjectConstructionContext}, so constructor arguments
 * retain normal override, constraint, generic-type, semantic, nullability, and cycle handling.
 *
 * <p>The Kotlin DSL supplies the adapter for immutable Kotlin classes. This interface deliberately
 * contains no Kotlin types so {@code random-data-generator-core} remains a Java-only artifact.
 */
public interface ObjectConstructionAdapter {

    /**
     * Returns whether this adapter owns construction of {@code type}.
     *
     * @param type requested object type
     * @return {@code true} when {@link #construct(ObjectConstructionContext)} can construct it
     */
    boolean supports(Class<?> type);

    /**
     * Constructs the value described by {@code context}.
     *
     * <p>The adapter stands in for a constructor. Object generation then fills the type's other mutable
     * fields, those that no parameter the adapter resolved or asked about through the context names, as it
     * fills a class that it builds through a constructor. A field in a package that is not open to random-data-generator,
     * such as one of a JDK superclass, stays as the adapter built it. An instance is returned as it is where a
     * static field holds it: one of its class or a superclass, whatever type the field is declared with, as a
     * Kotlin {@code object}'s {@code INSTANCE} holds it, or the field of the enclosing class that is named after
     * the instance's class and declared with it, as a Kotlin companion object is held. No other field of an
     * enclosing class is read, since reading one could initialize that class.
     *
     * @param context requested type and access to the standard parameter resolver
     * @return a non-null value assignable to {@link ObjectConstructionContext#getType()}
     */
    Object construct(ObjectConstructionContext<?> context);

    /**
     * Returns the direct subclasses that this adapter's language declares for a sealed {@code type}.
     *
     * <p>Object generation generates a sealed interface or abstract class as one of its concrete
     * subclasses. It asks the adapter that {@linkplain #supports supports} the type first, and reads
     * {@link Class#getPermittedSubclasses()} only when the adapter returns an empty {@code Optional}.
     * Kotlin metadata, for example, lists the subclasses of a sealed class whatever JVM target it was
     * compiled for. A present but empty list declares a sealed type with no subclass, which fails
     * generation.
     *
     * @param type an interface or abstract class that this adapter supports
     * @return the direct subclasses in any order, or an empty {@code Optional} when this adapter does
     *     not declare {@code type} sealed
     */
    default Optional<List<Class<?>>> sealedSubclasses(Class<?> type) {
        return Optional.empty();
    }

    /**
     * Returns whether this adapter's language declares a member non-null, so that {@code objectNullProbability}
     * must not leave it {@code null}.
     *
     * <p>Object generation asks every adapter it discovers, not only the one that {@linkplain #supports supports}
     * the owner: a member is required when any adapter returns {@code true}. So an adapter answers for the classes
     * of its own language only, and returns {@code false} for any other class. It is asked about the members that
     * an adapter resolves through {@link ObjectConstructionContext#generate}, with the constructed type as
     * {@code ownerType}, and about those that object generation fills itself: the fields of a class that it
     * builds, with the class that declares the field, and the components of a record. It is asked only after
     * {@code objectNullProbability} has drawn {@code null} for the member, so the same seed draws the same numbers
     * whatever the answer, and the answer for a member must be the same every time.
     *
     * <p>A required member skips only that probability. Its overrides, constraints, semantic generator,
     * {@code objectUniqueField} and exclusions apply as before; an override that gives {@code null} still gives it,
     * and so does a cycle or the depth limit.
     *
     * @param ownerType the type whose member it is: the constructed type for a constructor parameter or a record
     *     component, the declaring class for a field
     * @param memberName the member's name, as the adapter passed it to the context or as the field is named
     * @param member the element that the member is generated under, such as the {@link java.lang.reflect.Parameter}
     *     or the {@link java.lang.reflect.Field}
     * @return {@code true} when the member must not be left {@code null} by {@code objectNullProbability}; the
     *     default returns {@code false}
     */
    default boolean requiresValue(Class<?> ownerType, String memberName, AnnotatedElement member) {
        return false;
    }
}
