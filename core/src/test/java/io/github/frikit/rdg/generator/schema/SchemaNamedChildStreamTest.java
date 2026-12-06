/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GenerationRecipe;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.extension.ExtensionModule;
import io.github.frikit.rdg.generator.extension.ExtensionModuleContext;
import io.github.frikit.rdg.generator.text.ProviderTemplateGenerator;
import io.github.frikit.rdg.generator.text.WordGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Schema named child streams")
class SchemaNamedChildStreamTest {

    private static final GeneratorConfig CONFIG = GeneratorConfig.builder()
            .seed(73L)
            .clock(Clock.fixed(Instant.parse("2026-07-10T12:00:00Z"), ZoneOffset.UTC))
            .build();

    @Test
    @DisplayName("unrelated columns do not perturb seeded values at existing columns")
    void unrelatedColumnsDoNotPerturbExistingColumns() {
        Schema original = new Schema(CONFIG, orderedFields("first", "second"));
        Schema expanded = new Schema(CONFIG, orderedFields("unrelated", "first", "second"));

        List<Map<String, Object>> originalRecords = original.nextRecords(3);
        List<Map<String, Object>> expandedRecords = expanded.nextRecords(3);

        for (int recordIndex = 0; recordIndex < originalRecords.size(); recordIndex++) {
            assertEquals(
                    originalRecords.get(recordIndex).get("first"),
                    expandedRecords.get(recordIndex).get("first"));
            assertEquals(
                    originalRecords.get(recordIndex).get("second"),
                    expandedRecords.get(recordIndex).get("second"));
        }
    }

    @Test
    @DisplayName("a recipe replays every schema column across record indexes")
    void recipeReplaysSchemaColumns() {
        GenerationRecipe recipe = CONFIG.getGenerationRecipe().orElseThrow();
        Schema original = new Schema(CONFIG, orderedFields("first", "second"));
        Schema replay = new Schema(recipe.toGeneratorConfig(), orderedFields("first", "second"));

        assertEquals(original.nextRecords(4), replay.nextRecords(4));
    }

    @Test
    @DisplayName("schema failures print a safe portable replay recipe")
    void schemaFailureCarriesSafeReplayRecipe() {
        Schema schema = new Schema(
                GeneratorConfig.builder().seed("do-not-log-this-text").build(), Map.of("broken", context -> {
                    throw new IllegalStateException("fixture failure");
                }));

        SchemaGenerationException error = assertThrows(SchemaGenerationException.class, schema::nextRecord);

        String recipe = error.getReplayRecipe().orElseThrow();
        assertTrue(error.getMessage().contains("Replay recipe:"));
        assertTrue(recipe.contains("format=rdg-recipe"));
        assertFalse(recipe.contains("do-not-log-this-text"));
    }

    @Test
    @DisplayName("public schema failure constructor has no replay recipe")
    void publicSchemaFailureConstructorHasNoReplayRecipe() {
        SchemaGenerationException error =
                new SchemaGenerationException("broken", 0, new IllegalStateException("fixture failure"));

        assertTrue(error.getReplayRecipe().isEmpty());
    }

    @Test
    @DisplayName("Field references and template placeholders draw from each value's named stream")
    void fieldProvidersDrawFromNamedStreams() {
        // Fresh fields and schemas, with an unrelated column of the same kind first: it used to take the
        // shared generator's first values, and so change the values of the column after it.
        for (String reference : List.of("person.first_name", "custom.word", "template")) {
            List<Map<String, Object>> alone = new Schema(CONFIG, columns(reference, "x")).nextRecords(5);
            List<Map<String, Object>> expanded =
                    new Schema(CONFIG, columns(reference, "unrelated", "x")).nextRecords(5);
            for (int i = 0; i < 5; i++) {
                assertEquals(alone.get(i).get("x"), expanded.get(i).get("x"), reference);
            }
            // Equal columns draw from streams of their own, so they differ, and a recipe replays them.
            long repeated = expanded.stream()
                    .filter(record -> record.get("x").equals(record.get("unrelated")))
                    .count();
            assertTrue(repeated < 2, reference + ": " + expanded);
            GeneratorConfig replay = CONFIG.getGenerationRecipe().orElseThrow().toGeneratorConfig();
            assertEquals(expanded, new Schema(replay, columns(reference, "unrelated", "x")).nextRecords(5));
        }
    }

