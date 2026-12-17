// ArchUnit rules for layers and feature slices (ADR-0008). Contains test code only.
plugins {
    id("heatscout.java-conventions")
}

dependencies {
    testImplementation(project(":domain"))
    testImplementation(project(":use-cases"))
    testImplementation(project(":adapters"))
    testImplementation(project(":app-api"))
    testImplementation(project(":app-import"))
    testImplementation(libs.archunit)

    // Forbidden libraries, referenced only by the deliberately broken fixtures.
    testImplementation(libs.spring.context)
    testImplementation(libs.jakarta.persistence.api)
    testImplementation(libs.jts.core)
    testImplementation(libs.hibernate.core)

    // Spring Boot annotations, referenced only by the test coverage fixtures.
    testImplementation(libs.spring.boot.starter)
}

// The test class check (#34) needs the compiled test classes of the production modules. Their
// directories are passed to the test JVM in the system property heatscout.testClassDirs.
val productionModules = listOf(":domain", ":use-cases", ":adapters", ":app-api", ":app-import")

// Resolved lazily, so the production modules are fully configured before their source sets are read.
val productionTestClassDirs = files(provider {
    productionModules.map { path ->
        project(path).extensions.getByType<SourceSetContainer>()["test"].output.classesDirs
    }
})

/** Passes the test class directories as system property and declares them as test task input. */
class TestClassDirsArgumentProvider(
    @get:InputFiles @get:Classpath val testClassDirs: FileCollection,
) : CommandLineArgumentProvider {
    override fun asArguments() =
        listOf("-Dheatscout.testClassDirs=" + testClassDirs.joinToString(File.pathSeparator))
}

tasks.named<Test>("test") {
    dependsOn(productionModules.map { "$it:testClasses" })
    jvmArgumentProviders.add(TestClassDirsArgumentProvider(productionTestClassDirs))
    // Modules without test sources (use-cases) have no test class directory.
    val testClassDirs: FileCollection = productionTestClassDirs
    doFirst { testClassDirs.forEach { it.mkdirs() } }
}
