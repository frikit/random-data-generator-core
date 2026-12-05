/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Checks two rules of {@code rdg/README.md} on every bundled data file, whatever loader reads it: an entry
 * appears once in its file, byte for byte, and every line is in Unicode normalization form C.
 *
 * <p>A repeated entry is drawn twice as often as the others, and removing it later moves every seeded pick of
 * that file. An entry that is not in form C looks the same as its composed spelling and is a different string.
 */
@DisplayName("Bundled data files hold each entry once, in normalization form C")
class BundledDataFilesTest {

    private static final String ROOT_MARKER = "rdg/README.md";

    @Test
    @DisplayName("no file under rdg/ repeats an entry or holds a line outside normalization form C")
    void everyFileHoldsUniqueNormalizedEntries() throws IOException, URISyntaxException {
        Path root = dataRoot();
        List<Path> files;
        try (Stream<Path> paths = Files.walk(root)) {
            files = paths.filter(path -> path.toString().endsWith(".txt"))
                    .sorted()
                    .toList();
        }
        assertFalse(files.isEmpty(), "no data files under " + root);

        List<String> problems = new ArrayList<>();
        for (Path file : files) {
            String name = root.relativize(file).toString();
            Map<String, Integer> firstLineOf = new HashMap<>();
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int index = 0; index < lines.size(); index++) {
                String line = lines.get(index);
                int number = index + 1;
                if (!Normalizer.isNormalized(line, Normalizer.Form.NFC)) {
                    problems.add(name + ":" + number + " is not in normalization form C: " + line);
                }
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                Integer first = firstLineOf.putIfAbsent(line, number);
                if (first != null) {
                    problems.add(name + ":" + number + " repeats line " + first + ": " + line);
                }
            }
        }
        assertEquals(List.of(), problems);
    }

    private static Path dataRoot() throws URISyntaxException {
        URL marker = Objects.requireNonNull(
                BundledDataFilesTest.class.getClassLoader().getResource(ROOT_MARKER), ROOT_MARKER);
        return Objects.requireNonNull(Path.of(marker.toURI()).getParent(), ROOT_MARKER);
    }
}