    @Test
    @DisplayName("a parsed column that its name resolves draws from its own named stream")
    void parsedSemanticColumnsDrawFromNamedStreams() {
        // Both names resolve to person.email, whose generator the two columns used to share.
        Map<String, Object> wider = new LinkedHashMap<>();
        wider.put("emailAddress", Map.of());
        wider.put("email", Map.of());
        List<Map<String, Object>> alone = SchemaParser.fromJsonSchema(
                        Map.of("type", "object", "properties", Map.of("email", Map.of())), CONFIG)
                .nextRecords(5);
        List<Map<String, Object>> expanded = SchemaParser.fromJsonSchema(
                        Map.of("type", "object", "properties", wider), CONFIG)
                .nextRecords(5);
        for (int i = 0; i < 5; i++) {
            assertEquals(alone.get(i).get("email"), expanded.get(i).get("email"));
        }
    }

    @Test
    @DisplayName("a seeded schema keeps its named streams when its configuration has no portable recipe")
    void seededSchemaWithoutRecipeKeepsNamedStreams() {
        GeneratorConfig portable = GeneratorConfig.builder().seed(42L).build();
        ExtensionModule module = new ExtensionModule() {
            @Override
            public String id() {
                return "test.empty";
            }

            @Override
            public void configure(ExtensionModuleContext context) {
                // Installs nothing: the module only leaves the configuration without a recipe.
            }
        };
        List<Map<String, Object>> expected = List.of(
                pinnedRecord("Zoey", "41-uc", "glantsheerkmardnot", "joumseastswurstush"),
                pinnedRecord("Anna", "58-ib", "drandtreardjietvul", "stoaschaing"),
                pinnedRecord("Roger", "54-tb", "staertcruirprair", "truirdniethtaethpruil"));
        assertEquals(expected, new Schema(portable, pinned(new Field(portable))).nextRecords(3));
        // An object rule, an exclusion or a module has nothing to do with a schema, so none of them moves a
        // value; they used to leave every column on one shared sequence.
        for (GeneratorConfig other : List.of(
                portable.toBuilder().objectExcludeField("ghost").build(),
                portable.toBuilder().objectOverride(String.class, () -> "fixed").build(),
                portable.toBuilder().install(module).build())) {
            assertTrue(other.getGenerationRecipe().isEmpty());
            assertEquals(expected, new Schema(other, pinned(new Field(other))).nextRecords(3));
            // A column more leaves the others' values, as with a recipe.
            Field field = new Field(other);
            Map<String, SchemaValueProvider> wider = new LinkedHashMap<>();
            wider.put("before", field.bind("person.first_name"));
            wider.putAll(pinned(field));
            List<Map<String, Object>> records = new Schema(other, wider).nextRecords(3);
            for (int i = 0; i < 3; i++) {
                assertEquals("before", records.get(i).keySet().iterator().next());
                Map<String, Object> others = new LinkedHashMap<>(records.get(i));
                others.remove("before");
                assertEquals(expected.get(i), others);
            }
            // A parsed schema too.
            Map<String, Object> properties = new LinkedHashMap<>();
            properties.put("firstName", Map.of("type", "string"));
            properties.put("email", Map.of());
            assertEquals(
                    List.of(
                            Map.of("firstName", "Carter", "email", "jhernandez@example.net"),
                            Map.of("firstName", "Hudson", "email", "ccox@example.com")),
                    SchemaParser.fromJsonSchema(Map.of("type", "object", "properties", properties), other)
                            .nextRecords(2));
        }
        // A failure of such a schema has no recipe to print.
        Schema broken =
                new Schema(portable.toBuilder().objectExcludeField("ghost").build(), Map.of("broken", context -> {
                    throw new IllegalStateException("fixture failure");
                }));
        assertTrue(assertThrows(SchemaGenerationException.class, broken::nextRecord)
                .getReplayRecipe()
                .isEmpty());
    }

