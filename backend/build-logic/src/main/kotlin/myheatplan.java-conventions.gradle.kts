// Shared setup for every backend module: Java toolchain, dependency versions,
// JUnit Platform and formatting/lint with Spotless (palantir-java-format).
plugins {
    java
    id("com.diffplug.spotless")
}

val libs = versionCatalogs.named("libs")

fun library(alias: String) = libs.findLibrary(alias).get()

fun version(alias: String) = libs.findVersion(alias).get().requiredVersion

group = "de.myheatplan"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(version("java"))
    }
}

dependencies {
    // Versions come from the Spring Boot BOM; test-only, so modules without
    // production dependencies (domain) stay free of any dependency.
    testImplementation(platform(library("spring-boot-dependencies")))
    testImplementation(library("junit-jupiter"))
    testImplementation(library("assertj-core"))
    testRuntimeOnly(library("junit-platform-launcher"))
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // Testcontainers loads native code through JNA.
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

spotless {
    java {
        palantirJavaFormat(version("palantir-java-format"))
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
}
