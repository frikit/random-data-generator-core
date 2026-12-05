/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.github.frikit.rdg.generator.EmailDomainPolicy;
import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.Generators;
import io.github.frikit.rdg.generator.object.exception.ObjectGenerationException;
import io.github.frikit.rdg.generator.user.AvatarUrlGenerator;
import io.github.frikit.rdg.generator.user.CompanyInfo;
import io.github.frikit.rdg.generator.user.CompanyInfoGenerator;
import io.github.frikit.rdg.generator.user.CompanyUrlGenerator;
import io.github.frikit.rdg.generator.user.ProfileGenerator;
import io.github.frikit.rdg.generator.user.SocialProfile;
import io.github.frikit.rdg.generator.user.SocialProfileGenerator;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.apache.commons.validator.routines.InetAddressValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Network safety policy")
class NetworkSafetyPolicyTest {

    private static final int DRAWS = 500;
    private static final Pattern TEST_NET_ADDRESS =
            Pattern.compile("(?:192\\.0\\.2|198\\.51\\.100|203\\.0\\.113)\\.(?:[1-9]\\d?|1\\d\\d|2[0-4]\\d|25[0-4])");
    private static final Pattern RESERVED_DOMAIN = Pattern.compile("[a-z]+\\.test");
    private static final Pattern RESERVED_HOSTNAME = Pattern.compile("[a-z]+\\.[a-z]+\\.test");
    private static final Pattern RESERVED_URL = Pattern.compile("(?:https?|ftp|wss?)://[a-z]+\\.test");
    private static final InetAddressValidator ADDRESSES = InetAddressValidator.getInstance();

    /**
     * Output under {@link NetworkSafetyPolicy#REALISTIC_UNCLASSIFIED} for seed 42 and {@link Locale#US},
     * unless named otherwise, recorded from the implementation before the policy existed (commit
     * ed844edd). Only generators that draw from their own stream, with no child generators, are pinned
     * here. One fresh generator per entry, four draws each. The IPv4 addresses of {@code ipv4} and
     * {@code ip} were captured again when the first octet stopped taking 0 and 127: it is now one draw
     * among 222 values where it was one among 224, so each first octet moved and the rest stayed.
     */
    private static final Map<String, List<String>> REALISTIC_GOLDEN = Map.ofEntries(
            Map.entry("ipv4", List.of("15.13.174.12", "49.241.70.181", "207.23.231.115", "25.97.70.176")),
            Map.entry("ipv4 public", List.of("161.13.174.12", "32.241.70.181", "204.23.231.115", "32.97.70.176")),
            Map.entry(
                    "ipv4 private", List.of("192.168.13.174", "192.168.79.241", "192.168.181.170", "192.168.231.115")),
            Map.entry(
                    "ipv4 cidr",
                    List.of("4.174.12.79/14", "40.181.170.23/12", "172.228.70.176/8", "122.200.255.235/18")),
            Map.entry(
                    "ipv6",
                    List.of(
                            "ba41:dfe:aee7:c45:4f08:f12b:46ee:b52c",
                            "aa61:1761:e743:7385:5e68:61b3:4697:b0bf",
                            "76b2:c318:c86c:ff88:eb59:26e6:6fbd:7096",
                            "bff9:ee3d:62f6:cc5c:2d68:268a:9827:569b")),
            Map.entry(
                    "ipv6 cidr",
                    List.of(
                            "dfe:aee7:c45:4f08:f12b:46ee:b52c:aa61/34",
                            "e743:7385:5e68:61b3:4697:b0bf:76b2:c318/55",
                            "ff88:eb59:26e6:6fbd:7096:bff9:ee3d:62f6/67",
                            "2d68:268a:9827:569b:35b3:402b:d372:5d7b/68")),
            Map.entry(
                    "ip",
                    List.of(
                            "15.13.174.12",
                            "ba41:dfe:aee7:c45:4f08:f12b:46ee:b52c",
                            "49.241.70.181",
                            "aa61:1761:e743:7385:5e68:61b3:4697:b0bf")),
            Map.entry(
                    "mac", List.of("BA:0D:AE:0C:4F:F1", "46:B5:AA:17:E7:73", "5E:61:46:B0:76:C3", "C8:FF:EB:26:6F:70")),
            Map.entry("domain", List.of("digital.us", "vertexsync.org", "code.us", "connecttech.online")),
            Map.entry("domain de", List.of("digital.de", "vertexsync.org", "code.de", "connecttech.online")),
            Map.entry("domain ar", List.of("digital.online", "syncnet.tech", "cloudflow.com", "makerconnect.tech")),
            Map.entry("domain tld", List.of("us", "com", "app", "us")),
            Map.entry(
                    "company url",
                    List.of(
                            "http://www.digital.us",
                            "https://www.vertexsync.org",
                            "http://www.code.us",
                            "https://www.connecttech.online")),
            Map.entry(
                    "company url from name",
                    List.of(
                            "https://www.advancedindustries.us",
                            "https://www.unitedanalytics.com",
                            "https://www.globalnetworks.app",
                            "https://www.advancedassociates.us")));