    @Test
    @DisplayName("schemas without a seed, and fields with a source of their own, keep their values")
    void otherSourcesKeepTheirValues() {
        GeneratorConfig portable = GeneratorConfig.builder().seed(42L).build();
        // Without a seed there are no named streams: the schema's columns share one source.
        GeneratorConfig unseeded = GeneratorConfig.defaults();
        // A field whose configuration owns its random source keeps it, even in a schema with named streams.
        Field owned = new Field(GeneratorConfig.builder().random(new Random(5L)).build());
        assertEquals(
                List.of(
                        pinnedRecord("Austin", "65-ak", "thousshondrairk", "baengfuist"),
                        pinnedRecord("Paisley", "75-uo", "spainhaentsienfourt", "pruishcrourt"),
                        pinnedRecord("Mia", "73-dm", "tringkuird", "prarddraer")),
                new Schema(portable, pinned(owned)).nextRecords(3));
        // A factory-made or secure source is the field's own too: with a factory, a schema with named streams
        // gives what one without them gives, and secure values differ from schema to schema, as values seeded
        // from the named streams would not.
        GeneratorConfig factory =
                GeneratorConfig.builder().randomFactory(() -> new Random(5L)).build();
        assertEquals(
                new Schema(unseeded, pinned(new Field(factory))).nextRecords(3),
                new Schema(portable, pinned(new Field(factory))).nextRecords(3));
        GeneratorConfig secure = GeneratorConfig.builder().secureRandom().build();
        assertNotEquals(
                new Schema(portable, pinned(new Field(secure))).nextRecords(3),
                new Schema(portable, pinned(new Field(secure))).nextRecords(3));
        // A provider template passes its own context, which is no named stream.
        ProviderTemplateGenerator template = new ProviderTemplateGenerator("{firstname} ##-?? {word}", portable);
        assertEquals("Victor 84-ah nessleengzeethstuld", template.generate());
        assertEquals("Kenneth 58-ar swoanshoang", template.generate());
        // A caller-owned source has no seed to derive streams from: the schema's columns, and the members
        // of a nested object, draw from it in turn.
        Map<String, SchemaValueProvider> members = new LinkedHashMap<>();
        members.put("first", context -> context.random().nextInt(1000));
        members.put("second", context -> context.random().nextInt(1000));
        Map<String, SchemaValueProvider> columns = new LinkedHashMap<>();
        columns.put("before", context -> context.random().nextInt(1000));
        columns.put("nested", new Field(portable).nested(members));
        Random expected = new Random(9L);
        Map<String, Object> record =
                new Schema(GeneratorConfig.builder().random(new Random(9L)).build(), columns).nextRecord();
        assertEquals(expected.nextInt(1000), record.get("before"));
        assertEquals(Map.of("first", expected.nextInt(1000), "second", expected.nextInt(1000)), record.get("nested"));
    }

