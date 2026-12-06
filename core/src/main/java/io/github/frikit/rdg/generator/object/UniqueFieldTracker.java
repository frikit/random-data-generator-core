/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Mutable state owned by one top-level generator: generated values of configured unique fields,
 * the {@link Randomizer} instances bound to fields, and the construction adapters found per type and in all.
 */
final class UniqueFieldTracker {

    /** What follows a member's name in the name of one of its elements, as in {@code id[]} and {@code id.value}. */
    private static final Pattern ELEMENT_SUFFIX = Pattern.compile("[\\[.].*");

    private final Map<String, Set<Object>> valuesByField = new HashMap<>();

    /**
     * The paths of the members that {@code objectNullProbability} left {@code null} in the objects being
     * generated, which the coherence pass must not fill as it fills a member that is merely empty.
     */
    private final Set<String> leftNull = new HashSet<>();

    /** The fields, unique only by default, whose values ran out: they repeat from then on. */
    private final Set<String> repeatingFields = new HashSet<>();

    /**
     * The values each field took for the root object that an {@link ObjectFaker} is generating, from
     * {@link #startObject} on, with the path of the member that took each, so that a rule that replaces that
     * member's value can give it back. A plain generator applies no rule after generation and starts no
     * object, so it remembers nothing more.
     */
    private @org.jspecify.annotations.Nullable Map<String, Map<Object, String>> takenByObject;

    /**
     * The path that the members of a parent, which a nested rule builds as an object of its own, are generated
     * under, its type's path, while it is built; their values are remembered under {@link #builtPath}, where the
     * parent stands in the root object, so that the root's members and the parent's are told apart.
     */
    private @org.jspecify.annotations.Nullable String builtRoot;

    private String builtPath = "";

    /**
     * The values taken since the outermost generation in progress began, in the order they were taken, so that
     * those of an object that could not be built, which no object holds, can be given back.
     */
    private final List<Map.Entry<String, Object>> taken = new ArrayList<>();

    private @org.jspecify.annotations.Nullable Object lastAdded;

    private @org.jspecify.annotations.Nullable String lastAddedKey;

    /**
     * {@link Randomizer} instances bound to fields. They share this tracker's lifetime — one
     * top-level generator — so a stateful randomizer keeps its state across generated objects.
     */
    private final Map<AnnotatedElement, Generator<?>> randomizers = new HashMap<>();

    /**
     * Construction adapters found for each generated type. {@code ServiceLoader} scans the class
     * path, so a generator looks each type up once instead of once per object.
     */
    private final Map<Class<?>, Optional<ObjectConstructionAdapter>> constructionAdapters = new HashMap<>();

    Optional<ObjectConstructionAdapter> constructionAdapter(
            Class<?> type, Function<Class<?>, @org.jspecify.annotations.Nullable ObjectConstructionAdapter> lookup) {
        Optional<ObjectConstructionAdapter> adapter = constructionAdapters.get(type);
        if (adapter == null) {
            adapter = Optional.ofNullable(lookup.apply(type));
            constructionAdapters.put(type, adapter);
        }
        return adapter;
    }

    /** Every construction adapter on the class path, found once, when a member's null draw first asks them. */
    private @org.jspecify.annotations.Nullable List<ObjectConstructionAdapter> allConstructionAdapters;

    /**
     * Whether any construction adapter declares the member non-null, so that {@code objectNullProbability} does
     * not leave it {@code null}: see {@link ObjectConstructionAdapter#requiresValue}.
     */
    boolean requiresValue(Class<?> ownerType, String memberName, AnnotatedElement member) {
        List<ObjectConstructionAdapter> adapters = allConstructionAdapters;
        if (adapters == null) {
            adapters = new ArrayList<>();
            ServiceLoader.load(ObjectConstructionAdapter.class).forEach(adapters::add);
            allConstructionAdapters = adapters;
        }
        for (ObjectConstructionAdapter adapter : adapters) {
            if (adapter.requiresValue(ownerType, memberName, member)) {
                return true;
            }
        }
        return false;
    }

