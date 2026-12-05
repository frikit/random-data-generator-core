/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.internal;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds lowercase ASCII email local-part tokens from locale names.
 *
 * <p>Latin-script names lose their diacritics; German-language names expand umlauts to
 * {@code ae}/{@code oe}/{@code ue}. Cyrillic names follow common Russian, the official Ukrainian
 * (2010), or the official Bulgarian (2009) romanization, and Greek names follow a simplified
 * ELOT 743 table. A name containing a letter of any other script is not truncated: it is replaced by
 * a romanized name shipped for the locale's language (Japanese, Chinese, Korean, Arabic, Hebrew,
 * Hindi, Thai) or, for other languages, by an English name.
 *
 * <p>{@code EmailGenerator} and the coherence pass of object generation both build local parts with it, so an
 * address derived from a generated object's names is romanized as a generated address is.
 *
 * <p>This package is not exported from the {@code io.github.frikit.rdg} module, so it is not public API:
 * VERSIONING.md lets it change in any release.
 */
public final class EmailLocalParts {

    /** The most octets a local part may hold (RFC 5321, section 4.5.3.1.1). */
    private static final int MAX_LENGTH = 64;

    private static final String ROMANIZED_NAMES = "rdg/names/romanized/";
    private static final String DEFAULT_ROMANIZED_PREFIX = "en_US";
    private static final Map<String, String> ROMANIZED_PREFIX_BY_LANGUAGE = Map.of(
            "ja", "ja_JP", "zh", "zh_CN", "ko", "ko_KR", "ar", "ar_SA", "he", "he_IL", "hi", "hi_IN", "th", "th_TH");

    private static final Map<Integer, String> LATIN = table("ßss", "æae", "œoe", "øo", "łl", "đd", "ðd", "þth", "ıi");
    private static final Map<Integer, String> RUSSIAN = table(
            "аa", "бb", "вv", "гg", "дd", "еe", "ёe", "жzh", "зz", "иi", "йy", "кk", "лl", "мm", "нn", "оo", "пp", "рr",
            "сs", "тt", "уu", "фf", "хkh", "цts", "чch", "шsh", "щshch", "ъ", "ыy", "ь", "эe", "юyu", "яya");
    private static final Map<Integer, String> UKRAINIAN =
            override(RUSSIAN, "гh", "ґg", "єie", "иy", "іi", "їi", "йi", "юiu", "яia");
    private static final Map<Integer, String> UKRAINIAN_WORD_INITIAL = table("єye", "їyi", "йy", "юyu", "яya");
    private static final Map<Integer, String> BULGARIAN = override(RUSSIAN, "хh", "щsht", "ъa", "ьy");
    private static final Map<Integer, String> GREEK = table(
            "αa", "βv", "γg", "δd", "εe", "ζz", "ηi", "θth", "ιi", "κk", "λl", "μm", "νn", "ξx", "οo", "πp", "ρr", "σs",
            "ςs", "τt", "υy", "φf", "χch", "ψps", "ωo");
    private static final Map<String, String> GREEK_DIGRAPHS = Map.of("ου", "ou", "αυ", "av", "ευ", "ev", "γγ", "ng");
    private static final Map<String, String[]> FALLBACK_NAMES = new ConcurrentHashMap<>();

    private EmailLocalParts() {}

    /**
     * Returns the ASCII local-part token for one name, drawing a romanized fallback name from
     * {@code random} only when the name cannot be romanized.
     *
     * @param name the name
     * @param locale the locale whose language picks the romanization
     * @param firstName whether a fallback is a first name rather than a last name
     * @param random the source of a fallback name
     * @return lowercase ASCII letters and digits, never empty
     */
    public static String token(String name, Locale locale, boolean firstName, Random random) {
        String romanized = romanize(name, locale);
        if (!romanized.isEmpty()) {
            return romanized;
        }
        String[] fallback = fallbackNames(locale, firstName);
        return fallback[random.nextInt(fallback.length)];
    }

