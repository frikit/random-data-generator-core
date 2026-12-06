/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.location;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.RandomDataGenerator;
import io.github.frikit.rdg.generator.schema.Field;
import io.github.frikit.rdg.generator.schema.Schema;
import io.github.frikit.rdg.generator.schema.SchemaValueProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Seeded street addresses, address records, the address schema columns and the session's place methods of the
 * Dutch, US and German locales, and the recipe text of a seeded configuration.
 */
@DisplayName("seeded addresses and recipes keep their values")
class StreetAddressPinsTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-07-10T12:00:00Z"), ZoneOffset.UTC);

    static final List<String> LOCALES = List.of("nl-NL", "en-US", "de", "de-DE", "de-AT", "de-CH");

    static final String PINNED_VALUES = """
                nl-NL street 7389 Molenstraat pad | 9180 Dorpsstraat Plantsoen | 1014 Beatrixstraat erf, Doetinchem, ZH 9596 HQ, Nederland
                nl-NL info 8101 Julianastraat rng. | 8101 Julianastraat rng., Helmond, DR 9596 HQ, Nederland
                nl-NL schema [{street=9105 Beatrixstraat dr., info=AddressInfo[address=3893 Dorpsweg stg., Brielle, LI 9259 QY, Nederland, street=3893 Dorpsweg stg., streetNumber=3893, streetName=Dorpsweg, streetSuffix=stg., streetPrefix=, streetUnit=, city=Brielle, state=Limburg, stateAbbr=LI, zip=9259 QY, country=Nederland, countryAbbr=NL]}, {street=3778 Waterstraat gr., info=AddressInfo[address=5320 Dorpsstraat sgl., Zwijndrecht, DR 3876 JQ, Nederland, street=5320 Dorpsstraat sgl., streetNumber=5320, streetName=Dorpsstraat, streetSuffix=sgl., streetPrefix=, streetUnit=, city=Zwijndrecht, state=Drenthe, stateAbbr=DR, zip=3876 JQ, country=Nederland, countryAbbr=NL]}]
                nl-NL session 2179 Havenstraat brk. | 's-Hertogenbosch | 8411 RE
                en-US street 7389 River Park | 9180 Jefferson Grove | 1014 Willow Xing, Reno, NV 89512, United States
                en-US info 8101 Broadway Grv | 8101 Broadway Grv, Fontana, CA 92335, United States
                en-US schema [{street=9105 Union Run, info=AddressInfo[address=3893 Cherry Fwy, West Valley City, UT 84118, United States, street=3893 Cherry Fwy, streetNumber=3893, streetName=Cherry, streetSuffix=Fwy, streetPrefix=, streetUnit=, city=West Valley City, state=Utah, stateAbbr=UT, zip=84118, country=United States, countryAbbr=US]}, {street=3778 Grove Pkwy, info=AddressInfo[address=5320 Main Knl, Carlsbad, CA 92010, United States, street=5320 Main Knl, streetNumber=5320, streetName=Main, streetSuffix=Knl, streetPrefix=, streetUnit=, city=Carlsbad, state=California, stateAbbr=CA, zip=92010, country=United States, countryAbbr=US]}]
                en-US session 2179 Sycamore Pass | New Haven | 38411
                de street Schlossanger 7389 | Rosenstrasse 9180 | Kantgart. 1014, Halle (Saale), Sachsen-Anhalt 06108, Deutschland
                de info Blumenstr. 8101 | Blumenstr. 8101, Mönchengladbach, Nordrhein-Westfalen 41061, Deutschland
                de schema [{street=Kanthöhe 9105, info=AddressInfo[address=Kirchch. 3893, Salzgitter, Niedersachsen 38226, Deutschland, street=Kirchch. 3893, streetNumber=3893, streetName=Kirch, streetSuffix=Ch., streetPrefix=, streetUnit=, city=Salzgitter, state=Niedersachsen, stateAbbr=, zip=38226, country=Deutschland, countryAbbr=DE]}, {street=Schillerprom. 3778, info=AddressInfo[address=Haupthöhe 5320, Siegen, Nordrhein-Westfalen 57072, Deutschland, street=Haupthöhe 5320, streetNumber=5320, streetName=Haupt, streetSuffix=Höhe, streetPrefix=, streetUnit=, city=Siegen, state=Nordrhein-Westfalen, stateAbbr=, zip=57072, country=Deutschland, countryAbbr=DE]}]
                de session Eichenstieg 2179 | Landshut | 54725
                de-DE street Schlossanger 7389 | Rosenstrasse 9180 | Kantgart. 1014, Halle (Saale), Sachsen-Anhalt 06108, Deutschland
                de-DE info Blumenstr. 8101 | Blumenstr. 8101, Mönchengladbach, Nordrhein-Westfalen 41061, Deutschland
                de-DE schema [{street=Kanthöhe 9105, info=AddressInfo[address=Kirchch. 3893, Salzgitter, Niedersachsen 38226, Deutschland, street=Kirchch. 3893, streetNumber=3893, streetName=Kirch, streetSuffix=Ch., streetPrefix=, streetUnit=, city=Salzgitter, state=Niedersachsen, stateAbbr=, zip=38226, country=Deutschland, countryAbbr=DE]}, {street=Schillerprom. 3778, info=AddressInfo[address=Haupthöhe 5320, Siegen, Nordrhein-Westfalen 57072, Deutschland, street=Haupthöhe 5320, streetNumber=5320, streetName=Haupt, streetSuffix=Höhe, streetPrefix=, streetUnit=, city=Siegen, state=Nordrhein-Westfalen, stateAbbr=, zip=57072, country=Deutschland, countryAbbr=DE]}]
                de-DE session Eichenstieg 2179 | Landshut | 54725
                de-AT street Schlossanger 7389 | Rosenstrasse 9180 | Kantgart. 1014, Wuppertal, Hamburg 2617, Österreich
                de-AT info Blumenstr. 8101 | Blumenstr. 8101, Oldenburg, Rheinland-Pfalz 2617, Österreich
                de-AT schema [{street=Kanthöhe 9105, info=AddressInfo[address=Kirchch. 3893, Wolfsburg, Brandenburg 7180, Österreich, street=Kirchch. 3893, streetNumber=3893, streetName=Kirch, streetSuffix=Ch., streetPrefix=, streetUnit=, city=Wolfsburg, state=Brandenburg, stateAbbr=, zip=7180, country=Österreich, countryAbbr=AT]}, {street=Schillerprom. 3778, info=AddressInfo[address=Haupthöhe 5320, Zwickau, Niedersachsen 6711, Österreich, street=Haupthöhe 5320, streetNumber=5320, streetName=Haupt, streetSuffix=Höhe, streetPrefix=, streetUnit=, city=Zwickau, state=Niedersachsen, stateAbbr=, zip=6711, country=Österreich, countryAbbr=AT]}]
                de-AT session Eichenstieg 2179 | Landshut | 5236
                de-CH street Schlossanger 7389 | Rosenstrasse 9180 | Kantgart. 1014, Wuppertal, Hamburg 2617, Schweiz
                de-CH info Blumenstr. 8101 | Blumenstr. 8101, Oldenburg, Rheinland-Pfalz 2617, Schweiz
                de-CH schema [{street=Kanthöhe 9105, info=AddressInfo[address=Kirchch. 3893, Wolfsburg, Brandenburg 7180, Schweiz, street=Kirchch. 3893, streetNumber=3893, streetName=Kirch, streetSuffix=Ch., streetPrefix=, streetUnit=, city=Wolfsburg, state=Brandenburg, stateAbbr=, zip=7180, country=Schweiz, countryAbbr=CH]}, {street=Schillerprom. 3778, info=AddressInfo[address=Haupthöhe 5320, Zwickau, Niedersachsen 6711, Schweiz, street=Haupthöhe 5320, streetNumber=5320, streetName=Haupt, streetSuffix=Höhe, streetPrefix=, streetUnit=, city=Zwickau, state=Niedersachsen, stateAbbr=, zip=6711, country=Schweiz, countryAbbr=CH]}]
                de-CH session Eichenstieg 2179 | Landshut | 5236
                """;

    @Test
    @DisplayName("street addresses, address records, schema columns and session places keep their values")
    void seededAddressValuesArePinned() {
        assertEquals(PINNED_VALUES, values(LOCALES));
    }

    @Test
    @DisplayName("the recipe of a seeded configuration keeps its text")
    void defaultRecipeTextIsPinned() {
        assertEquals(
                """
                format=rdg-recipe
                recipe-version=v4
                library-version=development
                algorithm=java.util.Random-v1
                seed=42
                locale=de-DE
                clock-instant=2026-07-10T12%3A00%3A00Z
                clock-zone=Z
                profile=custom
                construction-policy=safe-constructors
                provider-dataset-version=builtin-v1
                setting.banking.safety-policy=DISABLED
                setting.business-tax-identifier.safety-policy=DISABLED
                setting.charset=US-ASCII
                setting.collection.max=10
                setting.collection.min=1
                setting.crypto-address.safety-policy=DISABLED
                setting.email.domain-policy=TEST_SAFE_RESERVED_DOMAINS
                setting.identity-document.safety-policy=DISABLED
                setting.national-id.safety-policy=DISABLED
                setting.network.safety-policy=TEST_SAFE_RESERVED
                setting.object.ignore-errors=false
                setting.object.max-depth=5
                setting.object.null-probability=0.0
                setting.object.optional-empty-probability=0.0
                setting.object.override-default-initialization=false
                setting.object.requested-unique-fields=-
                setting.object.semantic-mode=RELAXED
                setting.object.unique-fields=email%2Cemailaddress%2Cusername%2Cuserhandle%2Cuuid%2Cguid%2Cid
                setting.object.uniqueness-max-attempts=256
                setting.payment.card-safety-policy=TEST_SAFE_NON_ROUTABLE
                setting.phone-number.safety-policy=TEST_SAFE_WHERE_AVAILABLE
                setting.securities-identifier.safety-policy=DISABLED
                setting.string.max=20
                setting.string.min=5
                """,
                GeneratorConfig.builder()
                        .locale(Locale.GERMANY)
                        .seed(42L)
                        .clock(CLOCK)
                        .build()
                        .getGenerationRecipe()
                        .orElseThrow()
                        .serialize());
    }

    /** The pinned values of the given locales, one line for each value group. */
    static String values(List<String> tags) {
        List<String> out = new ArrayList<>();
        for (String tag : tags) {
            Locale locale = Locale.forLanguageTag(tag);
            GeneratorConfig config = GeneratorConfig.builder()
                    .locale(locale)
                    .seed(42L)
                    .clock(CLOCK)
                    .build();
            StreetAddressGenerator streets = new StreetAddressGenerator(config);
            out.add(tag + " street " + streets.generate() + " | " + streets.generate(false) + " | "
                    + streets.generateFullAddress());
            AddressInfo info = new AddressInfoGenerator(config).generate();
            out.add(tag + " info " + info.street() + " | " + info.address());
            Field field = new Field(config);
            Map<String, SchemaValueProvider> fields = new LinkedHashMap<>();
            fields.put("street", field.bind("address.street_address"));
            fields.put("info", field.bind("address.address_info"));
            out.add(tag + " schema " + new Schema(config, fields).nextRecords(2));
            RandomDataGenerator fake = RandomDataGenerator.of(
                    GeneratorConfig.builder().seed("pins").locale(locale).build());
            out.add(tag + " session " + fake.streetAddress() + " | " + fake.city() + " | " + fake.postalCode());
        }
        return String.join("\n", out) + "\n";
    }
}
