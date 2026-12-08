---
layout: page
title: Jackson Integration
permalink: /guides/jackson-integration/
---

# Jackson Integration

Use `random-data-generator-jackson` when you want Jackson to understand random-data-generator schema definitions.

## Jackson 3

`random-data-generator-jackson` is built for **Jackson 3** (`tools.jackson.core:jackson-databind`, packages
`tools.jackson.*`) and brings `jackson-databind` 3 transitively. Jackson 3 has no annotations module
of its own: it uses the Jackson 2.x `com.fasterxml.jackson.core:jackson-annotations` (package
`com.fasterxml.jackson.annotation`), and `jackson-databind` brings the matching version, `2.23` for
Jackson 3.3. Leave that version to Jackson. The artifact's `3.0-rc` versions are pre-releases that
Jackson 3 does not use, although Maven Central lists `3.0-rc5` as its latest release.

`RdgJacksonModule` is a Jackson 3 module. It cannot be registered with a Jackson 2
(`com.fasterxml.jackson.databind`) `ObjectMapper`. On Jackson 2, register a serializer of your own that writes
`schema.toJsonSchema()`.

When Spring Boot 4 auto-configures Jackson, it builds a Jackson 3 `JsonMapper` and registers every
`JacksonModule` bean with it, so a `RdgJacksonModule` bean is enough there; see
[Spring Boot Starter]({{ '/guides/spring-boot-starter/' | relative_url }}#jackson-version).

## Dependency

`random-data-generator-jackson` comes from [random-data-generator-java](https://github.com/frikit/random-data-generator-java); the [Java page]({{ '/java/' | relative_url }}) names its version, which
the snippets below call `rdgJavaVersion`.

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    implementation("io.github.frikit:random-data-generator-core:0.1.0")
    implementation("io.github.frikit:random-data-generator-jackson:$rdgJavaVersion")
}
```

## Configure A JsonMapper

Jackson 3 mappers are immutable, so add the module while the mapper is built:

```java
import io.github.frikit.rdg.jackson.RdgJacksonModule;
import tools.jackson.databind.json.JsonMapper;

JsonMapper mapper = JsonMapper.builder()
        .addModule(new RdgJacksonModule())
        .build();
```

`RdgJackson.configure(builder)` adds the module to any Jackson 3 mapper builder and returns the
same builder, and `RdgJackson.newJsonMapper()` is the shortest setup path:

```java
import io.github.frikit.rdg.jackson.RdgJackson;

JsonMapper configured = RdgJackson.configure(JsonMapper.builder()).build();
JsonMapper mapper = RdgJackson.newJsonMapper();
```

Jackson 3 methods throw the unchecked `tools.jackson.core.JacksonException`, so serializing needs no
`try`/`catch`.

## Serialize A Schema As JSON Schema

```java
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.schema.Field;
import io.github.frikit.rdg.generator.schema.Schema;
import io.github.frikit.rdg.generator.schema.SchemaValueProvider;
import io.github.frikit.rdg.jackson.RdgJackson;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

GeneratorConfig cfg = GeneratorConfig.builder()
        .locale(Locale.US)
        .seed(42L)
        .build();

Field field = new Field(cfg);
Map<String, SchemaValueProvider> fields = new LinkedHashMap<>();
fields.put("order", field.bind("commerce.order_info"));
fields.put("company", field.bind("company.info"));
fields.put("payment", field.bind("finance.payment_info"));

Schema schema = new Schema(cfg, fields);
JsonMapper mapper = RdgJackson.newJsonMapper();

JsonNode jsonSchema = mapper.valueToTree(schema);
String type = jsonSchema.path("properties").path("order").path("type").asString(); // "object"
```

Serializing a `Schema` is side-effect free: it reads provider JSON Schema metadata and does not
advance seeded row generation.

### The document is written whole

The module writes the document of `schema.toJsonSchema()` whole, whatever the mapper is configured with. An
inclusion rule such as `JsonInclude.Include.NON_EMPTY` or `NON_NULL`, set as the mapper's default or for a type,
and the tree settings `SerializationFeature.WRITE_EMPTY_JSON_ARRAYS` and `JsonNodeFeature.WRITE_NULL_PROPERTIES`
apply to the mapper's other values and drop no member of the document, so a property that its `required` list
names is always in its `properties`. To do this, the module writes the document with a mapper of its own that
has Jackson's defaults. The serializers, modules and other settings of your mapper therefore do not apply
inside the document either: a value in a provider's metadata, such as a `LocalDate` in its `examples`, is
written as a mapper with Jackson's defaults writes it, even when your mapper has a serializer of its own for
that type. Only `SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS` is followed, which writes the members of each
object of the document in key order. The document goes to your mapper's generator, so the output format and
the generator's settings, such as indentation, stay yours.

### Written, not read

The module writes a `Schema` and does not read one: it has no deserializer, and
`mapper.readValue(json, Schema.class)` fails. The JSON Schema describes the shape of a row, the names and JSON
types of its fields, and carries neither the providers nor the configuration of the `Schema`. It is therefore
no way to save a `Schema` and load it again: a schema built from the written document generates other values
for the same seed. To repeat the data, keep the code that builds the `Schema`, and its seed.

## Serialize Generated Rows

Generated rows are ordinary maps, `Map<String, @Nullable Object>`, whose value is `null` where its
provider returns `null`. Composite provider outputs are Java records, so Jackson serializes them as
nested objects:

```java
Map<String, @Nullable Object> row = schema.nextRecord();

JsonNode rowJson = mapper.valueToTree(row);
String orderNumber = rowJson.path("order").path("orderNumber").asString();
String companyName = rowJson.path("company").path("name").asString();
String orderedOn = rowJson.path("order").path("orderedOn").asString(); // ISO-8601 date text
```

By default, Jackson 3 serializes `java.time` values, such as an order's `orderedOn` date, as ISO-8601
text without an extra module, and writes a `java.util.Date` as ISO-8601 text rather than epoch
milliseconds. It lists a class's properties in alphabetical order, while a record keeps the order of
its components.

For non-Jackson exports, `Schema` also preserves composite records as structured data:

```java
String jsonl = schema.toJsonLines(10);
String csv = schema.toCsv(10);
String xml = schema.toXml(10);
String sql = schema.toSqlInserts("public.orders", 10);
Map<String, Object> jsonSchemaMap = schema.toJsonSchema();
```
