/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("SchemaParser: documents that are malformed or nested without end")
class SchemaParserMalformedInputTest {

    private static final GeneratorConfig CONFIG =
            GeneratorConfig.builder().seed(42L).build();

    /** The most schemas, and the most values of a const or enum, one inside another. */
    private static final int DEPTH_LIMIT = 100;

    @Test
    @DisplayName("a supported keyword of the wrong type is rejected with its path, where it was ignored")
    void malformedKeywordsAreRejected() {
        // A JSON null for the type generated a string, as no type does.
        assertEquals(
                "JSON Schema type must be a string or list at $.properties.v", rejection(column(schema("type", null))));
        // A bound that is no number left the integer unbounded.
        assertEquals(
                "JSON Schema minimum must be a finite number at $.properties.v",
                rejection(column(schema("type", "integer", "minimum", "1000"))));
        assertEquals(
                "JSON Schema maximum must be a finite number at $.properties.v",
                rejection(column(schema("type", "number", "maximum", List.of(10)))));
        assertEquals(
                "JSON Schema maximum must be a finite number at $.properties.v",
                rejection(column(schema("type", "number", "maximum", null))));
        assertEquals(
                "JSON Schema exclusiveMinimum must be a finite number or a boolean at $.properties.v",
                rejection(column(schema("type", "integer", "exclusiveMinimum", "1"))));
        assertEquals(
                "JSON Schema exclusiveMaximum must be a finite number or a boolean at $.properties.v",
                rejection(column(schema("type", "integer", "exclusiveMaximum", null))));
        // A pattern that is no string generated any text.
        assertEquals(
                "JSON Schema pattern must be a string at $.properties.v",
                rejection(column(schema("type", "string", "pattern", 42))));
        assertEquals(
                "JSON Schema nullable must be a boolean at $.properties.v",
                rejection(column(schema("type", "integer", "nullable", "true"))));
        // The path is the keyword's schema, at any depth, and a keyword is checked whatever the type.
        assertEquals(
                "JSON Schema minimum must be a finite number at $.properties.v.items",
                rejection(column(schema("type", "array", "items", schema("type", "integer", "minimum", "1")))));
        assertEquals(
                "JSON Schema pattern must be a string at $.properties.v.properties.inner",
                rejection(column(schema("type", "object", "properties", schema("inner", schema("pattern", true))))));
        assertEquals(
                "JSON Schema minimum must be a finite number at $.properties.v",
                rejection(column(schema("type", "string", "minimum", "1"))));
        assertEquals(
                "JSON Schema nullable must be a boolean at $",
                rejection(schema("type", "object", "properties", schema("v", schema()), "nullable", 1)));
    }

    @Test
    @DisplayName("a bound that is NaN or infinite is rejected with its path")
    void nonFiniteBoundsAreRejected() {
        for (Number bound : List.<Number>of(
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Float.NaN, Float.POSITIVE_INFINITY)) {
            for (String keyword : List.of("minimum", "maximum")) {
                IllegalArgumentException error = assertThrows(
                        IllegalArgumentException.class,
                        () -> SchemaParser.fromJsonSchema(column(schema("type", "number", keyword, bound)), CONFIG));

                // It was a NumberFormatException, which names no path.
                assertEquals(IllegalArgumentException.class, error.getClass());
                assertEquals(
                        "JSON Schema " + keyword + " must be a finite number at $.properties.v", error.getMessage());
            }
            for (String keyword : List.of("exclusiveMinimum", "exclusiveMaximum")) {
                IllegalArgumentException error = assertThrows(
                        IllegalArgumentException.class,
                        () -> SchemaParser.fromJsonSchema(column(schema("type", "integer", keyword, bound)), CONFIG));

                assertEquals(IllegalArgumentException.class, error.getClass());
                assertEquals(
                        "JSON Schema " + keyword + " must be a finite number or a boolean at $.properties.v",
                        error.getMessage());
            }
        }
    }

    @Test
    @DisplayName("the well-formed forms of those keywords generate as before")
    void wellFormedKeywordsStillGenerate() {
        // Numbers of every kind, and both forms of an exclusive bound.
        assertEquals(
                List.of(7, 7, 7),
                values(schema("type", "integer", "minimum", new BigDecimal("6.5"), "maximum", new BigInteger("7"))));
        assertEquals(
                List.of(6, 6, 6),
                values(schema("type", "integer", "minimum", 5L, "exclusiveMinimum", true, "maximum", 6.0f)));
        assertEquals(List.of(6, 6, 6), values(schema("type", "integer", "exclusiveMinimum", 5, "exclusiveMaximum", 7)));
        assertEquals(
                List.of(5, 5, 5),
                values(schema(
                        "type",
                        "integer",
                        "minimum",
                        5,
                        "exclusiveMinimum",
                        false,
                        "maximum",
                        5,
                        "exclusiveMaximum",
                        false)));
        assertEquals(List.of("ab", "ab", "ab"), values(schema("type", "string", "pattern", "^ab$")));
        // nullable, in both of its values, and a schema without a type.
        assertEquals(
                List.of(3, 3, 3), values(schema("type", "integer", "minimum", 3, "maximum", 3, "nullable", false)));
        for (Object value : values(schema("type", "integer", "minimum", 3, "maximum", 3, "nullable", true))) {
            assertTrue(value == null || value.equals(3), String.valueOf(value));
        }
        for (Object value : values(schema())) {
            assertTrue(value instanceof String, String.valueOf(value));
        }
    }