    @Test
    @DisplayName("the members of a nested object draw from streams of their own, whatever their order")
    void nestedMembersDrawFromTheirOwnStreams() {
        Field field = new Field(CONFIG);
        Map<String, SchemaValueProvider> members = new LinkedHashMap<>();
        members.put("city", field.bind("address.city"));
        members.put("zip", field.bind("address.postal_code"));
        members.put("draw", context -> context.random().nextLong());
        List<Map<String, Object>> records = nestedRecords(field.nested(members));

        // The same members in the other order: the same values, in that order.
        List<Map<String, Object>> reversed = nestedRecords(field.nested(reversed(members)));
        assertEquals(records, reversed);
        assertEquals(
                List.of("draw", "zip", "city"),
                List.copyOf(nested(reversed.get(0)).keySet()));
        // A member more leaves the others' values.
        Map<String, SchemaValueProvider> wider = new LinkedHashMap<>();
        wider.put("extra", field.bind("address.city"));
        wider.putAll(members);
        List<Map<String, Object>> widened = nestedRecords(field.nested(wider));
        for (int i = 0; i < records.size(); i++) {
            Map<String, Object> others = new LinkedHashMap<>(nested(widened.get(i)));
            others.remove("extra");
            assertEquals(nested(records.get(i)), others);
        }
        // Members of one name in two objects differ, as do the objects of a list, and equal members differ.
        Map<String, SchemaValueProvider> draws = new LinkedHashMap<>();
        draws.put("a", context -> context.random().nextLong());
        draws.put("b", context -> context.random().nextLong());
        Map<String, SchemaValueProvider> columns = new LinkedHashMap<>();
        columns.put("one", field.nested(draws));
        columns.put("two", field.nested(draws));
        columns.put("list", field.list(field.nested(draws), 3, 3));
        Map<String, Object> record = new Schema(CONFIG, columns).nextRecord();
        Set<Object> distinct = new HashSet<>();
        distinct.addAll(((Map<?, ?>) record.get("one")).values());
        distinct.addAll(((Map<?, ?>) record.get("two")).values());
        for (Object item : (List<?>) record.get("list")) {
            distinct.addAll(((Map<?, ?>) item).values());
        }
        assertEquals(10, distinct.size(), record.toString());
        // A recipe replays them.
        GeneratorConfig replay = CONFIG.getGenerationRecipe().orElseThrow().toGeneratorConfig();
        assertEquals(record, new Schema(replay, columns).nextRecord());
    }

    @Test
    @DisplayName("the properties of a parsed object and the keys of a payload template draw from streams of their own")
    void parsedPropertiesAndTemplateKeysDrawFromTheirOwnStreams() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("city", Map.of("type", "string"));
        properties.put("count", Map.of("type", "integer", "minimum", 0, "maximum", 1_000_000));
        properties.put("code", Map.of("type", "string", "pattern", "^[A-Z]{8}$"));
        Function<Map<String, ?>, List<Map<String, Object>>> parsed = nestedProperties -> SchemaParser.fromJsonSchema(
                        Map.of(
                                "type",
                                "object",
                                "properties",
                                Map.of("address", Map.of("type", "object", "properties", nestedProperties))),
                        CONFIG)
                .nextRecords(3);
        List<Map<String, Object>> records = parsed.apply(properties);
        assertEquals(records, parsed.apply(reversed(properties)));
        Map<String, Object> wider = new LinkedHashMap<>();
        wider.put("extra", Map.of("type", "integer"));
        wider.putAll(properties);
        List<Map<String, Object>> widened = parsed.apply(wider);
        for (int i = 0; i < records.size(); i++) {
            Map<String, Object> others = new LinkedHashMap<>(nested(widened.get(i)));
            others.remove("extra");
            assertEquals(nested(records.get(i)), others);
        }

