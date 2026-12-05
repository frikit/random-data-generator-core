pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (providers.gradleProperty("useLocalMaven").isPresent) {
            mavenLocal()
        }
        mavenCentral()
    }
}

val currentJava =
    org.gradle.api.JavaVersion
        .current()
if (!currentJava.isCompatibleWith(org.gradle.api.JavaVersion.VERSION_21)) {
    throw org.gradle.api.GradleException(
        "random-data-generator requires Java 21+ to build. Current runtime: " +
            System.getProperty("java.version") +
            " at " +
            System.getProperty("java.home") +
            ". Set JAVA_HOME to a JDK 21 installation and retry.",
    )
}

// Not "random-data-generator-core": with the group io.github.frikit those are the coordinates of the published
// jar, and the public API check (build.gradle.kts) would resolve its released baseline to this project.
rootProject.name = "random-data-generator-core-build"

include(":core")
include(":bom")
include(":benchmarks")
