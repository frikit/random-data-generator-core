/*
 * Copyright (c) 2026 random-data-generator contributors
 *
 * Licensed under the MIT License. See LICENSE in the project root for license information.
 */
package io.github.frikit.rdg.generator.object;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.frikit.rdg.generator.Generator;
import io.github.frikit.rdg.generator.GeneratorConfig;
import io.github.frikit.rdg.generator.report.GenerationDecision;
import io.github.frikit.rdg.generator.report.GenerationReportEntry;
import io.github.frikit.rdg.generator.report.GenerationStep;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("Object generation: objectNullProbability applies to a member with a semantic name")
class ObjectGeneratorSemanticNullProbabilityTest {

    private static GeneratorConfig.Builder always(long seed) {
        return GeneratorConfig.builder().seed(seed).objectNullProbability(1.0);
    }

    @ParameterizedTest
    @EnumSource(ObjectGenerationSemanticMode.class)
    @DisplayName("at probability 1.0 every nullable member is null, whatever its name, and stays null")
    void everyNullableMemberIsNull(ObjectGenerationSemanticMode mode) throws IllegalAccessException {
        for (long seed = 0; seed < 20; seed++) {
            Profile profile = new ObjectGenerator<>(
                            Profile.class, always(seed).objectSemanticMode(mode).build())
                    .generate();

            for (Field field : Profile.class.getDeclaredFields()) {
                assertNull(field.get(profile), field.getName() + " with seed " + seed);
            }
        }
    }

    @Test
    @DisplayName("a record's components with semantic names are null too, and the pass derives nothing for them")
    void recordComponentsAreNull() {
        Person person = new ObjectGenerator<>(Person.class, always(7L).build()).generate();

        assertEquals(new Person(null, null, null, null, null), person);
    }

    @Test
    @DisplayName("the members that the null decision never reaches keep their values")
    void exemptMembersKeepTheirValues() {
        for (long seed = 0; seed < 20; seed++) {
            Exempt exempt = new ObjectGenerator<>(
                            Exempt.class, always(seed).collectionSize(2, 2).build())
                    .generate();

            assertNotNull(exempt.email(), "a required member");
            assertTrue(exempt.username().contains("@"), "a constrained member: " + exempt.username());
            assertEquals("fixed", exempt.firstName(), "a member with a @Randomizer");
            assertNotNull(exempt.city(), "an Optional is never null");
            assertEquals(2, exempt.emails().size());
            exempt.emails().forEach(element -> assertNotNull(element, "an element is never null"));
        }
    }

    @Test
    @DisplayName("at probability 0.5 a semantic name is null about half the time, and never filled afterwards")
    void halfTheSemanticMembersAreNull() {
        ObjectGenerator<Person> generator = new ObjectGenerator<>(
                Person.class,
                GeneratorConfig.builder().seed(11L).objectNullProbability(0.5).build());

        List<Person> people = generator.generateList(400);

        for (String member : List.of("firstName", "lastName", "fullName", "email", "username")) {
            long nulls = people.stream()
                    .filter(person -> component(person, member) == null)
                    .count();
            assertTrue(nulls > 150 && nulls < 250, member + " was null " + nulls + " times of 400");
        }
    }

    @Test
    @DisplayName("probability 0 draws nothing: seeded values are those of a configuration without the setting")
    void probabilityZeroChangesNothing() {
        GeneratorConfig plain = GeneratorConfig.builder().seed(5L).build();
        GeneratorConfig zero =
                GeneratorConfig.builder().seed(5L).objectNullProbability(0.0).build();

        assertEquals(
                new ObjectGenerator<>(Person.class, plain).generateList(5),
                new ObjectGenerator<>(Person.class, zero).generateList(5));
    }

    @Test
    @DisplayName("the report tells a semantic member left null as a null-probability decision")
    void nullDecisionIsReported() {
        List<GenerationReportEntry> entries = new ArrayList<>();

        new ObjectGenerator<>(
                        Person.class,
                        always(3L).generationReportListener(entries::add).build())
                .generate();

        GenerationReportEntry email = entries.stream()
                .filter(entry -> entry.path().equals("Person.email"))
                .findFirst()
                .orElseThrow();
        assertEquals(GenerationStep.NULL, email.step());
        assertEquals(List.of(GenerationDecision.NULL_PROBABILITY), email.decisions());
        assertEquals(List.of("object.null-probability"), email.settings());
    }

    private static Object component(Person person, String name) {
        return switch (name) {
            case "firstName" -> person.firstName();
            case "lastName" -> person.lastName();
            case "fullName" -> person.fullName();
            case "email" -> person.email();
            default -> person.username();
        };
    }

    static class Profile {
        Long id;
        String email;
        String firstName;
        String lastName;
        String fullName;
        String city;
        String country;
        String status;
        String phone;
        String title;
        String description;
        String username;
        String url;
        String company;
        Instant createdAt;
        Instant updatedAt;
        LocalDate birthDate;
        Integer age;
        BigDecimal price;
        BigDecimal amount;
        Boolean active;
        String note;
        Integer rank;
    }

    record Person(String firstName, String lastName, String fullName, String email, String username) {}

    record Exempt(
            @NotNull String email,
            @Email String username,
            @Randomizer(FixedName.class) String firstName,
            Optional<String> city,
            int age,
            @NotNull List<String> emails) {}

    static class FixedName implements Generator<String> {
        @Override
        public String generate() {
            return "fixed";
        }
    }
}
