rootProject.name = "heat-scout-backend"

pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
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