    Generator<?> randomizer(AnnotatedElement element, Supplier<Generator<?>> factory) {
        Generator<?> existing = randomizers.get(element);
        if (existing != null) {
            return existing;
        }
        Generator<?> created = factory.get();
        randomizers.put(element, created);
        return created;
    }

    /**
     * The key of one field's values. A field is the class that declares it and its name, so two fields
     * may hold the same value: {@code orderId} and {@code customerId}, or {@code id} on two types. A
     * constructor argument comes with the type being built, and counts as the instance field of that
     * name on that type or its nearest superclass, so an argument and the inherited field it fills share
     * values. So do their elements, named as in {@code id[]}, which keep a set of their own.
     */
    static String fieldKey(Class<?> ownerType, String fieldName) {
        String memberName = ELEMENT_SUFFIX.matcher(fieldName).replaceFirst("");
        for (Class<?> current = ownerType; current != null; current = current.getSuperclass()) {
            try {
                if (!Modifier.isStatic(current.getDeclaredField(memberName).getModifiers())) {
                    return current.getName() + "." + fieldName;
                }
            } catch (NoSuchFieldException notDeclaredHere) {
                // Keep looking in the superclass.
            }
        }
        return ownerType.getName() + "." + fieldName;
    }

    /**
     * Whether this very value, not just an equal one, is what the last {@link #nextUnique} added to
     * this field since {@link #forgetLastAdded}. A lenient fallback can be the same cached box as a
     * value added earlier, and a nested object forgets what it added when it is done.
     */
    boolean addedLast(String fieldKey, @org.jspecify.annotations.Nullable Object value) {
        return value == lastAdded && fieldKey.equals(lastAddedKey);
    }

    /**
     * Starts a new value, so that an instance the JDK caches, such as an empty {@code Optional}, does
     * not count as added because an earlier object's field added it.
     */
    void forgetLastAdded() {
        lastAdded = null;
        lastAddedKey = null;
    }

    Object nextUnique(String fieldKey, Supplier<Object> supplier, int maxAttempts) {
        return nextUnique(fieldKey, null, supplier, maxAttempts);
    }

    /**
     * A value the field has not had yet, which the member at {@code memberPath}, where it is known, takes: an
     * object begun by {@link #startObject} remembers it there.
     */
    Object nextUnique(
            String fieldKey,
            @org.jspecify.annotations.Nullable String memberPath,
            Supplier<Object> supplier,
            int maxAttempts) {
        Objects.requireNonNull(fieldKey, "fieldKey must not be null");
        Objects.requireNonNull(supplier, "supplier must not be null");
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }

