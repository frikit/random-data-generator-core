/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.network;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import java.util.Objects;
import java.util.Random;

/**
 * Generates browser and bot user-agent strings.
 */
public final class UserAgentGenerator implements Generator<String> {

    private static final String[] OS = {
        "Windows NT 10.0; Win64; x64",
        "Macintosh; Intel Mac OS X 13_5",
        "X11; Linux x86_64",
        "Linux; Android 14; Pixel 8",
        "iPhone; CPU iPhone OS 17_2 like Mac OS X"
    };

    /**
     * Complete browser user agents. In each, the operating system, the engine and the browser are ones that
     * ship together, with the tokens that browser sends on that system: Chrome and Edge on Windows, macOS
     * and Linux, Firefox on Windows and Linux, Chrome on Android, and Safari on macOS and iOS.
     */
    private static final String[] BROWSER_USER_AGENTS = {
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 13_5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36 Edg/122.0.0.0",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 13_5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36 Edg/122.0.0.0",
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36 Edg/122.0.0.0",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:123.0) Gecko/20100101 Firefox/123.0",
        "Mozilla/5.0 (X11; Linux x86_64; rv:123.0) Gecko/20100101 Firefox/123.0",
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Mobile Safari/537.36",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 13_5) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.2 Safari/605.1.15",
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.2 Mobile/15E148 Safari/604.1"
    };

    private static final String[] BOTS = {
        "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)",
        "Mozilla/5.0 (compatible; bingbot/2.0; +http://www.bing.com/bingbot.htm)",
        "DuckDuckBot/1.0; (+http://duckduckgo.com/duckduckbot.html)",
        "Twitterbot/1.0"
    };

    private final Random random;

    /**
     * Creates a user-agent generator with default configuration.
     */
    public UserAgentGenerator() {
        this(GeneratorConfig.defaults());
    }

    /**
     * Creates a user-agent generator with the specified configuration.
     */
    public UserAgentGenerator(GeneratorConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        this.random = config.createRandom();
    }

    /**
     * Generates a browser user-agent string: one of a list of complete user agents, in each of which the
     * operating system, the engine and the browser go together.
     */
    @Override
    public String generate() {
        return BROWSER_USER_AGENTS[random.nextInt(BROWSER_USER_AGENTS.length)];
    }

    /**
     * Generates a crawler/bot user-agent string.
     */
    public String generateBot() {
        return BOTS[random.nextInt(BOTS.length)];
    }

    /**
     * Generates a Chrome-like user-agent string.
     */
    public String generateChrome() {
        String os = OS[random.nextInt(OS.length)];
        return "Mozilla/5.0 (" + os + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    }

    /**
     * Generates a Firefox-like user-agent string.
     */
    public String generateFirefox() {
        String os = OS[random.nextInt(OS.length)];
        return "Mozilla/5.0 (" + os + "; rv:124.0) Gecko/20100101 Firefox/124.0";
    }

    /**
     * Generates a Safari-like user-agent string.
     */
    public String generateSafari() {
        return "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_4) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Safari/605.1.15";
    }

    /**
     * Generates an Opera-like user-agent string.
     */
    public String generateOpera() {
        String os = OS[random.nextInt(OS.length)];
        return "Mozilla/5.0 (" + os
                + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 OPR/109.0.0.0";
    }

    /**
     * Generates an Android browser user-agent string.
     */
    public String generateAndroid() {
        return "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
    }

    /**
     * Generates an iOS browser user-agent string.
     */
    public String generateIos() {
        return "Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1";
    }
}
