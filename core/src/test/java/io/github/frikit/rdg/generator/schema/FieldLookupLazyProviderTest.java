/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.DataRegistryContext;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Vocabulary;
import io.github.frikit.rdg.generator.extension.ExtensionModule;
import io.github.frikit.rdg.generator.extension.ExtensionModuleContext;
import io.github.frikit.rdg.generator.location.CityDataProvider;
import io.github.frikit.rdg.generator.provider.ConflictPolicy;
import io.github.frikit.rdg.generator.provider.ProviderDescriptor;
import io.github.frikit.rdg.generator.provider.ProviderSchemaProjection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FieldLookup builds a provider when a reference of it is first resolved")
class FieldLookupLazyProviderTest {

    private static final SchemaContext CONTEXT = new SchemaContext(Locale.US, new Random(1L), 0);

    @Test
    @DisplayName("a schema of constants needs no locale data")
    void constantOnlySchemaNeedsNoLocaleData() {
        GeneratorConfig config = GeneratorConfig.builder()
                .seed(42L)
                .registryContext(DataRegistryContext.builder().isolated().build())
                .build();
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("id", Map.of("type", "integer", "const", 7));
        properties.put("count", Map.of("type", "integer", "minimum", 3, "maximum", 3));

        // Building the lookup built every built-in provider, the first-name one among them, which failed here.
        assertEquals(
                List.of(Map.of("id", 7, "count", 3)),
                SchemaParser.fromJsonSchema(Map.of("type", "object", "properties", properties), config)
                        .nextRecords(1));

        Field field = new Field(config);
        Map<String, SchemaValueProvider> columns = new LinkedHashMap<>();
        columns.put("constant", field.constant("fixed"));
        columns.put("list", field.list(field.constant(1), 2, 2));
        assertEquals(Map.of("constant", "fixed", "list", List.of(1, 1)), new Schema(config, columns).nextRecord());

        // The references are all known, and one whose data is missing fails when it is bound.
        assertTrue(field.supportedReferences().contains("person.first_name"));
        UnsupportedOperationException error =
                assertThrows(UnsupportedOperationException.class, () -> field.bind("person.first_name"));
        assertTrue(error.getMessage().contains("Locale en_US is not supported"), error.getMessage());
        assertThrows(
                UnsupportedOperationException.class, () -> field.template(Map.of("name", "{{person.first_name}}")));
    }

    @Test
    @DisplayName("a registry with one vocabulary serves the references that read it")
    void oneVocabularyServesItsReferences() {
        GeneratorConfig config = GeneratorConfig.builder()
                .seed(42L)
                .registryContext(DataRegistryContext.builder()
                        .isolated()
                        .register(Vocabulary.CITY, new CityDataProvider() {
                            @Override
                            public Locale getLocale() {
                                return Locale.US;
                            }

                            @Override
                            public String[] getCities() {
                                return new String[] {"Testville"};
                            }
                        })
                        .build())
                .build();
        Field field = new Field(config);

        assertEquals(
                List.of(Map.of("city", "Testville"), Map.of("city", "Testville")),
                new Schema(config, Map.of("city", field.bind("address.city"))).nextRecords(2));
        assertThrows(UnsupportedOperationException.class, () -> field.bind("person.first_name"));
    }

    @Test
    @DisplayName("only the providers of resolved references take a source from a random factory")
    void onlyResolvedProvidersAreBuilt() {
        AtomicInteger sources = new AtomicInteger();
        GeneratorConfig config = GeneratorConfig.builder()
                .randomFactory(() -> new Random(sources.incrementAndGet()))
                .build();
        FieldLookup lookup = new FieldLookup(config);

        // Knowing a reference, its aliases and its metadata builds nothing.
        assertTrue(lookup.has("person.first_name"));
        assertTrue(lookup.supportedReferences().contains("address.city"));
        assertEquals("address.city", lookup.aliases().get("city"));
        assertEquals(0, sources.get());

        SchemaValueProvider city = lookup.resolve("address.city");
        int built = sources.get();
        assertTrue(built > 0);
        assertTrue(city.generate(CONTEXT) instanceof String);
        // The provider is built once, for the reference and its aliases.
        assertSame(city, lookup.resolve("city"));
        lookup.resolve("address.city").generate(CONTEXT);
        assertEquals(built, sources.get());

        // Another reference builds its own, and one that is replaced builds none.
        lookup.register("person.first_name", context -> "replaced", ConflictPolicy.REPLACE);
        assertEquals("replaced", lookup.resolve("person.first_name").generate(CONTEXT));
        assertEquals(built, sources.get());
        lookup.resolve("person.last_name");
        assertTrue(sources.get() > built);
    }

    @Test
    @DisplayName("a module's provider is built when its reference is first resolved, and its failure fails that call")
    void moduleProviderIsBuiltOnFirstResolve() {
        AtomicInteger built = new AtomicInteger();
        ProviderDescriptor<Tracker> tracker = ProviderDescriptor.builder("test.tracker", Tracker.class, config -> {
                    built.incrementAndGet();
                    return new Tracker("TRK-1");
                })
                .schemaProjection(ProviderSchemaProjection.<Tracker>builder(
                                "test.tracking_code", (provider, config) -> provider.code())
                        .aliases("tracking_code")
                        .build())
                .build();
        ProviderDescriptor<Tracker> broken = ProviderDescriptor.builder("test.broken", Tracker.class, config -> {
                    throw new IllegalStateException("no tracker");
                })
                .schemaProjection(ProviderSchemaProjection.<Tracker>builder(
                                "test.broken_code", (provider, config) -> provider.code())
                        .build())
                .build();
        GeneratorConfig config = GeneratorConfig.builder()
                .seed(42L)
                .install(new ExtensionModule() {
                    @Override
                    public String id() {
                        return "test.tracking";
                    }

                    @Override
                    public void configure(ExtensionModuleContext context) {
                        context.registerProvider(tracker);
                        context.registerProvider(broken);
                    }
                })
                .build();

        Field field = new Field(config);
        assertEquals(0, built.get());
        assertTrue(field.supportedReferences().contains("test.broken_code"));

        SchemaValueProvider code = field.bind("tracking_code");
        assertEquals(1, built.get());
        field.bind("test.tracking_code");
        assertEquals(1, built.get());
        assertEquals("TRK-1", code.generate(CONTEXT));
        assertEquals(
                "no tracker",
                assertThrows(IllegalStateException.class, () -> field.bind("test.broken_code"))
                        .getMessage());
    }

    private record Tracker(String code) {}
}