        forgetLastAdded();
        Set<Object> seen = valuesByField.computeIfAbsent(fieldKey, ignored -> new HashSet<>());
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            Object candidate = supplier.get();
            if (candidate == null) {
                return candidate;
            }
            if (seen.add(candidate)) {
                taken.add(Map.entry(fieldKey, candidate));
                if (takenByObject != null && memberPath != null) {
                    takenByObject
                            .computeIfAbsent(fieldKey, ignored -> new HashMap<>())
                            .put(candidate, rememberedPath(memberPath));
                }
                lastAdded = candidate;
                lastAddedKey = fieldKey;
                return candidate;
            }
        }

        throw new ExhaustedException("Could not generate a unique value for field '" + fieldKey + "' after "
                + maxAttempts + " attempts; its values may have run out, so generate more distinct values, raise "
                + "objectUniquenessMaxAttempts, or leave the field out of objectUniqueFields");
    }

    /** The owner types whose by-name overrides were found to name their members. */
    private final Set<Class<?>> checkedByNameOverrides = new HashSet<>();

    /** Whether the by-name overrides of {@code ownerType} were found to name its members. */
    boolean checkedByNameOverrides(Class<?> ownerType) {
        return checkedByNameOverrides.contains(ownerType);
    }

    /** Remembers that the by-name overrides of {@code ownerType} name its members. */
    void markCheckedByNameOverrides(Class<?> ownerType) {
        checkedByNameOverrides.add(ownerType);
    }

    /** Starts the object at {@code objectPath}: what an earlier object at that path left null is forgotten. */
    void startObjectAt(String objectPath) {
        String members = objectPath + ".";
        leftNull.removeIf(path -> path.startsWith(members));
    }

    /** Remembers that generation decided to leave the member at {@code memberPath} null. */
    void leaveNull(String memberPath) {
        leftNull.add(memberPath);
    }

    /** Whether generation decided to leave the member at {@code memberPath} of the current object null. */
    boolean wasLeftNull(String memberPath) {
        return leftNull.contains(memberPath);
    }

    /**
     * Whether a field that is unique only by default has run out of values. Such a field is no longer
     * checked: it takes whatever its generator gives, for as long as this generator lives.
     */
    boolean repeats(String fieldKey) {
        return repeatingFields.contains(fieldKey);
    }

    /**
     * Ends the uniqueness of a field that is unique only by default, once {@link #nextUnique} found no new
     * value for it. Its values are no longer remembered.
     */
    void startRepeating(String fieldKey) {
        repeatingFields.add(fieldKey);
        valuesByField.remove(fieldKey);
    }

    /** Gives back a value that no object ended up with. */
    void release(String fieldKey, @org.jspecify.annotations.Nullable Object value) {
        Set<Object> seen = valuesByField.get(fieldKey);
        if (seen != null) {
            seen.remove(value);
        }
    }

    /** How many values have been taken so far: a mark for {@link #releaseTakenSince} and {@link #keepTakenSince}. */
    int takenMark() {
        return taken.size();
    }

    /** Gives back every value taken since the mark: the object that took them could not be built. */
    void releaseTakenSince(int mark) {
        while (taken.size() > mark) {
            Map.Entry<String, Object> last = taken.remove(taken.size() - 1);
            release(last.getKey(), last.getValue());
        }
    }

    /** Stops following the values taken since the mark, which the object that was built keeps. */
    void keepTakenSince(int mark) {
        taken.subList(mark, taken.size()).clear();
    }

    /** Starts a root object whose rules run after generation: the values it takes from now on are remembered. */
    void startObject() {
        takenByObject = new HashMap<>();
    }

    /**
     * Builds a parent that a nested rule writes into, which {@code build} generates as an object of its own, its
     * members under {@code generatedRoot}, its type's path. The values they take are remembered under
     * {@code path}, where the parent stands in the root object, as the rule's path names them.
     */
    <V> V buildParent(String generatedRoot, String path, Supplier<V> build) {
        builtRoot = generatedRoot;
        builtPath = path;
        try {
            return build.get();
        } finally {
            builtRoot = null;
        }
    }

    /** The path a member's value is remembered under: in a parent that a nested rule builds, its path there. */
    private String rememberedPath(String memberPath) {
        String root = builtRoot;
        return root == null ? memberPath : builtPath + memberPath.substring(root.length());
    }

    /**
     * Gives back a value that the member at {@code memberPath} took for this field, in the object begun by
     * {@link #startObject}, which a rule has replaced. A value it did not take, such as an initializer it kept,
     * may be held by another member or another object, and stays.
     */
    void releaseTaken(String fieldKey, @org.jspecify.annotations.Nullable Object value, String memberPath) {
        // An empty map of Collections, unlike Map.of(), answers for a null value too.
        if (memberPath.equals(Objects.requireNonNull(takenByObject, "an object has started")
                .getOrDefault(fieldKey, Collections.emptyMap())
                .get(value))) {
            release(fieldKey, value);
        }
    }

    /** No attempt produced a value the field has not had yet. */
    static final class ExhaustedException extends ObjectGenerationException {

        private static final long serialVersionUID = 1L;

        private ExhaustedException(String message) {
            super(message);
        }
    }
}
