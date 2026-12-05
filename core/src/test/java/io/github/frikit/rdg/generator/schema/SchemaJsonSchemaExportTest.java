/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.extension.ExtensionModule;
import io.github.frikit.rdg.generator.extension.ExtensionModuleContext;
import io.github.frikit.rdg.generator.provider.ProviderDescriptor;
import io.github.frikit.rdg.generator.provider.ProviderSchemaProjection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Schema.toJsonSchema: the exported document")
class SchemaJsonSchemaExportTest {

    @Test
    @DisplayName("the safety policy of a classified reference is written with its keys in one order")
    void safetyPolicyKeysKeepOneOrder() {
        GeneratorConfig config = GeneratorConfig.builder().seed(42L).build();
        Field field = new Field(config);
        Map<String, SchemaValueProvider> columns = new LinkedHashMap<>();
        columns.put("card", field.bind("finance.credit_card_number"));
        columns.put("phone", field.bind("address.phone_number"));
        columns.put("bank", field.bind("finance.bank_info"));
        Map<String, Object> document = new Schema(config, columns).toJsonSchema();

        // The two keys came from Map.of, whose order changes from one JVM run to the next.
        for (String column : columns.keySet()) {
            Map<?, ?> safety = (Map<?, ?>) property(document, column).get("x-rdg-safety");
            assertEquals(
                    List.of("formatValidity", "checksumValidity", "semanticPlausibility", "testSafety", "policy"),
                    List.copyOf(safety.keySet()),
                    column);
            assertEquals(
                    List.of("setting", "selected"), List.copyOf(((Map<?, ?>) safety.get("policy")).keySet()), column);
        }
        assertTrue(
                document.toString().contains("policy={setting=payment.card-safety-policy, selected="),
                document.toString());
    }

    @Test
    @DisplayName("a record member with a lower-bounded wildcard exports items of any type, as its values can be")
    void lowerBoundedWildcardExportsAnyItems() {
        ProviderDescriptor<Basket> descriptor = ProviderDescriptor.builder(
                        "test.basket", Basket.class, config -> new Basket(List.<Object>of("text", 1), List.of(2.5)))
                .schemaProjection(ProviderSchemaProjection.<Basket>builder("test.basket", (basket, config) -> basket)
                        .record(Basket.class)
                        .build())
                .build();
        GeneratorConfig config = GeneratorConfig.builder()
                .seed(42L)
                .install(new ExtensionModule() {
                    @Override
                    public String id() {
                        return "test.basket";
                    }

                    @Override
                    public void configure(ExtensionModuleContext context) {
                        context.registerProvider(descriptor);
                    }
                })
                .build();
        Schema schema = new Schema(config, Map.of("basket", new Field(config).bind("test.basket")));

        // A List<Object> is a List<? super Integer>, so the generated items need not be integers.
        assertEquals("[{\"basket\":{\"anything\":[\"text\",1],\"numbers\":[2.5]}}]\n", schema.toJson(1));
        Map<?, ?> members =
                (Map<?, ?>) property(schema.toJsonSchema(), "basket").get("properties");
        assertEquals(Map.of("type", "array", "items", Map.of()), members.get("anything"));
        // An upper bound still says what the items are.
        assertEquals(Map.of("type", "array", "items", Map.of("type", "number")), members.get("numbers"));
    }

    private static Map<?, ?> property(Map<String, Object> document, String column) {
        return (Map<?, ?>) ((Map<?, ?>) document.get("properties")).get(column);
    }

    public record Basket(List<? super Integer> anything, List<? extends Number> numbers) {}
}
