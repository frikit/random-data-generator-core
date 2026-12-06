/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.location;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The country an address names: the configured locale's country; for a locale without one, the
 * country of the postal places it resolved; and otherwise a random country.
 *
 * <p>The name and the code of one address belong to one country: the name is always the display name of
 * the code in the locale's language.
 */
final class AddressCountry {

    private final CountryGenerator countryGenerator;
    private final Locale locale;
    private final boolean localeHasCountry;
    private final @Nullable String placeCountryCode;

    AddressCountry(CountryGenerator countryGenerator, Locale locale, @Nullable PostalPlaces places) {
        this.countryGenerator = countryGenerator;
        this.locale = locale;
        this.localeHasCountry = !locale.getCountry().isBlank();
        this.placeCountryCode = places == null || places.countryCode().isEmpty() ? null : places.countryCode();
    }

    /** Reseeds the country stream, as a new build from a configuration with this seed would seed it. */
    void reseedTo(long seed) {
        countryGenerator.reseedTo(seed);
    }

    /**
     * The country of the next address. Only a locale without a country and without postal places draws:
     * one ISO 3166-1 country, whose code names it.
     */
    Named next() {
        if (localeHasCountry) {
            return new Named(countryGenerator.currentCountry(), countryGenerator.currentCountryCode());
        }
        String code = placeCountryCode != null ? placeCountryCode : countryGenerator.generateCode();
        return new Named(new Locale("", code).getDisplayCountry(locale), code);
    }

    /**
     * A country as an address carries it.
     *
     * @param name the country's name in the locale's language
     * @param code the country's ISO 3166-1 alpha-2 code
     */
    record Named(String name, String code) {}
}
