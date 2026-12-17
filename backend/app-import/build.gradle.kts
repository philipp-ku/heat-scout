// Spring Boot entry point: import process, runs and exits, no web server (ADR-0008).
plugins {
    id("heatscout.spring-boot-application")
}

dependencies {
    implementation(project(":adapters"))
    implementation(libs.spring.boot.starter)

    testImplementation(testFixtures(project(":adapters")))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.testcontainers.junit.jupiter)
    testRuntimeOnly(libs.postgresql)
}
