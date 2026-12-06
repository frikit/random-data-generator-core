/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator;

import io.github.frikit.rdg.generator.extension.ExtensionModule;
import io.github.frikit.rdg.generator.failure.GenerationFailureListener;
import io.github.frikit.rdg.generator.finance.BankingSafetyPolicy;
import io.github.frikit.rdg.generator.finance.CryptoAddressSafetyPolicy;
import io.github.frikit.rdg.generator.finance.PaymentCardSafetyPolicy;
import io.github.frikit.rdg.generator.finance.SecuritiesIdentifierSafetyPolicy;
import io.github.frikit.rdg.generator.location.PhoneNumberSafetyPolicy;
import io.github.frikit.rdg.generator.network.NetworkSafetyPolicy;
import io.github.frikit.rdg.generator.object.ObjectConstructionPolicy;
import io.github.frikit.rdg.generator.object.ObjectGenerationSemanticMode;
import io.github.frikit.rdg.generator.object.SemanticFieldRegistry;
import io.github.frikit.rdg.generator.report.GenerationReportListener;
import io.github.frikit.rdg.generator.user.IdentityDocumentSafetyPolicy;
import io.github.frikit.rdg.generator.user.nationalid.NationalIdSafetyPolicy;
import io.github.frikit.rdg.internal.ConfigAccess;
import io.github.frikit.rdg.internal.ExtensionRegistry;
import io.github.frikit.rdg.internal.StreamSeeds;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Configuration whose value fields are immutable after construction.
 *
 * <p>A caller-owned {@link Random} and a caller-supplied random factory are retained by
 * reference. Their state, lifecycle, and thread-safety remain the caller's responsibility.
 * Object generators, contextual generators, predicates, listeners, and other callbacks are also
 * retained by reference and are never invoked while configuration is copied or built. An installed
 * {@link ExtensionModule} is the exception: its {@code configure} method runs when the configuration
 * that installs it is built. A copy with the same modules, which is what {@link #toBuilder()} builds
 * unless another module is installed on it, and what {@link #forChildStream(String)} and
 * {@link #snapshotClock()} return, keeps what the modules contributed and does not run them again.
 * Arrays and collections supplied to builder methods are normalized and copied before they become part
 * of a built configuration.
 *
 * <p>Obtain an instance via the fluent {@link Builder}:
 * <pre>{@code
 *   GeneratorConfig config = GeneratorConfig.builder()
 *       .seed(42L)
 *       .charset(StandardCharsets.UTF_8)
 *       .stringLength(8, 32)
 *       .locale(Locale.GERMANY)
 *       .build();
 * }</pre>
 * <p>
 * or use {@link #defaults()} for a zero-configuration instance.
 */
public final class GeneratorConfig {

    /**
     * Stable algorithm ID used to derive {@code long} seeds from string seeds: FNV-1a 64 over the text's UTF-8
     * bytes, finished by the SplitMix64 finalizer.
     */
    public static final String STRING_SEED_DERIVATION = "fnv1a64-splitmix64-v1";

    public static final int DEFAULT_OBJECT_MAX_DEPTH = 5;
    private static final int DEFAULT_OBJECT_UNIQUENESS_ATTEMPTS = 256;

    private static final GenerationFailureListener NO_FAILURE_LISTENER = diagnostic -> {};

    static {
        ConfigAccess.install(new ConfigAccess.Access() {
            @Override
            public GeneratorConfig withSeed(GeneratorConfig config, long seed) {
                return withSeedCopy(config, seed);
            }

            @Override
            public boolean isRestoredFromRecipe(GeneratorConfig config) {
                return config.isRestoredFromRecipe();
            }

            @Override
            public Optional<Generator<?>> getObjectTypeOverride(GeneratorConfig config, Class<?> type) {
                return config.getObjectTypeOverride(type);
            }

            @Override
            public Optional<Generator<?>> getObjectFieldOverride(
                    GeneratorConfig config, Class<?> ownerType, String fieldName) {
                return config.getObjectFieldOverride(ownerType, fieldName);
            }

            @Override
            public Optional<ContextualGenerator<?>> getObjectContextualTypeOverride(
                    GeneratorConfig config, Class<?> type) {
                return config.getObjectContextualTypeOverride(type);
            }

            @Override
            public Optional<ContextualGenerator<?>> getObjectContextualFieldOverride(
                    GeneratorConfig config, Class<?> ownerType, String fieldName) {
                return config.getObjectContextualFieldOverride(ownerType, fieldName);
            }

            @Override
            public Set<String> getObjectByNameOverrideNames(GeneratorConfig config, Class<?> ownerType) {
                return config.getObjectByNameOverrideNames(ownerType);
            }

            @Override
            public Optional<Generator<?>> getObjectFieldPredicateOverride(GeneratorConfig config, Field field) {
                return config.getObjectFieldPredicateOverride(field);
            }

            @Override
            public Optional<ContextualGenerator<?>> getObjectContextualFieldPredicateOverride(
                    GeneratorConfig config, Field field) {
                return config.getObjectContextualFieldPredicateOverride(field);
            }

            @Override
            public boolean shouldObjectExclude(GeneratorConfig config, Field field) {
                return config.shouldObjectExclude(field);
            }

            @Override
            public boolean isObjectFieldNameExcluded(GeneratorConfig config, String name) {
                return config.isObjectFieldNameExcluded(name);
            }

            @Override
            public ExtensionRegistry getExtensionRegistry(GeneratorConfig config) {
                return config.getExtensionRegistry();
            }
        });
    }

    private final OptionalLong seed;
    private final Optional<String> stringSeed;
    private final Charset charset;
    private final int minStringLength;
    private final int maxStringLength;
    private final int minCollectionSize;
    private final int maxCollectionSize;
    private final int objectMaxDepth;
    private final boolean objectOverrideDefaultInitialization;
    private final ObjectConstructionPolicy objectConstructionPolicy;
    private final boolean objectIgnoreErrors;
    private final GenerationFailureListener generationFailureListener;
    private final @Nullable GenerationReportListener generationReportListener;
    private final boolean generationReportParentsFirst;
    private final boolean restoredFromRecipe;
    private final @Nullable LocalDate objectDateMin;
    private final @Nullable LocalDate objectDateMax;
    private final ObjectGenerationSemanticMode objectSemanticMode;
    private final SemanticFieldRegistry objectSemanticRegistry;
    private final double objectNullProbability;
    private final double objectOptionalEmptyProbability;
    private final Set<String> objectUniqueFieldNames;
    private final Set<String> objectRequestedUniqueFieldNames;
    private final int objectUniquenessMaxAttempts;
    private final Map<Class<?>, Generator<?>> objectTypeOverrides;
    private final Map<ObjectFieldKey, Generator<?>> objectFieldOverrides;
    private final Map<Class<?>, ContextualGenerator<?>> objectContextualTypeOverrides;
    private final Map<ObjectFieldKey, ContextualGenerator<?>> objectContextualFieldOverrides;
    private final List<FieldGeneratorOverride> objectPredicateFieldOverrides;
    private final List<ContextualFieldGeneratorOverride> objectContextualPredicateFieldOverrides;
    private final List<Predicate<Field>> objectExclusionPredicates;
    private final java.util.Set<String> objectExcludedFieldNames;
    private final List<Predicate<Class<?>>> objectTypeExclusionPredicates;
    private final Map<Class<?>, Class<?>> objectSubtypes;
    private final Locale locale;
    private final @Nullable Random random;
    private final @Nullable Supplier<Random> randomFactory;
    private final DataRegistryContext registryContext;
    private final Clock clock;
    private final boolean secureRandom;
    private final String generationProfile;
    private final PaymentCardSafetyPolicy paymentCardSafetyPolicy;
    private final BankingSafetyPolicy bankingSafetyPolicy;
    private final BusinessTaxIdentifierSafetyPolicy businessTaxIdentifierSafetyPolicy;
    private final CryptoAddressSafetyPolicy cryptoAddressSafetyPolicy;
    private final SecuritiesIdentifierSafetyPolicy securitiesIdentifierSafetyPolicy;
    private final PhoneNumberSafetyPolicy phoneNumberSafetyPolicy;
    private final NationalIdSafetyPolicy nationalIdSafetyPolicy;
    private final IdentityDocumentSafetyPolicy identityDocumentSafetyPolicy;
    private final EmailDomainPolicy emailDomainPolicy;
    private final NetworkSafetyPolicy networkSafetyPolicy;
    private final String providerDatasetVersion;
    private final List<ExtensionModule> modules;
    private final ExtensionRegistry extensionRegistry;

    private GeneratorConfig(Builder b) {
        this.seed = effectiveSeed(b.numericSeed, b.stringSeed);
        this.stringSeed = b.stringSeed;
        this.charset = b.charset;
        this.minStringLength = b.minStringLength;
        this.maxStringLength = b.maxStringLength;
        this.minCollectionSize = b.minCollectionSize;
        this.maxCollectionSize = b.maxCollectionSize;
        this.objectMaxDepth = b.objectMaxDepth;
        this.objectOverrideDefaultInitialization = b.objectOverrideDefaultInitialization;
        this.objectConstructionPolicy = b.objectConstructionPolicy;
        this.objectIgnoreErrors = b.objectIgnoreErrors;
        this.generationFailureListener = b.generationFailureListener;
        this.generationReportListener = b.generationReportListener;
        this.generationReportParentsFirst = b.generationReportParentsFirst;
        this.restoredFromRecipe = b.restoredFromRecipe;
        this.objectDateMin = b.objectDateMin;
        this.objectDateMax = b.objectDateMax;
        this.objectSemanticMode = b.objectSemanticMode;
        this.modules = List.copyOf(b.modules);
        this.extensionRegistry = b.resolvedModules != null ? b.resolvedModules : ExtensionRegistry.resolve(modules);
        this.objectSemanticRegistry = extensionRegistry.applyTo(b.objectSemanticRegistry);
        this.objectNullProbability = b.objectNullProbability;
        this.objectOptionalEmptyProbability = b.objectOptionalEmptyProbability;
        this.objectUniqueFieldNames = Collections.unmodifiableSet(new LinkedHashSet<>(b.objectUniqueFieldNames));
        this.objectRequestedUniqueFieldNames =
                Collections.unmodifiableSet(new LinkedHashSet<>(b.objectRequestedUniqueFieldNames));
        this.objectUniquenessMaxAttempts = b.objectUniquenessMaxAttempts;
        this.objectTypeOverrides = Collections.unmodifiableMap(new HashMap<>(b.objectTypeOverrides));
        this.objectFieldOverrides = Collections.unmodifiableMap(new HashMap<>(b.objectFieldOverrides));
        this.objectContextualTypeOverrides =
                Collections.unmodifiableMap(new HashMap<>(b.objectContextualTypeOverrides));
        this.objectContextualFieldOverrides =
                Collections.unmodifiableMap(new HashMap<>(b.objectContextualFieldOverrides));
        this.objectPredicateFieldOverrides =
                Collections.unmodifiableList(new ArrayList<>(b.objectPredicateFieldOverrides));
        this.objectContextualPredicateFieldOverrides =
                Collections.unmodifiableList(new ArrayList<>(b.objectContextualPredicateFieldOverrides));
        this.objectExclusionPredicates = Collections.unmodifiableList(new ArrayList<>(b.objectExclusionPredicates));
        this.objectExcludedFieldNames =
                Collections.unmodifiableSet(new java.util.LinkedHashSet<>(b.objectExcludedFieldNames));
        this.objectTypeExclusionPredicates =
                Collections.unmodifiableList(new ArrayList<>(b.objectTypeExclusionPredicates));
        this.objectSubtypes = Collections.unmodifiableMap(new HashMap<>(b.objectSubtypes));
        this.locale = b.locale;
        this.random = b.random;
        this.randomFactory = b.randomFactory;
        this.registryContext = b.registryContext;
        this.clock = b.clock;
        this.secureRandom = b.secureRandom;
        this.generationProfile = b.generationProfile;
        this.paymentCardSafetyPolicy = b.paymentCardSafetyPolicy;
        this.bankingSafetyPolicy = b.bankingSafetyPolicy;
        this.businessTaxIdentifierSafetyPolicy = b.businessTaxIdentifierSafetyPolicy;
        this.cryptoAddressSafetyPolicy = b.cryptoAddressSafetyPolicy;
        this.securitiesIdentifierSafetyPolicy = b.securitiesIdentifierSafetyPolicy;
        this.phoneNumberSafetyPolicy = b.phoneNumberSafetyPolicy;
        this.nationalIdSafetyPolicy = b.nationalIdSafetyPolicy;
        this.identityDocumentSafetyPolicy = b.identityDocumentSafetyPolicy;
        this.emailDomainPolicy = b.emailDomainPolicy;
        this.networkSafetyPolicy = b.networkSafetyPolicy;
        this.providerDatasetVersion = b.providerDatasetVersion;
    }

    /**
     * The child stream of a seeded parent without modules, equal field by field to what
     * {@code parent.toBuilder().seed(childSeed).build()} makes, without its two copies. That build changes
     * only the random source, which becomes the numeric seed alone, and the recipe restoration, which it
     * clears. A parent that hands out child streams has a seed and so no other source; the library's own
     * reseeding also copies a parent with a caller-owned or secure source, which the seed replaces.
     * Without modules it resolves the empty extension registry and leaves the semantic registry as it is,
     * and it cannot fail for a parent that was built. The parent's collections are unmodifiable copies that
     * nothing else holds, and its other fields hold values or references that the rebuild shares too, so
     * the child shares them all.
     */
    private GeneratorConfig(GeneratorConfig parent, long childSeed) {
        this.seed = OptionalLong.of(childSeed);
        this.stringSeed = Optional.empty();
        this.charset = parent.charset;
        this.minStringLength = parent.minStringLength;
        this.maxStringLength = parent.maxStringLength;
        this.minCollectionSize = parent.minCollectionSize;
        this.maxCollectionSize = parent.maxCollectionSize;
        this.objectMaxDepth = parent.objectMaxDepth;
        this.objectOverrideDefaultInitialization = parent.objectOverrideDefaultInitialization;
        this.objectConstructionPolicy = parent.objectConstructionPolicy;
        this.objectIgnoreErrors = parent.objectIgnoreErrors;
        this.generationFailureListener = parent.generationFailureListener;
        this.generationReportListener = parent.generationReportListener;
        this.generationReportParentsFirst = parent.generationReportParentsFirst;
        this.restoredFromRecipe = false;
        this.objectDateMin = parent.objectDateMin;
        this.objectDateMax = parent.objectDateMax;
        this.objectSemanticMode = parent.objectSemanticMode;
        this.modules = parent.modules;
        this.extensionRegistry = parent.extensionRegistry;
        this.objectSemanticRegistry = parent.objectSemanticRegistry;
        this.objectNullProbability = parent.objectNullProbability;
        this.objectOptionalEmptyProbability = parent.objectOptionalEmptyProbability;
        this.objectUniqueFieldNames = parent.objectUniqueFieldNames;
        this.objectRequestedUniqueFieldNames = parent.objectRequestedUniqueFieldNames;
        this.objectUniquenessMaxAttempts = parent.objectUniquenessMaxAttempts;
        this.objectTypeOverrides = parent.objectTypeOverrides;
        this.objectFieldOverrides = parent.objectFieldOverrides;
        this.objectContextualTypeOverrides = parent.objectContextualTypeOverrides;
        this.objectContextualFieldOverrides = parent.objectContextualFieldOverrides;
        this.objectPredicateFieldOverrides = parent.objectPredicateFieldOverrides;
        this.objectContextualPredicateFieldOverrides = parent.objectContextualPredicateFieldOverrides;
        this.objectExclusionPredicates = parent.objectExclusionPredicates;
        this.objectExcludedFieldNames = parent.objectExcludedFieldNames;
        this.objectTypeExclusionPredicates = parent.objectTypeExclusionPredicates;
        this.objectSubtypes = parent.objectSubtypes;
        this.locale = parent.locale;
        this.random = null;
        this.randomFactory = null;
        this.registryContext = parent.registryContext;
        this.clock = parent.clock;
        this.secureRandom = false;
        this.generationProfile = parent.generationProfile;
        this.paymentCardSafetyPolicy = parent.paymentCardSafetyPolicy;
        this.bankingSafetyPolicy = parent.bankingSafetyPolicy;
        this.businessTaxIdentifierSafetyPolicy = parent.businessTaxIdentifierSafetyPolicy;
        this.cryptoAddressSafetyPolicy = parent.cryptoAddressSafetyPolicy;
        this.securitiesIdentifierSafetyPolicy = parent.securitiesIdentifierSafetyPolicy;
        this.phoneNumberSafetyPolicy = parent.phoneNumberSafetyPolicy;
        this.nationalIdSafetyPolicy = parent.nationalIdSafetyPolicy;
        this.identityDocumentSafetyPolicy = parent.identityDocumentSafetyPolicy;
        this.emailDomainPolicy = parent.emailDomainPolicy;
        this.networkSafetyPolicy = parent.networkSafetyPolicy;
        this.providerDatasetVersion = parent.providerDatasetVersion;
    }

    /**
     * Config with all defaults applied.
     */
    public static GeneratorConfig defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Creates a builder pre-populated from this config.
     */
    public Builder toBuilder() {
        return new Builder(this);
    }

    /**
     * Returns a copy whose clock is fixed at the current instant and zone of this configuration.
     *
     * <p>Call before generation and use the returned configuration for both generation and replay
     * diagnostics. The original clock and configuration remain unchanged. This does not make
     * callbacks, custom registries, or caller-owned randomness portable.
     *
     * @return configuration with a captured clock
     */
    public GeneratorConfig snapshotClock() {
        return toBuilder().clock(Clock.fixed(clock.instant(), clock.getZone())).build();
    }

    /**
     * Returns the configuration a composite generator passes to one named child generator.
     *
     * <p>A configuration with a numeric or textual seed returns a copy whose numeric seed is
     * {@link GenerationRecipe#deriveChildSeed(long, String)} of this seed and {@code streamName}, so
     * sibling children draw from independent streams that the seed reproduces, even when their names differ
     * only in their last character. Nested composites derive their own children from the copy, whose seed is
     * that derived seed, in the same way. The seed this configuration reports, as given to
     * {@link Builder#seed(long)}, is itself never changed. Without a seed there is
     * nothing to derive from, and this configuration is returned unchanged: each child then takes
     * its own source from {@link #createRandom()}, which is a fresh unseeded {@link Random}, or a
     * fresh {@link SecureRandom} in secure mode, so siblings still draw from independent streams. A
     * caller-owned {@link Random} is shared by every child, and a random factory is called once for
     * each child; neither is reseeded.
     *
     * <p>Stream names are stable structural identifiers, unique among one parent's children.
     * Separate generators built from one seeded configuration each start from this seed, so they
     * draw the same random sequence unless each receives its own child stream.
     *
     * @param streamName non-blank, single-line, stable name of the child stream
     * @return configuration for the child generator
     * @throws IllegalArgumentException if {@code streamName} is blank or spans lines, seeded or not
     */
    public GeneratorConfig forChildStream(String streamName) {
        Objects.requireNonNull(streamName, "streamName must not be null");
        Builder.requireRecipeToken("streamIdentity", streamName);
        if (seed.isEmpty()) {
            return this;
        }
        return withSeedCopy(this, GenerationRecipe.deriveChildSeed(seed.getAsLong(), streamName));
    }

    /**
     * What {@code config.toBuilder().seed(seed).build()} makes: without modules, the field-by-field copy, and
     * with them, that build, which keeps the modules as the configuration resolved them and applies them to
     * the semantic registry again. {@link ConfigAccess} gives the library's other packages this copy.
     */
    private static GeneratorConfig withSeedCopy(GeneratorConfig config, long seed) {
        if (config.modules.isEmpty()) {
            return new GeneratorConfig(config, seed);
        }
        return config.toBuilder().seed(seed).build();
    }

    // ── Accessors ─────────────────────────────────────────────────────────────

    /**
     * Seed for deterministic generation; empty means unseeded generation.
     */
    public OptionalLong getSeed() {
        return seed;
    }

    /**
     * Original string seed used to derive {@link #getSeed()}, when configured.
     */
    public Optional<String> getStringSeed() {
        return stringSeed;
    }

    /**
     * Identifier of the string-seed derivation algorithm.
     */
    public String getSeedDerivationVersion() {
        return STRING_SEED_DERIVATION;
    }

    /**
     * Label of the profile that supplied this configuration, or {@code "custom"}.
     */
    public String getGenerationProfile() {
        return generationProfile;
    }

    /**
     * Enforceable policy for generated payment-card numbers.
     *
     * <p>The default produces issuer-shaped numbers that deliberately fail Luhn. Select
     * {@link PaymentCardSafetyPolicy#CHECKSUM_VALID} only for isolated validator fixtures.
     * {@link PaymentCardSafetyPolicy#STRIPE_SANDBOX} selects Stripe's fixed sandbox values and
     * requires Stripe sandbox/test API keys; it is not portable to other processors.
     */
    public PaymentCardSafetyPolicy getPaymentCardSafetyPolicy() {
        return paymentCardSafetyPolicy;
    }

    /**
     * Enforceable policy for generated banking identifiers and account values.
     *
     * <p>The default fails closed because random-data-generator has no portable non-routable banking-fixture
     * contract. {@link BankingSafetyPolicy#REALISTIC_UNCLASSIFIED} is an explicit compatibility
     * opt-in for isolated tests; it does not make values safe for production or external systems.
     */
    public BankingSafetyPolicy getBankingSafetyPolicy() {
        return bankingSafetyPolicy;
    }

    /**
     * Enforceable policy for generated corporate tax identifiers.
     *
     * <p>The default fails closed because random-data-generator has no portable non-routable CNPJ or EIN
     * fixture contract. {@link BusinessTaxIdentifierSafetyPolicy#REALISTIC_UNCLASSIFIED} is an
     * explicit compatibility opt-in for isolated tests; it does not make values safe for
     * production or external systems.
     */
    public BusinessTaxIdentifierSafetyPolicy getBusinessTaxIdentifierSafetyPolicy() {
        return businessTaxIdentifierSafetyPolicy;
    }

    /**
     * Enforceable policy for generated cryptocurrency destination-address shapes.
     *
     * <p>The default fails closed because a plausible address is not proof of a test network,
     * unspendability, or non-routability. {@link CryptoAddressSafetyPolicy#REALISTIC_UNCLASSIFIED}
     * is an explicit compatibility opt-in for isolated tests; it does not make values safe for a
     * wallet, exchange, or other external system.
     */
    public CryptoAddressSafetyPolicy getCryptoAddressSafetyPolicy() {
        return cryptoAddressSafetyPolicy;
    }

    /**
     * Enforceable policy for generated ISIN and CUSIP values.
     *
     * <p>The default fails closed because a valid check digit does not establish an assigned,
     * non-routable, or test-safe securities identifier. {@link
     * SecuritiesIdentifierSafetyPolicy#REALISTIC_UNCLASSIFIED} is an explicit compatibility
     * opt-in for isolated tests; it does not make values safe for a trading, custody, clearing,
     * settlement, or other external system.
     */
    public SecuritiesIdentifierSafetyPolicy getSecuritiesIdentifierSafetyPolicy() {
        return securitiesIdentifierSafetyPolicy;
    }

    /**
     * Enforceable policy for locale-style phone-number output.
     *
     * <p>The default uses NANPA's fictional 555-0100 through 555-0199 range for North American
     * Numbering Plan (NANP) locales, which resolve to the United States or Canada ({@code en_US},
     * {@code en_CA}, {@code fr_CA}, and the language-only {@code en}), and Ofcom's ranges for TV
     * and radio drama for United Kingdom locales such as {@code en_GB} (mobile numbers 07700 900000
     * through 07700 900999 and 16 geographic landline blocks). Other locales and custom
     * phone-number templates remain unclassified rather than being presented as non-routable.
     */
    public PhoneNumberSafetyPolicy getPhoneNumberSafetyPolicy() {
        return phoneNumberSafetyPolicy;
    }

    /**
     * Enforceable policy for generated national identity numbers.
     *
     * <p>The default fails closed because the library has no cross-country non-routable fixture
     * contract. {@link NationalIdSafetyPolicy#REALISTIC_UNCLASSIFIED} is an explicit compatibility
     * opt-in for isolated tests; it does not make values safe for production or external systems.
     */
    public NationalIdSafetyPolicy getNationalIdSafetyPolicy() {
        return nationalIdSafetyPolicy;
    }

    /**
     * Enforceable policy for generated passport and driving-license identifiers.
     *
     * <p>The default fails closed because generic document-number shapes do not establish a
     * portable non-routable fixture. {@link IdentityDocumentSafetyPolicy#REALISTIC_UNCLASSIFIED}
     * is an explicit compatibility opt-in for isolated tests; it does not make values safe for
     * production or external systems.
     */
    public IdentityDocumentSafetyPolicy getIdentityDocumentSafetyPolicy() {
        return identityDocumentSafetyPolicy;
    }

    /**
     * Enforceable policy for the domains of generated email addresses.
     *
     * <p>The default {@link EmailDomainPolicy#TEST_SAFE_RESERVED_DOMAINS} uses only reserved
     * domains ({@code example.com}, {@code example.net}, {@code example.org}, and the {@code .test}
     * top-level domain) so generated addresses can never reach a real mailbox.
     * {@link EmailDomainPolicy#REALISTIC_UNCLASSIFIED} is an explicit opt-in for popular
     * mailbox-provider domains in isolated fixtures.
     *
     * @return configured email-domain policy
     */
    public EmailDomainPolicy getEmailDomainPolicy() {
        return emailDomainPolicy;
    }

    /**
     * Enforceable policy for generated network destinations.
     *
     * <p>The default {@link NetworkSafetyPolicy#TEST_SAFE_RESERVED} uses only reserved fixture
     * destinations: the RFC 5737 and RFC 3849 documentation ranges and names under {@code .test}.
     * {@link NetworkSafetyPolicy#REALISTIC_UNCLASSIFIED} is an explicit opt-in for random public
     * addresses and realistic domains in isolated fixtures.
     *
     * @return configured network safety policy
     */
    public NetworkSafetyPolicy getNetworkSafetyPolicy() {
        return networkSafetyPolicy;
    }

    /**
     * Version label for the provider datasets used by this configuration.
     */
    public String getProviderDatasetVersion() {
        return providerDatasetVersion;
    }

    public Charset getCharset() {
        return charset;
    }

    public int getMinStringLength() {
        return minStringLength;
    }

    public int getMaxStringLength() {
        return maxStringLength;
    }

    public int getMinCollectionSize() {
        return minCollectionSize;
    }

    public int getMaxCollectionSize() {
        return maxCollectionSize;
    }

    /**
     * Maximum nesting depth used by object generation.
     */
    public int getObjectMaxDepth() {
        return objectMaxDepth;
    }

    /**
     * Controls whether generated values and type-level overrides overwrite non-default initialized
     * fields during object generation. A field-level override (by owner type and field name or by
     * field predicate, which includes {@code ObjectFaker} rules) replaces the initializer either way.
     */
    public boolean isObjectOverrideDefaultInitialization() {
        return objectOverrideDefaultInitialization;
    }

    /**
     * Construction policy used for non-record object generation.
     */
    public ObjectConstructionPolicy getObjectConstructionPolicy() {
        return objectConstructionPolicy;
    }

    /**
     * Controls whether object-generation population errors are swallowed.
     */
    public boolean isObjectIgnoreErrors() {
        return objectIgnoreErrors;
    }

    /**
     * Listener for strict and lenient value-sanitized object-generation failure diagnostics.
     */
    public GenerationFailureListener getGenerationFailureListener() {
        return generationFailureListener;
    }

    /**
     * The listener for value-free generation report entries, if one is set. Without one, object
     * generation builds no report.
     *
     * @return the listener, or empty when none is set
     */
    public Optional<GenerationReportListener> getGenerationReportListener() {
        return Optional.ofNullable(generationReportListener);
    }

    /**
     * Whether the generation report lists each object before its members, as set with
     * {@link Builder#generationReportParentsFirst(boolean)}. Off by default.
     *
     * @return {@code true} when the report lists parents first
     */
    public boolean isGenerationReportParentsFirst() {
        return generationReportParentsFirst;
    }

    /**
     * Whether this configuration was restored from a replay recipe with
     * {@link GenerationRecipe#toGeneratorConfig()} and keeps the recipe's seed. A new seed set through
     * {@link #toBuilder()} makes it an ordinary seeded configuration. {@link ConfigAccess} gives the library's
     * other packages this read.
     *
     * @return {@code true} for a configuration that replays a recipe
     */
    boolean isRestoredFromRecipe() {
        return restoredFromRecipe;
    }

    /**
     * Mapping of abstract/interface field types to the concrete implementations that
     * object generation instantiates for them.
     */
    public Map<Class<?>, Class<?>> getObjectSubtypes() {
        return objectSubtypes;
    }

    /**
     * Earliest date used for object-generated temporal fields, or {@code null} for built-in defaults.
     */
    public @Nullable LocalDate getObjectDateMin() {
        return objectDateMin;
    }

    /**
     * Latest date used for object-generated temporal fields, or {@code null} for built-in defaults.
     */
    public @Nullable LocalDate getObjectDateMax() {
        return objectDateMax;
    }

    /**
     * Semantic mode used by object generation.
     */
    public ObjectGenerationSemanticMode getObjectSemanticMode() {
        return objectSemanticMode;
    }

    /**
     * Registry used to resolve semantic object field names.
     */
    public SemanticFieldRegistry getObjectSemanticRegistry() {
        return objectSemanticRegistry;
    }

    /**
     * Returns the immutable registry of explicitly installed extension contributions. {@link ConfigAccess} gives
     * the library's other packages this read.
     *
     * @return configuration-scoped extension registry
     */
    ExtensionRegistry getExtensionRegistry() {
        return extensionRegistry;
    }

    /**
     * Probability that a nullable reference field resolves to {@code null}.
     */
    public double getObjectNullProbability() {
        return objectNullProbability;
    }

    /**
     * Probability that an {@code Optional<T>} field resolves to {@code Optional.empty()}.
     */
    public double getObjectOptionalEmptyProbability() {
        return objectOptionalEmptyProbability;
    }

    /**
     * Field names that are unique within one object-generator sequence: the default names unless
     * replaced, and every requested name. Semantic, built-in and enum values are checked under these
     * names, and semantic values under their semantic aliases too. Any other value, such as one from an
     * override or a constraint, is checked only under a requested name.
     *
     * @see #getObjectRequestedUniqueFieldNames()
     */
    public Set<String> getObjectUniqueFieldNames() {
        return objectUniqueFieldNames;
    }

    /**
     * The field names requested through {@link Builder#objectUniqueField(String)} or
     * {@link Builder#objectUniqueFields(String...)}, each one also in
     * {@link #getObjectUniqueFieldNames()}. A member with one of these names is unique however its
     * value is produced, and generation fails when its values run out. The name is matched as given,
     * without semantic aliases.
     */
    public Set<String> getObjectRequestedUniqueFieldNames() {
        return objectRequestedUniqueFieldNames;
    }

    /**
     * Maximum attempts used when generating a unique object field value.
     */
    public int getObjectUniquenessMaxAttempts() {
        return objectUniquenessMaxAttempts;
    }

    /**
     * Return the root-configured type-level override for object generation, if any. The object engine reads it,
     * and the lookups below, through {@link ConfigAccess}.
     */
    Optional<Generator<?>> getObjectTypeOverride(Class<?> type) {
        return Optional.ofNullable(objectTypeOverrides.get(type));
    }

    /**
     * Return the root-configured field-level override for object generation, if any.
     *
     * <p>Overrides are keyed by the owner's fully-qualified class name and the field name.
     */
    Optional<Generator<?>> getObjectFieldOverride(Class<?> ownerType, String fieldName) {
        return Optional.ofNullable(objectFieldOverrides.get(objectFieldKey(ownerType, fieldName)));
    }

    /**
     * Return the root-configured contextual type-level override for object generation, if any.
     */
    Optional<ContextualGenerator<?>> getObjectContextualTypeOverride(Class<?> type) {
        return Optional.ofNullable(objectContextualTypeOverrides.get(type));
    }

    /**
     * Return the root-configured contextual field-level override for object generation, if any.
     */
    Optional<ContextualGenerator<?>> getObjectContextualFieldOverride(Class<?> ownerType, String fieldName) {
        return Optional.ofNullable(objectContextualFieldOverrides.get(objectFieldKey(ownerType, fieldName)));
    }

    /**
     * The member names that plain and contextual by-name overrides name for exactly {@code ownerType}, in
     * alphabetical order, so that object generation can check them against the type's members.
     */
    Set<String> getObjectByNameOverrideNames(Class<?> ownerType) {
        Set<String> names = new java.util.TreeSet<>();
        Stream.concat(objectFieldOverrides.keySet().stream(), objectContextualFieldOverrides.keySet().stream())
                .filter(key -> key.ownerType() == ownerType)
                .forEach(key -> names.add(key.fieldName()));
        return names;
    }

    /**
     * Return the first root-configured predicate field override matching {@code field}, if any.
     */
    Optional<Generator<?>> getObjectFieldPredicateOverride(Field field) {
        Objects.requireNonNull(field, "field must not be null");
        for (FieldGeneratorOverride override : objectPredicateFieldOverrides) {
            if (override.predicate().test(field)) {
                return Optional.of(override.generator());
            }
        }
        return Optional.empty();
    }

    /**
     * Return the first root-configured contextual predicate field override matching {@code field}, if any.
     */
    Optional<ContextualGenerator<?>> getObjectContextualFieldPredicateOverride(Field field) {
        Objects.requireNonNull(field, "field must not be null");
        for (ContextualFieldGeneratorOverride override : objectContextualPredicateFieldOverrides) {
            if (override.predicate().test(field)) {
                return Optional.of(override.generator());
            }
        }
        return Optional.empty();
    }

    /**
     * Returns {@code true} if the root config excludes the given field from object generation.
     */
    boolean shouldObjectExclude(Field field) {
        Objects.requireNonNull(field, "field must not be null");
        for (Predicate<Field> predicate : objectExclusionPredicates) {
            if (predicate.test(field)) {
                return true;
            }
        }
        for (Predicate<Class<?>> predicate : objectTypeExclusionPredicates) {
            if (predicate.test(field.getType())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns {@code true} if {@link Builder#objectExcludeField(String)} excluded {@code name}.
     *
     * <p>Unlike {@link #shouldObjectExclude(Field)}, this answers for members that no field backs,
     * such as constructor parameters.
     */
    boolean isObjectFieldNameExcluded(String name) {
        Objects.requireNonNull(name, "name must not be null");
        return objectExcludedFieldNames.contains(name);
    }

    /**
     * Locale for locale-aware generators (names, addresses, etc.). Default: {@link Locale#US}.
     */
    public Locale getLocale() {
        return locale;
    }

    /**
     * Clock used by relative temporal generators. Default: {@link Clock#systemDefaultZone()}.
     */
    public Clock getClock() {
        return clock;
    }

    /**
     * Optional caller-owned random instance.
     *
     * <p>The instance is retained by reference and is never copied or implicitly reseeded.
     */
    public Optional<Random> getRandom() {
        return Optional.ofNullable(random);
    }

    /**
     * Optional caller-owned random factory.
     *
     * <p>The factory is invoked once for each call to {@link #createRandom()} and must
     * return a non-null source. The factory and returned sources are never implicitly reseeded.
     */
    public Optional<Supplier<Random>> getRandomFactory() {
        return Optional.ofNullable(randomFactory);
    }

    /**
     * Returns {@code true} when {@link SecureRandom} is the configured random source.
     */
    public boolean isSecureRandom() {
        return secureRandom;
    }

    /**
     * Obtains the configured random source.
     *
     * <p>A configuration has at most one explicit source, the one its builder was given last:
     * <ol>
     *   <li>A caller-owned instance is returned unchanged on every call.</li>
     *   <li>A configured factory is invoked on every call.</li>
     *   <li>A seed creates a fresh {@link Random} at the same initial state on every call.</li>
     *   <li>Secure mode creates a fresh {@link SecureRandom} on every call.</li>
     *   <li>With no explicit source, a fresh unseeded {@link Random} is created.</li>
     * </ol>
     */
    public Random createRandom() {
        if (random != null) {
            return random;
        }
        if (randomFactory != null) {
            return Objects.requireNonNull(randomFactory.get(), "randomFactory returned null");
        }
        if (seed.isPresent()) {
            return new Random(seed.getAsLong());
        }
        return secureRandom ? new SecureRandom() : new Random();
    }

    /**
     * Describes this configuration for a log line: its settings as values, and its callbacks,
     * overrides, exclusions and subtypes as counts.
     *
     * <p>Unique fields are the ones requested on the builder, without the semantic names that
     * {@link #getObjectUniqueFieldNames()} adds. The random source is named by its kind, with a numeric seed printed as it is; a seed set as
     * text prints as {@code seed text}, without the text or the number derived from it. Nothing is
     * called on a caller's {@link Random}, random factory, clock, listener, module or generator, apart
     * from the clock's zone and the modules' identifiers, so the result does not depend on when it
     * is made. The format is for people and may change in any release; do not parse it.
     *
     * @return a one-line description of this configuration
     */
    @Override
    public String toString() {
        int overrides = objectTypeOverrides.size()
                + objectFieldOverrides.size()
                + objectContextualTypeOverrides.size()
                + objectContextualFieldOverrides.size()
                + objectPredicateFieldOverrides.size()
                + objectContextualPredicateFieldOverrides.size();
        // An excluded field name is also one of the field predicates.
        int exclusions = objectExclusionPredicates.size() + objectTypeExclusionPredicates.size();
        return "GeneratorConfig[randomSource=" + randomSourceDescription()
                + ", locale=" + locale.toLanguageTag()
                + ", charset=" + charset.name()
                + ", stringLength=" + minStringLength + ".." + maxStringLength
                + ", collectionSize=" + minCollectionSize + ".." + maxCollectionSize
                + ", clockZone=" + clock.getZone()
                + ", generationProfile=" + generationProfile
                + ", providerDatasetVersion=" + providerDatasetVersion
                + ", modules=" + extensionRegistry.getModuleIds()
                + ", restoredFromRecipe=" + restoredFromRecipe
                + ", objectMaxDepth=" + objectMaxDepth
                + ", objectConstructionPolicy=" + objectConstructionPolicy
                + ", objectSemanticMode=" + objectSemanticMode
                + ", objectNullProbability=" + objectNullProbability
                + ", objectOptionalEmptyProbability=" + objectOptionalEmptyProbability
                + ", objectIgnoreErrors=" + objectIgnoreErrors
                + ", objectOverrideDefaultInitialization=" + objectOverrideDefaultInitialization
                + ", objectDateRange=" + (objectDateMin == null ? "default" : objectDateMin + ".." + objectDateMax)
                + ", objectUniqueFields=" + objectRequestedUniqueFieldNames
                + ", objectUniquenessMaxAttempts=" + objectUniquenessMaxAttempts
                + ", objectOverrides=" + overrides
                + ", objectExclusions=" + exclusions
                + ", objectSubtypes=" + objectSubtypes.size()
                + ", paymentCardSafetyPolicy=" + paymentCardSafetyPolicy
                + ", bankingSafetyPolicy=" + bankingSafetyPolicy
                + ", businessTaxIdentifierSafetyPolicy=" + businessTaxIdentifierSafetyPolicy
                + ", cryptoAddressSafetyPolicy=" + cryptoAddressSafetyPolicy
                + ", securitiesIdentifierSafetyPolicy=" + securitiesIdentifierSafetyPolicy
                + ", phoneNumberSafetyPolicy=" + phoneNumberSafetyPolicy
                + ", nationalIdSafetyPolicy=" + nationalIdSafetyPolicy
                + ", identityDocumentSafetyPolicy=" + identityDocumentSafetyPolicy
                + ", emailDomainPolicy=" + emailDomainPolicy
                + ", networkSafetyPolicy=" + networkSafetyPolicy
                + "]";
    }

    private String randomSourceDescription() {
        if (random != null) {
            return "caller-owned Random";
        }
        if (randomFactory != null) {
            return "random factory";
        }
        if (stringSeed.isPresent()) {
            return "seed text";
        }
        if (seed.isPresent()) {
            return "seed " + seed.getAsLong();
        }
        return secureRandom ? "SecureRandom" : "unseeded Random";
    }

    /**
     * Returns a portable replay recipe when every output-affecting input is serializable.
     *
     * <p>The clock is captured when this method is called. For temporal replay, call
     * {@link #snapshotClock()} before generation and use that returned configuration for both
     * generation and diagnostics; a later capture cannot recover an earlier live-clock instant.
     *
     * <p>Unseeded, secure, caller-owned, callback-backed, or custom-registry configurations have
     * state that cannot be replayed safely, so they return an empty result rather than a partial
     * recipe that would misrepresent the generated fixture. So does a configuration whose locale its
     * language tag, which a recipe records, does not read back as an equal {@link Locale}, such as
     * {@code new Locale("no", "NO", "NY")}, whose tag is {@code nn-NO}: its recipe would replay in another
     * locale.
     */
    public Optional<GenerationRecipe> getGenerationRecipe() {
        if (!isPortableRecipeConfiguration()) {
            return Optional.empty();
        }
        GenerationRecipe.Builder recipe = GenerationRecipe.builder()
                .libraryVersion(GenerationRecipe.currentLibraryVersion())
                .seed(seed.getAsLong())
                .locale(locale)
                .clock(clock.instant(), clock.getZone())
                .profile(generationProfile)
                .constructionPolicy(objectConstructionPolicy)
                .providerDatasetVersion(providerDatasetVersion)
                .setting("payment.card-safety-policy", paymentCardSafetyPolicy.name())
                .setting("banking.safety-policy", bankingSafetyPolicy.name())
                .setting("business-tax-identifier.safety-policy", businessTaxIdentifierSafetyPolicy.name())
                .setting("crypto-address.safety-policy", cryptoAddressSafetyPolicy.name())
                .setting("securities-identifier.safety-policy", securitiesIdentifierSafetyPolicy.name())
                .setting("phone-number.safety-policy", phoneNumberSafetyPolicy.name())
                .setting("national-id.safety-policy", nationalIdSafetyPolicy.name())
                .setting("identity-document.safety-policy", identityDocumentSafetyPolicy.name())
                .setting("email.domain-policy", emailDomainPolicy.name())
                .setting("network.safety-policy", networkSafetyPolicy.name())
                .setting("charset", charset.name())
                .setting("string.min", Integer.toString(minStringLength))
                .setting("string.max", Integer.toString(maxStringLength))
                .setting("collection.min", Integer.toString(minCollectionSize))
                .setting("collection.max", Integer.toString(maxCollectionSize))
                .setting("object.max-depth", Integer.toString(objectMaxDepth))
                .setting(
                        "object.override-default-initialization", Boolean.toString(objectOverrideDefaultInitialization))
                .setting("object.ignore-errors", Boolean.toString(objectIgnoreErrors))
                .setting("object.semantic-mode", objectSemanticMode.name())
                .setting("object.null-probability", Double.toString(objectNullProbability))
                .setting("object.optional-empty-probability", Double.toString(objectOptionalEmptyProbability))
                .setting("object.unique-fields", GenerationRecipe.fieldNamesSetting(objectUniqueFieldNames))
                .setting(
                        "object.requested-unique-fields",
                        GenerationRecipe.fieldNamesSetting(objectRequestedUniqueFieldNames))
                .setting("object.uniqueness-max-attempts", Integer.toString(objectUniquenessMaxAttempts));
        if (stringSeed.isPresent()) {
            recipe.seedText(stringSeed.get());
        }
        if (objectDateMin != null) {
            recipe.setting("object.date-min", objectDateMin.toString())
                    .setting(
                            "object.date-max",
                            Objects.requireNonNull(objectDateMax).toString());
        }
        return Optional.of(recipe.build());
    }

    /**
     * Scoped registry context used by locale-aware generators.
     */
    public DataRegistryContext getRegistryContext() {
        return registryContext;
    }

    private boolean isPortableRecipeConfiguration() {
        // Each random-source setter of the builder clears the others, so a present seed excludes a
        // caller-owned or secure source, and seed ownership is the only random-source condition here.
        return seed.isPresent()
                && GenerationRecipe.isPortableLocale(locale)
                && registryContext == DataRegistryContext.globalDefault()
                && extensionRegistry.getModuleIds().isEmpty()
                && objectSemanticRegistry == SemanticFieldRegistry.defaults()
                && hasNoCustomObjectGenerationState();
    }

    private boolean hasNoCustomObjectGenerationState() {
        boolean[] emptyStates = {
            objectTypeOverrides.isEmpty(),
            objectFieldOverrides.isEmpty(),
            objectContextualTypeOverrides.isEmpty(),
            objectContextualFieldOverrides.isEmpty(),
            objectPredicateFieldOverrides.isEmpty(),
            objectContextualPredicateFieldOverrides.isEmpty(),
            objectExclusionPredicates.isEmpty(),
            objectTypeExclusionPredicates.isEmpty(),
            objectSubtypes.isEmpty()
        };
        for (boolean emptyState : emptyStates) {
            if (!emptyState) {
                return false;
            }
        }
        return true;
    }

    /**
     * Derives a stable 64-bit seed from a non-blank string: the FNV-1a 64 hash of its UTF-8 bytes, passed once
     * through the SplitMix64 finalizer, so texts that differ only in their last character, such as {@code run-1}
     * and {@code run-2}, give seeds whose sequences do not correlate.
     *
     * <p>The algorithm contract is versioned by {@link #STRING_SEED_DERIVATION}
     * and must remain stable for deterministic replay.
     *
     * @param seedText textual seed
     * @return deterministic 64-bit seed
     */
    public static long deriveSeed(String seedText) {
        Objects.requireNonNull(seedText, "seedText");
        if (seedText.isBlank()) {
            throw new IllegalArgumentException("seedText must not be blank");
        }
        return StreamSeeds.textSeed(seedText.getBytes(StandardCharsets.UTF_8));
    }

    private static OptionalLong effectiveSeed(OptionalLong numericSeed, Optional<String> stringSeed) {
        if (numericSeed.isPresent()) {
            return numericSeed;
        }
        if (stringSeed.isPresent()) {
            return OptionalLong.of(deriveSeed(stringSeed.get()));
        }
        return OptionalLong.empty();
    }

    private static ObjectFieldKey objectFieldKey(Class<?> ownerType, String fieldName) {
        return new ObjectFieldKey(ownerType, fieldName);
    }

    /** The owner type and member name of a by-name object override. */
    private record ObjectFieldKey(Class<?> ownerType, String fieldName) {}

    private record FieldGeneratorOverride(Predicate<Field> predicate, Generator<?> generator) {}

    private record ContextualFieldGeneratorOverride(Predicate<Field> predicate, ContextualGenerator<?> generator) {}

    // ── Builder ───────────────────────────────────────────────────────────────

    public static final class Builder {

        private OptionalLong numericSeed = OptionalLong.empty();
        private Optional<String> stringSeed = Optional.empty();
        private Charset charset = StandardCharsets.US_ASCII;
        private int minStringLength = 5;
        private int maxStringLength = 20;
        private int minCollectionSize = 1;
        private int maxCollectionSize = 10;
        private int objectMaxDepth = DEFAULT_OBJECT_MAX_DEPTH;
        private boolean objectOverrideDefaultInitialization;
        private ObjectConstructionPolicy objectConstructionPolicy = ObjectConstructionPolicy.SAFE_CONSTRUCTORS;
        private boolean objectIgnoreErrors;
        private GenerationFailureListener generationFailureListener = NO_FAILURE_LISTENER;
        private @Nullable GenerationReportListener generationReportListener;
        private boolean generationReportParentsFirst;
        private boolean restoredFromRecipe;
        private @Nullable LocalDate objectDateMin;
        private @Nullable LocalDate objectDateMax;
        private ObjectGenerationSemanticMode objectSemanticMode = ObjectGenerationSemanticMode.RELAXED;
        private SemanticFieldRegistry objectSemanticRegistry = SemanticFieldRegistry.defaults();
        private double objectNullProbability;
        private double objectOptionalEmptyProbability;
        // A List keeps the declaration order; Set.of iteration order is randomized per JVM and
        // would make the serialized default recipe differ between runs.
        private Set<String> objectUniqueFieldNames =
                new LinkedHashSet<>(List.of("email", "emailaddress", "username", "userhandle", "uuid", "guid", "id"));
        private Set<String> objectRequestedUniqueFieldNames = new LinkedHashSet<>();
        private int objectUniquenessMaxAttempts = DEFAULT_OBJECT_UNIQUENESS_ATTEMPTS;
        private final Map<Class<?>, Generator<?>> objectTypeOverrides = new HashMap<>();
        private final Map<ObjectFieldKey, Generator<?>> objectFieldOverrides = new HashMap<>();
        private final Map<Class<?>, ContextualGenerator<?>> objectContextualTypeOverrides = new HashMap<>();
        private final Map<ObjectFieldKey, ContextualGenerator<?>> objectContextualFieldOverrides = new HashMap<>();
        private final List<FieldGeneratorOverride> objectPredicateFieldOverrides = new ArrayList<>();
        private final List<ContextualFieldGeneratorOverride> objectContextualPredicateFieldOverrides =
                new ArrayList<>();
        private final List<Predicate<Field>> objectExclusionPredicates = new ArrayList<>();
        private final java.util.Set<String> objectExcludedFieldNames = new java.util.LinkedHashSet<>();
        private final List<Predicate<Class<?>>> objectTypeExclusionPredicates = new ArrayList<>();
        private final Map<Class<?>, Class<?>> objectSubtypes = new HashMap<>();
        private Locale locale = Locale.US;
        private @Nullable Random random;
        private @Nullable Supplier<Random> randomFactory;
        private DataRegistryContext registryContext = DataRegistryContext.globalDefault();
        private Clock clock = Clock.systemDefaultZone();
        private boolean secureRandom;
        private String generationProfile = GenerationRecipe.CUSTOM_PROFILE;
        private PaymentCardSafetyPolicy paymentCardSafetyPolicy = PaymentCardSafetyPolicy.TEST_SAFE_NON_ROUTABLE;
        private BankingSafetyPolicy bankingSafetyPolicy = BankingSafetyPolicy.DISABLED;
        private BusinessTaxIdentifierSafetyPolicy businessTaxIdentifierSafetyPolicy =
                BusinessTaxIdentifierSafetyPolicy.DISABLED;
        private CryptoAddressSafetyPolicy cryptoAddressSafetyPolicy = CryptoAddressSafetyPolicy.DISABLED;
        private SecuritiesIdentifierSafetyPolicy securitiesIdentifierSafetyPolicy =
                SecuritiesIdentifierSafetyPolicy.DISABLED;
        private PhoneNumberSafetyPolicy phoneNumberSafetyPolicy = PhoneNumberSafetyPolicy.TEST_SAFE_WHERE_AVAILABLE;
        private NationalIdSafetyPolicy nationalIdSafetyPolicy = NationalIdSafetyPolicy.DISABLED;
        private IdentityDocumentSafetyPolicy identityDocumentSafetyPolicy = IdentityDocumentSafetyPolicy.DISABLED;
        private EmailDomainPolicy emailDomainPolicy = EmailDomainPolicy.TEST_SAFE_RESERVED_DOMAINS;
        private NetworkSafetyPolicy networkSafetyPolicy = NetworkSafetyPolicy.TEST_SAFE_RESERVED;
        private String providerDatasetVersion = GenerationRecipe.BUILTIN_PROVIDER_DATASET_VERSION;
        private final List<ExtensionModule> modules = new ArrayList<>();
        /**
         * What the modules of the copied configuration resolved to, while this builder has the same modules;
         * {@code null} in a new builder and once a module is installed, so that the build resolves them.
         */
        private @Nullable ExtensionRegistry resolvedModules;

        private Builder() {}

        private Builder(GeneratorConfig source) {
            this.numericSeed = source.seed;
            this.stringSeed = source.stringSeed;
            this.charset = source.charset;
            this.minStringLength = source.minStringLength;
            this.maxStringLength = source.maxStringLength;
            this.minCollectionSize = source.minCollectionSize;
            this.maxCollectionSize = source.maxCollectionSize;
            this.objectMaxDepth = source.objectMaxDepth;
            this.objectOverrideDefaultInitialization = source.objectOverrideDefaultInitialization;
            this.objectConstructionPolicy = source.objectConstructionPolicy;
            this.objectIgnoreErrors = source.objectIgnoreErrors;
            this.generationFailureListener = source.generationFailureListener;
            this.generationReportListener = source.generationReportListener;
            this.generationReportParentsFirst = source.generationReportParentsFirst;
            this.restoredFromRecipe = source.restoredFromRecipe;
            this.objectDateMin = source.objectDateMin;
            this.objectDateMax = source.objectDateMax;
            this.objectSemanticMode = source.objectSemanticMode;
            this.objectSemanticRegistry = source.objectSemanticRegistry;
            this.objectNullProbability = source.objectNullProbability;
            this.objectOptionalEmptyProbability = source.objectOptionalEmptyProbability;
            this.objectUniqueFieldNames = new LinkedHashSet<>(source.objectUniqueFieldNames);
            this.objectRequestedUniqueFieldNames = new LinkedHashSet<>(source.objectRequestedUniqueFieldNames);
            this.objectUniquenessMaxAttempts = source.objectUniquenessMaxAttempts;
            this.objectTypeOverrides.putAll(source.objectTypeOverrides);
            this.objectFieldOverrides.putAll(source.objectFieldOverrides);
            this.objectContextualTypeOverrides.putAll(source.objectContextualTypeOverrides);
            this.objectContextualFieldOverrides.putAll(source.objectContextualFieldOverrides);
            this.objectPredicateFieldOverrides.addAll(source.objectPredicateFieldOverrides);
            this.objectContextualPredicateFieldOverrides.addAll(source.objectContextualPredicateFieldOverrides);
            this.objectExclusionPredicates.addAll(source.objectExclusionPredicates);
            this.objectExcludedFieldNames.addAll(source.objectExcludedFieldNames);
            this.objectTypeExclusionPredicates.addAll(source.objectTypeExclusionPredicates);
            this.objectSubtypes.putAll(source.objectSubtypes);
            this.locale = source.locale;
            this.random = source.random;
            this.randomFactory = source.randomFactory;
            this.registryContext = source.registryContext;
            this.clock = source.clock;
            this.secureRandom = source.secureRandom;
            this.generationProfile = source.generationProfile;
            this.paymentCardSafetyPolicy = source.paymentCardSafetyPolicy;
            this.bankingSafetyPolicy = source.bankingSafetyPolicy;
            this.businessTaxIdentifierSafetyPolicy = source.businessTaxIdentifierSafetyPolicy;
            this.cryptoAddressSafetyPolicy = source.cryptoAddressSafetyPolicy;
            this.securitiesIdentifierSafetyPolicy = source.securitiesIdentifierSafetyPolicy;
            this.phoneNumberSafetyPolicy = source.phoneNumberSafetyPolicy;
            this.nationalIdSafetyPolicy = source.nationalIdSafetyPolicy;
            this.identityDocumentSafetyPolicy = source.identityDocumentSafetyPolicy;
            this.emailDomainPolicy = source.emailDomainPolicy;
            this.networkSafetyPolicy = source.networkSafetyPolicy;
            this.providerDatasetVersion = source.providerDatasetVersion;
            this.modules.addAll(source.modules);
            this.resolvedModules = source.extensionRegistry;
        }

        /**
         * Installs one explicit, configuration-scoped extension module.
         *
         * <p>Module identifiers must be unique. Contributions are resolved at build time and
         * conflicts with built-in or previously installed names fail closed. The build runs
         * {@link ExtensionModule#configure} of every module of this builder, those copied from another
         * configuration included; a copy on which no module is installed keeps the resolved contributions
         * and runs none.
         *
         * @param module module to install
         * @return this builder
         */
        public Builder install(ExtensionModule module) {
            ExtensionModule contribution = Objects.requireNonNull(module, "module must not be null");
            String id = Objects.requireNonNull(contribution.id(), "module id must not be null")
                    .trim();
            if (id.isEmpty() || id.indexOf('\n') >= 0 || id.indexOf('\r') >= 0) {
                throw new IllegalArgumentException("module id must be a non-blank single-line value");
            }
            boolean alreadyInstalled = modules.stream()
                    .anyMatch(existing -> id.equals(existing.id().trim()));
            if (alreadyInstalled) {
                throw new IllegalArgumentException("Module already installed: " + id);
            }
            modules.add(contribution);
            resolvedModules = null;
            return this;
        }

        /**
         * Fix the PRNG seed for reproducible output.
         *
         * <p>A configuration has one random source, the one its builder was given last: a seed replaces a
         * {@link #random(Random)}, {@link #randomFactory(Supplier)} or {@link #secureRandom()} set earlier
         * on this builder, or copied into it by {@link GeneratorConfig#toBuilder()}.
         */
        public Builder seed(long seed) {
            clearRandomSource();
            this.numericSeed = OptionalLong.of(seed);
            this.restoredFromRecipe = false;
            return this;
        }

        /**
         * Derive a deterministic numeric seed from a non-blank string.
         *
         * <p>The seed replaces a random source set earlier, as {@link #seed(long)} does.
         */
        public Builder seed(String seedText) {
            Objects.requireNonNull(seedText, "seedText");
            if (seedText.isBlank()) {
                throw new IllegalArgumentException("seedText must not be blank");
            }
            clearRandomSource();
            this.stringSeed = Optional.of(seedText);
            this.restoredFromRecipe = false;
            return this;
        }

        /**
         * Use a caller-owned random instance for generated values.
         *
         * <p>The instance is retained by reference, returned unchanged, and never reseeded.
         * It replaces a seed, random factory or secure mode set earlier, as the source set last wins.
         * Object generation draws the
         * seed of each reseedable {@code @Randomizer} generator from it, so the same sequence repeats those
         * members too; a randomizer that controls its own randomness does not repeat.
         */
        public Builder random(Random random) {
            Objects.requireNonNull(random, "random");
            clearRandomSource();
            this.random = random;
            return this;
        }

        /**
         * Inject a caller-owned random factory for advanced use cases and tests.
         *
         * <p>The factory is invoked once per {@link GeneratorConfig#createRandom()} call.
         * Its result is not reseeded. It replaces a seed, caller-owned instance or secure mode set
         * earlier, as the source set last wins. Object
         * generation draws the seed of each reseedable {@code @Randomizer} generator from the source the
         * object's other members draw from, so a factory whose sources repeat repeats those members too.
         */
        public Builder randomFactory(Supplier<? extends Random> randomFactory) {
            Objects.requireNonNull(randomFactory, "randomFactory");
            clearRandomSource();
            this.randomFactory = () -> randomFactory.get();
            return this;
        }

        /**
         * Use fresh {@link SecureRandom} instances for generation.
         *
         * <p>Secure mode replaces a seed, caller-owned instance or random factory set earlier, as the
         * source set last wins.
         */
        public Builder secureRandom() {
            return secureRandom(true);
        }

        /**
         * Controls whether generation uses fresh {@link SecureRandom} instances.
         *
         * <p>{@code true} replaces a random source set earlier, as {@link #secureRandom()} does;
         * {@code false} turns secure mode off and leaves any other source as it is.
         */
        public Builder secureRandom(boolean secureRandom) {
            if (secureRandom) {
                clearRandomSource();
            }
            this.secureRandom = secureRandom;
            return this;
        }

        /** Forgets the random source set so far, so that the setter that calls this sets the only one. */
        private void clearRandomSource() {
            this.numericSeed = OptionalLong.empty();
            this.stringSeed = Optional.empty();
            this.random = null;
            this.randomFactory = null;
            this.secureRandom = false;
        }

        /**
         * Character set used by string / char generators.
         */
        public Builder charset(Charset charset) {
            this.charset = Objects.requireNonNull(charset, "charset");
            return this;
        }

        /**
         * Length range (inclusive on both ends) for generated strings.
         */
        public Builder stringLength(int min, int max) {
            if (min < 1) throw new IllegalArgumentException("min string length must be >= 1");
            if (max < min) throw new IllegalArgumentException("max string length must be >= min");
            if (max == Integer.MAX_VALUE) {
                throw new IllegalArgumentException("max string length must be below Integer.MAX_VALUE");
            }
            this.minStringLength = min;
            this.maxStringLength = max;
            return this;
        }

        /**
         * Size range (inclusive on both ends) for generated collections / arrays.
         */
        public Builder collectionSize(int min, int max) {
            if (min < 0) throw new IllegalArgumentException("min collection size must be >= 0");
            if (max < min) throw new IllegalArgumentException("max collection size must be >= min");
            if (max == Integer.MAX_VALUE) {
                throw new IllegalArgumentException("max collection size must be below Integer.MAX_VALUE");
            }
            this.minCollectionSize = min;
            this.maxCollectionSize = max;
            return this;
        }

        /**
         * Maximum nesting depth for object generation. A nested object member past this depth is left
         * {@code null}, unless it is required (for example {@code @NotNull}), which fails generation
         * with the member's path.
         */
        public Builder objectMaxDepth(int objectMaxDepth) {
            if (objectMaxDepth < 1) {
                throw new IllegalArgumentException("objectMaxDepth must be >= 1");
            }
            this.objectMaxDepth = objectMaxDepth;
            return this;
        }

        /**
         * Controls whether generated values and type-level overrides overwrite non-default initialized
         * fields during object generation. A field-level override (by owner type and field name or by
         * field predicate, which includes {@code ObjectFaker} rules) replaces the initializer either way.
         */
        public Builder objectOverrideDefaultInitialization(boolean objectOverrideDefaultInitialization) {
            this.objectOverrideDefaultInitialization = objectOverrideDefaultInitialization;
            return this;
        }

        /**
         * Selects how non-record classes are constructed. The default invokes constructors safely.
         */
        public Builder objectConstructionPolicy(ObjectConstructionPolicy objectConstructionPolicy) {
            this.objectConstructionPolicy =
                    Objects.requireNonNull(objectConstructionPolicy, "objectConstructionPolicy must not be null");
            return this;
        }

        /**
         * Controls whether object-generation population errors are swallowed.
         *
         * <p>When {@code true}, affected fields are left at {@code null} / their primitive
         * default and each ignored failure is logged at SLF4J {@code DEBUG} level
         * so it remains diagnosable. Default: {@code false} (errors propagate as
         * {@code ObjectGenerationException}). An override that throws is such an error: its exception is
         * the cause of an {@code ObjectGenerationException} that names the member.
         *
         * <p>Only a member can be passed over. A failure of the root object itself still
         * propagates, after the failure listener has been told, since generation never returns
         * {@code null}: a root type override that throws, returns {@code null} or returns a
         * value of another type, and a root that cannot be constructed.
         */
        public Builder objectIgnoreErrors(boolean objectIgnoreErrors) {
            this.objectIgnoreErrors = objectIgnoreErrors;
            return this;
        }

        /**
         * Sets the synchronous listener for value-free generation report entries: one for each value that
         * object generation produces, naming its path, seed source, recipe settings, generator, matched
         * rule, constraints, safety policies and fallback decisions, never the value. Reporting draws
         * nothing from any random stream, so seeded output is the same with or without a listener, and
         * without one nothing is reported or built. A listener that throws is logged and ignored.
         *
         * @param generationReportListener the listener
         * @return this builder
         */
        public Builder generationReportListener(GenerationReportListener generationReportListener) {
            this.generationReportListener =
                    Objects.requireNonNull(generationReportListener, "generationReportListener must not be null");
            return this;
        }

        /**
         * Controls the order of the generation report. Off by default, which keeps the order of earlier
         * releases: each entry is delivered as its value is decided, so a nested object, a collection or an
         * element comes after the entries of its members, such as {@code Order.customer.name} before
         * {@code Order.customer}. When on, the report lists each of them before its members, so it reads from
         * the root down, and a generation delivers its entries to the listener once it ends, or once it fails,
         * rather than one at a time. The entries themselves are the same, and so are the generated values and
         * the recipe, which does not record this setting.
         *
         * @param parentsFirst {@code true} to list each parent before its members
         * @return this builder
         */
        public Builder generationReportParentsFirst(boolean parentsFirst) {
            this.generationReportParentsFirst = parentsFirst;
            return this;
        }

        /** Marks the configuration as restored from a recipe, once the recipe's seed is set. */
        Builder restoredFromRecipe() {
            this.restoredFromRecipe = true;
            return this;
        }

        /**
         * Sets the synchronous listener for value-sanitized object-generation failures.
         *
         * <p>The listener receives structured context, the cause class name, and an optional
         * replay identity. It never receives generated field values or the throwable itself.
         */
        public Builder generationFailureListener(GenerationFailureListener generationFailureListener) {
            this.generationFailureListener =
                    Objects.requireNonNull(generationFailureListener, "generationFailureListener must not be null");
            return this;
        }

        /**
         * Maps an abstract or interface type to the concrete implementation that object
         * generation instantiates for it, for a member of that type and for a root of it.
         *
         * <p>random-data-generator does not scan the classpath for implementations; this explicit
         * mapping is the supported way to populate abstract and interface fields. A sealed type
         * needs none, because it is generated as one of its permitted subclasses, but a mapping for
         * it wins, and a mapping for an abstract subclass that is not sealed makes that
         * subclass's implementation one of the choices.
         *
         * @param declaredType abstract class or interface declared by fields
         * @param implementationType concrete subtype to instantiate for those fields
         */
        public Builder objectSubtype(Class<?> declaredType, Class<?> implementationType) {
            Objects.requireNonNull(declaredType, "declaredType must not be null");
            Objects.requireNonNull(implementationType, "implementationType must not be null");
            if (!declaredType.isAssignableFrom(implementationType)) {
                throw new IllegalArgumentException("implementationType " + implementationType.getName()
                        + " is not assignable to " + declaredType.getName());
            }
            if (implementationType.isInterface() || Modifier.isAbstract(implementationType.getModifiers())) {
                throw new IllegalArgumentException(
                        "implementationType must be a concrete class, got: " + implementationType.getName());
            }
            objectSubtypes.put(declaredType, implementationType);
            return this;
        }

        /**
         * Global date range for object-generated temporal fields.
         */
        public Builder objectDateRange(LocalDate min, LocalDate max) {
            Objects.requireNonNull(min, "min must not be null");
            Objects.requireNonNull(max, "max must not be null");
            if (min.isAfter(max)) {
                throw new IllegalArgumentException("objectDateMin must be <= objectDateMax, got " + min + " > " + max);
            }
            this.objectDateMin = min;
            this.objectDateMax = max;
            return this;
        }

        /**
         * Controls how strongly semantic field-name matching influences object generation.
         */
        public Builder objectSemanticMode(ObjectGenerationSemanticMode objectSemanticMode) {
            this.objectSemanticMode = Objects.requireNonNull(objectSemanticMode, "objectSemanticMode");
            return this;
        }

        /**
         * Sets the registry used to resolve semantic object field names.
         */
        public Builder objectSemanticRegistry(SemanticFieldRegistry objectSemanticRegistry) {
            this.objectSemanticRegistry = Objects.requireNonNull(objectSemanticRegistry, "objectSemanticRegistry");
            return this;
        }

        /**
         * Sets the probability that nullable reference fields are generated as {@code null}, whatever would
         * give their value: a field with a semantic name, such as {@code email}, takes it too. A primitive,
         * a required field, a field with a {@code @Randomizer} or a constraint that gives its value, and
         * the elements of a collection are never {@code null} this way, and a field with an override keeps
         * the override's value.
         */
        public Builder objectNullProbability(double objectNullProbability) {
            this.objectNullProbability = requireProbability("objectNullProbability", objectNullProbability);
            return this;
        }

        /**
         * Sets the probability that {@code Optional<T>} fields are generated as {@code Optional.empty()}. An
         * optional whose content is required, such as {@code Optional<@NotNull String>}, is never empty, as
         * Bean Validation reads empty content as {@code null}; a constraint on the optional itself, such as
         * {@code @NotNull Optional<String>}, leaves the probability as it is.
         */
        public Builder objectOptionalEmptyProbability(double objectOptionalEmptyProbability) {
            this.objectOptionalEmptyProbability =
                    requireProbability("objectOptionalEmptyProbability", objectOptionalEmptyProbability);
            return this;
        }

        /**
         * Requests these field names, and only these, as unique within one object-generator sequence.
         * This replaces the default names, and with no names nothing is unique.
         *
         * @see #objectUniqueField(String)
         */
        public Builder objectUniqueFields(String... fieldNames) {
            Objects.requireNonNull(fieldNames, "fieldNames");
            this.objectUniqueFieldNames = normalizedFieldNames(fieldNames);
            this.objectRequestedUniqueFieldNames = new LinkedHashSet<>(this.objectUniqueFieldNames);
            return this;
        }

        /**
         * Requests one field name as unique within one object-generator sequence, keeping the names
         * already configured. A member with this name stays unique however its value is produced, and
         * generation fails when its values run out. The name is matched as given, so {@code id} says
         * nothing about {@code customerId}.
         */
        public Builder objectUniqueField(String fieldName) {
            String normalized = normalizeObjectFieldName(fieldName);
            this.objectUniqueFieldNames.add(normalized);
            this.objectRequestedUniqueFieldNames.add(normalized);
            return this;
        }

        /**
         * Restores both sets from a recipe. {@link #objectUniqueFields(String...)} alone would turn the
         * default names into requested ones.
         */
        Builder objectUniqueFieldsFromRecipe(String[] fieldNames, String[] requestedFieldNames) {
            objectUniqueFields(fieldNames);
            LinkedHashSet<String> requested = normalizedFieldNames(requestedFieldNames);
            if (!this.objectUniqueFieldNames.containsAll(requested)) {
                throw new IllegalArgumentException(
                        "Recipe setting 'object.requested-unique-fields' names a field missing from 'object.unique-fields'");
            }
            this.objectRequestedUniqueFieldNames = requested;
            return this;
        }

        /**
         * Maximum attempts used when generating a unique object field value. When every attempt repeats
         * a value, a name requested with {@link #objectUniqueField(String)} or
         * {@link #objectUniqueFields(String...)} fails generation, or with
         * {@link #objectIgnoreErrors(boolean)} the field gets its default. A name that is unique only by
         * default takes the last value drawn instead, and repeats from then on.
         */
        public Builder objectUniquenessMaxAttempts(int objectUniquenessMaxAttempts) {
            if (objectUniquenessMaxAttempts < 1) {
                throw new IllegalArgumentException("objectUniquenessMaxAttempts must be >= 1");
            }
            this.objectUniquenessMaxAttempts = objectUniquenessMaxAttempts;
            return this;
        }

        /**
         * Registers a type-level override for object generation.
         *
         * <p>The override is also the factory for a root object of {@code type}, so it can safely
         * construct interfaces, abstract types, or immutable values without reflective access.
         * Root factory results must be non-null and assignable to {@code type}.
         *
         * <p>An override that throws, of this or any other kind, fails generation with an
         * {@code ObjectGenerationException} that names the member and has the override's exception as its
         * cause, unless {@link #objectIgnoreErrors(boolean)} passes over it.
         */
        public <T> Builder objectOverride(Class<T> type, Generator<? extends T> generator) {
            Objects.requireNonNull(type, "type must not be null");
            Objects.requireNonNull(generator, "generator must not be null");
            objectTypeOverrides.put(type, generator);
            return this;
        }

        /**
         * Register a field-level override for object generation.
         *
         * <p>{@code fieldName} names a field, a record component, or a constructor parameter of
         * {@code ownerType}. Constructor parameters match by name only when the owner was compiled
         * with {@code -parameters}; otherwise they are addressed by position as
         * {@code constructorArg0}, {@code constructorArg1}, and so on.
         *
         * <p>A field that a superclass of {@code ownerType} declares is reached too, on objects of
         * {@code ownerType} and of its subclasses, unless the name is also a parameter of
         * {@code ownerType}'s own constructor. An override registered for the declaring class, and then a
         * predicate override that matches the field, come before it; of the overrides of several subclasses,
         * the one nearest the generated class applies. A name that matches no member of {@code ownerType}
         * makes generation fail with an {@link IllegalArgumentException} when it first builds an object of
         * {@code ownerType} or of a subclass, whatever {@link #objectIgnoreErrors(boolean)} says.
         */
        public <T extends @Nullable Object> Builder objectOverride(
                Class<?> ownerType, String fieldName, Generator<T> generator) {
            Objects.requireNonNull(ownerType, "ownerType must not be null");
            Objects.requireNonNull(fieldName, "fieldName must not be null");
            Objects.requireNonNull(generator, "generator must not be null");
            objectFieldOverrides.put(objectFieldKey(ownerType, fieldName), generator);
            return this;
        }

        /**
         * Registers a contextual type-level override for object generation.
         *
         * <p>For a root object, the context uses field name {@code "$root"}, the requested type as
         * owner, and depth zero. Contextual type overrides take precedence over plain type
         * overrides. Results must be non-null and assignable to {@code type}.
         */
        public <T> Builder objectOverride(Class<T> type, ContextualGenerator<? extends T> generator) {
            Objects.requireNonNull(type, "type must not be null");
            Objects.requireNonNull(generator, "generator must not be null");
            objectContextualTypeOverrides.put(type, generator);
            return this;
        }

        /**
         * Register a contextual field-level override for object generation. As with a plain field
         * override, the generator may return {@code null} for a reference field, so {@code T} may be
         * nullable. It names its member, reaches an inherited field and is checked as
         * {@link #objectOverride(Class, String, Generator)} describes; at the same owner it comes before a
         * plain field override.
         */
        public <T extends @Nullable Object> Builder objectOverride(
                Class<?> ownerType, String fieldName, ContextualGenerator<T> generator) {
            Objects.requireNonNull(ownerType, "ownerType must not be null");
            Objects.requireNonNull(fieldName, "fieldName must not be null");
            Objects.requireNonNull(generator, "generator must not be null");
            objectContextualFieldOverrides.put(objectFieldKey(ownerType, fieldName), generator);
            return this;
        }

        /**
         * Register a predicate field override for object generation.
         */
        public <T extends @Nullable Object> Builder objectOverride(Predicate<Field> predicate, Generator<T> generator) {
            Objects.requireNonNull(predicate, "predicate must not be null");
            Objects.requireNonNull(generator, "generator must not be null");
            objectPredicateFieldOverrides.add(new FieldGeneratorOverride(predicate, generator));
            return this;
        }

        /**
         * Register a context-aware predicate field override for object generation. As with a plain
         * predicate override, the generator may return {@code null} for a reference field, so {@code T}
         * may be nullable.
         */
        public <T extends @Nullable Object> Builder objectOverride(
                Predicate<Field> predicate, ContextualGenerator<T> generator) {
            Objects.requireNonNull(predicate, "predicate must not be null");
            Objects.requireNonNull(generator, "generator must not be null");
            objectContextualPredicateFieldOverrides.add(new ContextualFieldGeneratorOverride(predicate, generator));
            return this;
        }

        /**
         * Add a field-exclusion predicate for object generation.
         */
        public Builder objectExclude(Predicate<Field> predicate) {
            Objects.requireNonNull(predicate, "predicate must not be null");
            objectExclusionPredicates.add(predicate);
            return this;
        }

        /**
         * Exclude all object fields whose name equals {@code name}, and constructor parameters of
         * that name even when no field backs them.
         */
        public Builder objectExcludeField(String name) {
            Objects.requireNonNull(name, "name must not be null");
            objectExcludedFieldNames.add(name);
            return objectExclude(field -> field.getName().equals(name));
        }

        /**
         * Exclude all object fields whose declared type is exactly {@code type}.
         */
        public Builder objectExcludeType(Class<?> type) {
            Objects.requireNonNull(type, "type must not be null");
            objectTypeExclusionPredicates.add(candidate -> candidate == type);
            return this;
        }

        /**
         * Exclude all object fields whose declared type matches {@code predicate}.
         */
        public Builder objectExcludeType(Predicate<Class<?>> predicate) {
            Objects.requireNonNull(predicate, "predicate must not be null");
            objectTypeExclusionPredicates.add(predicate);
            return this;
        }

        /**
         * Locale for locale-aware generators (names, addresses, phone numbers, etc.).
         */
        public Builder locale(Locale locale) {
            this.locale = Objects.requireNonNull(locale, "locale");
            return this;
        }

        /**
         * Clock used by relative temporal generators and semantic object generation.
         */
        public Builder clock(Clock clock) {
            this.clock = Objects.requireNonNull(clock, "clock");
            return this;
        }

        /**
         * Labels this configuration with a named profile for replay diagnostics.
         */
        public Builder generationProfile(String generationProfile) {
            this.generationProfile = requireRecipeToken("generationProfile", generationProfile);
            return this;
        }

        /**
         * Selects the enforceable policy for generated payment-card numbers.
         *
         * <p>The default deliberately fails Luhn while preserving issuer shape and length. Choose
         * {@link PaymentCardSafetyPolicy#CHECKSUM_VALID} only for isolated validator fixtures.
         * {@link PaymentCardSafetyPolicy#STRIPE_SANDBOX} selects Stripe's fixed sandbox values
         * and requires Stripe sandbox/test API keys; it is not portable to another processor.
         *
         * @param paymentCardSafetyPolicy card-number safety policy
         * @return this builder
         */
        public Builder paymentCardSafetyPolicy(PaymentCardSafetyPolicy paymentCardSafetyPolicy) {
            this.paymentCardSafetyPolicy =
                    Objects.requireNonNull(paymentCardSafetyPolicy, "paymentCardSafetyPolicy must not be null");
            return this;
        }

        /**
         * Selects the enforceable policy for generated banking identifiers and account values.
         *
         * <p>The default is {@link BankingSafetyPolicy#DISABLED}. Select
         * {@link BankingSafetyPolicy#REALISTIC_UNCLASSIFIED} only for isolated fixtures that do
         * not leave the test boundary.
         *
         * @param bankingSafetyPolicy banking generation policy
         * @return this builder
         */
        public Builder bankingSafetyPolicy(BankingSafetyPolicy bankingSafetyPolicy) {
            this.bankingSafetyPolicy =
                    Objects.requireNonNull(bankingSafetyPolicy, "bankingSafetyPolicy must not be null");
            return this;
        }

        /**
         * Selects the enforceable policy for generated corporate tax identifiers.
         *
         * <p>The default is {@link BusinessTaxIdentifierSafetyPolicy#DISABLED}. Select
         * {@link BusinessTaxIdentifierSafetyPolicy#REALISTIC_UNCLASSIFIED} only for isolated
         * fixtures that do not leave the test boundary.
         *
         * @param businessTaxIdentifierSafetyPolicy corporate tax-identifier generation policy
         * @return this builder
         */
        public Builder businessTaxIdentifierSafetyPolicy(
                BusinessTaxIdentifierSafetyPolicy businessTaxIdentifierSafetyPolicy) {
            this.businessTaxIdentifierSafetyPolicy = Objects.requireNonNull(
                    businessTaxIdentifierSafetyPolicy, "businessTaxIdentifierSafetyPolicy must not be null");
            return this;
        }

        /**
         * Selects the enforceable policy for generated cryptocurrency destination-address shapes.
         *
         * <p>The default is {@link CryptoAddressSafetyPolicy#DISABLED}. Select
         * {@link CryptoAddressSafetyPolicy#REALISTIC_UNCLASSIFIED} only for isolated fixtures that
         * do not leave the test boundary.
         *
         * @param cryptoAddressSafetyPolicy cryptocurrency address generation policy
         * @return this builder
         */
        public Builder cryptoAddressSafetyPolicy(CryptoAddressSafetyPolicy cryptoAddressSafetyPolicy) {
            this.cryptoAddressSafetyPolicy =
                    Objects.requireNonNull(cryptoAddressSafetyPolicy, "cryptoAddressSafetyPolicy must not be null");
            return this;
        }

        /**
         * Selects the enforceable policy for generated ISIN and CUSIP values.
         *
         * <p>The default is {@link SecuritiesIdentifierSafetyPolicy#DISABLED}. Select
         * {@link SecuritiesIdentifierSafetyPolicy#REALISTIC_UNCLASSIFIED} only for isolated
         * fixtures that do not leave the test boundary.
         *
         * @param securitiesIdentifierSafetyPolicy securities-identifier generation policy
         * @return this builder
         */
        public Builder securitiesIdentifierSafetyPolicy(
                SecuritiesIdentifierSafetyPolicy securitiesIdentifierSafetyPolicy) {
            this.securitiesIdentifierSafetyPolicy = Objects.requireNonNull(
                    securitiesIdentifierSafetyPolicy, "securitiesIdentifierSafetyPolicy must not be null");
            return this;
        }

        /**
         * Selects the enforceable policy for locale-style phone-number output.
         *
         * <p>The default uses NANPA's fictional 555-0100 through 555-0199 range for North American
         * Numbering Plan (NANP) locales, which resolve to the United States or Canada
         * ({@code en_US}, {@code en_CA}, {@code fr_CA}, and the language-only {@code en}), and
         * Ofcom's ranges for TV and radio drama for United Kingdom locales such as {@code en_GB}
         * (mobile numbers 07700 900000 through 07700 900999 and 16 geographic landline blocks).
         * Other locales and custom templates remain unclassified.
         *
         * @param phoneNumberSafetyPolicy locale-style phone-number safety policy
         * @return this builder
         */
        public Builder phoneNumberSafetyPolicy(PhoneNumberSafetyPolicy phoneNumberSafetyPolicy) {
            this.phoneNumberSafetyPolicy =
                    Objects.requireNonNull(phoneNumberSafetyPolicy, "phoneNumberSafetyPolicy must not be null");
            return this;
        }

        /**
         * Selects the enforceable policy for generated national identity numbers.
         *
         * <p>The default is {@link NationalIdSafetyPolicy#DISABLED}. Select
         * {@link NationalIdSafetyPolicy#REALISTIC_UNCLASSIFIED} only for isolated fixtures that
         * do not leave the test boundary.
         *
         * @param nationalIdSafetyPolicy national-ID generation policy
         * @return this builder
         */
        public Builder nationalIdSafetyPolicy(NationalIdSafetyPolicy nationalIdSafetyPolicy) {
            this.nationalIdSafetyPolicy =
                    Objects.requireNonNull(nationalIdSafetyPolicy, "nationalIdSafetyPolicy must not be null");
            return this;
        }

        /**
         * Selects the enforceable policy for generated passport and driving-license identifiers.
         *
         * <p>The default is {@link IdentityDocumentSafetyPolicy#DISABLED}. Select
         * {@link IdentityDocumentSafetyPolicy#REALISTIC_UNCLASSIFIED} only for isolated fixtures
         * that do not leave the test boundary.
         *
         * @param identityDocumentSafetyPolicy identity-document generation policy
         * @return this builder
         */
        public Builder identityDocumentSafetyPolicy(IdentityDocumentSafetyPolicy identityDocumentSafetyPolicy) {
            this.identityDocumentSafetyPolicy = Objects.requireNonNull(
                    identityDocumentSafetyPolicy, "identityDocumentSafetyPolicy must not be null");
            return this;
        }

        /**
         * Selects the enforceable policy for the domains of generated email addresses.
         *
         * <p>The default is {@link EmailDomainPolicy#TEST_SAFE_RESERVED_DOMAINS}. Select
         * {@link EmailDomainPolicy#REALISTIC_UNCLASSIFIED} only for isolated fixtures that never
         * send mail; it restores popular mailbox-provider domains such as {@code gmail.com}.
         *
         * @param emailDomainPolicy email-domain policy
         * @return this builder
         */
        public Builder emailDomainPolicy(EmailDomainPolicy emailDomainPolicy) {
            this.emailDomainPolicy = Objects.requireNonNull(emailDomainPolicy, "emailDomainPolicy must not be null");
            return this;
        }

        /**
         * Selects the enforceable policy for generated network destinations.
         *
         * <p>The default is {@link NetworkSafetyPolicy#TEST_SAFE_RESERVED}. Select
         * {@link NetworkSafetyPolicy#REALISTIC_UNCLASSIFIED} only for isolated fixtures that never connect
         * to what they generate; it restores random public addresses and realistic domains.
         *
         * @param networkSafetyPolicy network safety policy
         * @return this builder
         */
        public Builder networkSafetyPolicy(NetworkSafetyPolicy networkSafetyPolicy) {
            this.networkSafetyPolicy =
                    Objects.requireNonNull(networkSafetyPolicy, "networkSafetyPolicy must not be null");
            return this;
        }

        /**
         * Labels the provider dataset version for deterministic replay diagnostics.
         */
        public Builder providerDatasetVersion(String providerDatasetVersion) {
            this.providerDatasetVersion = requireRecipeToken("providerDatasetVersion", providerDatasetVersion);
            return this;
        }

        /**
         * Registry context used by locale-aware generators.
         */
        public Builder registryContext(DataRegistryContext registryContext) {
            this.registryContext = Objects.requireNonNull(registryContext, "registryContext");
            return this;
        }

        private static double requireProbability(String name, double value) {
            if (Double.isNaN(value) || value < 0.0 || value > 1.0) {
                throw new IllegalArgumentException(name + " must be between 0.0 and 1.0");
            }
            return value;
        }

        private static LinkedHashSet<String> normalizedFieldNames(String[] fieldNames) {
            LinkedHashSet<String> normalized = new LinkedHashSet<>();
            for (String fieldName : fieldNames) {
                normalized.add(normalizeObjectFieldName(fieldName));
            }
            return normalized;
        }

        private static String normalizeObjectFieldName(String fieldName) {
            Objects.requireNonNull(fieldName, "fieldName");
            StringBuilder normalized = new StringBuilder(fieldName.length());
            for (int i = 0; i < fieldName.length(); i++) {
                char ch = fieldName.charAt(i);
                if (Character.isLetterOrDigit(ch)) {
                    normalized.append(Character.toLowerCase(ch));
                }
            }
            if (normalized.isEmpty()) {
                throw new IllegalArgumentException("fieldName must contain at least one letter or digit");
            }
            return normalized.toString();
        }

        private static String requireRecipeToken(String name, String value) {
            Objects.requireNonNull(value, name + " must not be null");
            if (value.isBlank() || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
                throw new IllegalArgumentException(name + " must be a non-blank single-line value");
            }
            return value;
        }

        /**
         * Builds the configuration. Its random source is the one this builder was given last, or a fresh
         * unseeded {@link Random} for each generator when it was given none.
         */
        public GeneratorConfig build() {
            return new GeneratorConfig(this);
        }
    }
}
