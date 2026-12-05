/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.schema;

import io.github.frikit.rdg.generator.DataRegistryContext;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.provider.ConflictPolicy;
import io.github.frikit.rdg.generator.provider.ProviderCatalog;
import io.github.frikit.rdg.generator.provider.ProviderDescriptor;
import io.github.frikit.rdg.generator.provider.ProviderFactory;
import io.github.frikit.rdg.generator.provider.ProviderSafetyMetadata;
import io.github.frikit.rdg.generator.provider.ProviderSchemaProjection;
import io.github.frikit.rdg.internal.ConfigAccess;
import io.github.frikit.rdg.internal.Reseeding;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Resolves string field references to concrete value providers.
 *
 * <p>In a {@link Schema} with a seeded configuration, which gives each value a stream named by its record
 * index and column, with or without a portable recipe, a built-in reference, and one that
 * {@code registerProvider} adds, make their generator for each value, seeded from that stream, so a column's
 * values do not depend on other columns.
 * Elsewhere, and for a lookup whose configuration uses a caller-owned, factory-made, or secure random
 * source, each reference draws from one generator, in sequence.
 *
 * <p>A lookup knows every built-in reference and every reference of an installed module, but builds the
 * provider behind one only when {@link #resolve(String)} first gives a reference of it, so a lookup needs
 * the locale data of the references it gives and of no other. A provider that cannot be built, such as one
 * whose locale has no data in the configuration's registry context, fails that call.
 */
public final class FieldLookup {

    private final GeneratorConfig config;
    private final Map<String, SchemaValueProvider> providers = new LinkedHashMap<>();
    private final Map<String, String> aliases = new LinkedHashMap<>();

    /** The descriptor behind each canonical reference that one backs, and whether it is a built-in. */
    private final Map<String, Backing<?>> backings = new HashMap<>();

    /** The providers of the descriptors whose references have been resolved, each built on the first. */
    private final Map<ProviderDescriptor<?>, Shared<?>> shared = new ConcurrentHashMap<>();

    /** Whether a value may take a seed of its own, which a caller-owned, factory-made, or secure source may not. */
    private final boolean seedsValues;

    /**
     * Whether this lookup's configuration has modules, whose resolution a value's configuration repeats, so
     * that it is built and not copied.
     */
    private final boolean hasModules;

    /**
     * A builder of this lookup's configuration for each thread, which only ever changes its seed, so that a
     * value's configuration with modules costs the copy that {@code build()} makes and not a new builder's
     * copy as well.
     */
    private final ThreadLocal<GeneratorConfig.Builder> valueBuilders;

    /**
     * Creates a lookup with generators initialized from the provided config.
     *
     * @param config generator config used for locale/seed propagation
     */
    public FieldLookup(GeneratorConfig config) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.seedsValues =
                config.getRandom().isEmpty() && config.getRandomFactory().isEmpty() && !config.isSecureRandom();
        this.hasModules =
                !ConfigAccess.getExtensionRegistry(config).getModuleIds().isEmpty();
        this.valueBuilders = ThreadLocal.withInitial(config::toBuilder);
        registerBuiltIns();
        registerExtensions();
    }

    /**
     * The configuration for one value: in a schema with a seed, which gives each value a stream named by
     * its record and column, this lookup's configuration seeded from that stream, so that the value
     * depends on nothing else; otherwise null, and a shared generator gives the value in its own sequence.
     * Without modules it is the copy that a child stream's configuration is, equal to the build.
     */
    @org.jspecify.annotations.Nullable GeneratorConfig valueConfig(SchemaContext context) {
        if (!seedsValues || !(context.random() instanceof Schema.FieldStream stream)) {
            return null;
        }
        long seed = stream.nextLong();
        return hasModules ? valueBuilders.get().seed(seed).build() : ConfigAccess.withSeed(config, seed);
    }

    private static String normalize(String reference) {
        Objects.requireNonNull(reference, "reference must not be null");
        String key = reference.trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) {
            throw new IllegalArgumentException("reference must not be blank");
        }
        return key;
    }

    /**
     * Registers a schema reference using {@link ConflictPolicy#FAIL}.
     *
     * @param reference schema token reference
     * @param provider  value provider
     */
    public void register(String reference, SchemaValueProvider provider) {
        register(reference, provider, ConflictPolicy.FAIL);
    }

    /**
     * Registers a schema reference.
     *
     * @param reference schema token reference
     * @param provider  value provider
     * @param policy    conflict policy
     */
    public void register(String reference, SchemaValueProvider provider, ConflictPolicy policy) {
        String key = normalize(reference);
        SchemaValueProvider value = Objects.requireNonNull(provider, "provider must not be null");
        ConflictPolicy conflictPolicy = Objects.requireNonNull(policy, "policy must not be null");
        if ((providers.containsKey(key) || aliases.containsKey(key)) && conflictPolicy == ConflictPolicy.FAIL) {
            throw new IllegalArgumentException("Field reference already registered: " + key);
        }
        aliases.remove(key);
        backings.remove(key);
        providers.put(key, value);
    }

    /**
     * Registers a schema reference backed by a provider factory.
     *
     * @param reference      schema token reference
     * @param factory        provider factory
     * @param providerType   expected provider type
     * @param valueExtractor extractor invoked on the provider instance
     * @param <T>            provider type
     */
    public <T> void registerProvider(
            String reference, ProviderFactory factory, Class<T> providerType, Function<? super T, ?> valueExtractor) {
        registerProvider(reference, factory, providerType, valueExtractor, ConflictPolicy.FAIL);
    }

    /**
     * Registers a schema reference backed by a provider factory.
     *
     * @param reference      schema token reference
     * @param factory        provider factory
     * @param providerType   expected provider type
     * @param valueExtractor extractor invoked on the provider instance
     * @param policy         conflict policy
     * @param <T>            provider type
     */
    public <T> void registerProvider(
            String reference,
            ProviderFactory factory,
            Class<T> providerType,
            Function<? super T, ?> valueExtractor,
            ConflictPolicy policy) {
        registerProvider(reference, factory, providerType, valueExtractor, JsonSchemaSupport.any(), policy);
    }

    /**
     * Registers a schema reference backed by a provider factory with explicit JSON Schema metadata.
     *
     * @param reference      schema token reference
     * @param factory        provider factory
     * @param providerType   expected provider type
     * @param valueExtractor extractor invoked on the provider instance
     * @param jsonSchema     JSON Schema fragment for extracted values
     * @param <T>            provider type
     */
    public <T> void registerProvider(
            String reference,
            ProviderFactory factory,
            Class<T> providerType,
            Function<? super T, ?> valueExtractor,
            Map<String, ?> jsonSchema) {
        registerProvider(reference, factory, providerType, valueExtractor, jsonSchema, ConflictPolicy.FAIL);
    }

    /**
     * Registers a schema reference backed by a provider factory with explicit JSON Schema metadata.
     *
     * @param reference      schema token reference
     * @param factory        provider factory
     * @param providerType   expected provider type
     * @param valueExtractor extractor invoked on the provider instance
     * @param jsonSchema     JSON Schema fragment for extracted values
     * @param policy         conflict policy
     * @param <T>            provider type
     */
    public <T> void registerProvider(
            String reference,
            ProviderFactory factory,
            Class<T> providerType,
            Function<? super T, ?> valueExtractor,
            Map<String, ?> jsonSchema,
            ConflictPolicy policy) {
        String key = normalize(reference);
        ProviderFactory providerFactory = Objects.requireNonNull(factory, "factory must not be null");
        Class<T> expectedType = Objects.requireNonNull(providerType, "providerType must not be null");
        Function<? super T, ?> extractor = Objects.requireNonNull(valueExtractor, "valueExtractor must not be null");
        Map<String, ?> schema = Objects.requireNonNull(jsonSchema, "jsonSchema must not be null");
        ConflictPolicy conflictPolicy = Objects.requireNonNull(policy, "policy must not be null");
        if ((providers.containsKey(key) || aliases.containsKey(key)) && conflictPolicy == ConflictPolicy.FAIL) {
            throw new IllegalArgumentException("Field reference already registered: " + key);
        }
        T typedProvider = provider(providerFactory, expectedType, reference, config);
        register(
                key,
                ctx -> {
                    GeneratorConfig valueConfig = valueConfig(ctx);
                    return extractor.apply(
                            valueConfig == null
                                    ? typedProvider
                                    : provider(providerFactory, expectedType, reference, valueConfig));
                },
                schema,
                conflictPolicy);
    }

    private static <T> T provider(
            ProviderFactory factory, Class<T> providerType, String reference, GeneratorConfig config) {
        Object provider = Objects.requireNonNull(factory.create(config), "provider factory must not return null");
        if (!providerType.isInstance(provider)) {
            throw new IllegalArgumentException("Provider for reference '" + reference + "' is "
                    + provider.getClass().getName() + ", not " + providerType.getName());
        }
        return providerType.cast(provider);
    }

    /**
     * Registers a schema reference alias using {@link ConflictPolicy#FAIL}.
     *
     * @param alias           alias token
     * @param targetReference canonical target reference
     */
    public void registerAlias(String alias, String targetReference) {
        registerAlias(alias, targetReference, ConflictPolicy.FAIL);
    }

    /**
     * Registers a schema reference alias.
     *
     * @param alias           alias token
     * @param targetReference canonical target reference
     * @param policy          conflict policy
     */
    public void registerAlias(String alias, String targetReference, ConflictPolicy policy) {
        String aliasKey = normalize(alias);
        String targetKey = normalize(targetReference);
        ConflictPolicy conflictPolicy = Objects.requireNonNull(policy, "policy must not be null");
        if (!providers.containsKey(targetKey)) {
            throw new IllegalArgumentException("Target field reference is not registered: " + targetKey);
        }
        if (providers.containsKey(aliasKey) && !aliasKey.equals(targetKey)) {
            throw new IllegalArgumentException("Alias conflicts with canonical field reference: " + aliasKey);
        }
        if (aliases.containsKey(aliasKey) && conflictPolicy == ConflictPolicy.FAIL) {
            throw new IllegalArgumentException("Field alias already registered: " + aliasKey);
        }
        aliases.put(aliasKey, targetKey);
    }

    /**
     * Checks whether a canonical reference or alias is registered.
     *
     * @param reference reference or alias
     * @return true if supported
     */
    public boolean has(String reference) {
        String key = normalize(reference);
        return providers.containsKey(key) || aliases.containsKey(key);
    }

    /**
     * Resolves a string reference to a provider.
     *
     * <p>The provider behind a built-in reference, or behind a module's, is built when a reference of it is
     * first resolved, so this call fails where that provider cannot be built, such as for a locale without
     * data in the configuration's registry context.
     *
     * @param reference field reference
     * @return resolved value provider
     */
    public SchemaValueProvider resolve(String reference) {
        String canonical = resolveName(reference);
        SchemaValueProvider provider = providers.get(canonical);
        if (provider == null) {
            throw new IllegalArgumentException(
                    "Unknown field reference '" + reference + "'. Supported references: " + supportedReferences());
        }
        Backing<?> backing = backings.get(canonical);
        if (backing != null) {
            shared(backing);
        }
        return provider;
    }

    /**
     * Returns supported string references.
     *
     * @return immutable reference set
     */
    public Set<String> supportedReferences() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(providers.keySet()));
    }

    /**
     * Returns the current alias mapping.
     *
     * @return immutable alias map (alias -&gt; canonical reference)
     */
    public Map<String, String> aliases() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(aliases));
    }

    /**
     * Returns the generator config used by this lookup.
     *
     * @return generator config
     */
    public GeneratorConfig getConfig() {
        return config;
    }

    private String resolveName(String reference) {
        String key = normalize(reference);
        if (providers.containsKey(key)) {
            return key;
        }
        String canonical = aliases.get(key);
        if (canonical == null) {
            throw new IllegalArgumentException("Unknown field reference '" + reference + "'. Supported references: "
                    + supportedReferences() + ", aliases: " + aliases.keySet());
        }
        return canonical;
    }

    private void register(
            String reference, SchemaValueProvider provider, Map<String, ?> jsonSchema, ConflictPolicy policy) {
        register(reference, SchemaValueProvider.withJsonSchema(provider, jsonSchema), policy);
    }

    private void registerBuiltInDescriptor(ProviderDescriptor<?> descriptor) {
        registerDescriptorTyped(descriptor, ConflictPolicy.REPLACE, true);
    }

    private void registerExtensionDescriptor(ProviderDescriptor<?> descriptor) {
        registerDescriptorTyped(descriptor, ConflictPolicy.FAIL, false);
    }

    private <T> void registerDescriptorTyped(ProviderDescriptor<T> descriptor, ConflictPolicy policy, boolean builtIn) {
        Backing<T> backing = new Backing<>(descriptor, builtIn);
        for (ProviderSchemaProjection<T> projection : descriptor.getSchemaProjections()) {
            register(
                    projection.getReference(),
                    context -> {
                        Shared<T> built = shared(backing);
                        ReseededProviders<T> reseeded = built.reseeded();
                        if (reseeded == null) {
                            GeneratorConfig valueConfig = valueConfig(context);
                            return valueConfig == null
                                    ? projection.extract(built.provider(), config)
                                    : projection.extract(descriptor.create(valueConfig), valueConfig);
                        }
                        return context.random() instanceof Schema.FieldStream stream
                                ? projection.extract(reseeded.reseededTo(stream.nextLong()), config)
                                : projection.extract(built.provider(), config);
                    },
                    jsonSchemaFor(projection),
                    policy);
            backings.put(normalize(projection.getReference()), backing);
            for (String alias : projection.getAliases()) {
                registerAlias(alias, projection.getReference(), policy);
            }
        }
    }

    /** A descriptor whose projections back references of this lookup, and whether it is a built-in. */
    private record Backing<T>(ProviderDescriptor<T> descriptor, boolean builtIn) {}

    /**
     * A descriptor's provider for the values that take no seed of their own, and its reseeded generators
     * where it has them: see {@link #reseededProviders}.
     */
    private record Shared<T>(
            T provider, @org.jspecify.annotations.Nullable ReseededProviders<T> reseeded) {}

    /**
     * The provider that the references of one descriptor share, built when the first of them is resolved and
     * kept from then on. Building one resolves no reference, so this never reenters the map.
     */
    @SuppressWarnings("unchecked")
    private <T> Shared<T> shared(Backing<T> backing) {
        return (Shared<T>) shared.computeIfAbsent(backing.descriptor(), descriptor -> {
            T provider = backing.descriptor().create(config);
            return new Shared<>(provider, reseededProviders(backing.descriptor(), provider, backing.builtIn()));
        });
    }

    /**
     * The generators of a built-in descriptor for each thread, reseeded for each value, when its class's reseed
     * leaves it as a new build with that seed would be and this lookup may use it; otherwise null, and each
     * value builds its generator. A reseeded generator gives what a build for each value gives, and its
     * projections read only the configuration's locale, which each value's configuration shares with this
     * lookup's. A value takes no seed of its own from a caller-owned, factory-made or secure source. Each
     * value's build resolves modules again, which a reseed would skip, so a configuration with modules keeps
     * building; so does one with a registry context of its own, whose providers may give a later build other
     * data. A provider that {@code registerProvider} adds, or a module's descriptor, is not a built-in.
     */
    private <T> @org.jspecify.annotations.Nullable ReseededProviders<T> reseededProviders(
            ProviderDescriptor<T> descriptor, T provider, boolean builtIn) {
        if (!builtIn
                || !seedsValues
                || hasModules
                || config.getRegistryContext() != DataRegistryContext.globalDefault()) {
            return null;
        }
        Reseeding.Reseeder<T> reseeder = Reseeding.reseederOf(provider);
        return reseeder == null ? null : new ReseededProviders<>(descriptor, config, reseeder);
    }

    /** One generator of a descriptor for each thread, which each value reseeds. */
    private static final class ReseededProviders<T> {

        private final Reseeding.Reseeder<T> reseeder;
        private final ThreadLocal<T> providers;

        ReseededProviders(ProviderDescriptor<T> descriptor, GeneratorConfig config, Reseeding.Reseeder<T> reseeder) {
            this.reseeder = reseeder;
            this.providers = ThreadLocal.withInitial(() -> descriptor.create(ConfigAccess.withSeed(config, 0L)));
        }

        T reseededTo(long seed) {
            T provider = providers.get();
            reseeder.reseed(provider, seed);
            return provider;
        }
    }

    private Map<String, ?> jsonSchemaFor(ProviderSchemaProjection<?> projection) {
        Map<String, Object> schema;
        if (projection.getRecordType().isPresent()) {
            schema = JsonSchemaSupport.record(
                    projection.getRecordType().orElseThrow(), projection.getNullableComponents());
        } else if (projection.isInteger()) {
            schema = JsonSchemaSupport.integer();
        } else {
            schema = projection.getFormat().map(JsonSchemaSupport::stringFormat).orElseGet(JsonSchemaSupport::string);
        }
        return withSafetyMetadata(schema, projection.getSafetyMetadata());
    }

    private Map<String, Object> withSafetyMetadata(Map<String, Object> schema, ProviderSafetyMetadata metadata) {
        if (metadata.isUnclassified()) {
            return schema;
        }
        Map<String, Object> safety = new LinkedHashMap<>();
        safety.put("formatValidity", metadata.formatValidity().name());
        safety.put("checksumValidity", metadata.checksumValidity().name());
        safety.put("semanticPlausibility", metadata.semanticPlausibility().name());
        safety.put("testSafety", metadata.testSafety().name());
        metadata.safetyPolicy().ifPresent(safetyPolicy -> {
            // In one order on every run, as the other members are, so that an exported document is stable.
            Map<String, Object> policy = new LinkedHashMap<>();
            policy.put("setting", safetyPolicy.getSetting());
            policy.put("selected", safetyPolicy.selectedValue(config));
            safety.put("policy", Collections.unmodifiableMap(policy));
        });
        Map<String, Object> extended = new LinkedHashMap<>(schema);
        extended.put("x-rdg-safety", Collections.unmodifiableMap(safety));
        return Collections.unmodifiableMap(extended);
    }

    private void registerBuiltIns() {
        for (ProviderDescriptor<?> descriptor : ProviderCatalog.schemaBuiltIns()) {
            registerBuiltInDescriptor(descriptor);
        }
    }

    private void registerExtensions() {
        for (ProviderDescriptor<?> descriptor :
                ConfigAccess.getExtensionRegistry(config).getProviderDescriptors()) {
            registerExtensionDescriptor(descriptor);
        }
    }
}
