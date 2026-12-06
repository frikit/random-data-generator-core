/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator;

import io.github.frikit.rdg.generator.finance.BankingSafetyPolicy;
import io.github.frikit.rdg.generator.finance.CryptoAddressSafetyPolicy;
import io.github.frikit.rdg.generator.finance.PaymentCardSafetyPolicy;
import io.github.frikit.rdg.generator.finance.SecuritiesIdentifierSafetyPolicy;
import io.github.frikit.rdg.generator.location.PhoneNumberSafetyPolicy;
import io.github.frikit.rdg.generator.network.NetworkSafetyPolicy;
import io.github.frikit.rdg.generator.object.ObjectConstructionPolicy;
import io.github.frikit.rdg.generator.user.IdentityDocumentSafetyPolicy;
import io.github.frikit.rdg.generator.user.nationalid.NationalIdSafetyPolicy;
import io.github.frikit.rdg.internal.StreamSeeds;
import java.lang.module.ModuleDescriptor;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * A portable, versioned description of deterministic generation.
 *
 * <p>The serialized form is line-oriented, human-readable, and stable: every line is
 * {@code key=value}, required fields appear in a fixed order, and optional settings are sorted by
 * name. Values are UTF-8 form-encoded, so a recipe can safely carry arbitrary string seed text.
 *
 * <p>Recipe version and random algorithm are separate compatibility boundaries. Version {@value
 * #RECIPE_VERSION} uses {@value #ALGORITHM}; patch releases must preserve its child-stream and
 * {@link Random} behavior. A future algorithm change requires a new recipe version.
 *
 * <p>A recipe is {@code rdg-recipe/v4}: version {@code v4} derives every named stream with
 * {@link #deriveChildSeed(long, String)}, an FNV-1a 64 hash finished by the SplitMix64 finalizer, and every member
 * stream and semantic provider seed of a seeded object by name. A recipe of another version is rejected as
 * unsupported, with a message that names the version this release replays. Among them is {@code v3}, which
 * derived the same streams without the finalizer, so its seeds would give other values here.
 * A recipe that kRandom wrote has the format {@code krandom-recipe}; it is rejected with a message that says it
 * replays only with the kRandom release that wrote it.
 *
 * <p>A recipe does not record the Java runtime's time-zone database or locale data, so values that
 * follow them, such as zone IDs, zone offsets and formatted money amounts, can differ on another JDK.
 *
 * <p>A recipe records its locale as a BCP 47 language tag, so it holds only a locale that its tag reads
 * back as an equal {@link Locale}. {@code new Locale("no", "NO", "NY")}, whose tag is {@code nn-NO}, is not
 * one, and neither is a locale whose language or region is no well-formed subtag, such as
 * {@code new Locale("en_US")}: a configuration with such a locale has no recipe.
 */
public final class GenerationRecipe {

    /** Stable name for the line-oriented recipe format. */
    public static final String FORMAT = "rdg-recipe";

    /**
     * Current recipe format and replay-contract version.
     *
     * <p>This is a compile-time constant, so the compiler inlines its value into the code that reads
     * it: code compiled against one release keeps that release's value, even on a later release, until
     * it is compiled again.
     */
    public static final String RECIPE_VERSION = "v4";

    /** The format name of a recipe that kRandom, which this library continues, wrote. */
    private static final String KRANDOM_FORMAT = "krandom-recipe";

    /**
     * Random algorithm used by recipe version {@value #RECIPE_VERSION}: {@link Random}, seeded with the recipe's seed
     * and with the seeds that {@link #deriveChildSeed(long, String)} derives. The derivation itself is part of the
     * recipe version.
     */
    public static final String ALGORITHM = "java.util.Random-v1";

    /** Version label for the built-in provider datasets shipped by this library line. */
    public static final String BUILTIN_PROVIDER_DATASET_VERSION = "builtin-v1";

    /** Default profile label for configurations that were not created through a named profile. */
    public static final String CUSTOM_PROFILE = "custom";

    private static final String FORMAT_KEY = "format";
    private static final String RECIPE_VERSION_KEY = "recipe-version";
    private static final String LIBRARY_VERSION_KEY = "library-version";
    private static final String ALGORITHM_KEY = "algorithm";
    private static final String SEED_KEY = "seed";
    private static final String SEED_TEXT_KEY = "seed-text";
    private static final String LOCALE_KEY = "locale";
    private static final String CLOCK_INSTANT_KEY = "clock-instant";
    private static final String CLOCK_ZONE_KEY = "clock-zone";
    private static final String PROFILE_KEY = "profile";
    private static final String CONSTRUCTION_POLICY_KEY = "construction-policy";
    private static final String PROVIDER_DATASET_VERSION_KEY = "provider-dataset-version";
    private static final String SETTING_PREFIX = "setting.";
    /** No field names, because a setting cannot be blank. A name holds only letters and digits, so none is this. */
    private static final String NO_FIELD_NAMES = "-";

    private final String libraryVersion;
    private final String recipeVersion;
    private final String algorithm;
    private final long seed;
    private final @Nullable String seedText;
    private final Locale locale;
    private final Instant clockInstant;
    private final ZoneId clockZone;
    private final String profile;
    private final ObjectConstructionPolicy constructionPolicy;
    private final String providerDatasetVersion;
    private final Map<String, String> settings;

    private GenerationRecipe(Builder builder) {
        this.libraryVersion = requireToken("libraryVersion", builder.libraryVersion);
        this.recipeVersion = requireSupportedRecipeVersion(builder.recipeVersion);
        this.algorithm = requireSupportedAlgorithm(builder.algorithm);
        this.seed = builder.seed;
        this.seedText = builder.seedText;
        if (seedText != null && GeneratorConfig.deriveSeed(seedText) != seed) {
            throw new IllegalArgumentException("seedText must derive the configured seed");
        }
        this.locale = requirePortableLocale(builder.locale);
        this.clockInstant = Objects.requireNonNull(builder.clockInstant, "clockInstant must not be null");
        this.clockZone = Objects.requireNonNull(builder.clockZone, "clockZone must not be null");
        this.profile = requireToken("profile", builder.profile);
        this.constructionPolicy =
                Objects.requireNonNull(builder.constructionPolicy, "constructionPolicy must not be null");
        this.providerDatasetVersion = requireToken("providerDatasetVersion", builder.providerDatasetVersion);
        this.settings = Collections.unmodifiableMap(new TreeMap<>(builder.settings));
    }

    /**
     * Returns a builder populated with portable default metadata.
     *
     * @return recipe builder
     */
    static Builder builder() {
        return new Builder();
    }

    /**
     * Parses the stable line-oriented recipe representation.
     *
     * <p>Lines end with a line feed, as {@link #serialize()} writes them, or with a carriage return and a
     * line feed, as an editor or a checkout on Windows leaves them. A value that cannot be read, such as a
     * {@code locale} that is no well-formed language tag ({@code en_US} for {@code en-US}), a
     * {@code clock-instant} that is no ISO-8601 instant or a {@code clock-zone} that is no zone ID, fails
     * with a message that names its key.
     *
     * @param serialized serialized recipe text
     * @return parsed recipe
     * @throws IllegalArgumentException if the form is malformed, incomplete, or unsupported, such as a
     *                                  {@code krandom-recipe} recipe, which kRandom wrote, or an
     *                                  {@code rdg-recipe} of another version
     */
    public static GenerationRecipe parse(String serialized) {
        Objects.requireNonNull(serialized, "serialized must not be null");
        if (serialized.isBlank()) {
            throw new IllegalArgumentException("serialized recipe must not be blank");
        }

        Map<String, String> entries = new LinkedHashMap<>();
        String[] lines = serialized.split("\\r?\\n", -1);
        for (int lineNumber = 0; lineNumber < lines.length; lineNumber++) {
            String line = lines[lineNumber];
            if (line.isEmpty() && lineNumber == lines.length - 1) {
                continue;
            }
            int separator = line.indexOf('=');
            if (separator <= 0) {
                throw new IllegalArgumentException("Invalid recipe line " + (lineNumber + 1));
            }
            String key = line.substring(0, separator);
            if (!key.matches("[a-z][a-z0-9.-]*")) {
                throw new IllegalArgumentException("Invalid recipe key: " + key);
            }
            if (entries.putIfAbsent(key, decode(line.substring(separator + 1))) != null) {
                throw new IllegalArgumentException("Duplicate recipe key: " + key);
            }
        }

        if (KRANDOM_FORMAT.equals(entries.get(FORMAT_KEY))) {
            throw new IllegalArgumentException(kRandomRecipeMessage());
        }
        requireExact(entries, FORMAT_KEY, FORMAT);
        String recipeVersion = required(entries, RECIPE_VERSION_KEY);
        String algorithm = required(entries, ALGORITHM_KEY);
        Builder builder = builder()
                .recipeVersion(recipeVersion)
                .libraryVersion(required(entries, LIBRARY_VERSION_KEY))
                .algorithm(algorithm)
                .seed(parseLong(entries, SEED_KEY))
                .locale(parseLocale(required(entries, LOCALE_KEY)))
                .clock(
                        parseValue(
                                "key '" + CLOCK_INSTANT_KEY + "'",
                                required(entries, CLOCK_INSTANT_KEY),
                                Instant::parse),
                        parseValue("key '" + CLOCK_ZONE_KEY + "'", required(entries, CLOCK_ZONE_KEY), ZoneId::of))
                .profile(required(entries, PROFILE_KEY))
                .constructionPolicy(parseConstructionPolicy(required(entries, CONSTRUCTION_POLICY_KEY)))
                .providerDatasetVersion(required(entries, PROVIDER_DATASET_VERSION_KEY));
        String seedText = entries.remove(SEED_TEXT_KEY);
        if (seedText != null) {
            builder.seedText(seedText);
        }

        entries.remove(FORMAT_KEY);
        entries.remove(RECIPE_VERSION_KEY);
        entries.remove(LIBRARY_VERSION_KEY);
        entries.remove(ALGORITHM_KEY);
        entries.remove(SEED_KEY);
        entries.remove(LOCALE_KEY);
        entries.remove(CLOCK_INSTANT_KEY);
        entries.remove(CLOCK_ZONE_KEY);
        entries.remove(PROFILE_KEY);
        entries.remove(CONSTRUCTION_POLICY_KEY);
        entries.remove(PROVIDER_DATASET_VERSION_KEY);
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            if (!entry.getKey().startsWith(SETTING_PREFIX) || entry.getKey().length() == SETTING_PREFIX.length()) {
                throw new IllegalArgumentException("Unknown recipe key: " + entry.getKey());
            }
            builder.setting(entry.getKey().substring(SETTING_PREFIX.length()), entry.getValue());
        }
        return builder.build();
    }

    /**
     * Returns the current runtime library version when it is known.
     *
     * <p>A published jar carries its version twice: in its module descriptor, which is read when the
     * library runs as the named module {@code io.github.frikit.rdg}, and in its manifest, which is read
     * when it runs on the class path. Test and IDE classpaths may supply {@code rdg.version}; the final
     * fallback deliberately identifies that development metadata is unavailable rather than claiming a
     * release version.
     *
     * @return runtime library version label
     */
    public static String currentLibraryVersion() {
        return currentLibraryVersion(
                GenerationRecipe.class.getModule().getDescriptor(),
                GenerationRecipe.class.getPackage().getImplementationVersion());
    }

    // A class of a named module has no manifest version, and one on the class path has no module descriptor.
    static String currentLibraryVersion(@Nullable ModuleDescriptor module, @Nullable String manifestVersion) {
        if (module != null && module.rawVersion().isPresent()) {
            return module.rawVersion().get();
        }
        return manifestVersion != null ? manifestVersion : System.getProperty("rdg.version", "development");
    }

    /** @return library version that produced this recipe */
    public String getLibraryVersion() {
        return libraryVersion;
    }

    /** @return recipe compatibility version */
    public String getRecipeVersion() {
        return recipeVersion;
    }

    /** @return random and child-stream algorithm identifier */
    public String getAlgorithm() {
        return algorithm;
    }

    /** @return deterministic root seed */
    public long getSeed() {
        return seed;
    }

    /** @return original textual seed, or {@code null} when a numeric seed was used */
    public @Nullable String getSeedText() {
        return seedText;
    }

    /** @return locale used for locale-aware generators */
    public Locale getLocale() {
        return locale;
    }

    /** @return captured clock instant */
    public Instant getClockInstant() {
        return clockInstant;
    }

    /** @return captured clock zone */
    public ZoneId getClockZone() {
        return clockZone;
    }

    /** @return configuration profile label */
    public String getProfile() {
        return profile;
    }

    /** @return object construction policy */
    public ObjectConstructionPolicy getConstructionPolicy() {
        return constructionPolicy;
    }

    /** @return provider dataset version label */
    public String getProviderDatasetVersion() {
        return providerDatasetVersion;
    }

    /** @return immutable replay settings beyond the top-level recipe fields */
    public Map<String, String> getSettings() {
        return settings;
    }

    /**
     * Creates an independent child random source identified by a stable structural name.
     *
     * @param streamIdentity non-blank structural stream identity
     * @return fresh child random source
     */
    public Random childRandom(String streamIdentity) {
        return new Random(deriveChildSeed(seed, streamIdentity));
    }

    /**
     * Recreates a portable generator configuration with a fixed clock.
     *
     * <p>Every safety-policy setting, the email-domain policy and both sets of unique fields are
     * required, because they select which values generators produce; the serialized form of a seeded
     * configuration always records them. A setting this library does not recognize is rejected rather
     * than ignored, so a recipe never replays with other values than it describes.
     *
     * @return replay configuration
     * @throws IllegalArgumentException if this library does not recognize a recorded setting, a required
     *                                  setting is missing or incomplete, or a setting's value cannot be
     *                                  read, such as an {@code object.date-min} that is no ISO-8601 date
     */
    public GeneratorConfig toGeneratorConfig() {
        GeneratorConfig.Builder builder = GeneratorConfig.builder()
                .seed(seed)
                .locale(locale)
                .clock(Clock.fixed(clockInstant, clockZone))
                .generationProfile(profile)
                .providerDatasetVersion(providerDatasetVersion)
                .objectConstructionPolicy(constructionPolicy);
        if (seedText != null) {
            builder.seed(seedText);
        }
        applySettings(builder);
        return builder.restoredFromRecipe().build();
    }

    /**
     * Serializes this recipe in its stable portable form.
     *
     * @return stable human-readable recipe text
     */
    public String serialize() {
        return serialize(true);
    }

    /**
     * Serializes this recipe for logs, failure diagnostics, and test reports.
     *
     * <p>The numeric derived seed remains sufficient for exact replay, while original textual seed
     * material is omitted so diagnostics cannot reveal user-provided text.
     *
     * @return safe stable recipe text
     */
    public String serializeForDiagnostics() {
        return serialize(false);
    }

    private String serialize(boolean includeSeedText) {
        StringBuilder builder = new StringBuilder();
        append(builder, FORMAT_KEY, FORMAT);
        append(builder, RECIPE_VERSION_KEY, recipeVersion);
        append(builder, LIBRARY_VERSION_KEY, libraryVersion);
        append(builder, ALGORITHM_KEY, algorithm);
        append(builder, SEED_KEY, Long.toString(seed));
        if (includeSeedText && seedText != null) {
            append(builder, SEED_TEXT_KEY, seedText);
        }
        append(builder, LOCALE_KEY, locale.toLanguageTag());
        append(builder, CLOCK_INSTANT_KEY, clockInstant.toString());
        append(builder, CLOCK_ZONE_KEY, clockZone.getId());
        append(builder, PROFILE_KEY, profile);
        append(builder, CONSTRUCTION_POLICY_KEY, constructionPolicyId(constructionPolicy));
        append(builder, PROVIDER_DATASET_VERSION_KEY, providerDatasetVersion);
        for (Map.Entry<String, String> setting : settings.entrySet()) {
            append(builder, SETTING_PREFIX + setting.getKey(), setting.getValue());
        }
        return builder.toString();
    }

    @Override
    public String toString() {
        return serialize();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof GenerationRecipe recipe && serialize().equals(recipe.serialize());
    }

    @Override
    public int hashCode() {
        return serialize().hashCode();
    }

    /**
     * Derives the stable child seed used by recipe version {@value #RECIPE_VERSION}.
     *
     * <p>This is the low-level form of {@link #childRandom(String)} for internal generation
     * boundaries that already hold a deterministic parent seed.
     *
     * <p>The seed is the FNV-1a 64 hash of the parent seed's eight bytes, lowest first, and the identity's UTF-8
     * bytes, passed once through the SplitMix64 finalizer. The finalizer spreads every input bit over the whole
     * seed, so identities that differ only in their last character, such as {@code item1} and {@code item2}, give
     * seeds whose {@link Random} sequences do not correlate. A child of a child derives from the child's seed,
     * the finished value this method returned.
     *
     * @param parentSeed parent stream seed
     * @param streamIdentity non-blank structural stream identity
     * @return deterministic child seed
     */
    public static long deriveChildSeed(long parentSeed, String streamIdentity) {
        String identity = requireToken("streamIdentity", streamIdentity);
        return StreamSeeds.finish(
                StreamSeeds.fold(StreamSeeds.start(parentSeed), identity.getBytes(StandardCharsets.UTF_8)));
    }

    private void applySettings(GeneratorConfig.Builder builder) {
        String charset = settings.get("charset");
        if (charset != null) {
            builder.charset(Charset.forName(charset));
        }
        Integer stringMin = integerSetting("string.min");
        Integer stringMax = integerSetting("string.max");
        if (stringMin != null || stringMax != null) {
            builder.stringLength(requirePair("string.min", stringMin), requirePair("string.max", stringMax));
        }
        Integer collectionMin = integerSetting("collection.min");
        Integer collectionMax = integerSetting("collection.max");
        if (collectionMin != null || collectionMax != null) {
            builder.collectionSize(
                    requirePair("collection.min", collectionMin), requirePair("collection.max", collectionMax));
        }
        applyInteger(builder, "object.max-depth", builder::objectMaxDepth);
        applyBoolean(builder, "object.override-default-initialization", builder::objectOverrideDefaultInitialization);
        applyBoolean(builder, "object.ignore-errors", builder::objectIgnoreErrors);
        builder.paymentCardSafetyPolicy(PaymentCardSafetyPolicy.valueOf(requiredSetting("payment.card-safety-policy")));
        builder.bankingSafetyPolicy(BankingSafetyPolicy.valueOf(requiredSetting("banking.safety-policy")));
        builder.businessTaxIdentifierSafetyPolicy(
                BusinessTaxIdentifierSafetyPolicy.valueOf(requiredSetting("business-tax-identifier.safety-policy")));
        builder.cryptoAddressSafetyPolicy(
                CryptoAddressSafetyPolicy.valueOf(requiredSetting("crypto-address.safety-policy")));
        builder.securitiesIdentifierSafetyPolicy(
                SecuritiesIdentifierSafetyPolicy.valueOf(requiredSetting("securities-identifier.safety-policy")));
        builder.phoneNumberSafetyPolicy(PhoneNumberSafetyPolicy.valueOf(requiredSetting("phone-number.safety-policy")));
        builder.nationalIdSafetyPolicy(NationalIdSafetyPolicy.valueOf(requiredSetting("national-id.safety-policy")));
        builder.identityDocumentSafetyPolicy(
                IdentityDocumentSafetyPolicy.valueOf(requiredSetting("identity-document.safety-policy")));
        builder.emailDomainPolicy(EmailDomainPolicy.valueOf(requiredSetting("email.domain-policy")));
        builder.networkSafetyPolicy(NetworkSafetyPolicy.valueOf(requiredSetting("network.safety-policy")));
        applyEnum(builder, "object.semantic-mode", builder::objectSemanticMode);
        applyDouble(builder, "object.null-probability", builder::objectNullProbability);
        applyDouble(builder, "object.optional-empty-probability", builder::objectOptionalEmptyProbability);
        applyInteger(builder, "object.uniqueness-max-attempts", builder::objectUniquenessMaxAttempts);
        applyUniqueFields(builder);
        applyDateRange(builder);
        for (String key : settings.keySet()) {
            if (!isKnownSetting(key)) {
                throw new IllegalArgumentException("Unsupported recipe setting: " + key);
            }
        }
    }

    private void applyUniqueFields(GeneratorConfig.Builder builder) {
        builder.objectUniqueFieldsFromRecipe(
                fieldNames("object.unique-fields"), fieldNames("object.requested-unique-fields"));
    }

    private String[] fieldNames(String key) {
        String value = requiredSetting(key);
        return NO_FIELD_NAMES.equals(value) ? new String[0] : value.split(",", -1);
    }

    static String fieldNamesSetting(Set<String> fieldNames) {
        return fieldNames.isEmpty() ? NO_FIELD_NAMES : String.join(",", fieldNames);
    }

    private void applyDateRange(GeneratorConfig.Builder builder) {
        String min = settings.get("object.date-min");
        String max = settings.get("object.date-max");
        if (min != null || max != null) {
            builder.objectDateRange(
                    parseValue(
                            "setting 'object.date-min'",
                            requirePair("object.date-min", min),
                            java.time.LocalDate::parse),
                    parseValue(
                            "setting 'object.date-max'",
                            requirePair("object.date-max", max),
                            java.time.LocalDate::parse));
        }
    }

    private String requiredSetting(String key) {
        String value = settings.get(key);
        if (value == null) {
            throw new IllegalArgumentException("Recipe requires setting: " + key);
        }
        return value;
    }

    private @Nullable Integer integerSetting(String key) {
        String value = settings.get(key);
        return value == null ? null : Integer.valueOf(value);
    }

    private static int requirePair(String key, @Nullable Integer value) {
        if (value == null) {
            throw new IllegalArgumentException("Recipe requires setting: " + key);
        }
        return value;
    }

    private static String requirePair(String key, @Nullable String value) {
        if (value == null) {
            throw new IllegalArgumentException("Recipe requires setting: " + key);
        }
        return value;
    }

    private static boolean isKnownSetting(String key) {
        return switch (key) {
            case "charset",
                    "string.min",
                    "string.max",
                    "collection.min",
                    "collection.max",
                    "object.max-depth",
                    "object.override-default-initialization",
                    "object.ignore-errors",
                    "object.semantic-mode",
                    "object.null-probability",
                    "object.optional-empty-probability",
                    "object.unique-fields",
                    "object.requested-unique-fields",
                    "object.uniqueness-max-attempts",
                    "object.date-min",
                    "object.date-max",
                    "payment.card-safety-policy",
                    "banking.safety-policy",
                    "phone-number.safety-policy",
                    "national-id.safety-policy",
                    "identity-document.safety-policy",
                    "business-tax-identifier.safety-policy",
                    "crypto-address.safety-policy",
                    "securities-identifier.safety-policy",
                    "email.domain-policy",
                    "network.safety-policy" -> true;
            default -> false;
        };
    }

    private static void append(StringBuilder builder, String key, String value) {
        builder.append(key).append('=').append(encode(value)).append('\n');
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String required(Map<String, String> entries, String key) {
        String value = entries.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Recipe requires key: " + key);
        }
        return value;
    }

    private static long parseLong(Map<String, String> entries, String key) {
        try {
            return Long.parseLong(required(entries, key));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Recipe key '" + key + "' must be a long", ex);
        }
    }

    /**
     * The locale a recipe's language tag names. The tag must be well formed: {@link Locale#forLanguageTag}
     * reads one that is not, such as {@code en_US}, as far as it can, which is the root locale there.
     */
    private static Locale parseLocale(String tag) {
        parseValue("key '" + LOCALE_KEY + "'", tag, new Locale.Builder()::setLanguageTag);
        return Locale.forLanguageTag(tag);
    }

    /** A value read by a parser of the JDK, whose failure becomes one that names the key or setting. */
    private static <T> T parseValue(String name, String value, java.util.function.Function<String, T> parser) {
        try {
            return parser.apply(value);
        } catch (java.time.DateTimeException | java.util.IllformedLocaleException ex) {
            throw new IllegalArgumentException("Recipe " + name + " holds a value that cannot be read: " + value, ex);
        }
    }

    /** Whether a locale's language tag reads back as an equal locale, as a recipe's locale must. */
    static boolean isPortableLocale(Locale locale) {
        return Locale.forLanguageTag(locale.toLanguageTag()).equals(locale);
    }

    private static Locale requirePortableLocale(Locale locale) {
        Objects.requireNonNull(locale, "locale must not be null");
        if (!isPortableLocale(locale)) {
            throw new IllegalArgumentException("locale " + locale + " does not read back from its language tag, "
                    + locale.toLanguageTag() + ", so a recipe cannot record it");
        }
        return locale;
    }

    private static void requireExact(Map<String, String> entries, String key, String expected) {
        String actual = required(entries, key);
        if (!expected.equals(actual)) {
            throw new IllegalArgumentException("Unsupported " + key + ": " + actual);
        }
    }

    private static String requireSupportedRecipeVersion(String value) {
        String version = requireToken("recipeVersion", value);
        if (!RECIPE_VERSION.equals(version)) {
            throw new IllegalArgumentException("Unsupported recipe version: " + version + ". This release replays "
                    + FORMAT + "/" + RECIPE_VERSION + " recipes only: replay it with the release that wrote it,"
                    + " which its library-version line names, or record it again with this release.");
        }
        return version;
    }

    /** Why a kRandom recipe does not replay here. */
    private static String kRandomRecipeMessage() {
        return "Unsupported format: " + KRANDOM_FORMAT + ". kRandom wrote this recipe; random-data-generator,"
                + " which continues kRandom, names its recipes " + FORMAT + " and does not replay kRandom recipes."
                + " A " + KRANDOM_FORMAT + " recipe replays only with the kRandom release that its"
                + " library-version line names.";
    }

    private static String requireSupportedAlgorithm(String value) {
        String algorithm = requireToken("algorithm", value);
        if (!ALGORITHM.equals(algorithm)) {
            throw new IllegalArgumentException("Unsupported recipe algorithm: " + algorithm);
        }
        return algorithm;
    }

    private static String requireToken(String name, String value) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isBlank() || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0) {
            throw new IllegalArgumentException(name + " must be a non-blank single-line value");
        }
        return value;
    }

    private static String constructionPolicyId(ObjectConstructionPolicy policy) {
        return switch (policy) {
            case SAFE_CONSTRUCTORS -> "safe-constructors";
            case UNSAFE_CONSTRUCTOR_BYPASS -> "unsafe-constructor-bypass";
        };
    }

    private static ObjectConstructionPolicy parseConstructionPolicy(String value) {
        return switch (value) {
            case "safe-constructors" -> ObjectConstructionPolicy.SAFE_CONSTRUCTORS;
            case "unsafe-constructor-bypass" -> ObjectConstructionPolicy.UNSAFE_CONSTRUCTOR_BYPASS;
            default -> throw new IllegalArgumentException("Unsupported construction policy: " + value);
        };
    }

    private void applyInteger(
            GeneratorConfig.Builder builder,
            String key,
            java.util.function.IntFunction<GeneratorConfig.Builder> setter) {
        String value = settings.get(key);
        if (value != null) {
            setter.apply(Integer.parseInt(value));
        }
    }

    private void applyBoolean(
            GeneratorConfig.Builder builder,
            String key,
            java.util.function.Function<Boolean, GeneratorConfig.Builder> setter) {
        String value = settings.get(key);
        if (value != null) {
            if (!"true".equals(value) && !"false".equals(value)) {
                throw new IllegalArgumentException("Recipe setting '" + key + "' must be true or false");
            }
            setter.apply(Boolean.parseBoolean(value));
        }
    }

    private void applyEnum(
            GeneratorConfig.Builder builder,
            String key,
            java.util.function.Function<
                            io.github.frikit.rdg.generator.object.ObjectGenerationSemanticMode, GeneratorConfig.Builder>
                    setter) {
        String value = settings.get(key);
        if (value != null) {
            setter.apply(io.github.frikit.rdg.generator.object.ObjectGenerationSemanticMode.valueOf(value));
        }
    }

    private void applyDouble(
            GeneratorConfig.Builder builder,
            String key,
            java.util.function.Function<Double, GeneratorConfig.Builder> setter) {
        String value = settings.get(key);
        if (value != null) {
            setter.apply(Double.parseDouble(value));
        }
    }

    /** Builder for a {@link GenerationRecipe}. */
    static final class Builder {

        private String libraryVersion = currentLibraryVersion();
        private String recipeVersion = RECIPE_VERSION;
        private String algorithm = ALGORITHM;
        private long seed;
        private @Nullable String seedText;
        private Locale locale = Locale.US;
        private Instant clockInstant = Instant.EPOCH;
        private ZoneId clockZone = ZoneId.of("UTC");
        private String profile = CUSTOM_PROFILE;
        private ObjectConstructionPolicy constructionPolicy = ObjectConstructionPolicy.SAFE_CONSTRUCTORS;
        private String providerDatasetVersion = BUILTIN_PROVIDER_DATASET_VERSION;
        private final Map<String, String> settings = new TreeMap<>();

        private Builder() {}

        Builder libraryVersion(String libraryVersion) {
            this.libraryVersion = libraryVersion;
            return this;
        }

        /**
         * Sets the recipe version that {@link GenerationRecipe#parse(String)} read; {@link #build()} accepts
         * only {@link GenerationRecipe#RECIPE_VERSION}, the default.
         */
        Builder recipeVersion(String recipeVersion) {
            this.recipeVersion = recipeVersion;
            return this;
        }

        /**
         * Sets the algorithm that {@link GenerationRecipe#parse(String)} read; {@link #build()} accepts only
         * {@link GenerationRecipe#ALGORITHM}, the default.
         */
        Builder algorithm(String algorithm) {
            this.algorithm = algorithm;
            return this;
        }

        Builder seed(long seed) {
            this.seed = seed;
            return this;
        }

        /**
         * Sets the text the seed derives from, any non-blank text, as {@link GeneratorConfig.Builder#seed(String)}
         * accepts it. The serialized form encodes it, line breaks too.
         */
        Builder seedText(String seedText) {
            Objects.requireNonNull(seedText, "seedText must not be null");
            if (seedText.isBlank()) {
                throw new IllegalArgumentException("seedText must not be blank");
            }
            this.seedText = seedText;
            return this;
        }

        Builder locale(Locale locale) {
            this.locale = Objects.requireNonNull(locale, "locale must not be null");
            return this;
        }

        Builder clock(Instant clockInstant, ZoneId clockZone) {
            this.clockInstant = Objects.requireNonNull(clockInstant, "clockInstant must not be null");
            this.clockZone = Objects.requireNonNull(clockZone, "clockZone must not be null");
            return this;
        }

        Builder profile(String profile) {
            this.profile = requireToken("profile", profile);
            return this;
        }

        Builder constructionPolicy(ObjectConstructionPolicy constructionPolicy) {
            this.constructionPolicy = Objects.requireNonNull(constructionPolicy, "constructionPolicy must not be null");
            return this;
        }

        Builder providerDatasetVersion(String providerDatasetVersion) {
            this.providerDatasetVersion = requireToken("providerDatasetVersion", providerDatasetVersion);
            return this;
        }

        Builder setting(String name, String value) {
            String settingName = requireToken("setting name", name);
            if (!settingName.matches("[a-z][a-z0-9.-]*")) {
                throw new IllegalArgumentException("setting name has an invalid format: " + settingName);
            }
            settings.put(settingName, requireToken("setting value", value));
            return this;
        }

        GenerationRecipe build() {
            return new GenerationRecipe(this);
        }
    }
}