    /**
     * Output of the generators with child generators under {@link NetworkSafetyPolicy#REALISTIC_UNCLASSIFIED}
     * for seed 42 and {@link Locale#US}, where each child draws from its own named stream. Recorded from
     * {@code main} {@code 3638668}, whose default configuration gives these values. One fresh generator per
     * entry, four draws each. {@code profile website} was captured again when a profile's website became an
     * {@code http} or {@code https} URL, with its scheme from a stream of its own; its domains stayed.
     */
    private static final Map<String, List<String>> REALISTIC_COMPOSITE_GOLDEN = Map.ofEntries(
            Map.entry("hostname", List.of("m.wave.us", "www.quick.com", "m.fastsolutions.site", "www.cloudflow.us")),
            Map.entry(
                    "url",
                    List.of("http://wave.us", "ws://quick.com", "ws://fastsolutions.site", "wss://cloudflow.us")),
            Map.entry(
                    "url path query",
                    List.of(
                            "http://wave.us/files?id=525&id=918&offset=93",
                            "ftp://quick.com/list/contact/list?type=170&status=209&page=863",
                            "https://fastsolutions.site/admin?format=458",
                            "ftp://cloudflow.us/docs?order=85")),
            Map.entry(
                    "uri",
                    List.of(
                            "wss://easylabs.com/posts?order=86",
                            "http://tech.us/services/list/items",
                            "https://info.tech/v1/contact?sort=819&status=559&limit=631",
                            "ftp://worldtech.us/data")),
            Map.entry(
                    "avatar",
                    List.of(
                            "https://ui-avatars.com/api/?name=sandramartin486&size=256",
                            "https://api.dicebear.com/8.x/identicon/svg?seed=kylie.jackson",
                            "https://api.dicebear.com/8.x/identicon/svg?seed=kayleemorris601",
                            "https://ui-avatars.com/api/?name=hperez22&size=256")),
            Map.entry(
                    "social link",
                    List.of(
                            "https://github.com/evahall620",
                            "https://linkedin.com/vflores153",
                            "https://x.com/alexandra_cook",
                            "https://github.com/megan-torres")),
            Map.entry(
                    "profile website",
                    List.of("http://easylabs.com", "https://tech.us", "http://info.tech", "https://worldtech.us")));

    private static GeneratorConfig reserved(long seed) {
        return GeneratorConfig.builder()
                .seed(seed)
                .networkSafetyPolicy(NetworkSafetyPolicy.TEST_SAFE_RESERVED)
                .build();
    }

    private static GeneratorConfig realistic(Locale locale) {
        return GeneratorConfig.builder()
                .seed(42L)
                .locale(locale)
                .networkSafetyPolicy(NetworkSafetyPolicy.REALISTIC_UNCLASSIFIED)
                .build();
    }

    private static <T> void assertEveryDraw(Supplier<T> draw, Function<T, String> text, Pattern shape) {
        for (int i = 0; i < DRAWS; i++) {
            String value = text.apply(draw.get());
            assertTrue(shape.matcher(value).matches(), value);
        }
    }

