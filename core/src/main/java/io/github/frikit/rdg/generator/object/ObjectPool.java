/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * The types being built on the current path of one object graph, which is how a cycle is found.
 *
 * <p>A type is <em>in progress</em> from the moment generation starts an object of it until that object
 * is done. A member that asks for a type in progress would repeat it without end, so generation does
 * not build it: the member is left {@code null}, and a collection, array, map or optional of it is left
 * empty. Nothing is kept of an object that is done, so no instance is ever used twice.
 *
 * <p>One instance is shared across the object graph built by one top-level
 * {@link ObjectGenerator#generate()} call, whose root is in progress for the whole call.
 *
 * <p><b>Thread safety:</b> Not thread-safe. Each top-level call has its own.
 */
final class ObjectPool {

    private final Set<PoolKey> inProgress = new HashSet<>();

    /**
     * Returns whether an object of a resolved type has been started on this path and is not done yet.
     *
     * <p>The raw class alone cannot distinguish {@code Box<String>} from {@code Box<List<Integer>>}
     * in one object graph, so the resolved type signature is part of the key.
     *
     * @param type raw runtime type
     * @param typeSignature resolved generic type signature
     * @return {@code true} when the same resolved type is being built
     */
    boolean isInProgress(Class<?> type, String typeSignature) {
        return inProgress.contains(key(type, typeSignature));
    }

    /**
     * Marks a resolved type as in progress.
     *
     * @param type raw runtime type
     * @param typeSignature resolved generic type signature
     */
    void begin(Class<?> type, String typeSignature) {
        inProgress.add(key(type, typeSignature));
    }

    /**
     * Marks a resolved type as done, so that it can be built again beside the object that is done.
     *
     * @param type raw runtime type
     * @param typeSignature resolved generic type signature
     */
    void end(Class<?> type, String typeSignature) {
        inProgress.remove(key(type, typeSignature));
    }

    private static PoolKey key(Class<?> type, String typeSignature) {
        return new PoolKey(
                Objects.requireNonNull(type, "type must not be null"),
                Objects.requireNonNull(typeSignature, "typeSignature must not be null"));
    }

    private record PoolKey(Class<?> type, String typeSignature) {}
}
