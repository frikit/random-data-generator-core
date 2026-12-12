plugins {
    application
}

val rdgVersion =
    providers
        .gradleProperty("rdgVersion")
        .orElse(providers.environmentVariable("RDG_VERSION"))
        .orElse("0.3.0-SNAPSHOT")

repositories {
    // -PrdgRepository=central leaves Maven local out, so a released version comes from Maven Central only
    // (scripts/verify_examples_central.sh).
    if (providers.gradleProperty("rdgRepository").orNull != "central") {
        mavenLocal()
    }
    mavenCentral()
}

dependencies {
    implementation("io.github.frikit:random-data-generator-core:${rdgVersion.get()}")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
    modularity.inferModulePath.set(true)
}

application {
    mainModule.set("io.github.frikit.rdg.examples.jpms.open")
    mainClass.set("io.github.frikit.rdg.examples.jpms.openconsumer.OpenConsumer")
}

// The consumer checks that the module reports the version this build resolved.
tasks.named<JavaExec>("run") {
    args(rdgVersion.get())
}
