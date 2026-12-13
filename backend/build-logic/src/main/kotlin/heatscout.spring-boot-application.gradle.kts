// Setup for the two Spring Boot entry points (app-api, app-import; ADR-0008).
plugins {
    id("heatscout.java-conventions")
    id("org.springframework.boot")
}

val libs = versionCatalogs.named("libs")

dependencies {
    implementation(platform(libs.findLibrary("spring-boot-dependencies").get()))
}
