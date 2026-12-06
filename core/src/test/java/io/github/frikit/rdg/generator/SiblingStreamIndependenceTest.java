/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.schema.SchemaValueProvider;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.LongFunction;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Streams whose names differ only in their last character, and neighbouring streams of one seed, give first
 * draws that do not correlate.
 *
 * <p>Each case pairs the first {@code nextDouble()} of two sibling streams over {@value #SAMPLES} parent seeds
 * from a fixed-seed {@link Random}. With independent streams the sample correlation is about zero, with a
 * standard error of {@code 1 / sqrt(SAMPLES)}, about 0.016, so the bound of {@value #BOUND} is more than six
 * standard errors wide. A derived seed that is a plain FNV-1a hash of the name gives correlations of -0.2 to
 * -0.36 here.
 */
@DisplayName("Sibling streams draw independent values")
class SiblingStreamIndependenceTest {

    private static final int SAMPLES = 4_000;
    private static final double BOUND = 0.1;

    /** A record whose two members the object engine fills from streams of their own. */
    record Pair(double a, double b) {}

    @Test
    @DisplayName("child streams whose names differ in their last character")
    void childStreams() {
        assertAll(Stream.of(new String[][] {{"a", "b"}, {"x", "y"}, {"field0", "field1"}, {"item10", "item11"}})
                .map(names -> () -> assertIndependent(
                        "forChildStream " + names[0] + " / " + names[1],
                        seed -> GeneratorConfig.builder().seed(seed).build().forChildStream(names[0]),
                        seed -> GeneratorConfig.builder().seed(seed).build().forChildStream(names[1]))));
    }

    @Test
    @DisplayName("text seeds that differ in their last character")
    void textSeeds() {
        assertIndependent(
                "seed(\"run-<n>-a\") / seed(\"run-<n>-b\")",
                seed -> GeneratorConfig.builder().seed("run-" + seed + "-a").build(),
                seed -> GeneratorConfig.builder().seed("run-" + seed + "-b").build());
    }

    @Test
    @DisplayName("a session's streams of their own whose names differ in their last character")
    void sessionStreams() {
        assertIndependent(
                "streamConfig user1 / user2",
                seed -> RandomDataGenerator.of(
                                GeneratorConfig.builder().seed(seed).build())
                        .streamConfig("user1"),
                seed -> RandomDataGenerator.of(
                                GeneratorConfig.builder().seed(seed).build())
                        .streamConfig("user2"));
    }

    @Test
    @DisplayName("two columns of a seeded schema, and one column in neighbouring records")
    void schemaColumnsAndRecords() {
        Map<String, SchemaValueProvider> fields = new LinkedHashMap<>();
        fields.put("x", context -> context.random().nextDouble());
        fields.put("y", context -> context.random().nextDouble());
        List<Map<String, Object>> rows = Generators.ofSchema(
                        GeneratorConfig.builder().seed(42L).build(), fields)
                .nextRecords(SAMPLES + 1);
        double[] x = new double[SAMPLES];
        double[] y = new double[SAMPLES];
        double[] next = new double[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            x[i] = (Double) rows.get(i).get("x");
            y[i] = (Double) rows.get(i).get("y");
            next[i] = (Double) rows.get(i + 1).get("x");
        }
        assertAll(
                () -> assertBounded("schema columns x / y", correlation(x, y)),
                () -> assertBounded("schema column x in record n / n+1", correlation(x, next)));
    }

    @Test
    @DisplayName("two members of a seeded object")
    void objectMembers() {
        Generator<Pair> pairs = Generators.ofObject(
                Pair.class, GeneratorConfig.builder().seed(42L).build());
        double[] a = new double[SAMPLES];
        double[] b = new double[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            Pair pair = pairs.generate();
            a[i] = pair.a();
            b[i] = pair.b();
        }
        assertBounded("object members a / b", correlation(a, b));
    }

    private static void assertIndependent(
            String label, LongFunction<GeneratorConfig> first, LongFunction<GeneratorConfig> second) {
        Random seeds = new Random(20_261_206L);
        double[] x = new double[SAMPLES];
        double[] y = new double[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            long seed = seeds.nextLong();
            x[i] = first.apply(seed).createRandom().nextDouble();
            y[i] = second.apply(seed).createRandom().nextDouble();
        }
        assertBounded(label, correlation(x, y));
    }

    private static void assertBounded(String label, double correlation) {
        assertTrue(
                Math.abs(correlation) < BOUND,
                () -> label + ": correlation of first draws " + correlation + ", bound " + BOUND);
    }

    private static double correlation(double[] x, double[] y) {
        double meanX = 0;
        double meanY = 0;
        for (int i = 0; i < x.length; i++) {
            meanX += x[i];
            meanY += y[i];
        }
        meanX /= x.length;
        meanY /= y.length;
        double xy = 0;
        double xx = 0;
        double yy = 0;
        for (int i = 0; i < x.length; i++) {
            xy += (x[i] - meanX) * (y[i] - meanY);
            xx += (x[i] - meanX) * (x[i] - meanX);
            yy += (y[i] - meanY) * (y[i] - meanY);
        }
        return xy / Math.sqrt(xx * yy);
    }
}
