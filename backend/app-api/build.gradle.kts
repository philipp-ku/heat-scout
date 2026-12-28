// Spring Boot entry point: API process (ADR-0008).
plugins {
    id("myheatplan.spring-boot-application")
    id("myheatplan.jacoco-conventions")
}

dependencies {
    implementation(project(":adapters"))
    // Exception to declaring every directly used library (#139): the starters are meant to bring Spring, Jackson and the
    // Swagger model classes.
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.jdbc)
    // The API owns the schema and applies the changelogs of :adapters at startup (#23, ADR-0010).
    implementation(libs.spring.boot.starter.liquibase)
    // OpenAPI document of the REST controllers (ADR-0013); OpenApiConfiguration uses its model classes.
    implementation(libs.springdoc.openapi.starter.webmvc.api)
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

// The OpenAPI drift test (ADR-0013) compares the generated document with the committed api/openapi.json, so a
// change of the file alone must rerun the tests. inputs.files accepts a missing file, so the update run below can
// create it. Update: ./gradlew :app-api:test --tests '*OpenApiContractTest' -PupdateOpenApi
tasks.test {
    inputs.files(rootProject.file("../api/openapi.json"))
        .withPropertyName("openApiDocument")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("myheatplan.openapi.update", providers.gradleProperty("updateOpenApi").isPresent.toString())
}
