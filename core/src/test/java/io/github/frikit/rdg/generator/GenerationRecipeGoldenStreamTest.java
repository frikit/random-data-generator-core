/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.frikit.rdg.generator.base.DigitGenerator;
import io.github.frikit.rdg.generator.object.ObjectGenerator;
import io.github.frikit.rdg.generator.schema.Schema;
import io.github.frikit.rdg.generator.schema.SchemaValueProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GenerationRecipeGoldenStreamTest {

    private static final GeneratorConfig CONFIG = GeneratorConfig.builder()
            .seed(24680L)
            .clock(Clock.fixed(Instant.parse("2026-07-10T12:00:00Z"), ZoneOffset.UTC))
            .stringLength(6, 6)
            .collectionSize(2, 2)
            .build();

    @Test
    void scalarGoldenStream() {
        assertEquals(List.of("8", "6", "5", "6", "8", "0", "1", "7"), new DigitGenerator(CONFIG).generateList(8));
    }

    @Test
    void objectGoldenStream() {
        assertEquals(
                new GoldenPerson("HnWNsS", -2_007_032_459),
                new ObjectGenerator<>(GoldenPerson.class, CONFIG).generate());
    }

    @Test
    void schemaGoldenStream() {
        Map<String, SchemaValueProvider> fields = new LinkedHashMap<>();
        fields.put("id", context -> context.random().nextInt(1_000));
        fields.put("active", context -> context.random().nextBoolean());
        assertEquals(
                List.of(Map.of("id", 564, "active", true), Map.of("id", 742, "active", false)),
                new Schema(CONFIG, fields).nextRecords(2));
    }

    record GoldenPerson(String code, int score) {}
}
