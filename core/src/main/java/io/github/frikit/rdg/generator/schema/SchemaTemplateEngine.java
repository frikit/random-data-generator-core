/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.schema;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.text.TemplateStringGenerator;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves registry-backed schema templates and payload shells.
 */
final class SchemaTemplateEngine {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([^{}]+?)\\s*}}");
    private static final Pattern FULL_PLACEHOLDER = Pattern.compile("^\\{\\{\\s*([^{}]+?)\\s*}}$");

    private final FieldLookup lookup;
    private final TemplateStringGenerator templateGenerator;

    SchemaTemplateEngine(FieldLookup lookup, GeneratorConfig config) {
        this.lookup = Objects.requireNonNull(lookup, "lookup must not be null");
        this.templateGenerator =
                new TemplateStringGenerator("", Objects.requireNonNull(config, "config must not be null"));
    }

    SchemaValueProvider template(String template) {
        String value = Objects.requireNonNull(template, "template must not be null");
        return SchemaValueProvider.withJsonSchema(
                context -> renderInterpolatedString(value, context), JsonSchemaSupport.string());
    }

    SchemaValueProvider templatePayload(Object template) {
        Objects.requireNonNull(template, "template must not be null");
        return SchemaValueProvider.withJsonSchema(
                context -> renderPayload(template, context), inferPayloadSchema(template));
    }

    private @org.jspecify.annotations.Nullable Object renderPayload(
            @org.jspecify.annotations.Nullable Object template, SchemaContext context) {
        if (template == null) {
            return null;
        }
        if (template instanceof String text) {
            Matcher matcher = FULL_PLACEHOLDER.matcher(text);
            if (matcher.matches()) {
                return lookup.resolve(matcher.group(1)).generate(context);
            }
            return renderInterpolatedString(text, context);
        }
        if (template instanceof Map<?, ?> map) {
            // Each member draws from a stream of its own where the schema has a seed, named as the writers
            // write its key, so its value depends neither on the order of the map nor on its other members.
            MemberStreams streams = new MemberStreams(context);
            Map<Object, Object> resolved = new LinkedHashMap<>(map.size());
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                SchemaContext member = streams.member(MemberStreams.identity(String.valueOf(entry.getKey())));
                resolved.put(entry.getKey(), renderPayload(entry.getValue(), member));
            }
            return resolved;
        }
        if (template instanceof Iterable<?> items) {
            List<Object> resolved = new ArrayList<>();
            for (Object item : items) {
                resolved.add(renderPayload(item, context));
            }
            return resolved;
        }
        if (template.getClass().isArray()) {
            int length = Array.getLength(template);
            @org.jspecify.annotations.Nullable Object[] resolved = new @org.jspecify.annotations.Nullable Object[length];
            for (int i = 0; i < length; i++) {
                resolved[i] = renderPayload(Array.get(template, i), context);
            }
            return resolved;
        }
        return template;
    }

    private Map<String, Object> inferPayloadSchema(@org.jspecify.annotations.Nullable Object template) {
        if (template == null) {
            return JsonSchemaSupport.nullType();
        }
        if (template instanceof String text) {
            Matcher matcher = FULL_PLACEHOLDER.matcher(text);
            if (matcher.matches()) {
                return lookup.resolve(matcher.group(1)).jsonSchema();
            }
            return JsonSchemaSupport.string();
        }
        if (template instanceof Map<?, ?> map) {
            // The payload keeps every key, which the writers write as its text.
            Map<String, List<Map<String, Object>>> members = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                JsonSchemaSupport.member(members, entry.getKey()).add(inferPayloadSchema(entry.getValue()));
            }
            return JsonSchemaSupport.members(members);
        }
        if (template instanceof Iterable<?> items) {
            List<Map<String, Object>> schemas = new ArrayList<>();
            for (Object item : items) {
                schemas.add(inferPayloadSchema(item));
            }
            return JsonSchemaSupport.array(JsonSchemaSupport.union(schemas));
        }
        if (template.getClass().isArray()) {
            int length = Array.getLength(template);
            List<Map<String, Object>> schemas = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                schemas.add(inferPayloadSchema(Array.get(template, i)));
            }
            return JsonSchemaSupport.array(JsonSchemaSupport.union(schemas));
        }
        return JsonSchemaSupport.infer(template);
    }

    private String renderInterpolatedString(String template, SchemaContext context) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder(template.length());
        int cursor = 0;
        while (matcher.find()) {
            appendLiteral(out, template.substring(cursor, matcher.start()), context);
            Object value = lookup.resolve(matcher.group(1)).generate(context);
            out.append(String.valueOf(value));
            cursor = matcher.end();
        }
        appendLiteral(out, template.substring(cursor), context);
        return out.toString();
    }

    /**
     * Writes literal text with its {@code #} and {@code ?} filled in, from the value's named stream where the
     * lookup gives the value a configuration of its own, as it does for its references.
     */
    private void appendLiteral(StringBuilder out, String literal, SchemaContext context) {
        if (!literal.isEmpty()) {
            GeneratorConfig valueConfig = lookup.valueConfig(context);
            TemplateStringGenerator generator =
                    valueConfig == null ? templateGenerator : new TemplateStringGenerator("", valueConfig);
            out.append(generator.bothify(literal));
        }
    }
}