    /**
     * Romanizes a name to lowercase ASCII letters and digits, or returns an empty string when it
     * contains a letter outside the supported transliterations.
     *
     * @param name the name
     * @param locale the locale whose language picks the romanization
     * @return lowercase ASCII letters and digits, or an empty string
     */
    public static String romanize(String name, Locale locale) {
        String language = locale.getLanguage();
        String text = Normalizer.normalize(name, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        if ("de".equals(language)) {
            text = text.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue");
        }
        String cyrillicFree = transliterateCyrillic(text, language);
        String unmarked =
                Normalizer.normalize(cyrillicFree, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return transliterateRemaining(unmarked);
    }

    /**
     * Writes the Latin letters of a lowercase text in ASCII where they have a usual ASCII spelling: a letter
     * loses its diacritics, and {@code ß}, {@code æ}, {@code œ}, {@code ø}, {@code ł}, {@code đ}, {@code ð},
     * {@code þ} and {@code ı} become {@code ss}, {@code ae}, {@code oe}, {@code o}, {@code l}, {@code d},
     * {@code d}, {@code th} and {@code i}. Every other character stays as it is, without its combining marks.
     *
     * @param lowercase the text, in lower case
     * @return the text with its Latin letters in ASCII
     */
    public static String foldLatin(String lowercase) {
        String unmarked = Normalizer.normalize(lowercase, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        StringBuilder out = new StringBuilder(unmarked.length());
        unmarked.codePoints().forEach(codePoint -> {
            String mapped = LATIN.get(codePoint);
            if (mapped != null) {
                out.append(mapped);
            } else {
                out.appendCodePoint(codePoint);
            }
        });
        return out.toString();
    }

    /**
     * Cuts a local part of ASCII tokens to the 64 octets that RFC 5321 allows, so that a long name still
     * gives an address a validator accepts. A {@code .} or {@code _} that the cut leaves at the end is
     * dropped as well, since a local part does not end in a dot.
     *
     * @param localPart ASCII tokens joined by single separators
     * @return the local part, of at most 64 characters
     */
    public static String fit(String localPart) {
        if (localPart.length() <= MAX_LENGTH) {
            return localPart;
        }
        char last = localPart.charAt(MAX_LENGTH - 1);
        return localPart.substring(0, last == '.' || last == '_' ? MAX_LENGTH - 1 : MAX_LENGTH);
    }

    private static String[] fallbackNames(Locale locale, boolean firstName) {
        String prefix = ROMANIZED_PREFIX_BY_LANGUAGE.getOrDefault(locale.getLanguage(), DEFAULT_ROMANIZED_PREFIX);
        String resource = ROMANIZED_NAMES + (firstName ? "first/" : "last/") + prefix + ".txt";
        return FALLBACK_NAMES.computeIfAbsent(resource, LocaleTextResourceLoader::load);
    }

    private static String transliterateCyrillic(String text, String language) {
        Map<Integer, String> table = switch (language) {
            case "uk" -> UKRAINIAN;
            case "bg" -> BULGARIAN;
            default -> RUSSIAN;
        };
        boolean ukrainian = "uk".equals(language);
        StringBuilder out = new StringBuilder(text.length() + 8);
        boolean wordStart = true;
        int index = 0;
        while (index < text.length()) {
            int codePoint = text.codePointAt(index);
            String initial = ukrainian && wordStart ? UKRAINIAN_WORD_INITIAL.get(codePoint) : null;
            String mapped = initial != null ? initial : table.get(codePoint);
            if (mapped != null) {
                out.append(mapped);
            } else {
                out.appendCodePoint(codePoint);
            }
            wordStart = Character.isWhitespace(codePoint);
            index += Character.charCount(codePoint);
        }
        return out.toString();
    }

    private static String transliterateRemaining(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        while (index < text.length()) {
            String digraph = GREEK_DIGRAPHS.get(text.substring(index, Math.min(index + 2, text.length())));
            if (digraph != null) {
                out.append(digraph);
                index += 2;
                continue;
            }
            int codePoint = text.codePointAt(index);
            String mapped = mapCodePoint(codePoint);
            if (mapped != null) {
                out.append(mapped);
            } else if (Character.isLetter(codePoint)) {
                return "";
            }
            index += Character.charCount(codePoint);
        }
        return out.toString();
    }

    private static @org.jspecify.annotations.Nullable String mapCodePoint(int codePoint) {
        if (codePoint < 0x80) {
            return Character.isLetterOrDigit(codePoint) ? Character.toString(codePoint) : "";
        }
        String greek = GREEK.get(codePoint);
        return greek != null ? greek : LATIN.get(codePoint);
    }

    private static Map<Integer, String> table(String... entries) {
        return override(Map.of(), entries);
    }

    private static Map<Integer, String> override(Map<Integer, String> base, String... entries) {
        Map<Integer, String> table = new HashMap<>(base);
        for (String entry : entries) {
            table.put(entry.codePointAt(0), entry.substring(Character.charCount(entry.codePointAt(0))));
        }
        return Map.copyOf(table);
    }
}
