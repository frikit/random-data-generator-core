import net.ltgt.gradle.errorprone.errorprone

plugins {
    `java-library`
    jacoco
    alias(libs.plugins.pitest)
    alias(libs.plugins.errorprone)
}

val coverageThreshold = "1.0".toBigDecimal()
val coverageCounters =
    listOf(
        // JaCoCo does not expose a STATEMENT counter; INSTRUCTION is the closest equivalent.
        "INSTRUCTION",
        "LINE",
        "BRANCH",
        "COMPLEXITY",
        "METHOD",
        "CLASS",
    )

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

dependencies {
    api(libs.jspecify)
    implementation(libs.slf4j.api)
    implementation(libs.objenesis)
    // Bean Validation is optional for consumers: core compiles against the API, detects it at
    // runtime (BeanValidationSupport#isAvailable) and ignores constraints when it is absent.
    compileOnly(libs.jakarta.validation.api)

    testImplementation(libs.jakarta.validation.api)
    testImplementation(libs.commons.validator)
    testImplementation(libs.hibernate.validator)
    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.junit.jupiter.params)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
    // Logging backend + capture API (ListAppender) for the build's own tests only;
    // intentionally NOT shipped to consumers.
    testImplementation(libs.logback.classic)

    // Nullness verification only: Error Prone hosts NullAway, every other Error Prone check is off.
    errorprone(libs.errorprone.core)
    errorprone(libs.nullaway)
}

// The tests in src/nullnessTest/java call the public API as null-marked consumer code does, so they
// compile only while the API accepts what such code passes it, such as a nullable type argument.
sourceSets.test {
    java.srcDir("src/nullnessTest/java")
}

// Every core package is @NullMarked (JSpecify). NullAway verifies those contracts in JSpecify mode
// for the main sources and the tests in src/nullnessTest/java; the test fixtures in src/test/java are
// deliberately unannotated and stay unchecked.
tasks.withType<JavaCompile>().configureEach {
    // Report every finding instead of javac's first 100.
    options.compilerArgs.addAll(listOf("-Xmaxerrs", "1000"))
    options.errorprone {
        disableAllChecks.set(true)
        error("NullAway")
        option("NullAway:AnnotatedPackages", "io.github.frikit.rdg")
        option("NullAway:JSpecifyMode", "true")
    }
}

tasks.compileTestJava {
    options.errorprone.excludedPaths.set(".*/src/test/java/.*")
}

// Test fixtures keep their constructor parameter names so the object engine resolves constructor
// arguments by name, as it does for consumers that compile with -parameters.
tasks.compileTestJava {
    options.compilerArgs.add("-parameters")
}

tasks.test {
    useJUnitPlatform()
    jvmArgs("-Xmx512m")
    systemProperty("rdg.rootDir", rootProject.projectDir.absolutePath)
    // -Prdg.baseline.write=true rewrites the committed seeded-output baseline of the generator catalog instead of
    // comparing with it (GeneratorCatalogSeededBaselineTest). Unset, the test only compares, and its inputs stay the same.
    providers.gradleProperty("rdg.baseline.write").orNull?.let { systemProperty("rdg.baseline.write", it) }
    finalizedBy(tasks.jacocoTestReport)
}

// Tests that need the API of Java 21, such as virtual threads. They compile with --release 21, while main
// and test keep to Java 17, and run only where the test Java is 21 or later: not in CI's Java 17 job
// (-PtestJavaVersion=17). They are left out of the coverage gate and of PIT, which read the test source set.
val java21Test: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

// The dependencies of the test source set, so both resolve the same verified artifacts.
configurations[java21Test.implementationConfigurationName].extendsFrom(configurations.testImplementation.get())
configurations[java21Test.runtimeOnlyConfigurationName].extendsFrom(configurations.testRuntimeOnly.get())

tasks.named<JavaCompile>(java21Test.compileJavaTaskName) {
    options.release.set(21)
    options.errorprone.enabled.set(false)
}

val java21TestTask =
    tasks.register<Test>("java21Test") {
        group = "verification"
        description = "Runs the tests that need Java 21 or later, when the test Java is 21 or later."
        testClassesDirs = java21Test.output.classesDirs
        classpath = java21Test.runtimeClasspath
        useJUnitPlatform()
        onlyIf("the test Java is 21 or later") {
            javaLauncher
                .get()
                .metadata.languageVersion
                .asInt() >= 21
        }
    }