    private static void assertEveryDraw(Supplier<String> draw, Pattern shape) {
        assertEveryDraw(draw, Function.identity(), shape);
    }

    @Test
    @DisplayName("the realistic policy keeps the recorded output draw for draw")
    void theRealisticPolicyKeepsTheRecordedOutputDrawForDraw() {
        Map<String, Supplier<?>> draws = Map.ofEntries(
                Map.entry("ipv4", new IPv4Generator(realistic(Locale.US))::generate),
                Map.entry("ipv4 public", new IPv4Generator(realistic(Locale.US))::generatePublic),
                Map.entry("ipv4 private", new IPv4Generator(realistic(Locale.US))::generatePrivate),
                Map.entry("ipv4 cidr", new IPv4Generator(realistic(Locale.US))::generateCidr),
                Map.entry("ipv6", new IPv6Generator(realistic(Locale.US))::generate),
                Map.entry("ipv6 cidr", new IPv6Generator(realistic(Locale.US))::generateCidr),
                Map.entry("ip", new IPGenerator(realistic(Locale.US))::generate),
                Map.entry("mac", new MacAddressGenerator(realistic(Locale.US))::generate),
                Map.entry("domain", new DomainGenerator(realistic(Locale.US))::generate),
                Map.entry("domain de", new DomainGenerator(realistic(Locale.GERMANY))::generate),
                Map.entry("domain ar", new DomainGenerator(realistic(Locale.forLanguageTag("ar-SA")))::generate),
                Map.entry("domain tld", new DomainGenerator(realistic(Locale.US))::generateTld),
                Map.entry("company url", new CompanyUrlGenerator(realistic(Locale.US))::generate),
                Map.entry(
                        "company url from name",
                        new CompanyUrlGenerator(realistic(Locale.US))::generateFromCompanyName));

        Map<String, List<String>> actual = new java.util.TreeMap<>();
        draws.forEach((name, draw) -> actual.put(
                name,
                List.of(
                        draw.get().toString(),
                        draw.get().toString(),
                        draw.get().toString(),
                        draw.get().toString())));
        assertEquals(new java.util.TreeMap<>(REALISTIC_GOLDEN), actual);
    }

    @Test
    @DisplayName("the realistic policy keeps the recorded output of generators with child streams")
    void theRealisticPolicyKeepsTheRecordedCompositeOutput() {
        SocialProfileGenerator social = new SocialProfileGenerator(realistic(Locale.US));
        ProfileGenerator profiles = new ProfileGenerator(realistic(Locale.US));
        Map<String, Supplier<?>> draws = Map.ofEntries(
                Map.entry("hostname", new HostnameGenerator(realistic(Locale.US))::generate),
                Map.entry("url", new UrlGenerator(realistic(Locale.US))::generate),
                Map.entry("url path query", new UrlGenerator(realistic(Locale.US))::generateWithPathAndQuery),
                Map.entry("uri", new UriGenerator(realistic(Locale.US))::generate),
                Map.entry("avatar", new AvatarUrlGenerator(realistic(Locale.US))::generate),
                Map.entry("social link", () -> social.generate().profileUrl()),
                Map.entry("profile website", () -> profiles.generate().website()));

        Map<String, List<String>> actual = new java.util.TreeMap<>();
        draws.forEach((name, draw) -> actual.put(
                name,
                List.of(
                        draw.get().toString(),
                        draw.get().toString(),
                        draw.get().toString(),
                        draw.get().toString())));
        assertEquals(new java.util.TreeMap<>(REALISTIC_COMPOSITE_GOLDEN), actual);
    }

