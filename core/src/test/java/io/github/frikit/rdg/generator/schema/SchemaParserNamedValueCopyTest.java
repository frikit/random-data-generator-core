/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.schema;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("SchemaParser: every record has its own copy of a structured const or enum value")
class SchemaParserNamedValueCopyTest {

    private static final GeneratorConfig CONFIG =
            GeneratorConfig.builder().seed(42L).build();

    @Test
    @DisplayName("a change to a generated const reaches neither the schema document nor a later record")
    void changedConstantStaysInItsRecord() {
        List<Object> constant = new ArrayList<>(List.of("A"));
        Map<String, Object> document = column(schema("type", "array", "const", constant, "minItems", 1));
        Schema schema = SchemaParser.fromJsonSchema(document, CONFIG);

        List<?> first = (List<?>) schema.nextRecord().get("v");
        assertEquals(List.of("A"), first);
        first.clear();

        // The later record held the emptied list, which minItems does not allow, and so did the document.
        assertEquals(List.of("A"), schema.nextRecord().get("v"));
        assertEquals(List.of("A"), constant);
        assertEquals("[{\"v\":[\"A\"]}]\n", schema.toJson(1));
    }

    @Test
    @DisplayName("a change to the schema document after parsing reaches no record")
    void changedDocumentReachesNoRecord() {
        List<Object> constant = new ArrayList<>(List.of("A"));
        Map<String, Object> member = new LinkedHashMap<>();
        member.put("tags", new ArrayList<>(List.of(1, 2)));
        List<Object> members = new ArrayList<>(List.of(member));
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("constant", schema("const", constant));
        properties.put("member", schema("enum", members));
        Schema schema = SchemaParser.fromJsonSchema(schema("type", "object", "properties", properties), CONFIG);

        constant.add("B");
        ((List<?>) member.get("tags")).clear();
        member.put("later", true);
        members.add("other");

        for (Map<String, Object> record : schema.nextRecords(3)) {
            assertEquals(List.of("A"), record.get("constant"));
            assertEquals(Map.of("tags", List.of(1, 2)), record.get("member"));
        }
    }

    @Test
    @DisplayName("maps, lists, sets and arrays are copied at every depth, and each record's copy can be changed")
    void structuredValuesAreCopiedAtEveryDepth() {
        Map<String, Object> inner = new TreeMap<>();
        inner.put("list", new ArrayList<>(List.of("x")));
        inner.put("set", new TreeSet<>(Set.of(3, 1, 2)));
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("map", schema("enum", List.of(inner)));
        properties.put("numbers", schema("const", new int[] {1, 2}));
        properties.put("items", schema("const", new Object[] {new ArrayList<>(List.of("y")), "z", null}));
        // An array of a narrower type keeps the item its type holds.
        TreeMap<?, ?>[] typed = {new TreeMap<>(Map.of("k", 1))};
        properties.put("typed", schema("const", typed));
        properties.put("texts", schema("const", new String[] {"a", "b"}));
        Schema schema = SchemaParser.fromJsonSchema(schema("type", "object", "properties", properties), CONFIG);

        Map<String, Object> first = schema.nextRecord();
        Map<String, Object> second = schema.nextRecord();
        assertEquals(first.keySet(), second.keySet());

        Map<?, ?> map = (Map<?, ?>) first.get("map");
        assertEquals(List.of("list", "set"), List.copyOf(map.keySet()));
        assertEquals(List.of(1, 2, 3), List.copyOf((Set<?>) map.get("set")));
        ((List<?>) map.get("list")).clear();
        ((Set<?>) map.get("set")).clear();
        map.clear();
        assertEquals(Map.of("list", List.of("x"), "set", Set.of(1, 2, 3)), second.get("map"));
        assertEquals(List.of("x"), inner.get("list"));

        int[] numbers = (int[]) first.get("numbers");
        numbers[0] = 99;
        assertArrayEquals(new int[] {1, 2}, (int[]) second.get("numbers"));

        Object[] items = (Object[]) first.get("items");
        ((List<?>) items[0]).clear();
        items[1] = "changed";
        assertEquals(Arrays.asList(List.of("y"), "z", null), Arrays.asList((Object[]) second.get("items")));

        TreeMap<?, ?>[] firstTyped = (TreeMap<?, ?>[]) first.get("typed");
        assertNotSame(typed, firstTyped);
        assertSame(typed[0], firstTyped[0]);
        assertArrayEquals(new String[] {"a", "b"}, (String[]) first.get("texts"));
        assertNotSame(first.get("texts"), second.get("texts"));

        assertEquals(
                "[{\"map\":{\"list\":[\"x\"],\"set\":[1,2,3]},\"numbers\":[1,2],\"items\":[[\"y\"],\"z\",null],"
                        + "\"typed\":[{\"k\":1}],\"texts\":[\"a\",\"b\"]}]\n",
                schema.toJson(1));
    }

    @Test
    @DisplayName("a value that is no map, list, set or array is given as it is, and an enum draws as before")
    void otherValuesAreGivenAsTheyAre() {
        LocalDate date = LocalDate.of(2024, 1, 5);
        String text = new String("text");
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("date", schema("const", date));
        properties.put("text", schema("enum", List.of(text)));
        properties.put("none", schema("const", null));
        properties.put("pick", schema("enum", List.of("a", "b", "c", "d")));
        Schema schema = SchemaParser.fromJsonSchema(schema("type", "object", "properties", properties), CONFIG);

        List<Object> picks = new ArrayList<>();
        for (Map<String, Object> record : schema.nextRecords(6)) {
            assertSame(date, record.get("date"));
            assertSame(text, record.get("text"));
            assertEquals(null, record.get("none"));
            picks.add(record.get("pick"));
        }
        assertEquals(List.of("c", "a", "b", "c", "d", "b"), picks);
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
