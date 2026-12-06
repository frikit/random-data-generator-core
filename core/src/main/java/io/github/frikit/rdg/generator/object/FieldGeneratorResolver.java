/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import io.github.frikit.rdg.generator.ContextualGenerator;
import io.github.frikit.rdg.generator.GenerationContext;
import io.github.frikit.rdg.generator.GenerationRecipe;
import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Seedable;
import io.github.frikit.rdg.generator.base.BigIntegerGenerator;
import io.github.frikit.rdg.generator.base.CharGenerator;
import io.github.frikit.rdg.generator.base.EnumGenerator;
import io.github.frikit.rdg.generator.base.NumberGenerator;
import io.github.frikit.rdg.generator.base.StringGenerator;
import io.github.frikit.rdg.generator.datetime.DateGenerator;
import io.github.frikit.rdg.generator.datetime.InstantGenerator;
import io.github.frikit.rdg.generator.datetime.LegacyTimeZoneGenerator;
import io.github.frikit.rdg.generator.datetime.LocalDateTimeGenerator;
import io.github.frikit.rdg.generator.datetime.SqlDateGenerator;
import io.github.frikit.rdg.generator.datetime.SqlTimeGenerator;
import io.github.frikit.rdg.generator.datetime.SqlTimestampGenerator;
import io.github.frikit.rdg.generator.datetime.TimeGenerator;
import io.github.frikit.rdg.generator.datetime.UtilDateGenerator;
import io.github.frikit.rdg.generator.datetime.ZoneOffsetGenerator;
import io.github.frikit.rdg.generator.datetime.ZonedDateTimeGenerator;
import io.github.frikit.rdg.generator.failure.GenerationFailureCategory;
import io.github.frikit.rdg.generator.failure.GenerationFailureContext;
import io.github.frikit.rdg.generator.failure.GenerationOperation;
import io.github.frikit.rdg.generator.finance.CurrencyGenerator;
import io.github.frikit.rdg.generator.identifier.UuidGenerator;
import io.github.frikit.rdg.generator.locale.SupportedLocale;
import io.github.frikit.rdg.generator.location.CoordinatesGenerator;
import io.github.frikit.rdg.generator.network.UriGenerator;
import io.github.frikit.rdg.generator.network.UrlGenerator;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import io.github.frikit.rdg.generator.report.GenerationDecision;
import io.github.frikit.rdg.generator.report.GenerationStep;
import io.github.frikit.rdg.internal.Reseeding;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.MalformedURLException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.Stack;
import java.util.StringJoiner;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.Vector;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Internal resolver: maps a field's ({@link Type}, {@link Class}, name, owner) tuple
 * to a generated value.
 *
 * <p>Resolution order (first match wins):
 * <ol>
 *   <li>Contextual field-level override from {@link ObjectGeneratorConfig}, by owner type and
 *       field name, then by field predicate</li>
 *   <li>Field-level override from {@link ObjectGeneratorConfig} ({@code "OwnerType.fieldName"}),
 *       then by field predicate</li>
 *   <li>Contextual type-level override from {@link ObjectGeneratorConfig}</li>
 *   <li>Type-level override from {@link ObjectGeneratorConfig}</li>
 *   <li>Declarative {@link Randomizer} annotation on the field/component</li>
 *   <li>Bean Validation constraint annotation (e.g. {@code @Size}, {@code @Min}, {@code @Max})</li>
 *   <li>Built-in generator for Java primitives / wrappers / {@code String} / JSR-310 types /
 *       legacy {@code Date} and {@link Calendar} types / {@link UUID} / {@link BigDecimal} /
 *       {@link BigInteger}</li>
 *   <li>Enum: random constant</li>
 *   <li>Array ({@code T[]}): auto-populated with the shared collection-size defaults
 *       (default 1 to 10 elements)</li>
 *   <li>{@code List<T>} or {@code Set<T>}: auto-populated with the shared collection-size defaults
 *       and elements resolved from the declared generic element type</li>
 *   <li>{@code Map<K,V>}: auto-populated with the shared collection-size defaults</li>
 *   <li>{@code Optional<T>}: populated as {@code Optional.ofNullable(value)}, optionally
 *       respecting the configured empty-rate</li>
 *   <li>Cycle guard: a type that {@link ObjectPool} says is already being built on the path is not
 *       built again. The member is {@code null}, and a collection, array, map or optional of the type
 *       is empty</li>
 *   <li>Depth guard: if {@code currentDepth >= maxDepth} return primitive zero / {@code null}, or
 *       fail with field context when the member itself is required</li>
 *   <li>Nested class or record: delegate to a child {@link ObjectGenerator}</li>
 *   <li>Unsupported type: fail with field context, or return primitive zero / {@code null}
 *       in explicit lenient mode</li>
 * </ol>
 */
final class FieldGeneratorResolver {

    private static final String OBJECT_CHARACTER_POOL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final List<String> ZONE_IDS =
            ZoneId.getAvailableZoneIds().stream().sorted().toList();
    private static final long MILLIS_PER_DAY = Duration.ofDays(1).toMillis();

    static final int DEFAULT_MIN_ELEMENT_COUNT = GeneratorConfig.defaults().getMinCollectionSize();
    static final int DEFAULT_MAX_ELEMENT_COUNT = GeneratorConfig.defaults().getMaxCollectionSize();

    /**
     * Safe zero-values used when a primitive field cannot be assigned its resolved value
     * (e.g. at max depth, or when {@code ignoreErrors=true}).
     */
    private static final Map<Class<?>, Object> PRIMITIVE_DEFAULTS = new HashMap<>();

    private static final Map<Class<?>, Function<String, Object>> ARGUMENT_PARSERS = new HashMap<>();

    static {
        PRIMITIVE_DEFAULTS.put(byte.class, (byte) 0);
        PRIMITIVE_DEFAULTS.put(short.class, (short) 0);
        PRIMITIVE_DEFAULTS.put(int.class, 0);
        PRIMITIVE_DEFAULTS.put(long.class, 0L);
        PRIMITIVE_DEFAULTS.put(float.class, 0.0f);
        PRIMITIVE_DEFAULTS.put(double.class, 0.0);
        PRIMITIVE_DEFAULTS.put(char.class, '\0');
        PRIMITIVE_DEFAULTS.put(boolean.class, false);
    }

    static {
        ARGUMENT_PARSERS.put(String.class, s -> s);
        ARGUMENT_PARSERS.put(int.class, Integer::parseInt);
        ARGUMENT_PARSERS.put(Integer.class, Integer::valueOf);
        ARGUMENT_PARSERS.put(long.class, Long::parseLong);
        ARGUMENT_PARSERS.put(Long.class, Long::valueOf);
        ARGUMENT_PARSERS.put(double.class, Double::parseDouble);
        ARGUMENT_PARSERS.put(Double.class, Double::valueOf);
        ARGUMENT_PARSERS.put(float.class, Float::parseFloat);
        ARGUMENT_PARSERS.put(Float.class, Float::valueOf);
        ARGUMENT_PARSERS.put(boolean.class, Boolean::parseBoolean);
        ARGUMENT_PARSERS.put(Boolean.class, Boolean::valueOf);
        ARGUMENT_PARSERS.put(short.class, Short::parseShort);
        ARGUMENT_PARSERS.put(Short.class, Short::valueOf);
        ARGUMENT_PARSERS.put(byte.class, Byte::parseByte);
        ARGUMENT_PARSERS.put(Byte.class, Byte::valueOf);
        ARGUMENT_PARSERS.put(char.class, FieldGeneratorResolver::parseChar);
        ARGUMENT_PARSERS.put(Character.class, FieldGeneratorResolver::parseChar);
        ARGUMENT_PARSERS.put(BigInteger.class, BigInteger::new);
        ARGUMENT_PARSERS.put(BigDecimal.class, BigDecimal::new);
        ARGUMENT_PARSERS.put(java.util.Date.class, FieldGeneratorResolver::parseUtilDate);
        ARGUMENT_PARSERS.put(java.sql.Date.class, java.sql.Date::valueOf);
        ARGUMENT_PARSERS.put(java.sql.Time.class, java.sql.Time::valueOf);
        ARGUMENT_PARSERS.put(java.sql.Timestamp.class, java.sql.Timestamp::valueOf);
        ARGUMENT_PARSERS.put(LocalDate.class, LocalDate::parse);
        ARGUMENT_PARSERS.put(LocalTime.class, LocalTime::parse);
        ARGUMENT_PARSERS.put(LocalDateTime.class, LocalDateTime::parse);
    }

    private final ObjectGeneratorConfig config;
    private final GeneratorConfig generatorConfig;
    /**
     * What resolution gives for a value whose type is already being built on the path. A member takes it
     * as {@code null}; a collection, array, map or optional takes it as the end of its elements, and
     * comes out empty.
     */
    private static final Object CYCLE_CUT = new Object();

    private final ObjectPool pool;
    private final UniqueFieldTracker uniqueFieldTracker;
    private final @Nullable Long generationSeed;
    private final boolean namedChildStreams;
    private final Random sequenceRandom;
    /** Whether the caller supplies the random source, as a {@link Random} or a factory, rather than a seed. */
    private final boolean callerSuppliedSource;

    private final Map<Class<?>, Generator<?>> builtins;
    /** The semantic string generators, which {@code STRUCTURAL_ONLY} has none of. */
    private final @Nullable SemanticStringGenerators semanticStringGenerators;

    private final Map<String, Map<Class<?>, Generator<?>>> semanticTypedGenerators;
    private final ObjectGenerationSemanticMode semanticMode;
    private final SemanticFieldRegistry semanticRegistry;
    private final Set<String> uniqueFieldNames;
    private final ObjectGenerationFailurePolicy failurePolicy;
    private final Map<TypeVariable<?>, Type> typeBindings;
    private final String objectPath;
    /** The class of the object whose members this resolves, or {@code null} where no object is known. */
    private final @Nullable Class<?> builtType;

    private final @Nullable GenerationReporter reporter;
    private GenerationReporter.@Nullable Trace currentTrace;
    /**
     * The semantic generators that {@code @Fake} uses under {@code STRUCTURAL_ONLY}, which has none of its
     * own. They are built on the first {@code @Fake}, from a seed derived by name, so a type without one
     * draws exactly what it drew before.
     */
    private @Nullable SemanticStringGenerators structuralFakeStrings;

    private @Nullable Map<String, Map<Class<?>, Generator<?>>> structuralFakeTyped;

    /** The built-in generators of types that are built on first use, such as {@link Locale}. */
    private final Map<Class<?>, Generator<?>> lazyBuiltins = new HashMap<>();

    FieldGeneratorResolver(
            ObjectGeneratorConfig config,
            ObjectPool pool,
            UniqueFieldTracker uniqueFieldTracker,
            @Nullable Long generationSeed,
            Map<? extends TypeVariable<?>, ? extends Type> typeBindings,
            String objectPath) {
        this(config, pool, uniqueFieldTracker, generationSeed, typeBindings, objectPath, null);
    }

    /**
     * A resolver for the members of an object of {@code builtType}, whose by-name overrides are checked
     * against its members here, before any member is generated.
     */
    FieldGeneratorResolver(
            ObjectGeneratorConfig config,
            ObjectPool pool,
            UniqueFieldTracker uniqueFieldTracker,
            @Nullable Long generationSeed,
            Map<? extends TypeVariable<?>, ? extends Type> typeBindings,
            String objectPath,
            @Nullable Class<?> builtType) {
        if (builtType != null) {
            ByNameOverrides.check(config, uniqueFieldTracker, builtType);
        }
        this.builtType = builtType;
        this.config = config;
        this.generatorConfig = config.getGeneratorConfig();
        this.pool = pool;
        this.uniqueFieldTracker = uniqueFieldTracker;
        this.generationSeed = generationSeed;
        this.namedChildStreams = ObjectFieldStreamPlanner.usesNamedChildStreams(generationSeed);
        this.sequenceRandom = generationSeed != null ? new Random(generationSeed) : this.generatorConfig.createRandom();
        this.callerSuppliedSource = this.generatorConfig.getRandom().isPresent()
                || this.generatorConfig.getRandomFactory().isPresent();
        this.builtins = buildBuiltins(config, this.generatorConfig, this.sequenceRandom);
        this.semanticRegistry = config.getSemanticRegistry();
        this.semanticMode = config.getSemanticMode();
        if (semanticMode == ObjectGenerationSemanticMode.STRUCTURAL_ONLY) {
            this.semanticStringGenerators = null;
            this.semanticTypedGenerators = Map.of();
        } else {
            this.semanticStringGenerators = buildSemanticStringGenerators(
                    this.generatorConfig, this.sequenceRandom, this.semanticRegistry, generationSeed);
            this.semanticTypedGenerators = buildSemanticTypedGenerators(
                    this.config,
                    this.generatorConfig,
                    this.sequenceRandom,
                    Objects.requireNonNull(this.builtins.get(ZoneOffset.class), "builtin ZoneOffset generator"));
        }
        this.uniqueFieldNames = config.getUniqueFieldNames();
        ObjectGeneratorConfig recipeSource = config;
        this.failurePolicy = new ObjectGenerationFailurePolicy(
                config.isIgnoreErrors(),
                generatorConfig.getGenerationFailureListener(),
                () -> recipeSource.generationRecipe().map(GenerationRecipe::serializeForDiagnostics));
        this.typeBindings = Map.copyOf(Objects.requireNonNull(typeBindings, "typeBindings must not be null"));
        this.objectPath = Objects.requireNonNull(objectPath, "objectPath must not be null");
        this.reporter = GenerationReporter.of(config, namedChildStreams);
    }

    private static Map<Class<?>, Generator<?>> buildBuiltins(
            ObjectGeneratorConfig cfg, GeneratorConfig generatorConfig, Random seedSource) {
        Map<Class<?>, Generator<?>> m = new HashMap<>();

        Long byteSeed = nextDeterministicSeed(generatorConfig, seedSource);
        Long shortSeed = nextDeterministicSeed(generatorConfig, seedSource);
        Long intSeed = nextDeterministicSeed(generatorConfig, seedSource);
        Long longSeed = nextDeterministicSeed(generatorConfig, seedSource);
        Long floatSeed = nextDeterministicSeed(generatorConfig, seedSource);
        Long doubleSeed = nextDeterministicSeed(generatorConfig, seedSource);
        Long charSeed = nextDeterministicSeed(generatorConfig, seedSource);
        Long booleanSeed = nextDeterministicSeed(generatorConfig, seedSource);

        Generator<Byte> byteGenerator = byteGenerator(byteSeed, seedSource, Byte.MIN_VALUE, Byte.MAX_VALUE);
        Generator<Short> shortGenerator = shortGenerator(shortSeed, seedSource, Short.MIN_VALUE, Short.MAX_VALUE);
        Generator<Integer> intGenerator = intGenerator(intSeed, seedSource, Integer.MIN_VALUE, Integer.MAX_VALUE);
        Generator<Long> longGenerator = longGenerator(longSeed, seedSource, Long.MIN_VALUE, Long.MAX_VALUE);
        Generator<Float> floatGenerator = floatGenerator(floatSeed, seedSource, 0f, 1f, null);
        Generator<Double> doubleGenerator = doubleGenerator(doubleSeed, seedSource, 0.0, 1.0, null);
        Generator<Character> charGenerator = lazyGenerator(() -> charGenerator(charSeed, seedSource));
        Generator<Boolean> booleanGenerator = booleanGenerator(booleanSeed, seedSource);
        Long stringSeed = nextDeterministicSeed(generatorConfig, seedSource);
        Generator<String> stringGenerator =
                lazyGenerator(() -> buildStringGenerator(generatorConfig, stringSeed, seedSource));
        Generator<BigDecimal> bigDecimalGenerator =
                bigDecimalGenerator(nextDeterministicSeed(generatorConfig, seedSource), seedSource, "0", "1000000", 2);
        Generator<BigInteger> bigIntegerGenerator =
                bigIntegerGenerator(nextDeterministicSeed(generatorConfig, seedSource), seedSource, 0L, Long.MAX_VALUE);
        Generator<Number> numberGenerator =
                lazyGenerator(lazyDerived(generatorConfig, seedSource, NumberGenerator::new));
        Generator<AtomicInteger> atomicIntegerGenerator = () -> new AtomicInteger(intGenerator.generate());
        Generator<AtomicLong> atomicLongGenerator = () -> new AtomicLong(longGenerator.generate());

        m.put(byte.class, byteGenerator);
        m.put(Byte.class, byteGenerator);
        m.put(short.class, shortGenerator);
        m.put(Short.class, shortGenerator);
        m.put(int.class, intGenerator);
        m.put(Integer.class, intGenerator);
        m.put(long.class, longGenerator);
        m.put(Long.class, longGenerator);
        m.put(float.class, floatGenerator);
        m.put(Float.class, floatGenerator);
        m.put(double.class, doubleGenerator);
        m.put(Double.class, doubleGenerator);
        m.put(char.class, charGenerator);
        m.put(Character.class, charGenerator);
        m.put(boolean.class, booleanGenerator);
        m.put(Boolean.class, booleanGenerator);
        m.put(String.class, stringGenerator);
        m.put(Number.class, numberGenerator);
        m.put(BigDecimal.class, bigDecimalGenerator);
        m.put(BigInteger.class, bigIntegerGenerator);
        m.put(AtomicInteger.class, atomicIntegerGenerator);
        m.put(AtomicLong.class, atomicLongGenerator);

        LocalDate lo = cfg.getDateMin() != null ? cfg.getDateMin() : LocalDate.of(1970, 1, 1);
        LocalDate hi = cfg.getDateMax() != null ? cfg.getDateMax() : LocalDate.of(2100, 12, 31);
        Generator<LocalDate> localDateGenerator = buildDateGenerator(generatorConfig, seedSource, lo, hi);
        Generator<LocalTime> localTimeGenerator =
                lazyGenerator(lazyDerived(generatorConfig, seedSource, TimeGenerator::new));
        Generator<LocalDateTime> localDateTimeGenerator =
                buildLocalDateTimeGenerator(generatorConfig, seedSource, lo, hi);
        Generator<Instant> instantGenerator = buildInstantGenerator(generatorConfig, seedSource, lo, hi);
        Generator<ZonedDateTime> zonedDateTimeGenerator =
                buildZonedDateTimeGenerator(generatorConfig, seedSource, lo, hi);
        Generator<ZoneOffset> offsetTimeOffsets =
                lazyGenerator(lazyDerived(generatorConfig, seedSource, ZoneOffsetGenerator::new));
        Generator<OffsetTime> offsetTimeGenerator =
                () -> localTimeGenerator.generate().atOffset(offsetTimeOffsets.generate());
        Random yearRandom = randomFor(generatorConfig, seedSource);
        Generator<Year> yearGenerator = () -> Year.of(yearRandom.nextInt(lo.getYear(), hi.getYear() + 1));
        Generator<YearMonth> yearMonthGenerator = () -> YearMonth.from(localDateGenerator.generate());
        Generator<MonthDay> monthDayGenerator = () -> MonthDay.from(localDateGenerator.generate());
        Random durationRandom = randomFor(generatorConfig, seedSource);
        Generator<Duration> durationGenerator =
                () -> Duration.ofSeconds(durationRandom.nextLong(0, 10L * 365 * 24 * 60 * 60 + 1));
        Random periodRandom = randomFor(generatorConfig, seedSource);
        Generator<Period> periodGenerator =
                () -> Period.of(periodRandom.nextInt(0, 11), periodRandom.nextInt(0, 12), periodRandom.nextInt(0, 31));
        Random zoneRandom = randomFor(generatorConfig, seedSource);
        Generator<ZoneId> zoneIdGenerator = () -> ZoneId.of(ZONE_IDS.get(zoneRandom.nextInt(ZONE_IDS.size())));
        Generator<ZoneOffset> zoneOffsetGenerator =
                lazyGenerator(lazyDerived(generatorConfig, seedSource, ZoneOffsetGenerator::new));
        // A zone's own offset can have seconds, so an offset date-time keeps only its local date-time.
        Generator<OffsetDateTime> offsetDateTimeGenerator =
                () -> zonedDateTimeGenerator.generate().toLocalDateTime().atOffset(zoneOffsetGenerator.generate());
        // A calendar is a zoned date-time from the same generator, so it draws no seed of its own.
        Generator<GregorianCalendar> calendarGenerator = () -> calendarOf(zonedDateTimeGenerator.generate());
        Generator<java.util.Date> utilDateGenerator = buildUtilDateGenerator(generatorConfig, seedSource, lo, hi);
        Generator<java.sql.Date> sqlDateGenerator = buildSqlDateGenerator(generatorConfig, seedSource, lo, hi);
        Generator<java.sql.Time> sqlTimeGenerator =
                lazyGenerator(lazyDerived(generatorConfig, seedSource, SqlTimeGenerator::new));
        Generator<java.sql.Timestamp> sqlTimestampGenerator =
                buildSqlTimestampGenerator(generatorConfig, seedSource, lo, hi);
        Generator<UUID> uuidGenerator = lazyGenerator(lazyDerived(generatorConfig, seedSource, UuidGenerator::new));
        Generator<TimeZone> timeZoneGenerator =
                lazyGenerator(lazyDerived(generatorConfig, seedSource, LegacyTimeZoneGenerator::new));
        Supplier<UriGenerator> uriStringGenerator = lazyDerived(generatorConfig, seedSource, UriGenerator::new);
        Supplier<UrlGenerator> urlStringGenerator = lazyDerived(generatorConfig, seedSource, UrlGenerator::new);
        Generator<URI> uriGenerator = () -> URI.create(uriStringGenerator.get().generate());
        Generator<java.net.URL> urlGenerator =
                () -> toUrl(URI.create(urlStringGenerator.get().generate("https")));

        m.put(LocalDate.class, localDateGenerator);
        m.put(LocalTime.class, localTimeGenerator);
        m.put(LocalDateTime.class, localDateTimeGenerator);
        m.put(Instant.class, instantGenerator);
        m.put(ZonedDateTime.class, zonedDateTimeGenerator);
        m.put(OffsetDateTime.class, offsetDateTimeGenerator);
        m.put(OffsetTime.class, offsetTimeGenerator);
        m.put(Year.class, yearGenerator);
        m.put(YearMonth.class, yearMonthGenerator);
        m.put(MonthDay.class, monthDayGenerator);
        m.put(Duration.class, durationGenerator);
        m.put(Period.class, periodGenerator);
        m.put(ZoneId.class, zoneIdGenerator);
        m.put(ZoneOffset.class, zoneOffsetGenerator);
        m.put(java.util.Date.class, utilDateGenerator);
        m.put(java.sql.Date.class, sqlDateGenerator);
        m.put(java.sql.Time.class, sqlTimeGenerator);
        m.put(java.sql.Timestamp.class, sqlTimestampGenerator);
        m.put(Calendar.class, calendarGenerator);
        m.put(GregorianCalendar.class, calendarGenerator);
        m.put(UUID.class, uuidGenerator);
        m.put(TimeZone.class, timeZoneGenerator);
        m.put(URI.class, uriGenerator);
        m.put(java.net.URL.class, urlGenerator);
        return Collections.unmodifiableMap(m);
    }

