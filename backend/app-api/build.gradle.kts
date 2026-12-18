// Spring Boot entry point: API process (ADR-0008).
plugins {
    id("heatscout.spring-boot-application")
    id("heatscout.jacoco-conventions")
}

dependencies {
    implementation(project(":adapters"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.jdbc)
    // The API owns the schema and applies the changelogs of :adapters at startup (#23, ADR-0010).
    implementation(libs.spring.boot.starter.liquibase)
    runtimeOnly(libs.postgresql)

    testImplementation(testFixtures(project(":adapters")))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit.jupiter)
    // Liquibase API for the rollback test only; migrations at startup come from the main dependencies.
    testImplementation(libs.liquibase.core)
}

// Liquibase sends product usage analytics to liquibase.com by default; tests opt out
// like the Docker image does (LIQUIBASE_ANALYTICS_ENABLED in the Dockerfile).
tasks.withType<Test>().configureEach {
    systemProperty("liquibase.analytics.enabled", "false")
}
