// ArchUnit rules for layers and feature slices (ADR-0008). Contains test code only.
plugins {
    id("myheatplan.java-conventions")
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

    // Spring Boot and JSpecify annotations, referenced only by the test coverage fixtures.
    testImplementation(libs.spring.boot.starter)
    testImplementation(libs.jspecify)
}

// The test class check (#34) needs the compiled test classes of the production modules. Their
// directories are passed to the test JVM in the system property myheatplan.testClassDirs.
val productionModules = listOf(":domain", ":use-cases", ":adapters", ":app-api", ":app-import")

fun testSourceSet(path: String) = project(path).extensions.getByType<SourceSetContainer>()["test"]

// Resolved lazily, so the production modules are fully configured before their source sets are read.
val productionTestClassDirs = files(provider { productionModules.map { testSourceSet(it).output.classesDirs } })

// Only modules without any test source directory (use-cases) get an empty directory created, so a
// missing directory of a module that has tests still fails in TestClassNames.
val testClassDirsOfModulesWithoutTests = files(provider {
    productionModules
        .map { testSourceSet(it) }
        .filter { sourceSet -> sourceSet.allSource.srcDirs.none { it.exists() } }
        .map { it.output.classesDirs }
})

/** Passes the test class directories as system property and declares them as test task input. */
class TestClassDirsArgumentProvider(
    @get:InputFiles @get:Classpath val testClassDirs: FileCollection,
) : CommandLineArgumentProvider {
    override fun asArguments() =
        listOf("-Dmyheatplan.testClassDirs=" + testClassDirs.joinToString(File.pathSeparator))
}

tasks.named<Test>("test") {
    dependsOn(productionModules.map { "$it:testClasses" })
    jvmArgumentProviders.add(TestClassDirsArgumentProvider(productionTestClassDirs))
    val emptyTestClassDirs: FileCollection = testClassDirsOfModulesWithoutTests
    doFirst { emptyTestClassDirs.forEach { it.mkdirs() } }
}