    /**
     * A non-lenient Gregorian calendar holding this date-time in its zone, with ISO week rules, as
     * {@link io.github.frikit.rdg.generator.datetime.CalendarGenerator} gives.
     */
    static GregorianCalendar calendarOf(ZonedDateTime value) {
        GregorianCalendar calendar = GregorianCalendar.from(value);
        calendar.setLenient(false);
        return calendar;
    }

    private static java.net.URL toUrl(URI uri) {
        try {
            return uri.toURL();
        } catch (MalformedURLException | IllegalArgumentException e) {
            throw new ObjectGenerationException("Generated URI could not be converted to URL", e);
        }
    }

    private static @Nullable Long nextDeterministicSeed(GeneratorConfig config, Random seedSource) {
        return config.getSeed().isPresent() ? seedSource.nextLong() : null;
    }

    private static GeneratorConfig configWithSeed(GeneratorConfig config, @Nullable Long seed) {
        return seed != null ? config.toBuilder().seed(seed).build() : config;
    }

    /**
     * Draws the derived configuration's seed now, keeping the resolver's draw order unchanged, but
     * builds the configuration and generator only on first use. A resolver is created for every
     * object (and every member with named streams), and most of its generators are never used.
     */
    private static <G> Supplier<G> lazyDerived(
            GeneratorConfig config, Random seedSource, Function<GeneratorConfig, G> factory) {
        Long seed = nextDeterministicSeed(config, seedSource);
        return lazy(() -> factory.apply(configWithSeed(config, seed)));
    }

    private static <T> Generator<T> lazyGenerator(Supplier<? extends Generator<T>> factory) {
        Supplier<? extends Generator<T>> generator = lazy(factory);
        return () -> generator.get().generate();
    }

    private static <G> Supplier<G> lazy(Supplier<G> factory) {
        return new Supplier<>() {
            private @Nullable G value;

            @Override
            public G get() {
                if (value == null) {
                    value = factory.get();
                }
                return value;
            }
        };
    }

    private static Random randomFor(GeneratorConfig config, Random seedSource) {
        Long seed = nextDeterministicSeed(config, seedSource);
        return seed != null ? new Random(seed) : seedSource;
    }

    private static CharGenerator buildCharGenerator(long seed) {
        return CharGenerator.builder().uppercase().lowercase().seed(seed).build();
    }

    private static Generator<Character> charGenerator(@Nullable Long seed, Random source) {
        if (seed != null) {
            return buildCharGenerator(seed);
        }
        return () -> OBJECT_CHARACTER_POOL.charAt(source.nextInt(OBJECT_CHARACTER_POOL.length()));
    }

    /**
     * Returns the random source of one scalar generator: a fresh {@link Random} started from the
     * engine-derived seed when the configuration is seeded, otherwise the resolver's shared source.
     *
     * <p>A resolver is created for every object, so the scalar generators below draw from this
     * source directly instead of building a seeded {@link GeneratorConfig} per generator. Each draws
     * exactly what the corresponding base generator draws, so seeded output is unchanged.
     */
    private static Random streamFor(@Nullable Long seed, Random source) {
        return seed != null ? new Random(seed) : source;
    }

    private static Generator<Boolean> booleanGenerator(@Nullable Long seed, Random source) {
        if (seed == null) {
            return source::nextBoolean;
        }
        Random random = new Random(seed);
        // The even-odds draw of BooleanGenerator, which seeded objects have always used.
        return () -> random.nextInt(100) < 50;
    }

    private static Generator<String> buildStringGenerator(GeneratorConfig config, @Nullable Long seed, Random source) {
        if (seed == null) {
            Generator<Character> characters = charGenerator(null, source);
            return () -> {
                int length = config.getMinStringLength() == config.getMaxStringLength()
                        ? config.getMinStringLength()
                        : (int) source.nextLong(config.getMinStringLength(), (long) config.getMaxStringLength() + 1L);
                StringBuilder value = new StringBuilder(length);
                for (int i = 0; i < length; i++) {
                    value.append(characters.generate());
                }
                return value.toString();
            };
        }
        StringGenerator.Builder builder = StringGenerator.builder()
                .minLength(config.getMinStringLength())
                .maxLength(config.getMaxStringLength())
                .charGenerator(buildCharGenerator(seed));
        return builder.seed(seed).build();
    }

    private static Generator<Byte> byteGenerator(@Nullable Long seed, Random source, byte min, byte maxExclusive) {
        Random random = streamFor(seed, source);
        return () -> (byte) random.nextInt(min, maxExclusive);
    }

    private static Generator<Short> shortGenerator(@Nullable Long seed, Random source, short min, short maxExclusive) {
        Random random = streamFor(seed, source);
        return () -> (short) random.nextInt(min, maxExclusive);
    }

    private static Generator<LocalDate> buildDateGenerator(
            GeneratorConfig config, Random seedSource, LocalDate min, LocalDate max) {
        if (min.equals(LocalDate.of(1970, 1, 1)) && max.equals(LocalDate.of(2100, 12, 31))) {
            return lazyGenerator(lazyDerived(config, seedSource, DateGenerator::new));
        }
        Long seed = nextDeterministicSeed(config, seedSource);
        if (seed != null) {
            return lazyGenerator(() -> {
                DateGenerator generator = new DateGenerator(min, max);
                generator.reseed(seed);
                return generator;
            });
        }
        return () -> randomDate(seedSource, min, max);
    }

    private static Generator<LocalDateTime> buildLocalDateTimeGenerator(
            GeneratorConfig config, Random seedSource, LocalDate min, LocalDate max) {
        if (min.equals(LocalDate.of(1970, 1, 1)) && max.equals(LocalDate.of(2100, 12, 31))) {
            return lazyGenerator(lazyDerived(config, seedSource, LocalDateTimeGenerator::new));
        }
        Long seed = nextDeterministicSeed(config, seedSource);
        if (seed != null) {
            return lazyGenerator(() -> {
                LocalDateTimeGenerator generator = new LocalDateTimeGenerator(min, max);
                generator.reseed(seed);
                return generator;
            });
        }
        return () -> randomLocalDateTime(seedSource, min, max);
    }

    private static Generator<Instant> buildInstantGenerator(
            GeneratorConfig config, Random seedSource, LocalDate min, LocalDate max) {
        if (min.equals(LocalDate.of(1970, 1, 1)) && max.equals(LocalDate.of(2100, 12, 31))) {
            return lazyGenerator(lazyDerived(config, seedSource, InstantGenerator::new));
        }
        Long seed = nextDeterministicSeed(config, seedSource);
        if (seed != null) {
            return lazyGenerator(() -> {
                InstantGenerator generator = new InstantGenerator(min, max);
                generator.reseed(seed);
                return generator;
            });
        }
        return () -> randomInstant(seedSource, min, max);
    }

    private static Generator<ZonedDateTime> buildZonedDateTimeGenerator(
            GeneratorConfig config, Random seedSource, LocalDate min, LocalDate max) {
        if (min.equals(LocalDate.of(1970, 1, 1)) && max.equals(LocalDate.of(2100, 12, 31))) {
            return lazyGenerator(lazyDerived(config, seedSource, ZonedDateTimeGenerator::new));
        }
        Long seed = nextDeterministicSeed(config, seedSource);
        if (seed != null) {
            return lazyGenerator(() -> {
                ZonedDateTimeGenerator generator = new ZonedDateTimeGenerator(min, max);
                generator.reseed(seed);
                return generator;
            });
        }
        return () -> {
            LocalDateTime dateTime = randomLocalDateTime(seedSource, min, max);
            ZonedDateTime zoned =
                    ZonedDateTime.of(dateTime, ZoneId.of(ZONE_IDS.get(seedSource.nextInt(ZONE_IDS.size()))));
            // As in ZonedDateTimeGenerator, a gap in the zone's rules must not move a value past the range.
            return zoned.toLocalDate().isAfter(max) ? dateTime.atZone(ZoneOffset.UTC) : zoned;
        };
    }

    private static Generator<java.util.Date> buildUtilDateGenerator(
            GeneratorConfig config, Random seedSource, LocalDate min, LocalDate max) {
        if (min.equals(LocalDate.of(1970, 1, 1)) && max.equals(LocalDate.of(2100, 12, 31))) {
            return lazyGenerator(lazyDerived(config, seedSource, UtilDateGenerator::new));
        }
        Long seed = nextDeterministicSeed(config, seedSource);
        if (seed != null) {
            return lazyGenerator(() -> {
                UtilDateGenerator generator = new UtilDateGenerator(min, max);
                generator.reseed(seed);
                return generator;
            });
        }
        long minMillis = min.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        long maxExclusiveMillis =
                max.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        return () -> new java.util.Date(seedSource.nextLong(minMillis, maxExclusiveMillis));
    }

    private static Generator<java.sql.Date> buildSqlDateGenerator(
            GeneratorConfig config, Random seedSource, LocalDate min, LocalDate max) {
        if (min.equals(LocalDate.of(1970, 1, 1)) && max.equals(LocalDate.of(2100, 12, 31))) {
            return lazyGenerator(lazyDerived(config, seedSource, SqlDateGenerator::new));
        }
        Long seed = nextDeterministicSeed(config, seedSource);
        if (seed != null) {
            return lazyGenerator(() -> {
                // Fails as SqlDateGenerator would, as an unsatisfiable constraint of the member.
                lastSqlDate(min, max);
                SqlDateGenerator generator = new SqlDateGenerator(min, max);
                generator.reseed(seed);
                return generator;
            });
        }
        return lazyGenerator(() -> {
            LocalDate lastHeld = lastSqlDate(min, max);
            return () -> sqlDateWithin(randomDate(seedSource, min, max), max, lastHeld);
        });
    }

    /**
     * The last day from {@code min} to {@code max} that a {@code java.sql.Date} holds in the default time zone,
     * as {@link SqlDateGenerator} finds it. A range with no such day, such as one in the year 0, is a
     * constraint that no {@code java.sql.Date} meets.
     */
    private static LocalDate lastSqlDate(LocalDate min, LocalDate max) {
        // The day of the latest instant a java.sql.Date holds bounds the search, as the year 1 does below.
        LocalDate latest = new java.sql.Date(Long.MAX_VALUE).toLocalDate();
        for (LocalDate day = max.isAfter(latest) ? latest : max;
                !day.isBefore(min) && day.getYear() > 0;
                day = day.minusDays(1)) {
            if (java.sql.Date.valueOf(day).toLocalDate().equals(day)) {
                return day;
            }
        }
        throw new BeanValidationSupport.ConstraintConflictException("no day from " + min + " to " + max
                + " is one that a java.sql.Date holds in the default time zone "
                + java.util.TimeZone.getDefault().getID());
    }

    /**
     * The day as a {@code java.sql.Date}, as {@link SqlDateGenerator} gives it: a day that the default time
     * zone cannot hold reads back as a later one, and gives {@code lastHeld} where that is past {@code max}.
     * A range that the {@code java.util.Date} members allow ends before the instants a {@code java.sql.Date}
     * holds run out, so no day reads back before {@code min}.
     */
    private static java.sql.Date sqlDateWithin(LocalDate day, LocalDate max, LocalDate lastHeld) {
        java.sql.Date date = java.sql.Date.valueOf(day);
        try {
            if (!date.toLocalDate().isAfter(max)) {
                return date;
            }
        } catch (java.time.DateTimeException unreadable) {
            // Long before the year 1, a day can read back as no date at all.
        }
        return java.sql.Date.valueOf(lastHeld);
    }

    private static Generator<java.sql.Timestamp> buildSqlTimestampGenerator(
            GeneratorConfig config, Random seedSource, LocalDate min, LocalDate max) {
        if (min.equals(LocalDate.of(1970, 1, 1)) && max.equals(LocalDate.of(2100, 12, 31))) {
            return lazyGenerator(lazyDerived(config, seedSource, SqlTimestampGenerator::new));
        }
        Long seed = nextDeterministicSeed(config, seedSource);
        if (seed != null) {
            return lazyGenerator(() -> {
                SqlTimestampGenerator generator = new SqlTimestampGenerator(min, max);
                generator.reseed(seed);
                return generator;
            });
        }
        long minMillis = min.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        long maxExclusiveMillis =
                max.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        return () -> new java.sql.Timestamp(seedSource.nextLong(minMillis, maxExclusiveMillis));
    }

    private static LocalDate randomDate(Random source, LocalDate min, LocalDate max) {
        return LocalDate.ofEpochDay(source.nextLong(min.toEpochDay(), max.toEpochDay() + 1L));
    }

    private static LocalDateTime randomLocalDateTime(Random source, LocalDate min, LocalDate max) {
        return LocalDateTime.of(
                randomDate(source, min, max), LocalTime.of(source.nextInt(24), source.nextInt(60), source.nextInt(60)));
    }

    private static Instant randomInstant(Random source, LocalDate min, LocalDate max) {
        return randomDate(source, min, max)
                .atStartOfDay()
                .toInstant(ZoneOffset.UTC)
                .plusMillis(source.nextLong(MILLIS_PER_DAY));
    }

    private static SemanticStringGenerators buildSemanticStringGenerators(
            GeneratorConfig config,
            Random seedSource,
            SemanticFieldRegistry semanticRegistry,
            @Nullable Long generationSeed) {
        // The number of provider-backed keys depends on installed modules. Member streams must not shift
        // when an unrelated provider is registered, so a seeded session derives each key's seed from its
        // name instead of drawing one; an unseeded session, which has no generation seed, gives none.
        Long statusSeed = nextDeterministicSeed(config, seedSource);
        return new LazySemanticGenerators(
                semanticRegistry.providerBackedSemanticKeys(),
                generationSeed,
                (key, seed) ->
                        buildProviderBackedSemanticGenerator(configWithSeed(config, seed), semanticRegistry, key),
                () -> newStatusStringGenerator(configWithSeed(config, statusSeed)));
    }

    /**
     * The built-in generator of a {@link Locale} or a {@link java.util.Currency}, built on its first use. A
     * seeded resolver gives it a source of its own, derived by name, so that it shifts no other member's
     * draws; an unseeded one draws on its own source, as every value it generates does.
     */
    private @Nullable Generator<?> lazyBuiltin(Class<?> rawType) {
        if (rawType != Locale.class && rawType != java.util.Currency.class) {
            return null;
        }
        return lazyBuiltins.computeIfAbsent(rawType, type -> {
            Random source = generationSeed != null
                    ? new Random(GenerationRecipe.deriveChildSeed(generationSeed, "built-in:" + type.getName()))
                    : sequenceRandom;
            if (type == Locale.class) {
                // One of the locales the library supports, whose data is curated.
                SupportedLocale[] locales = SupportedLocale.values();
                return (Generator<Locale>) () -> locales[source.nextInt(locales.length)].locale();
            }
            return buildJavaCurrencyGenerator(generatorConfig, source);
        });
    }

    /** Looks up a provider-backed semantic string generator by semantic key. */
    @FunctionalInterface
    private interface SemanticStringGenerators {

        @Nullable Generator<?> get(String semanticKey);
    }

    /**
     * Provider-backed semantic generators, built on first use. With a generation seed, each key's
     * seed is derived from the key's name, so building a generator only when a type uses it changes
     * no value; only the cost of building generators a type never uses is avoided.
     */
    private static final class LazySemanticGenerators implements SemanticStringGenerators {

