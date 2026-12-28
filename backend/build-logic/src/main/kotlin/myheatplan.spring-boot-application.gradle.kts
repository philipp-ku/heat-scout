// Setup for the two Spring Boot entry points (app-api, app-import; ADR-0008).
plugins {
    id("myheatplan.java-conventions")
    id("org.springframework.boot")
}

val libs = versionCatalogs.named("libs")

dependencies {
    implementation(platform(libs.findLibrary("spring-boot-dependencies").get()))
}

// Stable file name (app-api.jar, app-import.jar) for the Docker image build.
tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    archiveFileName = "${project.name}.jar"
}
