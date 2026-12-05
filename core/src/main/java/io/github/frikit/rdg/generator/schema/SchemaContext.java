/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.schema;

import java.util.Locale;
import java.util.Objects;
import java.util.Random;

/**
 * Context passed to schema field providers.
 *
 * @param locale      locale used for locale-aware generators
 * @param random      deterministic random source for this schema field and record. Seeded schemas
 *                    derive it from the seed, the record index and the field name, and give each
 *                    member of a nested object one derived from its object's source and its name;
 *                    other source modes retain their configured sequential source
 * @param recordIndex zero-based record index in batch generation
 */
public record SchemaContext(Locale locale, Random random, int recordIndex) {

    /**
     * Validates context invariants.
     */
    public SchemaContext {
        Objects.requireNonNull(locale, "locale must not be null");
        Objects.requireNonNull(random, "random must not be null");
        if (recordIndex < 0) {
            throw new IllegalArgumentException("recordIndex must be >= 0, got: " + recordIndex);
        }
    }
}