        Field field = new Field(CONFIG);
        Map<Object, Object> payload = new LinkedHashMap<>();
        payload.put("customer", "{{person.full_name}}");
        payload.put("reference", "ORD-####");
        payload.put(7, List.of("{{text.word}}", "{{text.word}}"));
        List<Map<String, Object>> templated = nestedRecords(field.template(payload));
        assertEquals(templated, nestedRecords(field.template(reversed(payload))));
        payload.put("extra", "{{person.email}}");
        List<Map<String, Object>> widenedPayload = nestedRecords(field.template(payload));
        for (int i = 0; i < templated.size(); i++) {
            Map<Object, Object> others = new LinkedHashMap<>(nested(widenedPayload.get(i)));
            others.remove("extra");
            assertEquals(nested(templated.get(i)), others);
        }
    }

    @Test
    @DisplayName("the members of nested objects keep the values their streams first gave")
    void nestedMemberValuesArePinned() {
        GeneratorConfig portable = GeneratorConfig.builder().seed(42L).build();
        Field field = new Field(portable);
        Map<String, SchemaValueProvider> members = new LinkedHashMap<>();
        members.put("city", field.bind("address.city"));
        members.put("zip", field.bind("address.postal_code"));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("customer", "{{person.full_name}}");
        payload.put("reference", "ORD-####");
        Map<String, SchemaValueProvider> columns = new LinkedHashMap<>();
        columns.put("address", field.nested(members));
        columns.put("payload", field.template(payload));
        assertEquals(
                List.of(
                        Map.of(
                                "address", Map.of("city", "Columbia", "zip", "24863"),
                                "payload", Map.of("customer", "Thomas Flores", "reference", "ORD-8277")),
                        Map.of(
                                "address", Map.of("city", "Salinas", "zip", "89182"),
                                "payload", Map.of("customer", "Sophie Reed", "reference", "ORD-6895"))),
                new Schema(portable, columns).nextRecords(2));

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("city", Map.of("type", "string"));
        properties.put("count", Map.of("type", "integer", "minimum", 0, "maximum", 1000));
        assertEquals(
                List.of(
                        Map.of("address", Map.of("city", "Columbia", "count", 675)),
                        Map.of("address", Map.of("city", "Salinas", "count", 325))),
                SchemaParser.fromJsonSchema(
                                Map.of(
                                        "type",
                                        "object",
                                        "properties",
                                        Map.of("address", Map.of("type", "object", "properties", properties))),
                                portable)
                        .nextRecords(2));
    }

    @Test
    @DisplayName("Field values from named streams keep the values they first gave")
    void namedStreamValuesArePinned() {
        GeneratorConfig portable = GeneratorConfig.builder().seed(42L).build();
        // A template column gives the same value alone and after another such column.
        Field alone = new Field(portable);
        Map<String, SchemaValueProvider> single = new LinkedHashMap<>();
        single.put("x", alone.template("##"));
        assertEquals("77", new Schema(portable, single).nextRecord().get("x"));
        Field after = new Field(portable);
        Map<String, SchemaValueProvider> pair = new LinkedHashMap<>();
        pair.put("before", after.template("##"));
        pair.put("x", after.template("##"));
        assertEquals("77", new Schema(portable, pair).nextRecord().get("x"));
        // A reference, a template, and a list of references.
        assertEquals(
                List.of(
                        pinnedRecord("Zoey", "41-uc", "glantsheerkmardnot", "joumseastswurstush"),
                        pinnedRecord("Anna", "58-ib", "drandtreardjietvul", "stoaschaing")),
                new Schema(portable, pinned(new Field(portable))).nextRecords(2));
        // A reference that registerProvider adds.
        Field provider = new Field(portable)
                .registerProvider("custom.word", WordGenerator::new, WordGenerator.class, WordGenerator::generateWord);
        Map<String, SchemaValueProvider> word = new LinkedHashMap<>();
        word.put("word", provider.bind("custom.word"));
        assertEquals(
                List.of(Map.of("word", "pruthshieshgeeng"), Map.of("word", "troasdulthaind")),
                new Schema(portable, word).nextRecords(2));
        // Parsed columns that their names resolve.
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("firstName", Map.of("type", "string"));
        properties.put("email", Map.of());
        assertEquals(
                List.of(
                        Map.of("firstName", "Carter", "email", "jhernandez@example.net"),
                        Map.of("firstName", "Hudson", "email", "ccox@example.com")),
                SchemaParser.fromJsonSchema(Map.of("type", "object", "properties", properties), portable)
                        .nextRecords(2));
    }

    @Test
    @DisplayName("SchemaOutputBenchmark's schema keeps the values its named streams first gave")
    void benchmarkSchemaValuesArePinned() {
        GeneratorConfig config = GeneratorConfig.builder()
                .locale(Locale.US)
                .seed(7L)
                .clock(Clock.fixed(Instant.parse("2026-07-10T12:00:00Z"), ZoneOffset.UTC))
                .build();
        Field field = new Field(config);
        Map<String, SchemaValueProvider> fields = new LinkedHashMap<>();
        fields.put("orderId", field.bind("code.uuid"));
        fields.put("customer", field.bind("person.full_name"));
        fields.put("email", field.bind("person.email"));
        fields.put("phone", field.bind("address.phone_number"));
        fields.put("currency", field.bind("finance.currency"));
        fields.put("amount", field.bind("finance.money"));
        fields.put("shipTo", field.bind("address.street_address"));
        fields.put("city", field.bind("address.city"));
        fields.put("state", field.bind("address.state"));
        fields.put("postalCode", field.bind("address.postal_code"));
        fields.put("createdAt", field.bind("datetime.timestamp"));
        fields.put("notes", field.bind("text.sentence"));

        assertEquals(
                List.of(
                        orderedRecord(
                                "bd425375-cc6d-4aeb-8083-1448ae41345c",
                                "Bryan Howard",
                                "landon.walker@example.org",
                                "660-555-0176",
                                "USD",
                                "$2,321.13",
                                "8293 Hillside Blvd",
                                "Moreno Valley",
                                "North Carolina",
                                "74003",
                                1824163200L,
                                "Fuithcan chouldfreald giemcraeshtaeld goufundnaer vangfreetthong"
                                        + " sliemppruingwunt frairsleasttreeng jairtprie vaeshontsnartvoont"
                                        + " glashkindrordwim preamdurdsnem sweertboam ciethswoathsheesh."),
                        orderedRecord(
                                "17e5f624-0da3-408b-9e2f-f3d896ce30d6",
                                "Brody Patterson",
                                "gavin_myers@example.net",
                                "(989) 555-0103",
                                "USD",
                                "$3,530.18",
                                "6622 Fairview Mall",
                                "Hayward",
                                "Hawaii",
                                "18853",
                                3525465600L,
                                "Pluiththaendspeerdcal proundcrordhaemptoal smaindjealslong"
                                        + " zoontchiempsmurtslien paetshoark chailsweem grashtous briendseesh"
                                        + " swengluithgeenslaeng foorsoothteantglool moulsloamptrondzoost"
                                        + " gluildspoumpgouploot ceanthunt naestcrumglear guistbrooldbirtthaild"
                                        + " vonsist.")),
                new Schema(config, fields).nextRecords(2));
    }

    @Test
    @DisplayName(
            "a lookup with a module builds each value's configuration without running the module again, for equal values")
    void lookupWithModuleBuildsEachValueConfiguration() {
        int[] configured = {0};
        ExtensionModule module = new ExtensionModule() {
            @Override
            public String id() {
                return "test.counting";
            }

            @Override
            public void configure(ExtensionModuleContext context) {
                configured[0]++;
                context.registerSemanticAliases("countingkey", "countingField");
            }
        };
        GeneratorConfig withModule =
                GeneratorConfig.builder().seed(11L).install(module).build();
        GeneratorConfig withoutModule = GeneratorConfig.builder().seed(11L).build();
        Map<String, SchemaValueProvider> moduleFields = new LinkedHashMap<>();
        moduleFields.put("name", new Field(withModule).bind("person.first_name"));
        Map<String, SchemaValueProvider> plainFields = new LinkedHashMap<>();
        plainFields.put("name", new Field(withoutModule).bind("person.first_name"));

        int before = configured[0];
        List<Map<String, Object>> records = new Schema(CONFIG, moduleFields).nextRecords(3);

        assertEquals(1, before);
        assertEquals(0, configured[0] - before);
        assertEquals(new Schema(CONFIG, plainFields).nextRecords(3), records);
    }

    @Test
    @DisplayName(
            "a seeded schema of a configuration with a module gives each value its stream without running the module again")
    void seededSchemaWithModuleConfiguresItOnce() {
        int[] configured = {0};
        ExtensionModule module = new ExtensionModule() {
            @Override
            public String id() {
                return "test.counting";
            }

            @Override
            public void configure(ExtensionModuleContext context) {
                configured[0]++;
                context.registerSemanticAliases("countingkey", "countingField");
            }
        };
        GeneratorConfig withModule = CONFIG.toBuilder().install(module).build();
        Map<String, SchemaValueProvider> moduleFields = new LinkedHashMap<>();
        moduleFields.put("name", new Field(withModule).bind("person.first_name"));
        moduleFields.put("city", new Field(withModule).bind("address.city"));
        Map<String, SchemaValueProvider> plainFields = new LinkedHashMap<>();
        plainFields.put("name", new Field(CONFIG).bind("person.first_name"));
        plainFields.put("city", new Field(CONFIG).bind("address.city"));

        List<Map<String, Object>> records = new Schema(withModule, moduleFields).nextRecords(5);

        assertEquals(1, configured[0]);
        assertEquals(new Schema(CONFIG, plainFields).nextRecords(5), records);
    }

    @Test
    @DisplayName("a column whose name holds a line break is rejected when the schema is built, seeded or not")
    void columnNameWithLineBreakIsRejected() {
        Map<String, String> escaped = Map.of("line\nbreak", "line\\nbreak", "carriage\rreturn", "carriage\\rreturn");
        for (Map.Entry<String, String> name : escaped.entrySet()) {
            for (GeneratorConfig config : List.of(CONFIG, GeneratorConfig.defaults())) {
                IllegalArgumentException error = assertThrows(
                        IllegalArgumentException.class,
                        () -> new Schema(config, orderedFields("first", name.getKey())));

                assertEquals(
                        "field names must not hold a line break, got: \"" + name.getValue() + "\"", error.getMessage());
            }
            // A parsed schema is one too, and so fails while it is parsed.
            Map<String, Object> properties = Map.of(name.getKey(), Map.of("type", "string"));
            assertThrows(
                    IllegalArgumentException.class,
                    () -> SchemaParser.fromJsonSchema(Map.of("type", "object", "properties", properties)));
        }
        // A tab or a line separator is no line break of a stream's name.
        assertEquals(
                List.of("tab\tbed", "separated\u2028"),
                List.copyOf(new Schema(CONFIG, orderedFields("tab\tbed", "separated\u2028"))
                        .nextRecord()
                        .keySet()));
    }

    /** The first three records of a seeded schema whose one column is a nested object. */
    private static List<Map<String, Object>> nestedRecords(SchemaValueProvider nested) {
        Map<String, SchemaValueProvider> columns = new LinkedHashMap<>();
        columns.put("address", nested);
        return new Schema(CONFIG, columns).nextRecords(3);
    }

    @SuppressWarnings("unchecked")
    private static <K> Map<K, Object> nested(Map<String, Object> record) {
        return (Map<K, Object>) record.get("address");
    }

    /** The same entries in the opposite order. */
    private static <K, V> Map<K, V> reversed(Map<K, V> map) {
        List<K> keys = new ArrayList<>(map.keySet());
        Collections.reverse(keys);
        Map<K, V> reversed = new LinkedHashMap<>();
        for (K key : keys) {
            reversed.put(key, map.get(key));
        }
        return reversed;
    }

    /** A record of the benchmark's columns, in their order. */
    private static Map<String, Object> orderedRecord(Object... values) {
        List<String> names = List.of(
                "orderId",
                "customer",
                "email",
                "phone",
                "currency",
                "amount",
                "shipTo",
                "city",
                "state",
                "postalCode",
                "createdAt",
                "notes");
        Map<String, Object> record = new LinkedHashMap<>();
        for (int i = 0; i < names.size(); i++) {
            record.put(names.get(i), values[i]);
        }
        return record;
    }

    private static Map<String, SchemaValueProvider> columns(String reference, String... names) {
        Field field = new Field(CONFIG)
                .registerProvider("custom.word", WordGenerator::new, WordGenerator.class, WordGenerator::generateWord);
        Map<String, SchemaValueProvider> columns = new LinkedHashMap<>();
        for (String name : names) {
            columns.put(
                    name, reference.equals("template") ? field.template("##-?? {{text.word}}") : field.bind(reference));
        }
        return columns;
    }

    private static Map<String, SchemaValueProvider> pinned(Field field) {
        Map<String, SchemaValueProvider> fields = new LinkedHashMap<>();
        fields.put("name", field.bind("person.first_name"));
        fields.put("code", field.template("##-??"));
        fields.put("words", field.list("text.word", 2, 2));
        return fields;
    }

    private static Map<String, Object> pinnedRecord(String name, String code, String... words) {
        return Map.of("name", name, "code", code, "words", List.of(words));
    }

    private static Map<String, SchemaValueProvider> orderedFields(String... names) {
        Map<String, SchemaValueProvider> fields = new LinkedHashMap<>();
        for (String name : names) {
            fields.put(name, context -> context.random().nextLong());
        }
        return fields;
    }
}
