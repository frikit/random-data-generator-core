/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("UserAgentGenerator variants")
class UserAgentVariantsTest {

    @Test
    @DisplayName("browser-specific user-agent methods produce expected tokens")
    void variants() {
        UserAgentGenerator generator = new UserAgentGenerator();
        assertTrue(generator.generateChrome().contains("Chrome/"));
        assertTrue(generator.generateFirefox().contains("Firefox/"));
        assertTrue(generator.generateSafari().contains("Safari/"));
        assertTrue(generator.generateOpera().contains("OPR/"));
        assertTrue(generator.generateAndroid().contains("Android"));
        assertTrue(generator.generateIos().contains("iPhone"));
    }

    @Test
    @DisplayName("generate() draws complete user agents whose system, engine and browser go together")
    void generateIsConsistent() {
        UserAgentGenerator generator =
                new UserAgentGenerator(GeneratorConfig.builder().seed(42L).build());
        Set<String> seen = new TreeSet<>();
        for (int i = 0; i < 2000; i++) {
            String userAgent = generator.generate();
            seen.add(userAgent);
            assertTrue(userAgent.startsWith("Mozilla/5.0 ("), userAgent);

            // Gecko is Firefox's engine: it comes with rv: and without the WebKit tokens.
            boolean firefox = userAgent.contains("Firefox/");
            assertEquals(firefox, userAgent.contains("Gecko/20100101"), userAgent);
            assertEquals(firefox, userAgent.contains("; rv:123.0)"), userAgent);
            assertEquals(!firefox, userAgent.contains("AppleWebKit/"), userAgent);
            assertEquals(!firefox, userAgent.contains("(KHTML, like Gecko)"), userAgent);
            assertFalse(firefox && (userAgent.contains("iPhone") || userAgent.contains("Macintosh")), userAgent);

            // Safari is the browser of Apple systems, and the only one with a Version token.
            boolean safari = userAgent.contains("Version/17.2");
            assertEquals(safari, userAgent.contains("AppleWebKit/605.1.15"), userAgent);
            assertEquals(safari, !firefox && !userAgent.contains("Chrome/"), userAgent);
            assertFalse(safari && !(userAgent.contains("iPhone") || userAgent.contains("Macintosh")), userAgent);
            assertEquals(userAgent.contains("iPhone"), userAgent.endsWith("Mobile/15E148 Safari/604.1"), userAgent);

            // Edge is Chromium: it keeps the Chrome and Safari tokens before its own.
            assertEquals(
                    userAgent.contains("Edg/"),
                    userAgent.endsWith("Chrome/122.0.0.0 Safari/537.36 Edg/122.0.0.0"),
                    userAgent);
            // Only Chrome on Android says Mobile Safari.
            assertEquals(
                    userAgent.contains("Android"),
                    userAgent.endsWith("Chrome/123.0.0.0 Mobile Safari/537.36"),
                    userAgent);
        }
        assertEquals(11, seen.size());
    }

    @Test
    @DisplayName("seeded generation is reproducible")
    void seeded() {
        GeneratorConfig config = GeneratorConfig.builder().seed(11L).build();
        UserAgentGenerator a = new UserAgentGenerator(config);
        UserAgentGenerator b = new UserAgentGenerator(config);
        assertEquals(a.generate(), b.generate());
    }
}
