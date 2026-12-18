// Aggregated JaCoCo report of all production modules (ADR-0012). Contains no sources.
plugins {
    base
    `jacoco-report-aggregation`
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

dependencies {
    jacocoAggregation(project(":domain"))
    jacocoAggregation(project(":use-cases"))
    jacocoAggregation(project(":adapters"))
    jacocoAggregation(project(":app-api"))
    jacocoAggregation(project(":app-import"))
}

reporting {
    reports {
        register<JacocoCoverageReport>("testCodeCoverageReport") {
            testSuiteName = "test"
        }
    }
}

tasks.named("check") {
    dependsOn(tasks.named("testCodeCoverageReport"))
}