    @Test
    @DisplayName("the realistic policy still produces public addresses and realistic hosts")
    void theRealisticPolicyStillProducesRealisticShapes() {
        DomainGenerator domains = new DomainGenerator(realistic(Locale.GERMANY));
        Set<String> tlds = new HashSet<>();
        AvatarUrlGenerator avatars = new AvatarUrlGenerator(realistic(Locale.US));
        Set<String> avatarHosts = new HashSet<>();
        SocialProfileGenerator social = new SocialProfileGenerator(realistic(Locale.US));
        IPv4Generator addresses = new IPv4Generator(realistic(Locale.US));
        MacAddressGenerator macs = new MacAddressGenerator(realistic(Locale.US));
        boolean publicAddress = false;
        boolean universalMac = false;
        for (int i = 0; i < DRAWS; i++) {
            String domain = domains.generate();
            tlds.add(domain.substring(domain.lastIndexOf('.') + 1));
            avatarHosts.add(hostOf(avatars.generate()));
            assertTrue(social.generate().profileUrl().matches("https://[a-z]+\\.com/.+"));
            publicAddress |= !TEST_NET_ADDRESS.matcher(addresses.generate()).matches();
            universalMac |= (Integer.parseInt(macs.generate().substring(0, 2), 16) & 0x02) == 0;
        }

        assertTrue(tlds.containsAll(List.of("de", "com", "net", "org", "io")), tlds.toString());
        assertEquals(Set.of("api.dicebear.com", "robohash.org", "ui-avatars.com"), avatarHosts);
        assertTrue(publicAddress);
        assertTrue(universalMac);
    }

    @Test
    @DisplayName("convenience constructors and factories inherit the reserved default")
    void convenienceConstructorsAndFactoriesInheritTheReservedDefault() {
        Pattern ipv6 = Pattern.compile("2001:db8(?::[0-9a-f]{1,4}){6}");
        assertTrue(TEST_NET_ADDRESS.matcher(new IPv4Generator().generate()).matches());
        assertTrue(ipv6.matcher(new IPv6Generator().generate()).matches());
        assertTrue(Pattern.compile(TEST_NET_ADDRESS.pattern() + "|" + ipv6.pattern())
                .matcher(new IPGenerator().generate())
                .matches());
        assertEquals(0x02, Integer.parseInt(new MacAddressGenerator().generate().substring(0, 2), 16) & 0x03);

        List<String> names = List.of(
                new DomainGenerator().generate(),
                new DomainGenerator(Locale.GERMANY).generate(),
                new HostnameGenerator().generate(),
                new HostnameGenerator(Locale.GERMANY).generate(),
                hostOf(new UrlGenerator().generate()),
                hostOf(new UrlGenerator(Locale.GERMANY).generate()),
                hostOf(new UriGenerator().generate()),
                hostOf(new UriGenerator(Locale.GERMANY).generate()),
                hostOf(new CompanyUrlGenerator().generate()),
                hostOf(new CompanyUrlGenerator(Locale.GERMANY).generate()),
                hostOf(new AvatarUrlGenerator().generate()),
                hostOf(new SocialProfileGenerator().generate().profileUrl()),
                hostOf(new SocialProfileGenerator(Locale.GERMANY).generate().profileUrl()),
                hostOf(new ProfileGenerator().generate().website()),
                hostOf(new CompanyInfoGenerator().generate().website()),
                Generators.ofDomain().generate(),
                Generators.ofHostname().generate(),
                Generators.network().domain().generate(),
                hostOf(Generators.person().avatarUrl().generate()),
                Generators.ofUriObject().generate().getHost(),
                Generators.ofUrlObject().generate().getHost());
        for (String name : names) {
            assertTrue(name.endsWith(".test"), name);
        }
    }

    @Test
    @DisplayName("IPv4 addresses are the 762 host addresses of the RFC 5737 blocks")
    void ipv4AddressesAreTheHostAddressesOfTheDocumentationBlocks() {
        IPv4Generator generator = new IPv4Generator(reserved(1L));
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 20_000; i++) {
            String address = generator.generate();
            assertTrue(TEST_NET_ADDRESS.matcher(address).matches(), address);
            seen.add(address);
        }

