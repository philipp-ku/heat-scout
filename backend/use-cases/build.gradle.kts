// Depends on domain only.
plugins {
    id("myheatplan.java-conventions")
    id("myheatplan.jacoco-conventions")
    `java-library`
}

dependencies {
    api(project(":domain"))
}
