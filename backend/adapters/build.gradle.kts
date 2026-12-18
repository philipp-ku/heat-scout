// Depends on use-cases and domain. Shares the PostGIS Testcontainers setup with
// other modules through test fixtures.
plugins {
    id("heatscout.java-conventions")
    id("heatscout.jacoco-conventions")
    `java-library`
    `java-test-fixtures`
}

dependencies {
    api(project(":use-cases"))

    implementation(libs.geotools.xsd.gml3)

    testFixturesApi(platform(libs.spring.boot.dependencies))
    testFixturesApi(libs.testcontainers.postgresql)

    testImplementation(libs.testcontainers.junit.jupiter)
    testRuntimeOnly(libs.postgresql)
}
