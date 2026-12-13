// Depends on domain only.
plugins {
    id("heatscout.java-conventions")
    `java-library`
}

dependencies {
    api(project(":domain"))
}