        private final Set<String> providerKeys;
        private final @Nullable Long derivationSeed;
        private final BiFunction<String, @Nullable Long, Generator<?>> providerFactory;
        private final Supplier<Generator<?>> statusFactory;
        private final Map<String, Optional<Generator<?>>> built = new HashMap<>();

        private LazySemanticGenerators(
                Set<String> providerKeys,
                @Nullable Long derivationSeed,
                BiFunction<String, @Nullable Long, Generator<?>> providerFactory,
                Supplier<Generator<?>> statusFactory) {
            this.providerKeys = providerKeys;
            this.derivationSeed = derivationSeed;
            this.providerFactory = providerFactory;
            this.statusFactory = statusFactory;
        }

        @Override
        public @Nullable Generator<?> get(String semanticKey) {
            Optional<Generator<?>> generator = built.get(semanticKey);
            if (generator == null) {
                generator = construct(semanticKey);
                built.put(semanticKey, generator);
            }
            return generator.orElse(null);
        }

        private Optional<Generator<?>> construct(String semanticKey) {
            try {
                // The status generator replaces any provider registered under the same key.
                if ("status".equals(semanticKey)) {
                    return Optional.of(statusFactory.get());
                }
                if (providerKeys.contains(semanticKey)) {
                    return Optional.of(providerFactory.apply(semanticKey, seedFor(semanticKey)));
                }
                return Optional.empty();
            } catch (UnsupportedOperationException unavailable) {
                // Locale/provider not available — fall back to generic type resolution.
                return Optional.empty();
            }
        }

        private @Nullable Long seedFor(String key) {
            return derivationSeed != null
                    ? Long.valueOf(GenerationRecipe.deriveChildSeed(derivationSeed, "semantic:" + key))
                    : null;
        }
    }

