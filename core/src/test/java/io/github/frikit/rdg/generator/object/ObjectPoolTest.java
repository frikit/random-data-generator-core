/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ObjectPool")
class ObjectPoolTest {

    private static final String STRING = String.class.getTypeName();

    @Test
    @DisplayName("a type is not in progress before it begins")
    void notInProgressInitially() {
        ObjectPool pool = new ObjectPool();

        assertFalse(pool.isInProgress(String.class, STRING));
    }

    @Test
    @DisplayName("a type is in progress from begin to end")
    void inProgressFromBeginToEnd() {
        ObjectPool pool = new ObjectPool();

        pool.begin(String.class, STRING);
        assertTrue(pool.isInProgress(String.class, STRING));

        pool.end(String.class, STRING);
        assertFalse(pool.isInProgress(String.class, STRING));
    }

    @Test
    @DisplayName("ending one type leaves another in progress")
    void typesAreTrackedApart() {
        ObjectPool pool = new ObjectPool();
        pool.begin(String.class, STRING);
        pool.begin(Integer.class, Integer.class.getTypeName());

        pool.end(String.class, STRING);

        assertFalse(pool.isInProgress(String.class, STRING));
        assertTrue(pool.isInProgress(Integer.class, Integer.class.getTypeName()));
    }

    @Test
    @DisplayName("generic specializations of one class are tracked apart")
    void genericSpecializationsAreTrackedApart() {
        ObjectPool pool = new ObjectPool();
        String stringSignature = "Box<java.lang.String>";
        String integerSignature = "Box<java.lang.Integer>";

        pool.begin(Object.class, stringSignature);

        assertTrue(pool.isInProgress(Object.class, stringSignature));
        assertFalse(pool.isInProgress(Object.class, integerSignature));
    }

    @Test
    @DisplayName("a type and a signature are required")
    void typeAndSignatureAreRequired() {
        ObjectPool pool = new ObjectPool();

        assertThrows(NullPointerException.class, () -> pool.begin(null, STRING));
        assertThrows(NullPointerException.class, () -> pool.isInProgress(String.class, null));
    }
}
