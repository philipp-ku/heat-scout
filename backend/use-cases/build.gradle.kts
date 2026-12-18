// Depends on domain only.
plugins {
    id("heatscout.java-conventions")
    id("heatscout.jacoco-conventions")
    `java-library`
}

dependencies {
    api(project(":domain"))
}
