// ArchUnit rules for layers and feature slices (ADR-0008). Contains test code only.
plugins {
    id("heatscout.java-conventions")
}

dependencies {
    testImplementation(project(":domain"))
    testImplementation(project(":use-cases"))
    testImplementation(project(":adapters"))
    testImplementation(project(":app-api"))
    testImplementation(project(":app-import"))
    testImplementation(libs.archunit)

    // Forbidden libraries, referenced only by the deliberately broken fixtures.
    testImplementation(libs.spring.context)
    testImplementation(libs.jakarta.persistence.api)
    testImplementation(libs.jts.core)
    testImplementation(libs.hibernate.core)

    // Spring Boot annotations, referenced only by the test coverage fixtures.
    testImplementation(libs.spring.boot.starter)
}