    @Test
    @DisplayName("schemas nested deeper than the limit are rejected with the path, and the limit itself generates")
    void schemasNestedTooDeepAreRejected() {
        // The root and the column are two of the schemas.
        UnaryOperator<Map<String, Object>> object = inner -> schema("type", "object", "properties", schema("n", inner));
        Schema deepest = SchemaParser.fromJsonSchema(column(nested(object, DEPTH_LIMIT - 2)), CONFIG);

        assertNotNull(deepest.nextRecord().get("v"));
        assertTrue(deepest.toJson(1).endsWith("}".repeat(DEPTH_LIMIT - 1) + "]\n"));
        assertNotNull(deepest.toYaml(1));
        assertNotNull(deepest.toJsonSchema());

        String message = rejection(column(nested(object, DEPTH_LIMIT - 1)));
        assertEquals(
                "JSON Schema is nested more than 100 schemas deep at $.properties.v"
                        + ".properties.n".repeat(DEPTH_LIMIT - 1),
                message);
        // A document nested without end overflowed the stack; it now fails as any other malformed one.
        assertEquals(message, rejection(column(nested(object, 5_000))));

        // Every keyword that holds a schema counts.
        UnaryOperator<Map<String, Object>> array =
                inner -> schema("type", "array", "items", inner, "minItems", 1, "maxItems", 1);
        assertNotNull(SchemaParser.fromJsonSchema(column(nested(array, DEPTH_LIMIT - 2)), CONFIG)
                .nextRecord());
        assertTrue(rejection(column(nested(array, 5_000))).endsWith(".items".repeat(DEPTH_LIMIT - 1)));
        UnaryOperator<Map<String, Object>> tuple =
                inner -> schema("type", "array", "items", List.of(schema("type", "integer")), "additionalItems", inner);
        // The item at a position is checked before the items after it.
        assertTrue(rejection(column(nested(tuple, 5_000)))
                .endsWith(".additionalItems".repeat(DEPTH_LIMIT - 2) + ".items[0]"));
        UnaryOperator<Map<String, Object>> positions =
                inner -> schema("type", "array", "items", List.of(inner, schema("type", "integer")));
        assertTrue(rejection(column(nested(positions, 5_000))).endsWith(".items[0]".repeat(DEPTH_LIMIT - 1)));
        UnaryOperator<Map<String, Object>> additional =
                inner -> schema("type", "object", "additionalProperties", inner, "minProperties", 1);
        assertTrue(
                rejection(column(nested(additional, 5_000))).endsWith(".additionalProperties".repeat(DEPTH_LIMIT - 1)));
    }

    @Test
    @DisplayName("a const or enum value nested deeper than the limit, or holding itself, is rejected with its path")
    void namedValuesNestedTooDeepAreRejected() {
        List<UnaryOperator<Object>> holders = List.of(
                inner -> new ArrayList<>(Arrays.asList(inner)),
                inner -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("first", 1);
                    map.put("inner", inner);
                    return map;
                },
                Optional::of,
                inner -> new Object[] {"first", inner});
        for (UnaryOperator<Object> holder : holders) {
            Object deepest = 1;
            for (int depth = 0; depth < DEPTH_LIMIT; depth++) {
                deepest = holder.apply(deepest);
            }
            Object allowed = deepest;
            assertNotNull(SchemaParser.fromJsonSchema(column(schema("const", allowed)), CONFIG)
                    .toJson(1));
            assertNotNull(SchemaParser.fromJsonSchema(column(schema("enum", List.of(allowed))), CONFIG)
                    .nextRecord());

            Object tooDeep = holder.apply(deepest);
            assertEquals(
                    "JSON Schema const is nested more than 100 values deep at $.properties.v",
                    rejection(column(schema("const", tooDeep))));
            assertEquals(
                    "JSON Schema enum value is nested more than 100 values deep at $.properties.v",
                    rejection(column(schema("enum", List.of(1, tooDeep)))));
        }

        // A value that holds itself has no end.
        List<Object> itself = new ArrayList<>();
        itself.add(itself);
        assertEquals(
                "JSON Schema const is nested more than 100 values deep at $.properties.v",
                rejection(column(schema("const", itself))));
        // The root's const too, and one inside a nested schema, with that schema's path.
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("v", itself);
        assertEquals(
                "JSON Schema const is nested more than 100 values deep at $",
                rejection(schema("type", "object", "properties", schema("v", schema()), "const", record)));
        assertEquals(
                "JSON Schema const is nested more than 100 values deep at $.properties.v.items",
                rejection(column(schema("type", "array", "items", schema("const", itself)))));
    }

    private static List<Object> values(Map<String, Object> columnSchema) {
        List<Object> values = new ArrayList<>();
        for (Map<String, Object> record :
                SchemaParser.fromJsonSchema(column(columnSchema), CONFIG).nextRecords(3)) {
            values.add(record.get("v"));
        }
        return values;
    }

    private static String rejection(Map<String, Object> document) {
        return assertThrows(IllegalArgumentException.class, () -> SchemaParser.fromJsonSchema(document, CONFIG))
                .getMessage();
    }

    /** A schema inside as many holders as asked, each holding the one before. */
    private static Map<String, Object> nested(UnaryOperator<Map<String, Object>> holder, int depth) {
        Map<String, Object> schema = schema("type", "integer");
        for (int level = 0; level < depth; level++) {
            schema = holder.apply(schema);
        }
        return schema;
    }

    /** A document whose one column, {@code v}, has the schema given. */
    private static Map<String, Object> column(Map<String, Object> columnSchema) {
        return schema("type", "object", "properties", schema("v", columnSchema));
    }

    private static Map<String, Object> schema(Object... keywords) {
        Map<String, Object> schema = new LinkedHashMap<>();
        for (int i = 0; i < keywords.length; i += 2) {
            schema.put((String) keywords[i], keywords[i + 1]);
        }
        return schema;
    }
}
