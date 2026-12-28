// Depends on use-cases and domain. Shares the PostGIS Testcontainers setup with
// other modules through test fixtures.
plugins {
    id("myheatplan.java-conventions")
    id("myheatplan.jacoco-conventions")
    `java-library`
    `java-test-fixtures`
}

dependencies {
    api(project(":use-cases"))

    implementation(libs.geotools.xsd.core)
    implementation(libs.geotools.xsd.gml3)
    implementation(libs.jts.core)
    implementation(platform(libs.spring.boot.dependencies))
    implementation(libs.spring.jdbc)
    implementation(libs.spring.tx)
    implementation(libs.commons.logging)
    implementation(libs.jackson.annotations)
    implementation(libs.jackson.core)
    implementation(libs.jackson.databind)
    // REST controllers and their OpenAPI annotations (ADR-0013). Exception to declaring every directly used library
    // (#139): the starter is meant to bring spring-web, spring-webmvc and the Swagger annotations.
    implementation(libs.springdoc.openapi.starter.webmvc.api)

    testFixturesApi(platform(libs.spring.boot.dependencies))
    testFixturesApi(libs.testcontainers.postgresql)
    testFixturesImplementation(libs.testcontainers.core)
    // Decodes vector tiles (#75) for the tests of this module and app-api, which read the geometries as JTS.
    testFixturesApi(libs.jts.core)
    testFixturesImplementation(libs.mapbox.vector.tile)

    testImplementation(libs.testcontainers.junit.jupiter)
    testRuntimeOnly(libs.postgresql)
    // ResponseEntityExceptionHandler needs the Servlet API; app-api gets it from Tomcat. The handler tests build a
    // ServletWebRequest from a mock request of spring-test, so both are needed at compile time of the tests.
    testImplementation(libs.jakarta.servlet.api)
    testImplementation(libs.spring.test)
}

// The source description tests compare the code with docs/data-sources.md (#52), so a change of the
// document alone must rerun them.
tasks.test {
    inputs.file(rootProject.file("../docs/data-sources.md"))
        .withPropertyName("dataSourcesDocument")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
