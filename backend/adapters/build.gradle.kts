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
    implementation(platform(libs.spring.boot.dependencies))
    implementation(libs.spring.jdbc)

    testFixturesApi(platform(libs.spring.boot.dependencies))
    testFixturesApi(libs.testcontainers.postgresql)

    testImplementation(libs.testcontainers.junit.jupiter)
    testRuntimeOnly(libs.postgresql)
}

// The source description tests compare the code with docs/data-sources.md (#52), so a change of the
// document alone must rerun them.
tasks.test {
    inputs.file(rootProject.file("../docs/data-sources.md"))
        .withPropertyName("dataSourcesDocument")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
