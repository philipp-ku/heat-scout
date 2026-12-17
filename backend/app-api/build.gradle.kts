// Spring Boot entry point: API process (ADR-0008).
plugins {
    id("heatscout.spring-boot-application")
}

dependencies {
    implementation(project(":adapters"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.jdbc)
    runtimeOnly(libs.postgresql)

    testImplementation(testFixtures(project(":adapters")))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit.jupiter)
    // Liquibase API for the rollback test only; migrations at startup come from the main dependencies.
    testImplementation(libs.liquibase.core)
}
