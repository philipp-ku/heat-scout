// Spring Boot entry point: import process, runs and exits, no web server (ADR-0008).
plugins {
    id("myheatplan.spring-boot-application")
    id("myheatplan.jacoco-conventions")
}

dependencies {
    implementation(project(":adapters"))
    // Exception to declaring every directly used library (#139): the starters are meant to bring Spring and SLF4J.
    implementation(libs.spring.boot.starter)
    // Database access without Liquibase: the API owns the schema (#23).
    implementation(libs.spring.boot.starter.jdbc)
    runtimeOnly(libs.postgresql)

    testImplementation(testFixtures(project(":adapters")))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.testcontainers.junit.jupiter)
    testRuntimeOnly(libs.postgresql)
}
