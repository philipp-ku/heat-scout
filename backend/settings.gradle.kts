rootProject.name = "heat-scout-backend"

pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
        // GeoTools is not published on Maven Central (ADR-0002). Only GeoTools
        // and the two transitive dependencies that are missing on Maven Central
        // are taken from this repository.
        maven("https://repo.osgeo.org/repository/release/") {
            name = "OSGeo"
            content {
                includeGroupByRegex("org\\.geotools(\\..*)?")
                includeGroup("it.geosolutions.jgridshift")
                includeModule("org.apache.xml", "xml-commons-resolver")
            }
        }
    }
}

include(
    "domain",
    "use-cases",
    "adapters",
    "app-api",
    "app-import",
    "architecture-tests",
    "coverage-report",
)