        assertEquals(762, seen.size());
    }

    @Test
    @DisplayName("public and private IPv4 methods fail closed, and work once realistic addresses are opted in")
    void publicAndPrivateIpv4MethodsFailClosed() {
        IPv4Generator generator = new IPv4Generator(reserved(1L));
        for (Executable call : List.<Executable>of(generator::generatePublic, generator::generatePrivate)) {
            IllegalStateException error = assertThrows(IllegalStateException.class, call);
            assertTrue(
                    error.getMessage().contains("networkSafetyPolicy(NetworkSafetyPolicy.REALISTIC_UNCLASSIFIED)"),
                    error.getMessage());
        }

        IPv4Generator realistic = new IPv4Generator(realistic(Locale.US));
        assertTrue(IPv4Generator.isPrivate(realistic.generatePrivate()));
        assertFalse(IPv4Generator.isPrivate(realistic.generatePublic()));
    }

    @Test
    @DisplayName("IPv4 CIDRs stay entirely inside one RFC 5737 block")
    void ipv4CidrsStayInsideOneBlock() {
        IPv4Generator generator = new IPv4Generator(reserved(2L));
        Set<Integer> prefixes = new HashSet<>();
        for (int i = 0; i < DRAWS; i++) {
            String cidr = generator.generateCidr();
            String[] parts = cidr.split("/");
            int prefix = Integer.parseInt(parts[1]);
            prefixes.add(prefix);
            assertTrue(TEST_NET_ADDRESS.matcher(parts[0]).matches(), cidr);
            assertTrue(prefix >= 24 && prefix <= 30, cidr);
        }

        assertEquals(Set.of(24, 25, 26, 27, 28, 29, 30), prefixes);
    }

    @Test
    @DisplayName("IPv6 addresses and CIDRs stay inside RFC 3849's prefix, in the generator's usual notation")
    void ipv6StaysInsideTheDocumentationPrefix() {
        IPv6Generator generator = new IPv6Generator(reserved(3L));
        Pattern address = Pattern.compile("2001:db8(?::[0-9a-f]{1,4}){6}");
        assertEveryDraw(generator::generate, address);

        Set<Integer> prefixes = new HashSet<>();
        for (int i = 0; i < DRAWS * 10; i++) {
            String[] parts = generator.generateCidr().split("/");
            int prefix = Integer.parseInt(parts[1]);
            prefixes.add(prefix);
            assertTrue(address.matcher(parts[0]).matches(), parts[0]);
            assertTrue(ADDRESSES.isValidInet6Address(parts[0]), parts[0]);
            assertTrue(prefix >= 32 && prefix <= 128, parts[1]);
        }

        assertEquals(97, prefixes.size());
    }

    @Test
    @DisplayName("the IP generator keeps both families reserved")
    void theIpGeneratorKeepsBothFamiliesReserved() {
        IPGenerator generator = new IPGenerator(reserved(4L));
        Pattern either = Pattern.compile(TEST_NET_ADDRESS.pattern() + "|2001:db8(?::[0-9a-f]{1,4}){6}");

        assertEveryDraw(generator::generate, either);
        assertEveryDraw(generator::generateIPv4, TEST_NET_ADDRESS);
        assertEveryDraw(generator::generateIPv6, Pattern.compile("2001:db8(?::[0-9a-f]{1,4}){6}"));
    }

    @Test
    @DisplayName("generated names are under .test, whatever the locale, with the usual variety")
    void generatedNamesAreUnderTest() {
        for (Locale locale : List.of(Locale.US, Locale.GERMANY, Locale.forLanguageTag("ar-SA"))) {
            DomainGenerator domains = new DomainGenerator(GeneratorConfig.builder()
                    .seed(5L)
                    .locale(locale)
                    .networkSafetyPolicy(NetworkSafetyPolicy.TEST_SAFE_RESERVED)
                    .build());
            assertEveryDraw(domains::generate, RESERVED_DOMAIN);
            assertEveryDraw(domains::generateDomainName, RESERVED_DOMAIN);
        }

        DomainGenerator domains = new DomainGenerator(reserved(5L));
        Set<String> names = new HashSet<>();
        for (int i = 0; i < DRAWS; i++) {
            names.add(domains.generate());
        }
        assertTrue(names.size() > 200, "only " + names.size() + " names");
    }

    @Test
    @DisplayName("a domain's own vocabulary is unchanged: a TLD or a label alone is no destination")
    void aDomainsOwnVocabularyIsUnchanged() {
        DomainGenerator reserved = new DomainGenerator(reserved(6L));
        DomainGenerator realistic = new DomainGenerator(realistic(Locale.US));

        assertEquals("us", reserved.getLocaleTld());
        assertFalse(reserved.generatePopularTld().isBlank());
        assertFalse(reserved.generateTld().equals("test"));
        assertEquals(realistic.getLocaleTld(), reserved.getLocaleTld());
        assertFalse(reserved.generateName().contains("."));
    }

    @Test
    @DisplayName("an explicit TLD or destination is used verbatim")
    void anExplicitTldOrDestinationIsUsedVerbatim() {
        assertTrue(new DomainGenerator(reserved(7L)).generate("com").endsWith(".com"));

        UrlGenerator urls = new UrlGenerator(reserved(7L));
        assertTrue(urls.generateWithDomain("corp.com").endsWith("://corp.com"));
        assertTrue(urls.generateWithOptions(new UrlGenerator.UrlOptions("https", "corp.com", "api", null, null, false))
                .equals("https://api.corp.com"));
    }

    @Test
    @DisplayName("a supplied subdomain, scheme, path or size does not choose a destination")
    void aSuppliedDetailDoesNotChooseADestination() {
        Pattern subdomainHost = Pattern.compile("api\\.[a-z]+\\.test");
        assertEveryDraw(() -> new HostnameGenerator(reserved(8L)).generate("api"), subdomainHost);

        UrlGenerator urls = new UrlGenerator(reserved(8L));
        assertEveryDraw(() -> urls.generate("https"), Pattern.compile("https://[a-z]+\\.test"));
        assertEveryDraw(
                () -> urls.generateWithDomainPrefix("api"),
                Pattern.compile("(?:https?|ftp|wss?)://api\\.[a-z]+\\.test"));
        assertEveryDraw(
                () -> urls.generateWithFixedPath("/v1/users"),
                Pattern.compile("(?:https?|ftp|wss?)://[a-z]+\\.test/v1/users"));
        assertEveryDraw(() -> urls.generateWithOptions(new UrlGenerator.UrlOptions()), RESERVED_URL);

        CompanyUrlGenerator companies = new CompanyUrlGenerator(reserved(8L));
        assertEquals("https://www.acmelabs.test", companies.generateFromCompanyName("Acme Labs"));
        assertEquals("https://www.company.test", companies.generateFromCompanyName("---"));

        AvatarUrlGenerator avatars = new AvatarUrlGenerator(reserved(8L));
        assertEveryDraw(() -> hostOf(avatars.generate("jsmith", 64)), Pattern.compile("[a-z.-]+\\.test"));
    }

    @Test
    @DisplayName("a supplied scheme or subdomain that would end the host is rejected, unless realistic")
    void aSuppliedSchemeOrSubdomainThatWouldEndTheHostIsRejected() {
        UrlGenerator urls = new UrlGenerator(reserved(8L));
        HostnameGenerator hosts = new HostnameGenerator(reserved(8L));
        for (Executable call : List.<Executable>of(
                () -> urls.generate("https://real.com/#"),
                () -> urls.generateWithDomainPrefix("real.com/"),
                () -> urls.generateWithDomainPrefix("real.com#"),
                () -> urls.generateWithOptions(
                        new UrlGenerator.UrlOptions("https://real.com/#", null, null, null, null, false)),
                () -> hosts.generate("real.com/"))) {
            assertThrows(IllegalArgumentException.class, call);
        }

        assertTrue(urls.generateWithDomainPrefix("api.v2").matches("[a-z]+://api\\.v2\\.[a-z]+\\.test"));
        assertEquals(
                "x+y://real.com/.corp.com",
                urls.generateWithOptions(
                        new UrlGenerator.UrlOptions("x+y", "corp.com", "real.com/", null, null, false)));
        assertTrue(new UrlGenerator(realistic(Locale.US))
                .generateWithDomainPrefix("real.com/")
                .contains("://real.com/."));
        assertTrue(new HostnameGenerator(realistic(Locale.US))
                .generate("real.com/")
                .startsWith("real.com/."));
    }

    @Test
    @DisplayName("URLs keep their shape under reserved names")
    void urlsKeepTheirShape() {
        UrlGenerator urls = new UrlGenerator(reserved(9L));
        assertEveryDraw(urls::generate, RESERVED_URL);
        assertEveryDraw(urls::generateUrl, RESERVED_URL);
        assertEveryDraw(urls::generateWithPath, Pattern.compile(RESERVED_URL.pattern() + "(?:/[a-z0-9]+){1,3}"));
        assertEveryDraw(
                urls::generateWithPathAndQuery,
                Pattern.compile(RESERVED_URL.pattern() + "(?:/[a-z0-9]+){1,3}\\?[a-z]+=\\d+(?:&[a-z]+=\\d+){0,2}"));

        UriGenerator uris = new UriGenerator(reserved(9L));
        assertEveryDraw(() -> hostOf(uris.generate()), RESERVED_DOMAIN);
        assertEveryDraw(() -> hostOf(uris.generateWithPath()), RESERVED_DOMAIN);
        assertEveryDraw(() -> hostOf(uris.generateWithQuery()), RESERVED_DOMAIN);

        HostnameGenerator hosts = new HostnameGenerator(reserved(9L));
        assertEveryDraw(hosts::generate, RESERVED_HOSTNAME);

        Generator<URI> uriObjects = Generators.ofUriObject(reserved(9L));
        assertEveryDraw(uriObjects::generate, URI::getHost, RESERVED_DOMAIN);
        Generator<java.net.URL> urlObjects = Generators.ofUrlObject(reserved(9L));
        assertEveryDraw(urlObjects::generate, java.net.URL::getHost, RESERVED_DOMAIN);
    }

    @Test
    @DisplayName("company URLs, avatar URLs and social links keep their shape under reserved hosts")
    void companyAvatarAndSocialUrlsKeepTheirShape() {
        CompanyUrlGenerator companies = new CompanyUrlGenerator(reserved(10L));
        assertEveryDraw(companies::generate, Pattern.compile("https?://www\\.[a-z]+\\.test"));
        assertEveryDraw(companies::generateFromCompanyName, Pattern.compile("https://www\\.[a-z0-9]+\\.test"));

        Pattern avatar = Pattern.compile("https://(?:api\\.dicebear\\.test/8\\.x/identicon/svg\\?seed=[^&]+"
                + "|robohash\\.test/[^/]+\\.png\\?size=128x128"
                + "|ui-avatars\\.test/api/\\?name=[^&]+&size=128)");
        AvatarUrlGenerator avatars = new AvatarUrlGenerator(reserved(10L));
        Set<String> hosts = new HashSet<>();
        for (int i = 0; i < DRAWS; i++) {
            String url = avatars.generate(128);
            assertTrue(avatar.matcher(url).matches(), url);
            hosts.add(hostOf(url));
        }
        assertEquals(Set.of("api.dicebear.test", "robohash.test", "ui-avatars.test"), hosts);

        SocialProfileGenerator social = new SocialProfileGenerator(reserved(10L));
        for (int i = 0; i < DRAWS; i++) {
            SocialProfile profile = social.generate();
            String slug = profile.handle().replaceFirst("^@", "");
            assertEquals("https://" + profile.platform() + ".test/" + slug, profile.profileUrl());
        }
    }

    @Test
    @DisplayName("composites keep reserved websites, even beside a realistic email")
    void compositesKeepReservedWebsites() {
        assertEveryDraw(
                new ProfileGenerator(reserved(11L))::generate, profile -> hostOf(profile.website()), RESERVED_DOMAIN);
        assertEveryDraw(
                new CompanyInfoGenerator(reserved(11L))::generate,
                CompanyInfo::website,
                Pattern.compile("https://www\\.[a-z0-9]+\\.test"));

        CompanyInfoGenerator companies = new CompanyInfoGenerator(GeneratorConfig.builder()
                .seed(11L)
                .networkSafetyPolicy(NetworkSafetyPolicy.TEST_SAFE_RESERVED)
                .emailDomainPolicy(EmailDomainPolicy.REALISTIC_UNCLASSIFIED)
                .build());
        boolean realisticEmail = false;
        for (int i = 0; i < DRAWS; i++) {
            CompanyInfo company = companies.generate();
            String emailDomain = company.email().substring(company.email().indexOf('@') + 1);
            String label = emailDomain.substring(0, emailDomain.lastIndexOf('.'));
            assertEquals("https://www." + label + ".test", company.website());
            realisticEmail |= !emailDomain.endsWith(".test");
        }
        assertTrue(realisticEmail);
    }

    @Test
    @DisplayName("MAC addresses are locally administered and unicast, in every format")
    void macAddressesAreLocallyAdministeredAndUnicast() {
        MacAddressGenerator generator = new MacAddressGenerator(reserved(12L));
        Set<Integer> firstOctets = new HashSet<>();
        for (int i = 0; i < DRAWS; i++) {
            for (String mac : List.of(generator.generate(), generator.generate('-'), generator.generateLowercase())) {
                int first = Integer.parseInt(mac.substring(0, 2), 16);
                assertEquals(0x02, first & 0x03, mac);
                firstOctets.add(first);
            }
        }

        assertEquals(64, firstOctets.size());
    }

    @Test
    @DisplayName("a unique IPv4 generator uses the reserved addresses, then fails rather than leave them")
    void aUniqueIpv4GeneratorFailsRatherThanLeaveTheReservedAddresses() {
        Generator<String> unique = Generators.unique(new IPv4Generator(reserved(13L)));
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 762; i++) {
            String address = unique.generate();
            assertTrue(TEST_NET_ADDRESS.matcher(address).matches(), address);
            seen.add(address);
        }

        assertEquals(762, seen.size());
        assertThrows(IllegalStateException.class, unique::generate);
    }

    @Test
    @DisplayName("few retries can fail before every reserved address is used, and never leave them")
    void fewRetriesCanFailBeforeEveryAddressIsUsed() {
        Generator<String> unique = Generators.unique(new IPv4Generator(reserved(14L)), 3);
        Set<String> seen = new HashSet<>();
        try {
            for (int i = 0; i < 762; i++) {
                String address = unique.generate();
                assertTrue(TEST_NET_ADDRESS.matcher(address).matches(), address);
                seen.add(address);
            }
            fail("expected to run out of retries before the 762nd address");
        } catch (IllegalStateException outOfRetries) {
            assertTrue(seen.size() < 762, "used " + seen.size());
        }
    }

    @Test
    @DisplayName("a requested unique object member keeps to the reserved addresses and fails when they run out")
    void aRequestedUniqueObjectMemberFailsWhenTheAddressesRunOut() {
        GeneratorConfig config = reserved(15L).toBuilder()
                .objectOverride(Device.class, "address", new IPv4Generator(reserved(15L)))
                .objectUniqueField("address")
                .objectUniquenessMaxAttempts(100_000)
                .build();
        Generator<Device> devices = Generators.ofObject(Device.class, config);

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 762; i++) {
            String address = devices.generate().address();
            assertTrue(TEST_NET_ADDRESS.matcher(address).matches(), address);
            seen.add(address);
        }

        assertEquals(762, seen.size());
        assertThrows(ObjectGenerationException.class, devices::generate);
    }

    @Test
    @DisplayName("provider expressions keep generated destinations reserved")
    void providerExpressionsKeepDestinationsReserved() {
        GeneratorConfig config = reserved(16L);

        assertEveryDraw(
                () -> Generators.ofDataFakerExpression("#{internet.domain_name}", config)
                        .generate(),
                RESERVED_DOMAIN);
        assertEveryDraw(
                () -> hostOf(Generators.ofDataFakerExpression("#{internet.url}", config)
                        .generate()),
                RESERVED_DOMAIN);
    }

    private static String hostOf(String url) {
        return URI.create(url).getHost();
    }

    record Device(String address) {}
}