    private static Map<String, Map<Class<?>, Generator<?>>> buildSemanticTypedGenerators(
            ObjectGeneratorConfig objectConfig, GeneratorConfig config, Random seedSource, Generator<?> zoneOffsets) {
        Map<String, Map<Class<?>, Generator<?>>> generators = new HashMap<>();

        LocalDate today = LocalDate.now(config.getClock());
        registerTemporalSemantic(
                generators, objectConfig, config, seedSource, zoneOffsets, "createdat", today.minusYears(10), today);
        registerTemporalSemantic(
                generators, objectConfig, config, seedSource, zoneOffsets, "updatedat", today.minusYears(10), today);
        registerTemporalSemantic(
                generators,
                objectConfig,
                config,
                seedSource,
                zoneOffsets,
                "birthdate",
                today.minusYears(90),
                today.minusYears(18));
        Generator<Integer> ageGenerator = intGenerator(nextDeterministicSeed(config, seedSource), seedSource, 18, 91);
        registerTypedSemantic(generators, "age", int.class, ageGenerator);
        registerTypedSemantic(generators, "age", Integer.class, ageGenerator);
        registerTypedSemantic(
                generators, "age", long.class, (Generator<Long>) () -> Long.valueOf(ageGenerator.generate()));
        registerTypedSemantic(
                generators, "age", Long.class, (Generator<Long>) () -> Long.valueOf(ageGenerator.generate()));
        registerTypedSemantic(generators, "age", short.class, (Generator<Short>)
                () -> Short.valueOf(ageGenerator.generate().shortValue()));
        registerTypedSemantic(generators, "age", Short.class, (Generator<Short>)
                () -> Short.valueOf(ageGenerator.generate().shortValue()));
        registerTypedSemantic(
                generators, "age", String.class, (Generator<String>) () -> Integer.toString(ageGenerator.generate()));

        registerNumericSemantic(
                generators,
                "amount",
                bigDecimalGenerator(nextDeterministicSeed(config, seedSource), seedSource, "0", "1000000", 2),
                bigIntegerGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, Long.MAX_VALUE),
                intGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1, Integer.MAX_VALUE),
                longGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, Long.MAX_VALUE),
                doubleGenerator(nextDeterministicSeed(config, seedSource), seedSource, 0.01, 1000000.0, 2),
                floatGenerator(nextDeterministicSeed(config, seedSource), seedSource, 0.01f, 1000000.0f, 2));

        registerNumericSemantic(
                generators,
                "balance",
                bigDecimalGenerator(nextDeterministicSeed(config, seedSource), seedSource, "0", "10000000", 2),
                bigIntegerGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, Long.MAX_VALUE),
                intGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1, Integer.MAX_VALUE),
                longGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, Long.MAX_VALUE),
                doubleGenerator(nextDeterministicSeed(config, seedSource), seedSource, 0.01, 10000000.0, 2),
                floatGenerator(nextDeterministicSeed(config, seedSource), seedSource, 0.01f, 10000000.0f, 2));

        registerNumericSemantic(
                generators,
                "price",
                bigDecimalGenerator(nextDeterministicSeed(config, seedSource), seedSource, "0", "10000", 2),
                bigIntegerGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, 10000L),
                intGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1, 10000),
                longGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, 10000L),
                doubleGenerator(nextDeterministicSeed(config, seedSource), seedSource, 0.01, 10000.0, 2),
                floatGenerator(nextDeterministicSeed(config, seedSource), seedSource, 0.01f, 10000.0f, 2));

        Generator<String> currencyCodeGenerator = buildLocaleCurrencyCodeGenerator(config, seedSource);
        registerTypedSemantic(generators, "currency", String.class, currencyCodeGenerator);
        registerTypedSemantic(
                generators,
                "currency",
                io.github.frikit.rdg.generator.finance.Currency.class,
                buildLibraryCurrencyGenerator(config, seedSource));
        registerTypedSemantic(
                generators, "currency", java.util.Currency.class, buildJavaCurrencyGenerator(config, seedSource));

        Generator<Long> stringIdGenerator =
                longGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, Long.MAX_VALUE);
        registerTypedSemantic(
                generators, "id", UUID.class, lazyGenerator(lazyDerived(config, seedSource, UuidGenerator::new)));
        registerTypedSemantic(generators, "id", String.class, () -> Long.toString(stringIdGenerator.generate()));
        registerTypedSemantic(
                generators,
                "id",
                BigInteger.class,
                bigIntegerGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, Long.MAX_VALUE));
        registerTypedSemantic(
                generators,
                "id",
                int.class,
                intGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1, Integer.MAX_VALUE));
        registerTypedSemantic(
                generators,
                "id",
                Integer.class,
                intGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1, Integer.MAX_VALUE));
        registerTypedSemantic(
                generators,
                "id",
                long.class,
                longGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, Long.MAX_VALUE));
        registerTypedSemantic(
                generators,
                "id",
                Long.class,
                longGenerator(nextDeterministicSeed(config, seedSource), seedSource, 1L, Long.MAX_VALUE));

        Generator<Boolean> activeGenerator = buildActiveGenerator(config, seedSource);
        registerTypedSemantic(generators, "active", boolean.class, activeGenerator);
        registerTypedSemantic(generators, "active", Boolean.class, activeGenerator);

        Supplier<CoordinatesGenerator> coordinates = lazyDerived(config, seedSource, CoordinatesGenerator::new);
        Generator<Double> latitude = () -> coordinates.get().generateLatitude();
        Generator<Double> longitude = () -> coordinates.get().generateLongitude();
        registerTypedSemantic(generators, "latitude", double.class, latitude);
        registerTypedSemantic(generators, "latitude", Double.class, latitude);
        registerTypedSemantic(generators, "latitude", float.class, (Generator<Float>)
                () -> latitude.generate().floatValue());
        registerTypedSemantic(generators, "latitude", Float.class, (Generator<Float>)
                () -> latitude.generate().floatValue());
        registerTypedSemantic(
                generators,
                "latitude",
                BigDecimal.class,
                () -> BigDecimal.valueOf(latitude.generate()).setScale(6, java.math.RoundingMode.HALF_UP));

        registerTypedSemantic(generators, "longitude", double.class, longitude);
        registerTypedSemantic(generators, "longitude", Double.class, longitude);
        registerTypedSemantic(generators, "longitude", float.class, (Generator<Float>)
                () -> longitude.generate().floatValue());
        registerTypedSemantic(generators, "longitude", Float.class, (Generator<Float>)
                () -> longitude.generate().floatValue());
        registerTypedSemantic(
                generators,
                "longitude",
                BigDecimal.class,
                () -> BigDecimal.valueOf(longitude.generate()).setScale(6, java.math.RoundingMode.HALF_UP));

        Map<String, Map<Class<?>, Generator<?>>> unmodifiable = new HashMap<>(generators.size());
        for (Map.Entry<String, Map<Class<?>, Generator<?>>> entry : generators.entrySet()) {
            unmodifiable.put(entry.getKey(), Collections.unmodifiableMap(new HashMap<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(unmodifiable);
    }

    private static void registerTemporalSemantic(
            Map<String, Map<Class<?>, Generator<?>>> generators,
            ObjectGeneratorConfig objectConfig,
            GeneratorConfig config,
            Random seedSource,
            Generator<?> zoneOffsets,
            String semanticKey,
            LocalDate min,
            LocalDate max) {
        LocalDate effectiveMin = objectConfig.getDateMin() != null ? objectConfig.getDateMin() : min;
        LocalDate effectiveMax = objectConfig.getDateMax() != null ? objectConfig.getDateMax() : max;
        registerTypedSemantic(
                generators,
                semanticKey,
                LocalDate.class,
                buildDateGenerator(config, seedSource, effectiveMin, effectiveMax));
        registerTypedSemantic(
                generators,
                semanticKey,
                LocalDateTime.class,
                buildLocalDateTimeGenerator(config, seedSource, effectiveMin, effectiveMax));
        registerTypedSemantic(
                generators,
                semanticKey,
                Instant.class,
                buildInstantGenerator(config, seedSource, effectiveMin, effectiveMax));
        Generator<ZonedDateTime> zonedGenerator =
                buildZonedDateTimeGenerator(config, seedSource, effectiveMin, effectiveMax);
        registerTypedSemantic(generators, semanticKey, ZonedDateTime.class, zonedGenerator);
        registerTypedSemantic(generators, semanticKey, OffsetDateTime.class, (Generator<OffsetDateTime>)
                () -> zonedGenerator.generate().toLocalDateTime().atOffset((ZoneOffset) zoneOffsets.generate()));
        Generator<GregorianCalendar> calendarGenerator = () -> calendarOf(zonedGenerator.generate());
        registerTypedSemantic(generators, semanticKey, Calendar.class, calendarGenerator);
        registerTypedSemantic(generators, semanticKey, GregorianCalendar.class, calendarGenerator);
        registerTypedSemantic(
                generators,
                semanticKey,
                java.util.Date.class,
                buildUtilDateGenerator(config, seedSource, effectiveMin, effectiveMax));
        registerTypedSemantic(
                generators,
                semanticKey,
                java.sql.Date.class,
                buildSqlDateGenerator(config, seedSource, effectiveMin, effectiveMax));
        registerTypedSemantic(
                generators,
                semanticKey,
                java.sql.Timestamp.class,
                buildSqlTimestampGenerator(config, seedSource, effectiveMin, effectiveMax));
    }

    private static void registerNumericSemantic(
            Map<String, Map<Class<?>, Generator<?>>> generators,
            String semanticKey,
            Generator<BigDecimal> bigDecimalGenerator,
            Generator<BigInteger> bigIntegerGenerator,
            Generator<Integer> intGenerator,
            Generator<Long> longGenerator,
            Generator<Double> doubleGenerator,
            Generator<Float> floatGenerator) {
        registerTypedSemantic(generators, semanticKey, BigDecimal.class, bigDecimalGenerator);
        registerTypedSemantic(generators, semanticKey, BigInteger.class, bigIntegerGenerator);
        registerTypedSemantic(generators, semanticKey, int.class, intGenerator);
        registerTypedSemantic(generators, semanticKey, Integer.class, intGenerator);
        registerTypedSemantic(generators, semanticKey, long.class, longGenerator);
        registerTypedSemantic(generators, semanticKey, Long.class, longGenerator);
        registerTypedSemantic(generators, semanticKey, double.class, doubleGenerator);
        registerTypedSemantic(generators, semanticKey, Double.class, doubleGenerator);
        registerTypedSemantic(generators, semanticKey, float.class, floatGenerator);
        registerTypedSemantic(generators, semanticKey, Float.class, floatGenerator);
    }

    private static void registerTypedSemantic(
            Map<String, Map<Class<?>, Generator<?>>> generators,
            String semanticKey,
            Class<?> rawType,
            Generator<?> generator) {
        generators.computeIfAbsent(semanticKey, ignored -> new HashMap<>()).put(rawType, generator);
    }

    private static Generator<?> newStatusStringGenerator(GeneratorConfig config) {
        List<String> values = List.of("ACTIVE", "INACTIVE", "PENDING", "SUSPENDED", "ENABLED", "DISABLED");
        Random random = config.createRandom();
        return () -> values.get(random.nextInt(values.size()));
    }

    private static Generator<?> buildProviderBackedSemanticGenerator(
            GeneratorConfig config, SemanticFieldRegistry semanticRegistry, String semanticKey) {
        String providerName = Objects.requireNonNull(
                semanticRegistry.semanticProviderNameFor(semanticKey),
                "No provider mapping for semantic key: " + semanticKey);
        Generator<?> provider = BuiltInProviderResolver.generator(providerName, config);
        if ("uuid".equals(semanticKey)) {
            return () -> provider.generate().toString();
        }
        return provider;
    }

    private static Generator<BigDecimal> bigDecimalGenerator(
            @Nullable Long seed, Random source, String min, String max, int scale) {
        BigDecimal lower = new BigDecimal(min);
        BigDecimal upper = new BigDecimal(max);
        long originInclusive = lower.scaleByPowerOfTen(scale).toBigInteger().longValueExact();
        long boundExclusive =
                Math.addExact(upper.scaleByPowerOfTen(scale).toBigInteger().longValueExact(), 1L);
        Random random = streamFor(seed, source);
        return () -> BigDecimal.valueOf(random.nextLong(originInclusive, boundExclusive), scale);
    }

    private static Generator<BigInteger> bigIntegerGenerator(
            @Nullable Long seed, Random source, long min, long maxExclusive) {
        if (seed != null) {
            // Seeded values keep BigIntegerGenerator's rejection sampling; its configuration is built
            // only when the object actually has such a field.
            BigInteger lower = BigInteger.valueOf(min);
            BigInteger upper = BigInteger.valueOf(Math.max(min + 1, maxExclusive));
            return lazyGenerator(() -> new BigIntegerGenerator(
                    lower, upper, GeneratorConfig.builder().seed(seed).build()));
        }
        return () -> BigInteger.valueOf(source.nextLong(min, maxExclusive));
    }

    private static Generator<Integer> intGenerator(@Nullable Long seed, Random source, int min, int maxExclusive) {
        Random random = streamFor(seed, source);
        return () -> random.nextInt(min, maxExclusive);
    }

    private static Generator<Long> longGenerator(@Nullable Long seed, Random source, long min, long maxExclusive) {
        Random random = streamFor(seed, source);
        return () -> random.nextLong(min, maxExclusive);
    }

    private static Generator<Double> doubleGenerator(
            @Nullable Long seed, Random source, double min, double max, @Nullable Integer precision) {
        Random random = streamFor(seed, source);
        return () -> {
            double value = random.nextDouble(min, max);
            return precision == null ? value : round(value, precision);
        };
    }

    private static Generator<Float> floatGenerator(
            @Nullable Long seed, Random source, float min, float max, @Nullable Integer precision) {
        Random random = streamFor(seed, source);
        return () -> {
            float value = random.nextFloat(min, max);
            return precision == null ? value : (float) round(value, precision);
        };
    }

    private static double round(double value, int precision) {
        return BigDecimal.valueOf(value)
                .setScale(precision, java.math.RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static Generator<Boolean> buildActiveGenerator(GeneratorConfig config, Random seedSource) {
        Random random = randomFor(config, seedSource);
        return () -> random.nextDouble() < 0.85d;
    }

    private static Generator<String> buildLocaleCurrencyCodeGenerator(GeneratorConfig config, Random seedSource) {
        Supplier<CurrencyGenerator> generator = lazyDerived(
                config,
                seedSource,
                derived -> BuiltInProviderResolver.provider("finance.currency", derived, CurrencyGenerator.class));
        return () -> generator.get().generateCurrencyIsoCode(config.getLocale());
    }

    private static Generator<io.github.frikit.rdg.generator.finance.Currency> buildLibraryCurrencyGenerator(
            GeneratorConfig config, Random seedSource) {
        Generator<String> codeGenerator = buildLocaleCurrencyCodeGenerator(config, seedSource);
        return () -> {
            io.github.frikit.rdg.generator.finance.Currency localeCurrency =
                    io.github.frikit.rdg.generator.finance.Currency.forLocale(config.getLocale());
            if (localeCurrency != null) {
                return localeCurrency;
            }
            // The code generator only emits codes from the library's own currency table.
            return Objects.requireNonNull(
                    io.github.frikit.rdg.generator.finance.Currency.fromCode(codeGenerator.generate()),
                    "generated currency code must resolve to a library currency");
        };
    }

    private static Generator<java.util.Currency> buildJavaCurrencyGenerator(GeneratorConfig config, Random seedSource) {
        Generator<String> codeGenerator = buildLocaleCurrencyCodeGenerator(config, seedSource);
        return () -> java.util.Currency.getInstance(codeGenerator.generate());
    }

    static String normalizeSemanticFieldName(String fieldName) {
        return SemanticFieldRegistry.normalizeFieldName(fieldName);
    }

    static @Nullable String semanticKeyForFieldName(String fieldName) {
        return SemanticFieldRegistry.defaults().semanticKeyForFieldName(fieldName);
    }

    static Set<String> semanticAliasesFor(String semanticKey) {
        return SemanticFieldRegistry.defaults().semanticAliasesFor(semanticKey);
    }

    static @Nullable String semanticProviderNameFor(String semanticKey) {
        return SemanticFieldRegistry.defaults().semanticProviderNameFor(semanticKey);
    }

    private @Nullable Generator<?> semanticGeneratorFor(Class<?> rawType, String fieldName) {
        if (semanticMode == ObjectGenerationSemanticMode.STRUCTURAL_ONLY) {
            return null;
        }
        String semanticKey = semanticRegistry.semanticKeyForFieldName(fieldName);
        if (semanticKey == null) {
            return null;
        }
        if (rawType.isEnum() && "status".equals(semanticKey)) {
            Generator<?> enumGenerator = semanticStatusEnumGenerator(rawType);
            if (enumGenerator != null) {
                return enumGenerator;
            }
        }
        Map<Class<?>, Generator<?>> typedGenerators = semanticTypedGenerators.get(semanticKey);
        if (typedGenerators != null) {
            Generator<?> typedGenerator = typedGenerators.get(rawType);
            if (typedGenerator != null) {
                return typedGenerator;
            }
        }
        if (rawType != String.class) {
            return null;
        }
        return Objects.requireNonNull(semanticStringGenerators, "semantic generators")
                .get(semanticKey);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private @Nullable Generator<?> semanticStatusEnumGenerator(Class<?> rawType) {
        Object[] constants = rawType.getEnumConstants();
        if (constants == null || constants.length == 0) {
            return null;
        }
        List<Enum> preferred = new ArrayList<>();
        for (Object constant : constants) {
            Enum<?> enumConstant = (Enum<?>) constant;
            String name = normalizeSemanticFieldName(enumConstant.name());
            if (Set.of(
                            "active",
                            "inactive",
                            "pending",
                            "suspended",
                            "enabled",
                            "disabled",
                            "open",
                            "closed",
                            "archived",
                            "deleted")
                    .contains(name)) {
                preferred.add((Enum) enumConstant);
            }
        }
        if (preferred.isEmpty()) {
            return null;
        }
        Random random = randomFor(generatorConfig, sequenceRandom);
        return () -> preferred.get(random.nextInt(preferred.size()));
    }

    /**
     * A value from an override, an annotation or a constraint, which may repeat unless its own name was
     * requested.
     */
    private @Nullable Object generateIfRequestedUnique(
            Generator<?> generator,
            Class<?> rawType,
            Type declaredType,
            Class<?> ownerType,
            String fieldName,
            int depth) {
        return config.isRequestedUniqueField(fieldName)
                ? generateUnique(generator, true, rawType, declaredType, ownerType, fieldName, depth)
                : generator.generate();
    }

    /**
     * A value from an override. An override that throws fails at the member's path, as a member's
     * {@code @Randomizer} does, so that lenient generation can pass over it and the listener is told. A
     * failure that already says where it happened, such as one of a generator the override runs, is left
     * as it is.
     */
    private @Nullable Object generateOverride(
            Generator<?> override,
            Class<?> rawType,
            Type declaredType,
            Class<?> ownerType,
            String fieldName,
            int depth) {
        try {
            return generateIfRequestedUnique(override, rawType, declaredType, ownerType, fieldName, depth);
        } catch (RuntimeException failure) {
            Throwable cause = failure;
            if (failure instanceof ObjectGenerationException known) {
                if (known.getContext().isPresent()) {
                    throw failure;
                }
                // As for a nested object: the text of a failure without a context may hold a value.
                cause = known.getCause();
            }
            GenerationReporter.failed(currentTrace, GenerationDecision.FAILURE_FALLBACK);
            return handleCustomGeneratorFailure(
                    "generate the override",
                    GenerationOperation.GENERATE,
                    rawType,
                    declaredType,
                    ownerType,
                    fieldName,
                    depth,
                    cause);
        }
    }

    /**
     * A value that is checked under every unique name, not just a requested one. The semantic route
     * passes its key, so that its aliases count too. Only the member's own requested name fails when its
     * values run out; a default name or an alias then repeats.
     */
    private @Nullable Object generateWithUniqueness(
            Generator<?> generator,
            @Nullable String semanticKey,
            Class<?> rawType,
            Type declaredType,
            Class<?> ownerType,
            String fieldName,
            int depth) {
        try {
            return isUniqueField(normalizeSemanticFieldName(fieldName), semanticKey)
                    ? generateUnique(
                            generator,
                            config.isRequestedUniqueField(fieldName),
                            rawType,
                            declaredType,
                            ownerType,
                            fieldName,
                            depth)
                    : generator.generate();
        } catch (BeanValidationSupport.ConstraintConflictException conflict) {
            // A configured range that no value of the member's type meets, such as an objectDateRange in the year 0
            // for a java.sql.Date.
            return handleConstraintConflict(rawType, declaredType, ownerType, fieldName, depth, conflict);
        }
    }

    /**
     * A value the field has not had yet. When no draw gives one, a {@code requested} name fails. A name
     * that is unique only by default takes the last value drawn, and repeats from then on: its values
     * ran out, and a plausible default must not fail a long run.
     */
    private @Nullable Object generateUnique(
            Generator<?> generator,
            boolean requested,
            Class<?> rawType,
            Type declaredType,
            Class<?> ownerType,
            String fieldName,
            int depth) {
        String fieldKey = UniqueFieldTracker.fieldKey(ownerType, fieldName);
        if (!requested && uniqueFieldTracker.repeats(fieldKey)) {
            return generator.generate();
        }
        @Nullable Object[] lastDrawn = new Object[1];
        try {
            return uniqueFieldTracker.nextUnique(
                    fieldKey,
                    memberPath(fieldName),
                    () -> lastDrawn[0] = generator.generate(),
                    config.getUniquenessMaxAttempts());
        } catch (UniqueFieldTracker.ExhaustedException exhausted) {
            if (requested) {
                return handleExhaustedUniqueField(rawType, declaredType, ownerType, fieldName, depth, exhausted);
            }
            uniqueFieldTracker.startRepeating(fieldKey);
            return lastDrawn[0];
        }
    }

    private boolean isUniqueField(String normalizedFieldName, @Nullable String semanticKey) {
        if (uniqueFieldNames.contains(normalizedFieldName)) {
            return true;
        }
        if (semanticKey == null) {
            return false;
        }
        if (uniqueFieldNames.contains(semanticKey)) {
            return true;
        }
        for (String alias : semanticRegistry.semanticAliasesFor(semanticKey)) {
            if (uniqueFieldNames.contains(alias)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether {@code objectNullProbability} leaves this member {@code null}. The decision is reported, and
     * remembered for the coherence pass, which would otherwise derive a value for a member it finds empty. A
     * member that a construction adapter declares non-null keeps its value; the adapters are asked only after
     * the draw, so the draw is made whatever they answer.
     */
    private boolean leavesNull(
            GenerationReporter.@Nullable Trace trace,
            String fieldName,
            Class<?> ownerType,
            @Nullable AnnotatedElement element,
            Class<?> rawType,
            @Nullable Generator<?> annotationGenerator,
            @Nullable Generator<?> bvGen,
            boolean requiredConstraint) {
        if (!shouldReturnNull(element, rawType, annotationGenerator, bvGen, requiredConstraint)
                || uniqueFieldTracker.requiresValue(
                        ownerType, fieldName, Objects.requireNonNull(element, "a drawn member's element"))) {
            return false;
        }
        GenerationReporter.step(trace, GenerationStep.NULL, "null");
        GenerationReporter.decision(trace, GenerationDecision.NULL_PROBABILITY, "object.null-probability");
        uniqueFieldTracker.leaveNull(memberPath(fieldName));
        return true;
    }

    private boolean shouldReturnNull(
            @Nullable AnnotatedElement element,
            Class<?> rawType,
            @Nullable Generator<?> annotationGenerator,
            @Nullable Generator<?> bvGen,
            boolean requiredConstraint) {
        if (element == null || element instanceof AnnotatedType || rawType.isPrimitive() || rawType == Optional.class) {
            return false;
        }
        if (annotationGenerator != null || bvGen != null || requiredConstraint) {
            return false;
        }
        double probability = config.getNullProbability();
        return probability > 0.0 && sequenceRandom.nextDouble() < probability;
    }

    private boolean shouldReturnNull(
            @Nullable AnnotatedElement element,
            Class<?> rawType,
            @Nullable Generator<?> annotationGenerator,
            @Nullable Generator<?> bvGen) {
        return shouldReturnNull(element, rawType, annotationGenerator, bvGen, false);
    }

    /** Whether the content of an optional member carries a constraint that requires a value. */
    private static boolean contentRequired(@Nullable AnnotatedElement element, ResolvedType valueType) {
        // A content with no annotated type reads as unconstrained.
        try {
            return BeanValidationSupport.constraintModelFor(
                            typeArgumentElement(element, 0), resolvedRawClass(valueType))
                    .required();
        } catch (BeanValidationSupport.ConstraintConflictException conflict) {
            // Constraints that contradict each other are reported where the content is generated, as before.
            return false;
        }
    }

    private boolean shouldReturnEmptyOptional(@Nullable AnnotatedElement element) {
        if (element == null || element instanceof AnnotatedType) {
            return false;
        }
        double probability = config.getOptionalEmptyProbability();
        return probability > 0.0 && sequenceRandom.nextDouble() < probability;
    }

    // ── Primary entry point ───────────────────────────────────────────────────

    private ResolvedType containerArgument(Type type, Class<?> containerContract, int index) {
        return containerArgument(typeBindings, type, containerContract, index);
    }

    /**
     * The argument {@code index} of a container contract, such as a list's element type, under the
     * bindings of the object that declares the container. {@link FixtureRuleAnalysis} follows containers
     * with it as generation does.
     */
    static ResolvedType containerArgument(
            Map<TypeVariable<?>, Type> typeBindings, Type type, Class<?> containerContract, int index) {
        // The type at the end of a chain of type variables, which holds the container's arguments.
        Type hierarchyType =
                mostSpecific(ResolvedType.resolve(type, typeBindings)).declaredType();
        Map<TypeVariable<?>, Type> bindings = new LinkedHashMap<>(typeBindings);
        bindings.putAll(ResolvedType.bindingsFor(hierarchyType));
        return ResolvedType.resolve(containerContract.getTypeParameters()[index], bindings);
    }

    /**
     * Follows the whole binding chain: {@code SortedSet<P>} resolves {@code Set}'s {@code E} to
     * {@code SortedSet}'s {@code E}, and only that resolves to {@code P}.
     */
    static ResolvedType mostSpecific(ResolvedType type) {
        ResolvedType current = type;
        while (current.effectiveType() != null) {
            current = current.effectiveType();
        }
        return current;
    }

    /** The raw class of a type the caller has already checked is resolved. */
    private static Class<?> resolvedRawClass(ResolvedType type) {
        return Objects.requireNonNull(mostSpecific(type).rawClass(), "type must be resolved");
    }

    static boolean isSortedContainer(Class<?> rawType) {
        return rawType == TreeSet.class
                || rawType == SortedSet.class
                || rawType == NavigableSet.class
                || rawType == PriorityQueue.class
                || rawType == TreeMap.class
                || rawType == SortedMap.class
                || rawType == NavigableMap.class;
    }

    /**
     * Sorted containers need an element order. Comparable elements use their natural order and other
     * types their {@code toString()}, where the library can vouch for that text, as
     * {@link #hasCertainText} decides. Other text may hold an identity hash code, such as that of an array
     * in a record's text, which differs between runs, so the order would too.
     */
    static boolean hasDeterministicOrder(ResolvedType elementType) {
        Class<?> type = resolvedRawClass(elementType);
        return Comparable.class.isAssignableFrom(type)
                || overridesToString(type) && hasCertainText(elementType, new HashSet<>());
    }

    /**
     * Whether a type's {@code toString()} is a function of its value that the library knows: a primitive,
     * a JDK type that keeps the JDK's text, an enum's name among them, whose type arguments qualify too,
     * as a collection's text holds its elements', or a record that keeps the text Java generates for it,
     * whose components all qualify. A class's own text, {@link Object#toString()} and an array's text do
     * not qualify.
     */
    private static boolean hasCertainText(ResolvedType type, Set<Class<?>> seen) {
        ResolvedType resolved = mostSpecific(type);
        Class<?> raw = resolved.rawClass();
        if (raw == null) {
            return false;
        }
        if (raw.isPrimitive()) {
            return true;
        }
        Method toString = toStringMethod(raw);
        if (raw.isRecord()) {
            return recordHasCertainText(raw, resolved, Objects.requireNonNull(toString), seen);
        }
        // An interface declares no toString() of its own; a JDK one is generated as a JDK class.
        Class<?> writer = toString == null ? raw : toString.getDeclaringClass();
        if (writer == Object.class || writer.getClassLoader() != null) {
            return false;
        }
        for (ResolvedType argument : resolved.arguments()) {
            if (!hasCertainText(argument, seen)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether a record keeps the {@code toString()} that Java generates, which is final, and whose text
     * is its components' text. A record already being checked, a component of its own type, qualifies
     * if the rest does.
     */
    private static boolean recordHasCertainText(
            Class<?> record, ResolvedType resolved, Method toString, Set<Class<?>> seen) {
        if (!Modifier.isFinal(toString.getModifiers())) {
            return false;
        }
        if (!seen.add(record)) {
            return true;
        }
        Map<TypeVariable<?>, Type> bindings = new HashMap<>();
        TypeVariable<?>[] parameters = record.getTypeParameters();
        for (int i = 0; i < resolved.arguments().size(); i++) {
            bindings.put(
                    parameters[i], mostSpecific(resolved.arguments().get(i)).declaredType());
        }
        for (RecordComponent component : record.getRecordComponents()) {
            if (!hasCertainText(ResolvedType.resolve(component.getGenericType(), bindings), seen)) {
                return false;
            }
        }
        return true;
    }

    private static boolean overridesToString(Class<?> type) {
        Method toString = toStringMethod(type);
        return toString != null && toString.getDeclaringClass() != Object.class;
    }

    /** A type's public {@code toString()}, or {@code null} for an interface, which declares none. */
    private static @Nullable Method toStringMethod(Class<?> type) {
        try {
            return type.getMethod("toString");
        } catch (NoSuchMethodException interfaceWithoutToString) {
            return null;
        }
    }

    private static @Nullable Comparator<Object> sortedOrderFor(ResolvedType elementType) {
        return Comparable.class.isAssignableFrom(resolvedRawClass(elementType))
                ? null
                : Comparator.comparing(String::valueOf);
    }

    private boolean hasResolvedArguments(Type type, Class<?> containerContract) {
        for (int i = 0; i < containerContract.getTypeParameters().length; i++) {
            if (!containerArgument(type, containerContract, i).isResolved()) {
                return false;
            }
        }
        return true;
    }

    private static @Nullable Set<Object> toSetType(Class<?> rawType, ResolvedType elementType, List<Object> values) {
        if (rawType == TreeSet.class || rawType == SortedSet.class || rawType == NavigableSet.class) {
            Set<Object> set = new TreeSet<>(sortedOrderFor(elementType));
            addAllOrThrow(set, values);
            return set;
        }
        if (rawType == Set.class) {
            return new LinkedHashSet<>(values);
        }
        if (rawType == java.util.EnumSet.class) {
            // EnumSet is abstract and has no constructor; it must be created for its element type.
            Set<Object> enumSet = newEnumSet(resolvedRawClass(elementType));
            addAllOrThrow(enumSet, values);
            return enumSet;
        }
        Set<Object> concrete = instantiateCollectionType(rawType, Set.class);
        if (concrete != null) {
            addAllOrThrow(concrete, values);
            return concrete;
        }
        if (rawType.isInterface() || java.lang.reflect.Modifier.isAbstract(rawType.getModifiers())) {
            return new LinkedHashSet<>(values);
        }
        return null;
    }

    // ── Array generation ──────────────────────────────────────────────────────

    /** A {@code Collection} or {@code Iterable} member, which is generated as a mutable list. */
    private static boolean isListLike(Class<?> rawType) {
        return rawType == Collection.class || rawType == Iterable.class;
    }

    private static @Nullable List<Object> toListType(Class<?> rawType, List<Object> values) {
        if (rawType == List.class || isListLike(rawType)) {
            return new ArrayList<>(values);
        }
        if (rawType == LinkedList.class) {
            return new LinkedList<>(values);
        }
        if (rawType == ArrayList.class) {
            return new ArrayList<>(values);
        }
        if (rawType == Vector.class) {
            return new Vector<>(values);
        }
        if (rawType == Stack.class) {
            Stack<Object> stack = new Stack<>();
            stack.addAll(values);
            return stack;
        }
        if (rawType == CopyOnWriteArrayList.class) {
            return new CopyOnWriteArrayList<>(values);
        }
        List<Object> concrete = instantiateCollectionType(rawType, List.class);
        if (concrete != null) {
            addAllOrThrow(concrete, values);
            return concrete;
        }
        if (rawType.isInterface() || java.lang.reflect.Modifier.isAbstract(rawType.getModifiers())) {
            return new ArrayList<>(values);
        }
        // Unknown concrete List subtype with no usable constructor — returning null preserves
        // assignability and avoids reflective assignment failures in ObjectGenerator.
        return null;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static @Nullable Queue<Object> toQueueType(
            Class<?> rawType, ResolvedType elementType, List<Object> values) {
        if (rawType == PriorityQueue.class) {
            Queue<Object> queue = new PriorityQueue<>(sortedOrderFor(elementType));
            addAllOrThrow(queue, values);
            return queue;
        }
        Queue<Object> concrete = instantiateCollectionType(rawType, Queue.class);
        if (concrete != null) {
            addAllOrThrow(concrete, values);
            return concrete;
        }
        if (rawType.isInterface() || java.lang.reflect.Modifier.isAbstract(rawType.getModifiers())) {
            Queue<Object> queue = new java.util.ArrayDeque<>();
            addAllOrThrow(queue, values);
            return queue;
        }
        return null;
    }

    private static @Nullable Map<Object, Object> toMapType(Class<?> rawType, ResolvedType keyType) {
        if (rawType == TreeMap.class || rawType == SortedMap.class || rawType == NavigableMap.class) {
            return new TreeMap<>(sortedOrderFor(keyType));
        }
        if (rawType == java.util.EnumMap.class) {
            // EnumMap has no no-argument constructor; it must be created for its key type.
            return newEnumMap(resolvedRawClass(keyType));
        }
        Map<Object, Object> concrete = instantiateCollectionType(rawType, Map.class);
        if (concrete != null) {
            return concrete;
        }
        if (rawType.isInterface() || java.lang.reflect.Modifier.isAbstract(rawType.getModifiers())) {
            return new LinkedHashMap<>();
        }
        // Unknown concrete map subtype with no usable constructor.
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Set<Object> newEnumSet(Class<?> enumType) {
        return java.util.EnumSet.noneOf(requireEnum(enumType));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Map<Object, Object> newEnumMap(Class<?> enumType) {
        return new java.util.EnumMap(requireEnum(enumType));
    }

    /**
     * A wildcard such as {@code EnumSet<? extends Enum<?>>} resolves to {@link Enum} itself, which
     * names no constants. Report it as a construction failure so the failure policy applies.
     */
    @SuppressWarnings("rawtypes")
    private static Class requireEnum(Class<?> type) {
        if (!type.isEnum()) {
            throw new CollectionConstructionFailure(new IllegalArgumentException(
                    "EnumSet and EnumMap need a concrete enum type argument, got " + type.getName()));
        }
        return type;
    }

    @SuppressWarnings("unchecked")
    private static <T> @Nullable T instantiateCollectionType(Class<?> rawType, Class<?> expectedType) {
        if (!expectedType.isAssignableFrom(rawType)) {
            return null;
        }
        if (rawType.isInterface() || java.lang.reflect.Modifier.isAbstract(rawType.getModifiers())) {
            return null;
        }
        try {
            Constructor<?> ctor = rawType.getDeclaredConstructor();
            ctor.setAccessible(true);
            return (T) ctor.newInstance();
        } catch (NoSuchMethodException ignored) {
            return null;
        } catch (InvocationTargetException e) {
            throw new CollectionConstructionFailure(e.getTargetException());
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new CollectionConstructionFailure(e);
        }
    }

    /**
     * Fills a collection or reports that it cannot hold the generated values, so that the failure policy
     * discards it whole. A queue, for example, rejects the null left for a cut nested object.
     */
    /**
     * Adds generated elements to a set until it holds {@code elementCount} of them or the attempts, shared
     * between calls, run out, and tells whether a cycle cut them short. An element the set rejects, such
     * as the null left for a cut nested object in a set sorted by natural order, fails as an insertion.
     */
    private boolean addElements(
            Set<Object> set,
            int elementCount,
            int[] attempts,
            int maxAttempts,
            ResolvedType elem,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element) {
        while (set.size() < elementCount && attempts[0]++ < maxAttempts) {
            Object value = resolveAndGenerate(
                    elem, fieldName + "[]", ownerType, currentDepth, typeArgumentElement(element, 0));
            if (value == CYCLE_CUT) {
                return true;
            }
            try {
                set.add(value);
            } catch (RuntimeException rejected) {
                throw new CollectionInsertionFailure(rejected);
            }
        }
        return false;
    }

    private static void addAllOrThrow(Collection<Object> target, List<Object> values) {
        try {
            target.addAll(values);
        } catch (RuntimeException failure) {
            throw new CollectionInsertionFailure(failure);
        }
    }

    private static final class CollectionInsertionFailure extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final RuntimeException insertionCause;

        private CollectionInsertionFailure(RuntimeException insertionCause) {
            super(insertionCause);
            this.insertionCause = insertionCause;
        }

        private RuntimeException insertionCause() {
            return insertionCause;
        }
    }

    private static final class CollectionConstructionFailure extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final Throwable constructionCause;

        private CollectionConstructionFailure(Throwable constructionCause) {
            super(constructionCause);
            this.constructionCause = constructionCause;
        }

        private Throwable constructionCause() {
            return constructionCause;
        }
    }

    /** The generator of a member's {@link Fake}, or {@code null} where its key gives no value of the type. */
    private @Nullable Generator<?> fakeAnnotationGeneratorFor(AnnotatedElement element, Class<?> rawType) {
        Fake annotation = Objects.requireNonNull(element.getAnnotation(Fake.class), "a @Fake member");
        String canonicalKey = fakeKey(annotation);
        // Try typed generators first (for non-String types)
        Map<Class<?>, Generator<?>> typedGenerators = fakeTypedGenerators().get(canonicalKey);
        if (typedGenerators != null) {
            Generator<?> typedGen = typedGenerators.get(rawType);
            if (typedGen != null) return typedGen;
        }
        // Fall back to string generator
        return rawType == String.class ? fakeStringGenerators().get(canonicalKey) : null;
    }

    private String fakeKey(Fake annotation) {
        String canonicalKey = semanticRegistry.semanticKeyForFieldName(annotation.value());
        return canonicalKey != null ? canonicalKey : normalizeSemanticFieldName(annotation.value());
    }

    /** Why a member's {@link Fake} gives it no value: its key names nothing, or nothing of the member's type. */
    private String inapplicableFake(Fake annotation, Class<?> rawType) {
        String key = fakeKey(annotation);
        boolean known =
                fakeTypedGenerators().containsKey(key) || fakeStringGenerators().get(key) != null;
        return "@Fake(\"" + annotation.value() + "\") "
                + (known ? "gives no value of type " + rawType.getTypeName() : "names no semantic generator");
    }

    private SemanticStringGenerators fakeStringGenerators() {
        if (semanticMode != ObjectGenerationSemanticMode.STRUCTURAL_ONLY) {
            return Objects.requireNonNull(semanticStringGenerators, "semantic generators");
        }
        buildStructuralFakeGenerators();
        return Objects.requireNonNull(structuralFakeStrings);
    }

    private Map<String, Map<Class<?>, Generator<?>>> fakeTypedGenerators() {
        if (semanticMode != ObjectGenerationSemanticMode.STRUCTURAL_ONLY) {
            return semanticTypedGenerators;
        }
        buildStructuralFakeGenerators();
        return Objects.requireNonNull(structuralFakeTyped);
    }

    /**
     * Builds the semantic generators of {@code @Fake} under {@code STRUCTURAL_ONLY} on its first use. A seeded
     * resolver gives them a source of their own, derived by name, so that no other member's draws shift;
     * an unseeded one draws on its own source, as every value it generates does.
     */
    private void buildStructuralFakeGenerators() {
        if (structuralFakeStrings != null) {
            return;
        }
        Random seedSource = generationSeed != null
                ? new Random(GenerationRecipe.deriveChildSeed(generationSeed, "structural-fake-generators"))
                : sequenceRandom;
        structuralFakeStrings =
                buildSemanticStringGenerators(generatorConfig, seedSource, semanticRegistry, generationSeed);
        structuralFakeTyped = buildSemanticTypedGenerators(
                config,
                generatorConfig,
                seedSource,
                Objects.requireNonNull(builtins.get(ZoneOffset.class), "builtin ZoneOffset generator"));
    }

    private @Nullable Generator<?> fakeRangeGeneratorFor(AnnotatedElement element, Class<?> rawType) {
        FakeRange annotation = Objects.requireNonNull(element.getAnnotation(FakeRange.class), "a @FakeRange member");
        long min = annotation.min();
        long max = annotation.max();
        Long seed = nextDeterministicSeed(generatorConfig, sequenceRandom);
        if (rawType == int.class || rawType == Integer.class) {
            long[] range = narrowFakeRange(min, max, Integer.MIN_VALUE, Integer.MAX_VALUE + 1L, "int");
            return range[1] > Integer.MAX_VALUE
                    ? longGenerator(seed, sequenceRandom, range[0], range[1]).map(Long::intValue)
                    : intGenerator(seed, sequenceRandom, (int) range[0], (int) range[1]);
        }
        if (rawType == long.class || rawType == Long.class) {
            long[] range = narrowFakeRange(min, max, Long.MIN_VALUE, Long.MAX_VALUE, "long");
            return longGenerator(seed, sequenceRandom, range[0], range[1]);
        }
        if (rawType == double.class || rawType == Double.class) {
            requireFakeRange(min, max, (double) min < (double) max, "double");
            return doubleGenerator(seed, sequenceRandom, min, max, null);
        }
        if (rawType == float.class || rawType == Float.class) {
            requireFakeRange(min, max, (float) min < (float) max, "float");
            return floatGenerator(seed, sequenceRandom, min, max, null);
        }
        if (rawType == short.class || rawType == Short.class) {
            long[] range = narrowFakeRange(min, max, Short.MIN_VALUE, Short.MAX_VALUE + 1L, "short");
            return range[1] > Short.MAX_VALUE
                    ? intGenerator(seed, sequenceRandom, (int) range[0], (int) range[1])
                            .map(Integer::shortValue)
                    : shortGenerator(seed, sequenceRandom, (short) range[0], (short) range[1]);
        }
        if (rawType == byte.class || rawType == Byte.class) {
            long[] range = narrowFakeRange(min, max, Byte.MIN_VALUE, Byte.MAX_VALUE + 1L, "byte");
            return range[1] > Byte.MAX_VALUE
                    ? intGenerator(seed, sequenceRandom, (int) range[0], (int) range[1])
                            .map(Integer::byteValue)
                    : byteGenerator(seed, sequenceRandom, (byte) range[0], (byte) range[1]);
        }
        return null;
    }

    /**
     * Narrows {@link FakeRange} bounds to an integral field type. The default {@code max} is
     * {@link Long#MAX_VALUE}, so a plain cast would overflow for {@code int}, {@code short} and
     * {@code byte} fields. A range that reaches past the type's largest value includes it, so the
     * returned exclusive bound can be one above that value; callers then sample a wider type.
     */
    private static long[] narrowFakeRange(
            long min, long maxExclusive, long typeMin, long typeMaxExclusive, String typeName) {
        long narrowedMin = Math.max(min, typeMin);
        long narrowedMax = Math.min(maxExclusive, typeMaxExclusive);
        requireFakeRange(min, maxExclusive, narrowedMin < narrowedMax, typeName);
        return new long[] {narrowedMin, narrowedMax};
    }

    /** Rejects a {@link FakeRange} that holds no value of the member's type, before any value is drawn. */
    private static void requireFakeRange(long min, long maxExclusive, boolean holdsValues, String typeName) {
        if (!holdsValues) {
            throw new IllegalArgumentException(
                    "@FakeRange(min = " + min + ", max = " + maxExclusive + ") has no " + typeName + " values");
        }
    }

    private @Nullable Generator<?> annotationRandomizerFor(
            AnnotatedElement element, Class<?> ownerType, String fieldName, int depth) {
        Randomizer annotation = element.getAnnotation(Randomizer.class);
        if (annotation == null) return null;
        Class<? extends Generator<?>> generatorType = annotation.value();
        String path = memberPath(fieldName);
        Generator<?> generator = uniqueFieldTracker.randomizer(
                element, () -> constructRandomizer(element, generatorType, ownerType, path, depth));
        if (generationSeed != null) {
            reseedRandomizer(generator, GenerationRecipe.deriveChildSeed(generationSeed, "randomizer:" + path));
        } else if (callerSuppliedSource && isReseedable(generator)) {
            return reseededOnFirstUse(generator, generatorType, ownerType, path, depth);
        }
        return () -> generateWithRandomizerContext(generator, generatorType, ownerType, path, depth);
    }

    /**
     * Seedable randomizers follow the object's seeded stream like built-in generators. The seed is derived by
     * name, so no other member's draws shift. So do the built-ins that are not Seedable but whose reseed leaves
     * them as a new build with that seed would be; any other randomizer keeps its own source.
     */
    private void reseedRandomizer(Generator<?> generator, long seed) {
        if (generator instanceof Seedable seedable) {
            seedable.reseed(seed);
            return;
        }
        Reseeding.Reseeder<Generator<?>> reseeder = Reseeding.reseederOf(generator);
        if (reseeder != null) {
            reseeder.reseed(generator, seed);
        }
    }

    private static boolean isReseedable(Generator<?> generator) {
        return generator instanceof Seedable || Reseeding.reseederOf(generator) != null;
    }

    /**
     * Without a seed, but with a caller-owned {@link Random} or a random factory, a randomizer that the seeded
     * path reseeds takes its seed from the sequence the other members draw from, so the same caller sequence
     * repeats it. The seed is drawn once per member value, just before the randomizer first generates it, so a
     * member whose randomizer is not used, such as an {@code Optional} or a {@code null} one, draws nothing. A
     * randomizer that cannot be reseeded never draws from the sequence.
     */
    private Generator<?> reseededOnFirstUse(
            Generator<?> generator,
            Class<? extends Generator<?>> generatorType,
            Class<?> ownerType,
            String path,
            int depth) {
        boolean[] reseeded = {false};
        return () -> {
            if (!reseeded[0]) {
                reseeded[0] = true;
                reseedRandomizer(generator, sequenceRandom.nextLong());
            }
            return generateWithRandomizerContext(generator, generatorType, ownerType, path, depth);
        };
    }

    private static Generator<?> constructRandomizer(
            AnnotatedElement element,
            Class<? extends Generator<?>> generatorType,
            Class<?> ownerType,
            String path,
            int depth) {
        try {
            RandomizerArgument[] args = element.getAnnotationsByType(RandomizerArgument.class);
            Class<?>[] parameterTypes = new Class<?>[args.length];
            Object[] parameterValues = new Object[args.length];
            for (int i = 0; i < args.length; i++) {
                parameterTypes[i] = args[i].type();
                parameterValues[i] = convertArgumentValue(args[i].value(), parameterTypes[i]);
            }
            Constructor<? extends Generator<?>> ctor = generatorType.getDeclaredConstructor(parameterTypes);
            ctor.setAccessible(true);
            return ctor.newInstance(parameterValues);
        } catch (InvocationTargetException e) {
            throw randomizerFailure(
                    GenerationOperation.CONSTRUCT, generatorType, ownerType, path, depth, e.getTargetException());
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw randomizerFailure(GenerationOperation.CONSTRUCT, generatorType, ownerType, path, depth, e);
        }
    }

    private static Object generateWithRandomizerContext(
            Generator<?> generator,
            Class<? extends Generator<?>> generatorType,
            Class<?> ownerType,
            String path,
            int depth) {
        try {
            return generator.generate();
        } catch (ObjectGenerationException e) {
            if (e.getContext().isPresent()) {
                throw e;
            }
            throw randomizerFailure(GenerationOperation.GENERATE, generatorType, ownerType, path, depth, e);
        } catch (RuntimeException e) {
            throw randomizerFailure(GenerationOperation.GENERATE, generatorType, ownerType, path, depth, e);
        }
    }

    /** A failure of a member's {@code @Randomizer}, at the member's path from the root object. */
    private static ObjectGenerationException randomizerFailure(
            GenerationOperation operation,
            Class<? extends Generator<?>> generatorType,
            Class<?> ownerType,
            String path,
            int depth,
            Throwable cause) {
        String generatorTypeName = generatorType.getName();
        GenerationFailureContext context = new GenerationFailureContext(
                GenerationFailureCategory.CUSTOM_GENERATOR, operation, path, ownerType, generatorTypeName, depth, -1);
        return new ObjectGenerationException(
                "Could not " + operation.name().toLowerCase(java.util.Locale.ROOT)
                        + " @" + Randomizer.class.getSimpleName() + " generator at '" + path
                        + "' (generator type " + generatorTypeName + ", depth " + depth + ")",
                context,
                cause);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Object convertArgumentValue(String rawValue, Class<?> type) {
        if (type.isArray()) {
            return convertArrayArgument(rawValue, type);
        }
        Function<String, Object> parser = ARGUMENT_PARSERS.get(type);
        if (parser != null) return parser.apply(rawValue);
        if (type.isEnum()) {
            return Enum.valueOf((Class<? extends Enum>) type.asSubclass(Enum.class), rawValue);
        }
        throw new IllegalArgumentException(
                "Unsupported @" + RandomizerArgument.class.getSimpleName() + " type: " + type.getName());
    }

    private static Object convertArrayArgument(String rawValue, Class<?> arrayType) {
        Class<?> componentType = arrayType.getComponentType();
        String[] parts = rawValue.split(",", -1);
        int length = parts.length;
        while (length > 0 && parts[length - 1].isEmpty()) {
            length--;
        }

        Object array = Array.newInstance(componentType, length);
        for (int i = 0; i < length; i++) {
            Array.set(array, i, convertArgumentValue(parts[i].trim(), componentType));
        }
        return array;
    }

    private static java.util.Date parseUtilDate(String rawValue) {
        LocalDateTime dateTime = LocalDateTime.parse(rawValue, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return java.util.Date.from(dateTime.toInstant(ZoneOffset.UTC));
    }

    private static Character parseChar(String rawValue) {
        if (rawValue.length() != 1) {
            throw new IllegalArgumentException("Expected single character value but got: " + rawValue);
        }
        return rawValue.charAt(0);
    }

    /**
     * Resolve and generate a value for a field whose generic type is known.
     *
     * @param genericType  the full generic type (e.g. {@code List<String>}) for collection resolution
     * @param rawType      the erasure of {@code genericType}
     * @param fieldName    name of the field (used for field-level override lookup)
     * @param ownerType    class that declares the field
     * @param currentDepth nesting depth of the parent {@link ObjectGenerator} (0 = root)
     * @param element      the declaration or annotated type node for annotation-based resolution;
     *                     {@code null} when no reflection metadata is available
     * @return generated value, or a safe default / {@code null} when the type is unsupported
     */
    @Nullable Object resolveAndGenerate(
            Type genericType,
            Class<?> rawType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element) {
        return nullIfCut(
                resolveAndGenerate(genericType, rawType, fieldName, ownerType, currentDepth, element, element, null));
    }

    /**
     * What a member holds for a value: {@code null} where its type is already being built on the path,
     * which only a container tells apart from a generated {@code null}, to come out empty.
     */
    private static @Nullable Object nullIfCut(@Nullable Object value) {
        return value == CYCLE_CUT ? null : value;
    }

    /**
     * Resolves a value whose Bean Validation constraints are read from {@code constraintSource}, which is
     * the element itself except for an array's component type, where it is {@code null}: see
     * {@link #generateArray}. A field predicate override matches {@code overrideField}, the field behind a
     * constructor parameter that an adapter resolves, or else the element where it is a field.
     */
    private @Nullable Object resolveAndGenerate(
            Type genericType,
            Class<?> rawType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            @Nullable AnnotatedElement constraintSource,
            java.lang.reflect.@Nullable Field overrideField) {
        return resolveAndGenerate(
                genericType,
                rawType,
                fieldName,
                ownerType,
                currentDepth,
                element,
                constraintSource,
                overrideField,
                element);
    }

    /**
     * Resolves a value as above, taking its {@link Randomizer} from {@code randomizerSource}: the element itself,
     * or the field that a constructor parameter fills.
     */
    private @Nullable Object resolveAndGenerate(
            Type genericType,
            Class<?> rawType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            @Nullable AnnotatedElement constraintSource,
            java.lang.reflect.@Nullable Field overrideField,
            @Nullable AnnotatedElement randomizerSource) {
        GenerationReporter active = reporter;
        if (active == null) {
            return resolveValue(
                    genericType,
                    rawType,
                    fieldName,
                    ownerType,
                    currentDepth,
                    element,
                    constraintSource,
                    overrideField,
                    randomizerSource,
                    null);
        }
        GenerationReporter.Trace trace = active.trace(memberPath(fieldName));
        GenerationReporter.Trace enclosing = currentTrace;
        currentTrace = trace;
        Object value;
        try {
            value = resolveValue(
                    genericType,
                    rawType,
                    fieldName,
                    ownerType,
                    currentDepth,
                    element,
                    constraintSource,
                    overrideField,
                    randomizerSource,
                    trace);
        } finally {
            currentTrace = enclosing;
        }
        // The entry is built from what the resolution decided, never from the value.
        active.emit(trace);
        return value;
    }

    /** Resolves one value, telling {@code trace}, when there is one, how it does so. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private @Nullable Object resolveValue(
            Type genericType,
            Class<?> rawType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            @Nullable AnnotatedElement constraintSource,
            java.lang.reflect.@Nullable Field overrideField,
            @Nullable AnnotatedElement randomizerSource,
            GenerationReporter.@Nullable Trace trace) {

        ResolvedType resolvedType = ResolvedType.resolve(genericType, typeBindings);
        rawType = Objects.requireNonNullElse(resolvedType.rawClass(), rawType);

        GenerationReporter.constraints(trace, constraintSource);
        Generator<?> override = overrideFor(
                rawType,
                genericType,
                fieldName,
                ownerType,
                currentDepth,
                element,
                overrideField != null ? overrideField : element instanceof java.lang.reflect.Field field ? field : null,
                trace);
        if (override != null) {
            return generateOverride(override, rawType, genericType, ownerType, fieldName, currentDepth);
        }

        Generator<?> annotationGenerator = randomizerSource != null
                ? annotationRandomizerFor(randomizerSource, ownerType, fieldName, currentDepth)
                : null;
        boolean hasFake = element != null && element.isAnnotationPresent(Fake.class);
        boolean hasFakeRange = element != null && element.isAnnotationPresent(FakeRange.class);
        Generator<?> fakeAnnotationGenerator =
                hasFake ? fakeAnnotationGeneratorFor(Objects.requireNonNull(element), rawType) : null;
        Generator<?> fakeRangeGenerator;
        try {
            fakeRangeGenerator = hasFakeRange ? fakeRangeGeneratorFor(Objects.requireNonNull(element), rawType) : null;
        } catch (IllegalArgumentException empty) {
            GenerationReporter.fallback(trace, rawType, GenerationDecision.FAILURE_FALLBACK);
            return handleCustomGeneratorFailure(
                    "apply @" + FakeRange.class.getSimpleName(),
                    GenerationOperation.CONSTRUCT,
                    rawType,
                    genericType,
                    ownerType,
                    fieldName,
                    currentDepth,
                    empty);
        }
        BeanValidationSupport.ConstraintModel bvConstraints;
        Generator<?> bvGen;
        try {
            bvConstraints = BeanValidationSupport.constraintModelFor(constraintSource, rawType);
            bvGen = constraintSource != null
                    ? BeanValidationSupport.constraintGeneratorFor(
                            constraintSource,
                            rawType,
                            sequenceRandom,
                            generatorConfig.getClock(),
                            bvConstraints,
                            generatorConfig.getEmailDomainPolicy())
                    : null;
        } catch (BeanValidationSupport.ConstraintConflictException conflict) {
            GenerationReporter.fallback(trace, rawType, GenerationDecision.CONSTRAINT_CONFLICT);
            Object fallback =
                    handleConstraintConflict(rawType, genericType, ownerType, fieldName, currentDepth, conflict);
            return fallback;
        }

        // ── 3a. Semantic field-name resolver ─────────────────────────────────
        String semanticKey = semanticRegistry.semanticKeyForFieldName(fieldName);
        Generator<?> semanticGenerator = semanticGeneratorFor(rawType, fieldName);
        if (semanticGenerator != null
                && !bvConstraints.constrained()
                && (semanticMode == ObjectGenerationSemanticMode.STRICT
                        || (annotationGenerator == null && !hasFake && !hasFakeRange))) {
            // The null decision comes first, as it does for every other route below.
            if (leavesNull(trace, fieldName, ownerType, element, rawType, annotationGenerator, bvGen, false)) {
                return null;
            }
            GenerationReporter.semantic(trace, Objects.requireNonNull(semanticKey, "semantic key"), generatorConfig);
            return generateWithUniqueness(
                    semanticGenerator, semanticKey, rawType, genericType, ownerType, fieldName, currentDepth);
        }
        if (semanticGenerator != null) {
            GenerationReporter.decision(trace, GenerationDecision.SEMANTIC_DEFERRED, "object.semantic-mode");
        }

        // ── 3ab. An annotation that names no generator for the member ─────────
        if (hasFake && fakeAnnotationGenerator == null) {
            GenerationReporter.fallback(trace, rawType, GenerationDecision.FAILURE_FALLBACK);
            return handleCustomGeneratorFailure(
                    "apply @" + Fake.class.getSimpleName(),
                    GenerationOperation.CONSTRUCT,
                    rawType,
                    genericType,
                    ownerType,
                    fieldName,
                    currentDepth,
                    new IllegalArgumentException(
                            inapplicableFake(Objects.requireNonNull(element).getAnnotation(Fake.class), rawType)));
        }
        if (hasFakeRange && fakeRangeGenerator == null) {
            GenerationReporter.fallback(trace, rawType, GenerationDecision.FAILURE_FALLBACK);
            return handleCustomGeneratorFailure(
                    "apply @" + FakeRange.class.getSimpleName(),
                    GenerationOperation.CONSTRUCT,
                    rawType,
                    genericType,
                    ownerType,
                    fieldName,
                    currentDepth,
                    new IllegalArgumentException("@FakeRange applies to no value of type " + rawType.getTypeName()));
        }

        // ── 3aa. Configured null/optional behavior ────────────────────────────
        if (bvConstraints.nullOnly()) {
            GenerationReporter.step(trace, GenerationStep.NULL, "jakarta.validation.constraints.Null");
            return generateConstraintValue(bvGen, rawType, genericType, ownerType, fieldName, currentDepth);
        }
        if (Optional.class == rawType) {
            if (!hasResolvedArguments(genericType, Optional.class)) {
                return unsupported(trace, rawType, genericType, ownerType, fieldName, currentDepth);
            }
            GenerationReporter.step(trace, GenerationStep.OPTIONAL, rawType);
            ResolvedType valueType = containerArgument(genericType, Optional.class, 0);
            // Content that is required, as in Optional<@NotNull String>, is validated as null when empty.
            if (!contentRequired(element, valueType) && shouldReturnEmptyOptional(element)) {
                GenerationReporter.decision(
                        trace, GenerationDecision.OPTIONAL_EMPTY, "object.optional-empty-probability");
                return Optional.empty();
            }
            Object value = resolveAndGenerate(
                    valueType, fieldName + ".value", ownerType, currentDepth, typeArgumentElement(element, 0));
            return Optional.ofNullable(nullIfCut(value));
        }
        if (leavesNull(
                trace, fieldName, ownerType, element, rawType, annotationGenerator, bvGen, bvConstraints.required())) {
            return null;
        }

        // ── 3b. Declarative @Randomizer override ─────────────────────────────
        if (annotationGenerator != null) {
            GenerationReporter.step(
                    trace,
                    GenerationStep.RANDOMIZER,
                    Objects.requireNonNull(randomizerSource, "an annotated element")
                            .getAnnotation(Randomizer.class)
                            .value());
            return generateIfRequestedUnique(
                    annotationGenerator, rawType, genericType, ownerType, fieldName, currentDepth);
        }

        // ── 3ba. Declarative @Fake override ──────────────────────────────────
        if (fakeAnnotationGenerator != null) {
            GenerationReporter.fake(
                    trace,
                    Objects.requireNonNull(element, "an annotated element")
                            .getAnnotation(Fake.class)
                            .value(),
                    semanticRegistry,
                    generatorConfig);
            try {
                return generateIfRequestedUnique(
                        fakeAnnotationGenerator, rawType, genericType, ownerType, fieldName, currentDepth);
            } catch (BeanValidationSupport.ConstraintConflictException conflict) {
                // A semantic value whose configured range no value of the member's type meets, as above.
                return handleConstraintConflict(rawType, genericType, ownerType, fieldName, currentDepth, conflict);
            }
        }

        // ── 3bb. Declarative @FakeRange override ─────────────────────────────
        if (fakeRangeGenerator != null) {
            GenerationReporter.step(trace, GenerationStep.FAKE_RANGE, rawType);
            return generateIfRequestedUnique(
                    fakeRangeGenerator, rawType, genericType, ownerType, fieldName, currentDepth);
        }

        // ── 3c. Bean Validation constraint override ───────────────────────────
        if (bvGen != null) {
            GenerationReporter.constraint(trace, rawType, bvConstraints, generatorConfig);
            return generateConstraintValue(bvGen, rawType, genericType, ownerType, fieldName, currentDepth);
        }

        // ── 4. Built-in (primitives, wrappers, String, JSR-310, UUID, BigDecimal, BigInteger) ──
        var builtin = builtins.get(rawType);
        if (builtin == null) {
            builtin = lazyBuiltin(rawType);
        }
        if (builtin != null) {
            GenerationReporter.builtIn(trace, rawType, config);
            return generateWithUniqueness(builtin, null, rawType, genericType, ownerType, fieldName, currentDepth);
        }

        // ── 5. Enum ───────────────────────────────────────────────────────────
        if (rawType.isEnum()) {
            GenerationReporter.step(trace, GenerationStep.ENUM, rawType);
            if (bvConstraints.required() && rawType.getEnumConstants().length == 0) {
                return handleConstraintConflict(
                        rawType,
                        genericType,
                        ownerType,
                        fieldName,
                        currentDepth,
                        new BeanValidationSupport.ConstraintConflictException(rawType.getName()
                                + " has no constants, so no value meets the member's required constraint"));
            }
            return generateEnum(rawType, genericType, ownerType, fieldName, currentDepth);
        }

        // ── 6a. Array ─────────────────────────────────────────────────────────
        if (rawType.isArray()) {
            if (!resolvedType.isResolved()) {
                return unsupported(trace, rawType, genericType, ownerType, fieldName, currentDepth);
            }
            GenerationReporter.collection(trace, rawType);
            return generateArray(resolvedType, rawType, ownerType, fieldName, currentDepth, element, bvConstraints);
        }

        // ── 6b. Set, list, queue or map ───────────────────────────────────────
        if (Set.class.isAssignableFrom(rawType)
                || List.class.isAssignableFrom(rawType)
                || Queue.class.isAssignableFrom(rawType)
                || Map.class.isAssignableFrom(rawType)
                || isListLike(rawType)) {
            if (rawType.getClassLoader() == null) {
                return generateContainer(
                        genericType, rawType, fieldName, ownerType, currentDepth, element, bvConstraints, trace);
            }
            // A collection or map class of the application may hold elements of its own type, as
            // Tree extends ArrayList<Tree> does, which would never end. It counts as being built while its
            // elements are, so that such an element is cut, and the collection comes out empty.
            String containerSignature = resolvedType.resolvedSignature();
            if (pool.isInProgress(rawType, containerSignature)) {
                GenerationReporter.step(trace, GenerationStep.COLLECTION, rawType);
                GenerationReporter.decision(trace, GenerationDecision.CYCLE_CUT, null);
                return CYCLE_CUT;
            }
            pool.begin(rawType, containerSignature);
            try {
                return generateContainer(
                        genericType, rawType, fieldName, ownerType, currentDepth, element, bvConstraints, trace);
            } finally {
                pool.end(rawType, containerSignature);
            }
        }

        if (!resolvedType.isResolved()
                || (resolvedType.kind() == ResolvedType.Kind.CLASS && rawType.getTypeParameters().length > 0)) {
            return unsupported(trace, rawType, genericType, ownerType, fieldName, currentDepth);
        }

        // ── 7. Cycle and depth guards ─────────────────────────────────────────
        // Abstract/interface field types may be mapped to a concrete implementation
        // via GeneratorConfig.objectSubtype / ObjectGeneratorConfig.subtype, and an
        // unmapped sealed one takes one of its concrete subclasses.
        Class<?> nestedType = config.resolveSubtype(rawType);
        boolean sealed = SealedTypes.isSealed(nestedType, uniqueFieldTracker);
        // A mapped class is generated as its own type, so a member of that type inside it sees it.
        String poolTypeSignature =
                nestedType == rawType ? poolTypeSignature(resolvedType) : subclassSignature(resolvedType, nestedType);
        // A type already being built is cut before the depth limit is asked, so that it is cut the same
        // way at every depth. A sealed type's choice is drawn below the limit only.
        if (!sealed && isNestableType(nestedType) && pool.isInProgress(nestedType, poolTypeSignature)) {
            GenerationReporter.step(trace, GenerationStep.OBJECT, nestedType);
            GenerationReporter.decision(trace, GenerationDecision.CYCLE_CUT, null);
            return CYCLE_CUT;
        }
        if (currentDepth >= config.getMaxDepth()) {
            GenerationReporter.fallback(trace, rawType, GenerationDecision.DEPTH_CUT);
            GenerationReporter.setting(trace, "object.max-depth");
            return bvConstraints.required() && !(element instanceof AnnotatedType)
                    ? handleRequiredMemberAtMaxDepth(rawType, genericType, ownerType, fieldName, currentDepth)
                    : PRIMITIVE_DEFAULTS.getOrDefault(rawType, null);
        }

        // ── 8. Nested class or record ─────────────────────────────────────────
        if (sealed) {
            List<Class<?>> subclasses;
            try {
                subclasses = SealedTypes.concreteSubclasses(nestedType, config, uniqueFieldTracker);
            } catch (RuntimeException unsupported) {
                return handleUnsupportedType(rawType, genericType, ownerType, fieldName, currentDepth, unsupported);
            }
            subclasses = subclassesOfDeclaredArguments(subclasses, resolvedType);
            if (subclasses.isEmpty()) {
                return handleUnsupportedType(
                        rawType,
                        genericType,
                        ownerType,
                        fieldName,
                        currentDepth,
                        new UnsupportedOperationException("Of the classes " + nestedType.getName()
                                + " permits, none is a "
                                + mostSpecific(resolvedType).declaredType().getTypeName()
                                + "; give the member a value with objectOverride(" + ownerType.getSimpleName()
                                + ".class, \"" + fieldName + "\", generator)"));
            }
            Class<?> chosen = chooseSubclass(subclasses, resolvedType);
            Generator<?> chosenOverride =
                    typeOverrideFor(chosen, genericType, fieldName, ownerType, currentDepth, element, trace);
            if (chosenOverride != null) {
                return generateOverride(chosenOverride, chosen, genericType, ownerType, fieldName, currentDepth);
            }
            if (chosen.isEnum()) {
                GenerationReporter.step(trace, GenerationStep.ENUM, chosen);
                return generateEnum(chosen, genericType, ownerType, fieldName, currentDepth);
            }
            nestedType = chosen;
            // The chosen class is generated as its own type, so a member of that type inside it sees it.
            poolTypeSignature = subclassSignature(resolvedType, chosen);
        }
        if (isNestableType(nestedType)) {
            GenerationReporter.step(trace, GenerationStep.OBJECT, nestedType);
            if (pool.isInProgress(nestedType, poolTypeSignature)) {
                // Every class of a sealed type is being built, so the one drawn is cut.
                GenerationReporter.decision(trace, GenerationDecision.CYCLE_CUT, null);
                return CYCLE_CUT;
            }
            // A configuration error, which no failure policy passes over, so it is checked outside the try.
            ByNameOverrides.check(config, uniqueFieldTracker, nestedType);
            pool.begin(nestedType, poolTypeSignature);
            try {
                Object instance = new ObjectGenerator<>(
                                nestedType,
                                config,
                                currentDepth + 1,
                                pool,
                                nextDeterministicSeed(generatorConfig, sequenceRandom),
                                uniqueFieldTracker,
                                nestedTypeBindings(resolvedType, nestedType),
                                memberPath(fieldName))
                        .generate();
                pool.end(nestedType, poolTypeSignature);
                // What the nested object added belongs to it, not to this member, even if it is this very value.
                uniqueFieldTracker.forgetLastAdded();
                return instance;
            } catch (ObjectGenerationException e) {
                pool.end(nestedType, poolTypeSignature);
                GenerationReporter.failed(currentTrace, GenerationDecision.FAILURE_FALLBACK);
                return failurePolicy.handle(
                        contextualizeNestedFailure(
                                e, nestedType, ownerType, fieldName, memberPath(fieldName), genericType, currentDepth),
                        null);
            } catch (Exception e) {
                pool.end(nestedType, poolTypeSignature);
                GenerationReporter.failed(currentTrace, GenerationDecision.FAILURE_FALLBACK);
                return failurePolicy.handle(
                        nestedFailure(
                                GenerationFailureCategory.REFLECTION,
                                GenerationOperation.GENERATE,
                                memberPath(fieldName),
                                ownerType,
                                genericType.getTypeName(),
                                currentDepth,
                                e),
                        null);
            }
        }

        // ── 9. Unsupported type ───────────────────────────────────────────────
        return unsupported(trace, rawType, genericType, ownerType, fieldName, currentDepth);
    }

    /**
     * Generates a set, list, queue or map with its elements. An element whose type is already being built
     * on the path would repeat that type without end, so the first such element ends the container, which
     * comes out empty whatever size it declares.
     */
    private @Nullable Object generateContainer(
            Type genericType,
            Class<?> rawType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            BeanValidationSupport.ConstraintModel bvConstraints,
            GenerationReporter.@Nullable Trace trace) {
        // ── 6b. Set ───────────────────────────────────────────────────────────
        if (Set.class.isAssignableFrom(rawType)) {
            if (!hasResolvedArguments(genericType, Set.class)) {
                return unsupported(trace, rawType, genericType, ownerType, fieldName, currentDepth);
            }
            ResolvedType elem = containerArgument(genericType, Set.class, 0);
            if (isSortedContainer(rawType) && !hasDeterministicOrder(elem)) {
                return unordered(trace, rawType, genericType, ownerType, fieldName, currentDepth, elem);
            }
            GenerationReporter.collection(trace, rawType);
            int elementCount = nextCollectionSize(bvConstraints);
            // A sorted set keeps one element per ordering key, so count distinct elements by that order.
            Set<Object> values =
                    isSortedContainer(rawType) ? new TreeSet<>(sortedOrderFor(elem)) : new LinkedHashSet<>();
            int[] attempts = {0};
            int maxAttempts = Math.max(10, elementCount * 10);
            try {
                boolean cut = addElements(
                        values, elementCount, attempts, maxAttempts, elem, fieldName, ownerType, currentDepth, element);
                Set<Object> set = toSetType(rawType, elem, new ArrayList<>(values));
                if (set == null) {
                    return handleNonConstructibleCollection(rawType, genericType, ownerType, fieldName, currentDepth);
                }
                // A set of a type already being built is empty whatever size it declares.
                if (!cut) {
                    // A concrete sorted set, such as a ConcurrentSkipListSet, keeps one element per key of its own
                    // order, which may be fewer than were counted, so it is topped up in that order. Any other set
                    // holds what was counted, and draws nothing more.
                    addElements(
                            set,
                            elementCount,
                            attempts,
                            maxAttempts,
                            elem,
                            fieldName,
                            ownerType,
                            currentDepth,
                            element);
                    BeanValidationSupport.ConstraintConflictException shortfall =
                            sizeShortfall(set.size(), bvConstraints);
                    if (shortfall != null) {
                        return handleConstraintConflict(
                                rawType, genericType, ownerType, fieldName, currentDepth, shortfall);
                    }
                }
                return set;
            } catch (CollectionInsertionFailure failure) {
                return handleCollectionInsertionFailure(
                        ownerType, fieldName, genericType, currentDepth, failure.insertionCause());
            } catch (CollectionConstructionFailure failure) {
                return handleCollectionConstructionFailure(
                        ownerType, fieldName, genericType, currentDepth, failure.constructionCause());
            }
        }

        // ── 6c. List / Queue, and a Collection or Iterable, which is generated as a list ──
        if (List.class.isAssignableFrom(rawType) || Queue.class.isAssignableFrom(rawType) || isListLike(rawType)) {
            Class<?> containerContract = List.class.isAssignableFrom(rawType)
                    ? List.class
                    : Queue.class.isAssignableFrom(rawType) ? Queue.class : rawType;
            if (!hasResolvedArguments(genericType, containerContract)) {
                return unsupported(trace, rawType, genericType, ownerType, fieldName, currentDepth);
            }
            ResolvedType elem = containerArgument(genericType, containerContract, 0);
            if (isSortedContainer(rawType) && !hasDeterministicOrder(elem)) {
                return unordered(trace, rawType, genericType, ownerType, fieldName, currentDepth, elem);
            }
            GenerationReporter.collection(trace, rawType);
            int elementCount = nextCollectionSize(bvConstraints);
            List<Object> els = new ArrayList<>(elementCount);
            for (int i = 0; i < elementCount; i++) {
                Object value = resolveAndGenerate(
                        elem, fieldName + "[]", ownerType, currentDepth, typeArgumentElement(element, 0));
                if (value == CYCLE_CUT) {
                    break;
                }
                els.add(value);
            }
            try {
                Collection<Object> collection =
                        Queue.class.isAssignableFrom(rawType) && !List.class.isAssignableFrom(rawType)
                                ? toQueueType(rawType, elem, els)
                                : toListType(rawType, els);
                return collection != null
                        ? collection
                        : handleNonConstructibleCollection(rawType, genericType, ownerType, fieldName, currentDepth);
            } catch (CollectionInsertionFailure failure) {
                return handleCollectionInsertionFailure(
                        ownerType, fieldName, genericType, currentDepth, failure.insertionCause());
            } catch (CollectionConstructionFailure failure) {
                return handleCollectionConstructionFailure(
                        ownerType, fieldName, genericType, currentDepth, failure.constructionCause());
            }
        }

        // ── 6d. Map ───────────────────────────────────────────────────────────
        if (!hasResolvedArguments(genericType, Map.class)) {
            return unsupported(trace, rawType, genericType, ownerType, fieldName, currentDepth);
        }
        ResolvedType k = containerArgument(genericType, Map.class, 0);
        ResolvedType v = containerArgument(genericType, Map.class, 1);
        if (isSortedContainer(rawType) && !hasDeterministicOrder(k)) {
            return unordered(trace, rawType, genericType, ownerType, fieldName, currentDepth, k);
        }
        GenerationReporter.collection(trace, rawType);
        Map<Object, Object> map;
        try {
            map = toMapType(rawType, k);
        } catch (CollectionConstructionFailure failure) {
            return handleCollectionConstructionFailure(
                    ownerType, fieldName, genericType, currentDepth, failure.constructionCause());
        }
        if (map == null) {
            return handleNonConstructibleCollection(rawType, genericType, ownerType, fieldName, currentDepth);
        }
        int elementCount = nextCollectionSize(bvConstraints);
        int attempts = 0;
        int maxAttempts = Math.max(10, elementCount * 10);
        boolean cut = false;
        while (map.size() < elementCount && attempts++ < maxAttempts) {
            Object key =
                    resolveAndGenerate(k, fieldName + ".key", ownerType, currentDepth, typeArgumentElement(element, 0));
            Object val = key == CYCLE_CUT
                    ? CYCLE_CUT
                    : resolveAndGenerate(
                            v, fieldName + ".value", ownerType, currentDepth, typeArgumentElement(element, 1));
            if (val == CYCLE_CUT) {
                cut = true;
                break;
            }
            if (key != null) {
                String entryPath = memberPath(fieldName) + "[" + map.size() + "]";
                try {
                    map.put(key, val);
                } catch (RuntimeException e) {
                    GenerationReporter.failed(currentTrace, GenerationDecision.FAILURE_FALLBACK);
                    String declaredType = genericType.getTypeName();
                    GenerationFailureContext context = new GenerationFailureContext(
                            GenerationFailureCategory.COLLECTION_INSERTION,
                            GenerationOperation.INSERT,
                            entryPath,
                            ownerType,
                            declaredType,
                            currentDepth,
                            -1);
                    return failurePolicy.handle(
                            new ObjectGenerationException(
                                    "Could not insert map entry at '" + entryPath + "' (declared type " + declaredType
                                            + ", depth " + currentDepth + ")",
                                    context,
                                    e),
                            null);
                }
            }
        }
        // A map of a type already being built is empty whatever size it declares.
        BeanValidationSupport.ConstraintConflictException shortfall =
                cut ? null : sizeShortfall(map.size(), bvConstraints);
        if (shortfall != null) {
            return handleConstraintConflict(rawType, genericType, ownerType, fieldName, currentDepth, shortfall);
        }
        return map;
    }

    /** An unsupported type, reported as a fallback before the failure policy decides. */
    /** A sorted container whose elements have no order that is the same in every run. */
    private @Nullable Object unordered(
            GenerationReporter.@Nullable Trace trace,
            Class<?> rawType,
            Type genericType,
            Class<?> ownerType,
            String fieldName,
            int currentDepth,
            ResolvedType elementType) {
        GenerationReporter.fallback(trace, rawType, GenerationDecision.UNSUPPORTED_TYPE);
        return handleUnsupportedType(
                rawType,
                genericType,
                ownerType,
                fieldName,
                currentDepth,
                new UnsupportedOperationException("A sorted container needs an order for "
                        + mostSpecific(elementType).declaredType().getTypeName()
                        + ", which is not Comparable and whose toString() may differ between runs; make it"
                        + " Comparable, keep the toString() Java generates for a record of such values, or give"
                        + " the member a value with objectOverride(" + ownerType.getSimpleName() + ".class, \""
                        + fieldName + "\", generator)"));
    }

    private @Nullable Object unsupported(
            GenerationReporter.@Nullable Trace trace,
            Class<?> rawType,
            Type genericType,
            Class<?> ownerType,
            String fieldName,
            int currentDepth) {
        GenerationReporter.fallback(trace, rawType, GenerationDecision.UNSUPPORTED_TYPE);
        return handleUnsupportedType(rawType, genericType, ownerType, fieldName, currentDepth);
    }

    /**
     * The override that supplies this member, in order of precedence, or {@code null} when none does. A field
     * predicate override is matched against {@code predicateField}, the member's field, when there is one.
     */
    private @Nullable Generator<?> overrideFor(
            Class<?> rawType,
            Type genericType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            java.lang.reflect.@Nullable Field predicateField,
            GenerationReporter.@Nullable Trace trace) {
        // ── 0a. Contextual field-level override ───────────────────────────────
        var ctxField = config.getContextualFieldOverride(ownerType, fieldName);
        if (ctxField.isPresent()) {
            GenerationReporter.override(trace, FixtureRuleKind.CONTEXT_FIELD_OVERRIDE, ctxField.get());
            return withContext(
                    ctxField.get(), generationContext(fieldName, ownerType, currentDepth, genericType, element));
        }

        // ── 0aa. Contextual predicate field override ─────────────────────────
        if (predicateField != null) {
            var ctxPredicateField = config.getContextualFieldPredicateOverride(predicateField);
            if (ctxPredicateField.isPresent()) {
                GenerationReporter.override(trace, FixtureRuleKind.CONTEXT_PREDICATE_OVERRIDE, ctxPredicateField.get());
                return withContext(
                        ctxPredicateField.get(),
                        generationContext(fieldName, ownerType, currentDepth, genericType, element));
            }
        }

        // ── 1. Field-level override ───────────────────────────────────────────
        var fieldOverride = config.getFieldOverride(ownerType, fieldName);
        if (fieldOverride.isPresent()) {
            GenerationReporter.override(trace, FixtureRuleKind.FIELD_OVERRIDE, fieldOverride.get());
            return fieldOverride.get();
        }

        // ── 1a. Predicate field-level override ───────────────────────────────
        if (predicateField != null) {
            var predicateFieldOverride = config.getFieldPredicateOverride(predicateField);
            if (predicateFieldOverride.isPresent()) {
                GenerationReporter.override(trace, FixtureRuleKind.PREDICATE_OVERRIDE, predicateFieldOverride.get());
                return predicateFieldOverride.get();
            }
        }

        // ── 1b. By-name override of a subclass, for a field that its superclass declares ──
        Class<?> inheritedOwner = config.inheritedByNameOverrideOwner(builtType, ownerType, fieldName);
        if (inheritedOwner != null) {
            var ctxInherited = config.getContextualFieldOverride(inheritedOwner, fieldName);
            if (ctxInherited.isPresent()) {
                GenerationReporter.override(trace, FixtureRuleKind.CONTEXT_FIELD_OVERRIDE, ctxInherited.get());
                return withContext(
                        ctxInherited.get(),
                        generationContext(fieldName, ownerType, currentDepth, genericType, element));
            }
            Generator<?> inherited =
                    config.getFieldOverride(inheritedOwner, fieldName).orElseThrow();
            GenerationReporter.override(trace, FixtureRuleKind.FIELD_OVERRIDE, inherited);
            return inherited;
        }

        // ── 2. Type-level override, after every field-level override ──────────
        return typeOverrideFor(rawType, genericType, fieldName, ownerType, currentDepth, element, trace);
    }

    /** The contextual or plain type override that generates {@code rawType} for this member, if any. */
    private @Nullable Generator<?> typeOverrideFor(
            Class<?> rawType,
            Type genericType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            GenerationReporter.@Nullable Trace trace) {
        // ── 2. Contextual type-level override ─────────────────────────────────
        var ctxType = config.getContextualTypeOverride(rawType);
        if (ctxType.isPresent()) {
            GenerationReporter.override(trace, FixtureRuleKind.CONTEXT_TYPE_OVERRIDE, ctxType.get());
            return withContext(
                    ctxType.get(), generationContext(fieldName, ownerType, currentDepth, genericType, element));
        }

        // ── 2a. Type-level override ───────────────────────────────────────────
        Generator<?> typeOverride = config.getTypeOverride(rawType).orElse(null);
        if (typeOverride != null) {
            GenerationReporter.override(trace, FixtureRuleKind.TYPE_OVERRIDE, typeOverride);
        }
        return typeOverride;
    }

    /** One of the enum's constants, or {@code null} for an enum with none. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private @Nullable Object generateEnum(
            Class<?> enumType, Type declaredType, Class<?> ownerType, String fieldName, int currentDepth) {
        Object[] constants = enumType.getEnumConstants();
        if (constants.length == 0) return null;
        Long enumSeed = nextDeterministicSeed(generatorConfig, sequenceRandom);
        Generator<?> enumGenerator = enumSeed != null
                ? new EnumGenerator((Class<? extends Enum>) enumType, enumSeed)
                : () -> constants[sequenceRandom.nextInt(constants.length)];
        return generateWithUniqueness(enumGenerator, null, enumType, declaredType, ownerType, fieldName, currentDepth);
    }

    /**
     * Draws one of a sealed type's classes. A class already being generated on this path would repeat
     * a cycle, so it is left out while another class remains, and a recursive hierarchy such as an
     * expression tree ends in a leaf.
     */
    /**
     * The classes of a sealed member that may be of its type arguments: a class whose arguments for the
     * sealed type differ from the member's, such as {@code Words implements Answer<String>} for an
     * {@code Answer<Integer>} member, is left out, as reading its value as the member's type would fail. A
     * class is left out only where the difference is certain: a type variable of the class, a raw
     * implementation and a variable that this object does not bind, read as its bound, may stand for any
     * argument, and a bounded wildcard takes any class within its bound.
     * The order of the classes is kept, so a member that leaves none out draws as it did.
     */
    private List<Class<?>> subclassesOfDeclaredArguments(List<Class<?>> subclasses, ResolvedType resolvedType) {
        ResolvedType generationType = mostSpecific(resolvedType);
        if (generationType.kind() != ResolvedType.Kind.PARAMETERIZED) {
            return subclasses;
        }
        List<Class<?>> matching = new ArrayList<>(subclasses.size());
        for (Class<?> subclass : subclasses) {
            if (!differsFromArguments(subclass, generationType)) {
                matching.add(subclass);
            }
        }
        return matching.size() == subclasses.size() ? subclasses : matching;
    }

    /** Whether the arguments a class gives a parameterized type certainly differ from the type's own. */
    private boolean differsFromArguments(Class<?> subclass, ResolvedType declared) {
        Map<TypeVariable<?>, Type> subclassBindings = ResolvedType.bindingsFor(subclass);
        TypeVariable<?>[] parameters = Objects.requireNonNull(declared.rawClass(), "a sealed type is resolved")
                .getTypeParameters();
        for (int i = 0; i < parameters.length; i++) {
            Type given = subclassBindings.get(parameters[i]);
            // A variable of a sealed type in between holds the argument that the class gives it.
            while (given instanceof TypeVariable<?> variable && subclassBindings.containsKey(variable)) {
                given = subclassBindings.get(variable);
            }
            if (given != null && certainlyDiffers(given, declared.arguments().get(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a type that a class gives certainly differs from a declared argument. Java's type arguments
     * are invariant, so two classes differ even where one extends the other.
     */
    private boolean certainlyDiffers(Type given, ResolvedType declared) {
        ResolvedType wanted = declared;
        // A variable stands for an argument only where this object binds it, not where it is read as its bound.
        while (wanted.kind() == ResolvedType.Kind.TYPE_VARIABLE
                && typeBindings.containsKey((TypeVariable<?>) wanted.declaredType())) {
            wanted = Objects.requireNonNull(wanted.effectiveType(), "a member's arguments are resolved");
        }
        Class<?> givenClass = argumentClass(given);
        if (givenClass == null) {
            return false;
        }
        if (wanted.kind() == ResolvedType.Kind.WILDCARD) {
            // A bounded wildcard takes a class within its bound: below it for extends, above it for super.
            Class<?> bound = resolvedRawClass(wanted);
            return ((WildcardType) wanted.declaredType()).getLowerBounds().length == 1
                    ? !givenClass.isAssignableFrom(bound)
                    : !bound.isAssignableFrom(givenClass);
        }
        if (wanted.kind() != ResolvedType.Kind.CLASS && wanted.kind() != ResolvedType.Kind.PARAMETERIZED) {
            return false;
        }
        if (givenClass != wanted.rawClass()) {
            return true;
        }
        if (given instanceof ParameterizedType givenType && wanted.kind() == ResolvedType.Kind.PARAMETERIZED) {
            Type[] givenArguments = givenType.getActualTypeArguments();
            for (int i = 0; i < givenArguments.length; i++) {
                if (certainlyDiffers(givenArguments[i], wanted.arguments().get(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The class that a type argument names, or {@code null} for a variable, a wildcard or an array. */
    private static @Nullable Class<?> argumentClass(Type type) {
        if (type instanceof Class<?> named) {
            return named;
        }
        return type instanceof ParameterizedType parameterized ? (Class<?>) parameterized.getRawType() : null;
    }

    private Class<?> chooseSubclass(List<Class<?>> subclasses, ResolvedType resolvedType) {
        List<Class<?>> open = new ArrayList<>(subclasses.size());
        for (Class<?> subclass : subclasses) {
            if (!pool.isInProgress(subclass, subclassSignature(resolvedType, subclass))) {
                open.add(subclass);
            }
        }
        List<Class<?>> choices = open.isEmpty() ? subclasses : open;
        return choices.get(sequenceRandom.nextInt(choices.size()));
    }

    /**
     * The cycle key of a class chosen for a sealed member: its own type, with the type arguments that the
     * member gives it, as a member declared with that type reads, so its self-references see it.
     */
    private String subclassSignature(ResolvedType resolvedType, Class<?> subclass) {
        return ResolvedType.resolvedSignature(subclass, nestedTypeBindings(resolvedType, subclass));
    }

    private static Generator<?> withContext(ContextualGenerator<?> generator, GenerationContext context) {
        return () -> generator.generate(context);
    }

    @Nullable Object resolveAndGenerateMember(
            Type genericType,
            Class<?> rawType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            String streamIdentity) {
        return resolveAndGenerateMember(
                genericType, rawType, fieldName, ownerType, currentDepth, element, null, streamIdentity);
    }

    /**
     * Resolves a member from its own stream where members have one. A field predicate override matches
     * {@code overrideField}, the field behind a constructor parameter that an adapter resolves, where it is
     * given, and otherwise the element where it is a field.
     */
    @Nullable Object resolveAndGenerateMember(
            Type genericType,
            Class<?> rawType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            java.lang.reflect.@Nullable Field overrideField,
            String streamIdentity) {
        return resolveAndGenerateMember(
                genericType,
                rawType,
                fieldName,
                ownerType,
                currentDepth,
                element,
                overrideField,
                element,
                streamIdentity);
    }

    /**
     * Resolves a member as above, taking its {@link Randomizer} from {@code randomizerSource}, such as the field
     * that a constructor parameter fills, rather than from {@code element}.
     */
    @Nullable Object resolveAndGenerateMember(
            Type genericType,
            Class<?> rawType,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            java.lang.reflect.@Nullable Field overrideField,
            @Nullable AnnotatedElement randomizerSource,
            String streamIdentity) {
        FieldGeneratorResolver memberResolver = namedChildStreams
                ? new FieldGeneratorResolver(
                        config,
                        pool,
                        uniqueFieldTracker,
                        GenerationRecipe.deriveChildSeed(Objects.requireNonNull(generationSeed), streamIdentity),
                        typeBindings,
                        objectPath,
                        builtType)
                : this;
        return nullIfCut(memberResolver.resolveAndGenerate(
                genericType,
                rawType,
                fieldName,
                ownerType,
                currentDepth,
                element,
                element,
                overrideField,
                randomizerSource));
    }

    private GenerationContext generationContext(
            String fieldName,
            Class<?> ownerType,
            int depth,
            Type declaredType,
            @Nullable AnnotatedElement declaration) {
        return new GenerationContext(
                fieldName, ownerType, depth, memberPath(fieldName), declaredType, declaration, generatorConfig);
    }

    private String memberPath(String fieldName) {
        return objectPath + "." + fieldName;
    }

    private Map<TypeVariable<?>, Type> nestedTypeBindings(ResolvedType resolvedType, Class<?> nestedType) {
        return nestedTypeBindings(typeBindings, resolvedType, nestedType);
    }

    /**
     * The type bindings of a nested object of {@code nestedType}, declared as {@code resolvedType} in an
     * object with {@code typeBindings}. {@link FixtureRuleAnalysis} follows nested objects with them as
     * generation does.
     */
    static Map<TypeVariable<?>, Type> nestedTypeBindings(
            Map<TypeVariable<?>, Type> typeBindings, ResolvedType resolvedType, Class<?> nestedType) {
        Map<TypeVariable<?>, Type> bindings = new LinkedHashMap<>(typeBindings);
        Map<TypeVariable<?>, Type> nestedBindings = ResolvedType.bindingsFor(nestedType);
        bindings.putAll(nestedBindings);
        // The type at the end of a chain of type variables, which holds the arguments.
        ResolvedType generationType = mostSpecific(resolvedType);
        Map<TypeVariable<?>, Type> declaredBindings =
                new LinkedHashMap<>(ResolvedType.bindingsFor(generationType.declaredType()));
        // The declared type's own arguments are written in this object's type variables, so one that names
        // a variable, or holds one, is read as this object binds it. A recursive generic member, such as
        // Node<T> next inside a Node<String>, Pair<B, A> inside a Pair<A, B>, or Grow<List<T>> inside a
        // Grow<String>, rebinds the same variables in the nested object, where they would name themselves.
        // The bindings of the declared class's superclasses are written in the nested object's own
        // variables, and are left as they are.
        Class<?> declaredClass = Objects.requireNonNull(generationType.rawClass(), "a nested type is resolved");
        for (TypeVariable<?> parameter : declaredClass.getTypeParameters()) {
            declaredBindings.computeIfPresent(parameter, (ignored, argument) -> substitute(argument, typeBindings));
        }
        bindings.putAll(declaredBindings);
        // A mapped or sealed subclass of a generic declared type takes its arguments.
        bindings.putAll(ResolvedType.subtypeArguments(nestedBindings, declaredBindings));
        return Map.copyOf(bindings);
    }

    /**
     * A type with the variables that {@code bindings} binds replaced by their types, also inside the
     * arguments of a parameterized type, as {@code List<T>} reads as {@code List<String>} where {@code T} is
     * bound to {@code String}. A wildcard and an array are left as they are.
     */
    static Type substitute(Type type, Map<TypeVariable<?>, Type> bindings) {
        if (type instanceof TypeVariable<?> variable) {
            return bindings.getOrDefault(variable, type);
        }
        if (type instanceof ParameterizedType parameterized) {
            Type[] arguments = parameterized.getActualTypeArguments();
            for (int i = 0; i < arguments.length; i++) {
                arguments[i] = substitute(arguments[i], bindings);
            }
            return new SubstitutedType((Class<?>) parameterized.getRawType(), arguments, parameterized.getOwnerType());
        }
        return type;
    }

    /** A parameterized type whose arguments {@link #substitute} has replaced. */
    private static final class SubstitutedType implements ParameterizedType {

        private final Class<?> rawType;

        private final Type[] arguments;

        private final @Nullable Type ownerType;

        private SubstitutedType(Class<?> rawType, Type[] arguments, @Nullable Type ownerType) {
            this.rawType = rawType;
            this.arguments = arguments;
            this.ownerType = ownerType;
        }

        @Override
        public Type[] getActualTypeArguments() {
            return arguments.clone();
        }

        @Override
        public Type getRawType() {
            return rawType;
        }

        @Override
        public @Nullable Type getOwnerType() {
            return ownerType;
        }

        @Override
        public String toString() {
            StringJoiner joined = new StringJoiner(", ", rawType.getTypeName() + "<", ">");
            for (Type argument : arguments) {
                joined.add(argument.getTypeName());
            }
            return joined.toString();
        }
    }

    /**
     * The cycle key of a nested type: the signature of what it resolves to, as {@link ObjectPool} asks,
     * so that a member reached through inherited type variables, or declared with type variables that its
     * object binds, such as {@code Node<T> next} inside a {@code Node<String>}, shares the key of a member
     * declared with the resolved type.
     */
    private static String poolTypeSignature(ResolvedType resolvedType) {
        return resolvedType.resolvedSignature();
    }

    private static ObjectGenerationException contextualizeNestedFailure(
            ObjectGenerationException failure,
            Class<?> nestedType,
            Class<?> ownerType,
            String fieldName,
            String parentPath,
            Type declaredType,
            int depth) {
        Optional<GenerationFailureContext> existing = failure.getContext();
        if (existing.isEmpty()) {
            return nestedFailure(
                    GenerationFailureCategory.REFLECTION,
                    GenerationOperation.GENERATE,
                    parentPath,
                    ownerType,
                    declaredType.getTypeName(),
                    depth,
                    failure.getCause());
        }

        GenerationFailureContext child = existing.orElseThrow();
        String contextualPath = child.path();
        if (!contextualPath.equals(parentPath) && !contextualPath.startsWith(parentPath + ".")) {
            String nestedRoot = nestedType.getSimpleName();
            if (contextualPath.equals(nestedRoot)) {
                contextualPath = parentPath;
            } else if (contextualPath.startsWith(nestedRoot + ".")) {
                contextualPath = parentPath + contextualPath.substring(nestedRoot.length());
            } else {
                contextualPath = parentPath + "." + contextualPath;
            }
        }
        return nestedFailure(
                child.category(),
                child.operation(),
                contextualPath,
                child.ownerType(),
                child.declaredType(),
                child.depth(),
                failure.getCause());
    }

    private static ObjectGenerationException nestedFailure(
            GenerationFailureCategory category,
            GenerationOperation operation,
            String path,
            @Nullable Class<?> ownerType,
            @Nullable String declaredType,
            int depth,
            @Nullable Throwable cause) {
        GenerationFailureContext context =
                new GenerationFailureContext(category, operation, path, ownerType, declaredType, depth, -1);
        return new ObjectGenerationException(
                "Could not generate nested value at '" + path + "' (declared type " + declaredType + ", depth " + depth
                        + ")",
                context,
                cause);
    }

    private @Nullable Object handleUnsupportedType(
            Class<?> rawType, Type declaredType, Class<?> ownerType, String fieldName, int depth) {
        return handleUnsupportedType(
                rawType,
                declaredType,
                ownerType,
                fieldName,
                depth,
                new UnsupportedOperationException("No generator is registered for the declared type; give the member"
                        + " a value with objectOverride(" + ownerType.getSimpleName() + ".class, \"" + fieldName
                        + "\", generator), or every member of its type with objectOverride("
                        + rawType.getSimpleName() + ".class, generator)"));
    }

    private @Nullable Object handleUnsupportedType(
            Class<?> rawType,
            Type declaredType,
            Class<?> ownerType,
            String fieldName,
            int depth,
            RuntimeException cause) {
        GenerationReporter.failed(currentTrace, GenerationDecision.UNSUPPORTED_TYPE);
        String path = memberPath(fieldName);
        String declaredTypeName = declaredType.getTypeName();
        GenerationFailureContext context = new GenerationFailureContext(
                GenerationFailureCategory.UNSUPPORTED_TYPE,
                GenerationOperation.GENERATE,
                path,
                ownerType,
                declaredTypeName,
                depth,
                -1);
        return failurePolicy.handle(
                new ObjectGenerationException(
                        "Unsupported type at '" + path + "' (declared type " + declaredTypeName + ", depth " + depth
                                + ")",
                        context,
                        cause),
                PRIMITIVE_DEFAULTS.getOrDefault(rawType, null));
    }

    /** An override or an annotation of the member that could not give its value: {@code Could not <action> at}. */
    private @Nullable Object handleCustomGeneratorFailure(
            String action,
            GenerationOperation operation,
            Class<?> rawType,
            Type declaredType,
            Class<?> ownerType,
            String fieldName,
            int depth,
            @Nullable Throwable cause) {
        String path = memberPath(fieldName);
        String declaredTypeName = declaredType.getTypeName();
        GenerationFailureContext context = new GenerationFailureContext(
                GenerationFailureCategory.CUSTOM_GENERATOR, operation, path, ownerType, declaredTypeName, depth, -1);
        return failurePolicy.handle(
                new ObjectGenerationException(
                        "Could not " + action + " at '" + path + "' (declared type " + declaredTypeName + ", depth "
                                + depth + ")",
                        context,
                        cause),
                PRIMITIVE_DEFAULTS.getOrDefault(rawType, null));
    }

    private @Nullable Object handleConstraintConflict(
            Class<?> rawType,
            Type declaredType,
            Class<?> ownerType,
            String fieldName,
            int depth,
            BeanValidationSupport.ConstraintConflictException cause) {
        GenerationReporter.failed(currentTrace, GenerationDecision.CONSTRAINT_CONFLICT);
        String path = memberPath(fieldName);
        String declaredTypeName = declaredType.getTypeName();
        GenerationFailureContext context = new GenerationFailureContext(
                GenerationFailureCategory.CONSTRAINT_CONFLICT,
                GenerationOperation.GENERATE,
                path,
                ownerType,
                declaredTypeName,
                depth,
                -1);
        return failurePolicy.handle(
                new ObjectGenerationException(
                        "Unsatisfiable constraints at '" + path + "' (declared type " + declaredTypeName + ", depth "
                                + depth + ")",
                        context,
                        cause),
                PRIMITIVE_DEFAULTS.getOrDefault(rawType, null));
    }

    /**
     * A required member must not be left {@code null} by the depth limit. A member no depth could
     * generate fails as it does above the limit, so the failure only asks for more depth when more
     * depth would help.
     */
    private @Nullable Object handleRequiredMemberAtMaxDepth(
            Class<?> rawType, Type declaredType, Class<?> ownerType, String fieldName, int depth) {
        Class<?> nestedType = config.resolveSubtype(rawType);
        if (!isNestableType(nestedType) && !SealedTypes.isSealed(nestedType, uniqueFieldTracker)) {
            return handleUnsupportedType(rawType, declaredType, ownerType, fieldName, depth);
        }
        GenerationReporter.failed(currentTrace, GenerationDecision.CONSTRAINT_CONFLICT);
        // The whole member path: an inherited field's owner is not the nested type on that path.
        String path = memberPath(fieldName);
        String declaredTypeName = declaredType.getTypeName();
        GenerationFailureContext context = new GenerationFailureContext(
                GenerationFailureCategory.CONSTRAINT_CONFLICT,
                GenerationOperation.GENERATE,
                path,
                ownerType,
                declaredTypeName,
                depth,
                -1);
        return failurePolicy.handle(
                new ObjectGenerationException(
                        "Required member would be null at '" + path + "' (declared type " + declaredTypeName
                                + ", depth " + depth + ")",
                        context,
                        new BeanValidationSupport.ConstraintConflictException(
                                "required member would be null at objectMaxDepth " + config.getMaxDepth()
                                        + "; raise objectMaxDepth or override the member")),
                null);
    }

    /**
     * The domain of a unique field ran out. The whole member path names it, because an inherited
     * field's owner is not the nested type on that path.
     */
    private @Nullable Object handleExhaustedUniqueField(
            Class<?> rawType,
            Type declaredType,
            Class<?> ownerType,
            String fieldName,
            int depth,
            UniqueFieldTracker.ExhaustedException cause) {
        GenerationReporter.failed(currentTrace, GenerationDecision.FAILURE_FALLBACK);
        String path = memberPath(fieldName);
        String declaredTypeName = declaredType.getTypeName();
        GenerationFailureContext context = new GenerationFailureContext(
                GenerationFailureCategory.UNIQUENESS_EXHAUSTED,
                GenerationOperation.GENERATE,
                path,
                ownerType,
                declaredTypeName,
                depth,
                -1);
        return failurePolicy.handle(
                new ObjectGenerationException(
                        "Could not generate a unique value at '" + path + "' (declared type " + declaredTypeName
                                + ", depth " + depth + ")",
                        context,
                        cause),
                PRIMITIVE_DEFAULTS.getOrDefault(rawType, null));
    }

    private @Nullable Object generateConstraintValue(
            @Nullable Generator<?> generator,
            Class<?> rawType,
            Type declaredType,
            Class<?> ownerType,
            String fieldName,
            int depth) {
        try {
            // A constrained model always carries its generator; the resolver only gets here for one.
            return generateIfRequestedUnique(
                    Objects.requireNonNull(generator, "constraint generator"),
                    rawType,
                    declaredType,
                    ownerType,
                    fieldName,
                    depth);
        } catch (BeanValidationSupport.ConstraintConflictException conflict) {
            Object fallback = handleConstraintConflict(rawType, declaredType, ownerType, fieldName, depth, conflict);
            return fallback;
        }
    }

    private @Nullable Object handleCollectionInsertionFailure(
            Class<?> ownerType, String fieldName, Type declaredType, int depth, RuntimeException cause) {
        GenerationReporter.failed(currentTrace, GenerationDecision.FAILURE_FALLBACK);
        String path = memberPath(fieldName);
        String declaredTypeName = declaredType.getTypeName();
        GenerationFailureContext context = new GenerationFailureContext(
                GenerationFailureCategory.COLLECTION_INSERTION,
                GenerationOperation.INSERT,
                path,
                ownerType,
                declaredTypeName,
                depth,
                -1);
        return failurePolicy.handle(
                new ObjectGenerationException(
                        "Could not populate collection at '" + path + "' (declared type " + declaredTypeName
                                + ", depth " + depth + ")",
                        context,
                        cause),
                null);
    }

    /**
     * A concrete collection subtype that is neither built in nor instantiable through a no-argument
     * constructor cannot be populated. Report it through the failure policy instead of silently
     * leaving the member {@code null}: strict mode throws, lenient mode returns {@code null} and
     * notifies the listener.
     */
    private @Nullable Object handleNonConstructibleCollection(
            Class<?> rawType, Type declaredType, Class<?> ownerType, String fieldName, int depth) {
        return handleCollectionConstructionFailure(
                ownerType,
                fieldName,
                declaredType,
                depth,
                new UnsupportedOperationException("No usable no-argument constructor for " + rawType.getName()));
    }

    private @Nullable Object handleCollectionConstructionFailure(
            Class<?> ownerType, String fieldName, Type declaredType, int depth, Throwable cause) {
        GenerationReporter.failed(currentTrace, GenerationDecision.FAILURE_FALLBACK);
        String path = memberPath(fieldName);
        String declaredTypeName = declaredType.getTypeName();
        GenerationFailureContext context = new GenerationFailureContext(
                GenerationFailureCategory.CONSTRUCTION,
                GenerationOperation.CONSTRUCT,
                path,
                ownerType,
                declaredTypeName,
                depth,
                -1);
        return failurePolicy.handle(
                new ObjectGenerationException(
                        "Could not construct collection at '" + path + "' (declared type " + declaredTypeName
                                + ", depth " + depth + ")",
                        context,
                        cause),
                null);
    }

    private @Nullable Object resolveAndGenerate(
            ResolvedType type,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element) {
        return resolveAndGenerate(type, fieldName, ownerType, currentDepth, element, element);
    }

    private @Nullable Object resolveAndGenerate(
            ResolvedType type,
            String fieldName,
            Class<?> ownerType,
            int currentDepth,
            @Nullable AnnotatedElement element,
            @Nullable AnnotatedElement constraintSource) {
        ResolvedType generationType = mostSpecific(type);
        Class<?> rawType = Objects.requireNonNullElse(generationType.rawClass(), Object.class);
        return resolveAndGenerate(
                generationType.declaredType(),
                rawType,
                fieldName,
                ownerType,
                currentDepth,
                element,
                constraintSource,
                null);
    }

    /**
     * Generates an array of the size its constraints and the configured collection size allow.
     *
     * <p>Java places an annotation written before an array type, as in {@code @Size(max = 3) String[]},
     * on the array's component type as well as on the declaration. Bean Validation reads such a
     * constraint for the array alone, as Hibernate Validator does, so the elements read no constraint
     * from the component type: {@code @NotEmpty Leaf[]} is a non-empty array of any {@code Leaf}. A
     * constraint on a type argument inside the component, as in {@code List<@Email String>[]}, still
     * applies to that container's elements.
     */
    private Object generateArray(
            ResolvedType declaredArrayType,
            Class<?> runtimeArrayType,
            Class<?> ownerType,
            String fieldName,
            int depth,
            @Nullable AnnotatedElement element,
            BeanValidationSupport.ConstraintModel constraints) {
        Class<?> comp = runtimeArrayType.getComponentType();
        ResolvedType declaredComponentType = Objects.requireNonNull(declaredArrayType.componentType());
        int elementCount = nextCollectionSize(constraints);
        Object arr = Array.newInstance(comp, elementCount);
        for (int i = 0; i < elementCount; i++) {
            Object el = resolveAndGenerate(
                    declaredComponentType, fieldName + "[]", ownerType, depth, arrayComponentElement(element), null);
            if (el == CYCLE_CUT) {
                // An array of a type already being built is empty, as a collection of it is.
                return Array.newInstance(comp, 0);
            }
            try {
                Array.set(arr, i, el);
            } catch (IllegalArgumentException e) {
                String elementPath = memberPath(fieldName) + "[" + i + "]";
                String declaredType = declaredArrayType.signature();
                GenerationFailureContext context = new GenerationFailureContext(
                        GenerationFailureCategory.COLLECTION_INSERTION,
                        GenerationOperation.INSERT,
                        elementPath,
                        ownerType,
                        declaredType,
                        depth,
                        -1);
                failurePolicy.handle(
                        new ObjectGenerationException(
                                "Could not insert array element at '" + elementPath + "' (declared type " + declaredType
                                        + ", depth " + depth + ")",
                                context,
                                e),
                        null);
                // Passed over: the array is still generated, with this element at its default, told after the
                // element's entry. Under a policy that throws, nothing is told.
                GenerationReporter active = reporter;
                if (active != null) {
                    active.failedStore(memberPath(fieldName + "[]"), comp, GenerationStep.DEFAULT);
                }
            }
        }
        return arr;
    }

    static @Nullable AnnotatedElement typeArgumentElement(@Nullable AnnotatedElement element, int index) {
        AnnotatedType type = annotatedTypeFor(element);
        if (!(type instanceof AnnotatedParameterizedType parameterizedType)) {
            return null;
        }
        AnnotatedType[] arguments = parameterizedType.getAnnotatedActualTypeArguments();
        return index < arguments.length ? arguments[index] : null;
    }

    static @Nullable AnnotatedElement arrayComponentElement(@Nullable AnnotatedElement element) {
        AnnotatedType type = annotatedTypeFor(element);
        return type instanceof AnnotatedArrayType arrayType ? arrayType.getAnnotatedGenericComponentType() : null;
    }

    private static @Nullable AnnotatedType annotatedTypeFor(@Nullable AnnotatedElement element) {
        if (element instanceof AnnotatedType annotatedType) {
            return annotatedType;
        }
        if (element instanceof java.lang.reflect.Field field) {
            // The field's own, or that of a getter or canonical constructor parameter that constrains its elements.
            return BeanValidationSupport.annotatedTypeOf(field);
        }
        if (element instanceof RecordComponent recordComponent) {
            return recordComponent.getAnnotatedType();
        }
        if (element instanceof Parameter parameter) {
            // A constructor argument whose type arguments declare no constraints takes those of the field
            // it initializes, which has the same type, as it does for the constraints on the declaration.
            AnnotatedType declared = parameter.getAnnotatedType();
            java.lang.reflect.Field field = BeanValidationSupport.initializedField(parameter);
            return field != null && !BeanValidationSupport.constrainsTypeArguments(declared)
                    ? BeanValidationSupport.annotatedTypeOf(field)
                    : declared;
        }
        return null;
    }

    /**
     * Distinct-element containers can end up smaller than requested when the element domain is
     * small (a {@code Set<Boolean>} holds at most two values). That is fine for the default size,
     * but a declared minimum must not be violated silently.
     */
    private static BeanValidationSupport.@Nullable ConstraintConflictException sizeShortfall(
            int reached, BeanValidationSupport.ConstraintModel constraints) {
        BeanValidationSupport.SizeRange declared = constraints.size();
        if (declared == null || reached >= declared.min()) {
            return null;
        }
        return new BeanValidationSupport.ConstraintConflictException(
                "only " + reached + " distinct values available for a declared minimum size of " + declared.min());
    }

    /** The configured collection size, within the declared size where there is one. */
    private int nextCollectionSize(BeanValidationSupport.ConstraintModel constraints) {
        return BeanValidationSupport.sizeFor(
                constraints.size(),
                sequenceRandom,
                generatorConfig.getMinCollectionSize(),
                generatorConfig.getMaxCollectionSize());
    }

    /**
     * Return {@code true} for concrete classes and records that {@link ObjectGenerator}
     * can instantiate. Excludes interfaces, abstract classes, and JDK types
     * (bootstrap-loaded classes) to avoid recursing into platform internals.
     *
     * <p>Arrays are excluded at step 5a in {@link #resolveAndGenerate} before this method
     * is ever called, so there is no {@code isArray} check here.
     */
    static boolean isNestableType(Class<?> type) {
        if (type.isInterface()) return false;
        if (java.lang.reflect.Modifier.isAbstract(type.getModifiers())) return false;
        // Bootstrap ClassLoader (null) loads all JDK platform classes — skip them
        if (type.getClassLoader() == null) return false;
        return true;
    }
}
