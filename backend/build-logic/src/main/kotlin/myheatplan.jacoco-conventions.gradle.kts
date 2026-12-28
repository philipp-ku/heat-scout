// Method coverage for the production modules (ADR-0012): every method of every class must be
// executed by a test of the same module. Line and branch coverage are reported, not enforced.
plugins {
    java
    jacoco
}

val libs = versionCatalogs.named("libs")

// Spring Boot application with only main; covered by the context smoke test, which does not run main.
val apiApplication = "de.myheatplan.app.api.ApiApplication"

// main calls System.exit(run(args)) and cannot run inside the test JVM; run is tested.
val importApplication = "de.myheatplan.app.importer.ImportApplication"

jacoco {
    toolVersion = libs.findVersion("jacoco").get().requiredVersion
}

tasks.named<JacocoReport>("jacocoTestReport") {
    dependsOn(tasks.named("test"))
    reports {
        xml.required = true
        html.required = true
    }
}

tasks.named("test") {
    finalizedBy(tasks.named("jacocoTestReport"))
}

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    violationRules {
        // Named classes only, no wildcards; new exclusions need the developer's approval.
        rule {
            element = "CLASS"
            excludes = listOf(apiApplication, importApplication)
            limit {
                counter = "METHOD"
                value = "MISSEDCOUNT"
                maximum = "0".toBigDecimal()
            }
        }
        // main is the only accepted missed method of ImportApplication.
        rule {
            element = "CLASS"
            includes = listOf(importApplication)
            limit {
                counter = "METHOD"
                value = "MISSEDCOUNT"
                maximum = "1".toBigDecimal()
            }
        }
    }
}

tasks.named("check") {
    dependsOn(tasks.named("jacocoTestCoverageVerification"))
}