pitest {
    targetClasses.set(
        setOf(
            "io.github.frikit.rdg.generator.GenerationRecipe",
            "io.github.frikit.rdg.generator.GenerationRecipe$*",
            "io.github.frikit.rdg.generator.GeneratorConfig",
            "io.github.frikit.rdg.generator.GeneratorConfig$*",
            "io.github.frikit.rdg.generator.color.ColorGenerator",
            "io.github.frikit.rdg.generator.finance.CryptoAddressGenerator",
            "io.github.frikit.rdg.generator.identifier.UuidGenerator",
            "io.github.frikit.rdg.generator.schema.MemberStreams",
            "io.github.frikit.rdg.generator.schema.Schema",
            "io.github.frikit.rdg.generator.schema.SchemaParser",
            "io.github.frikit.rdg.generator.schema.SchemaValueProvider",
            "io.github.frikit.rdg.generator.location.RegistryLookup",
            "io.github.frikit.rdg.generator.object.BeanValidationSupport",
            "io.github.frikit.rdg.generator.object.BuiltInProviderResolver",
            "io.github.frikit.rdg.generator.object.EmailShape",
            "io.github.frikit.rdg.generator.object.FieldGeneratorResolver",
            "io.github.frikit.rdg.generator.object.FieldGeneratorResolver$*",
            "io.github.frikit.rdg.generator.object.FixtureRuleAnalysis",
            "io.github.frikit.rdg.generator.object.FixtureRuleAnalysis$*",
            "io.github.frikit.rdg.generator.object.ObjectFaker",
            "io.github.frikit.rdg.generator.object.ObjectFieldStreamPlanner",
            "io.github.frikit.rdg.generator.object.ObjectGenerator",
            "io.github.frikit.rdg.generator.object.ObjectModel",
            "io.github.frikit.rdg.generator.object.PropertyPath",
            "io.github.frikit.rdg.generator.object.SealedTypes",
            "io.github.frikit.rdg.generator.object.SemanticCoherenceAdjuster",
            "io.github.frikit.rdg.generator.object.SemanticCoherenceAdjuster$*",
            "io.github.frikit.rdg.generator.text.NextWordGenerator",
            "io.github.frikit.rdg.generator.user.EmailGenerator",
            // The one derivation of child and text seeds, with its finalizer.
            "io.github.frikit.rdg.internal.StreamSeeds",
        ),
    )
    targetTests.set(
        setOf(
            "io.github.frikit.rdg.generator.ChildStreamsTest",
            "io.github.frikit.rdg.generator.ClockSnapshotTest",
            // Advancing convenience streams and StrictMath Gaussian draws, with nested groups.
            "io.github.frikit.rdg.generator.ConvenienceStreamsAndGaussianTest*",
            "io.github.frikit.rdg.generator.EnvironmentDeterminismTest",
            "io.github.frikit.rdg.generator.GenerationRecipe*",
            "io.github.frikit.rdg.generator.GeneratorConfigChildStreamTest",
            "io.github.frikit.rdg.generator.GeneratorConfigTest",
            "io.github.frikit.rdg.generator.GeneratorProfileTest",
            "io.github.frikit.rdg.generator.RandomSourceContractTest",
            // The seeded values of the child streams, the German street layout, randomizers and Gaussian draws.
            "io.github.frikit.rdg.generator.SeededDefaultsPinsTest",
            "io.github.frikit.rdg.generator.color.ColorGeneratorTest",
            "io.github.frikit.rdg.generator.finance.BankAccountAndCryptoAddressGeneratorTest",
            "io.github.frikit.rdg.generator.identifier.UuidGeneratorTest",
            "io.github.frikit.rdg.generator.schema.*",
            "io.github.frikit.rdg.generator.location.RegistryLookupTest",
            // The German locales' street-first layout.
            "io.github.frikit.rdg.generator.location.GermanStreetLayoutTest",
            "io.github.frikit.rdg.generator.object.*",
            "io.github.frikit.rdg.generator.text.NextWordGeneratorTest",
            "io.github.frikit.rdg.generator.user.EmailGeneratorTest",
            // The oracles of the per-column reseed in a seeded Schema (the second is also under schema.*).
            "io.github.frikit.rdg.internal.ReseedAsBuiltTest",
            "io.github.frikit.rdg.internal.StreamSeedsTest",
            "io.github.frikit.rdg.generator.schema.SchemaFreshBuildOracleTest",
        ),
    )
    pitestVersion.set(libs.versions.pitest.core)
    junit5PluginVersion.set(libs.versions.pitest.junit5.plugin)
    outputFormats.set(setOf("HTML", "XML"))
    timestampedReports.set(false)
    threads.set(1)
    // Each minion JVM gets a fixed heap, as the tests do, rather than a quarter of the machine's memory: a mutant
    // that allocates without end then stops at the cap instead of filling the machine's memory and swap.
    jvmArgs.set(listOf("-Xmx1g"))
    // The measured score is 92% (November 2026); the floor stays a little under it.
    mutationThreshold.set(90)
    coverageThreshold.set(98)
}

val providerCatalogDocumentationFile = rootProject.layout.projectDirectory.file("docs/reference/provider-catalog.md")

tasks.register<JavaExec>("generateProviderCatalogDocumentation") {
    group = "documentation"
    description = "Generates the built-in provider reference from ProviderCatalog."
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("io.github.frikit.rdg.generator.provider.ProviderCatalogDocumentation")
    args(providerCatalogDocumentationFile.asFile.absolutePath)
}

tasks.register("printRuntimeClasspath") {
    group = "help"
    description = "Prints the core runtime classpath for standalone smoke fixtures."
    doLast {
        println(configurations.runtimeClasspath.get().asPath)
    }
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
    reportsDirectory = layout.buildDirectory.dir("jacoco")
}

tasks.jacocoTestReport {
    reports {
        csv.required = true
        xml.required = true
        html.required = true
        csv.outputLocation = layout.buildDirectory.file("jacoco/jacoco.csv")
        xml.outputLocation = layout.buildDirectory.file("jacoco/jacoco.xml")
        html.outputLocation = layout.buildDirectory.dir("jacoco/html")
    }
    sourceSets(sourceSets.main.get())
}

tasks.jacocoTestCoverageVerification {
    // Without this, running the verification on its own silently checks stale execution data.
    dependsOn(tasks.test)
    violationRules {
        rule {
            coverageCounters.forEach { coverageCounter ->
                limit {
                    counter = coverageCounter
                    value = "COVEREDRATIO"
                    minimum = coverageThreshold
                }
            }
        }
    }
}

tasks.javadoc {
    options {
        (this as StandardJavadocDocletOptions).apply {
            addStringOption("Xdoclint:all,-missing", "-Werror")
            encoding = "UTF-8"
            charSet = "UTF-8"
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
    dependsOn(tasks.javadoc)
    dependsOn(java21TestTask)
}

tasks.clean {
    doLast {
        listOf("$rootDir/out/", "$rootDir/logs/").forEach {
            println("Delete [$it]")
            file(it).deleteRecursively()
        }
    }
}
