package de.myheatplan.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMembers;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Clean Architecture and feature slice rules (CLAUDE.md, ADR-0008).
 *
 * <p>Every rule is parameterised by the root package, so the same rule runs against the production
 * classes ({@code de.myheatplan}) and against the deliberately broken fixtures ({@code
 * de.myheatplan.archfixtures}). Below the root package the layout is {@code
 * <layer>.<slice>}, with the layers {@code domain}, {@code usecases}, {@code adapters} and {@code
 * app}.
 */
final class ArchitectureRules {

    static final String DOMAIN = "domain";
    static final String USE_CASES = "usecases";
    static final String ADAPTERS = "adapters";
    static final String APP = "app";

    static final String SHARED_SLICE = "shared";

    private static final List<String> SLICED_LAYERS = List.of(DOMAIN, USE_CASES, ADAPTERS);

    private static final String TEST_CLASS_SUFFIX = "Test";
    private static final String PACKAGE_INFO = "package-info";
    private static final String SPRING_BOOT_APPLICATION =
            "org.springframework.boot.autoconfigure.SpringBootApplication";
    private static final String CONFIGURATION = "org.springframework.context.annotation.Configuration";
    private static final String BEAN = "org.springframework.context.annotation.Bean";
    private static final String CONFIGURATION_PROPERTIES =
            "org.springframework.boot.context.properties.ConfigurationProperties";
    private static final String GENERATED = "Generated";
    private static final Set<String> GENERATED_RECORD_METHODS = Set.of("equals", "hashCode", "toString");

    /** Classes that need no test class of their own (CLAUDE.md, "Testing rules (backend)", Exceptions). */
    private static final DescribedPredicate<JavaClass> EXEMPT_FROM_OWN_TEST_CLASS = describe(
            "exempt from an own test class",
            javaClass -> isSpringBootApplication(javaClass)
                    || isPureConfiguration(javaClass)
                    || isPort(javaClass)
                    || isExceptionWithOnlyConstructors(javaClass)
                    || isRecordWithoutOwnMethods(javaClass)
                    || isEnumWithoutOwnMethods(javaClass));

    private static final String[] FORBIDDEN_IN_DOMAIN_AND_USE_CASES = {
        "org.springframework..",
        "org.locationtech..",
        "org.geotools..",
        "jakarta.persistence..",
        "org.hibernate..",
        "java.sql..",
        "javax.sql.."
    };

    private ArchitectureRules() {}

    /** Domain depends on no other layer, use cases only on domain, adapters only on use cases and
     * domain; the apps may use all layers and nothing depends on the apps. */
    static ArchRule layerDependencies(String rootPackage) {
        return layeredArchitecture()
                .consideringOnlyDependenciesInLayers()
                .withOptionalLayers(true)
                .layer("Domain")
                .definedBy(layerPackage(rootPackage, DOMAIN))
                .layer("UseCases")
                .definedBy(layerPackage(rootPackage, USE_CASES))
                .layer("Adapters")
                .definedBy(layerPackage(rootPackage, ADAPTERS))
                .layer("App")
                .definedBy(layerPackage(rootPackage, APP))
                .whereLayer("App")
                .mayNotBeAccessedByAnyLayer()
                .whereLayer("Adapters")
                .mayOnlyBeAccessedByLayers("App")
                .whereLayer("UseCases")
                .mayOnlyBeAccessedByLayers("Adapters", "App")
                .whereLayer("Domain")
                .mayOnlyBeAccessedByLayers("UseCases", "Adapters", "App");
    }

    /** Domain and use cases stay free of frameworks, geometry libraries and persistence APIs. */
    static ArchRule domainAndUseCasesAreFrameworkFree(String rootPackage) {
        return noClasses()
                .that()
                .resideInAnyPackage(layerPackage(rootPackage, DOMAIN), layerPackage(rootPackage, USE_CASES))
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(FORBIDDEN_IN_DOMAIN_AND_USE_CASES)
                .as(
                        "domain and use cases do not depend on Spring, JTS, GeoTools, Jakarta Persistence, Hibernate or JDBC");
    }

    /** Feature slices do not depend on each other; dependencies on the shared slice are allowed. */
    static ArchRule featureSlicesAreIndependent(String rootPackage) {
        return SlicesRuleDefinition.slices()
                .assignedFrom(new FeatureSliceAssignment(rootPackage))
                .should()
                .notDependOnEachOther();
    }

    /**
     * Every top-level production class below the root package has a test class {@code
     * <ClassName>Test} in the same package (CLAUDE.md, "Testing rules (backend)"). Classes whose
     * name is in {@code testClassNames} are test classes themselves and are not checked.
     *
     * <p>Known limits, checked in review instead: a hand-written {@code equals}, {@code hashCode},
     * {@code toString} or accessor in a record looks like the generated one, and a compact record
     * constructor with validation does not make the record require a test; {@code @Configuration} is
     * matched only as a direct annotation; the test class names of all modules form one set, so a
     * test with the same package and name in another module also counts.
     *
     * @param testClassNames fully qualified names of the existing test classes
     */
    static ArchRule everyProductionClassHasATestClass(String rootPackage, Set<String> testClassNames) {
        return classes()
                .that()
                .resideInAPackage(rootPackage + "..")
                .and()
                .areTopLevelClasses()
                .and()
                .doNotHaveSimpleName(PACKAGE_INFO)
                .and(not(namedIn(testClassNames)))
                .and(not(EXEMPT_FROM_OWN_TEST_CLASS))
                .should(haveATestClassIn(testClassNames))
                .as("every top-level production class below " + rootPackage
                        + " has a test class <ClassName>Test in the same package, unless an exception"
                        + " of the testing rules applies");
    }

    /**
     * No class, method, constructor or field below the root package carries an annotation whose
     * simple name contains {@code Generated}: JaCoCo hides such elements from the method coverage
     * check (ADR-0012).
     */
    static ArchRule noGeneratedAnnotations(String rootPackage) {
        DescribedPredicate<JavaAnnotation<?>> generatedAnnotation = generatedAnnotation();
        return CompositeArchRule.of(noClasses()
                        .that()
                        .resideInAPackage(rootPackage + "..")
                        .should()
                        .beAnnotatedWith(generatedAnnotation))
                .and(noMembers()
                        .that()
                        .areDeclaredInClassesThat()
                        .resideInAPackage(rootPackage + "..")
                        .should()
                        .beAnnotatedWith(generatedAnnotation))
                .as("no class or member below " + rootPackage
                        + " is annotated with an annotation whose simple name contains " + GENERATED);
    }

    /**
     * Classes annotated or meta-annotated with {@code @Configuration} (including Spring Boot
     * application classes) and {@code @ConfigurationProperties} classes reside only in the
     * application modules below {@code <root>.app}, where the mandatory context test executes them
     * (ADR-0012).
     */
    static ArchRule configurationClassesOnlyInApplicationModules(String rootPackage) {
        return classes()
                .that()
                .resideInAPackage(rootPackage + "..")
                .and(isConfigurationClass())
                .should()
                .resideInAPackage(layerPackage(rootPackage, APP))
                .as("@Configuration and @ConfigurationProperties classes below " + rootPackage + " reside in "
                        + layerPackage(rootPackage, APP));
    }

    private static DescribedPredicate<JavaAnnotation<?>> generatedAnnotation() {
        return describe(
                "an annotation whose simple name contains " + GENERATED,
                annotation -> annotation.getRawType().getSimpleName().contains(GENERATED));
    }

    private static DescribedPredicate<JavaClass> isConfigurationClass() {
        return describe(
                "configuration classes",
                javaClass -> javaClass.isMetaAnnotatedWith(CONFIGURATION)
                        || javaClass.isAnnotatedWith(CONFIGURATION_PROPERTIES));
    }

    private static DescribedPredicate<JavaClass> namedIn(Set<String> classNames) {
        return describe("test classes", javaClass -> classNames.contains(javaClass.getName()));
    }

    private static ArchCondition<JavaClass> haveATestClassIn(Set<String> testClassNames) {
        return new ArchCondition<>("have a test class <ClassName>Test in the same package") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                String expectedTestClass = javaClass.getName() + TEST_CLASS_SUFFIX;
                if (!testClassNames.contains(expectedTestClass)) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass, javaClass.getName() + " has no test class " + expectedTestClass));
                }
            }
        };
    }

    private static boolean isSpringBootApplication(JavaClass javaClass) {
        return javaClass.isAnnotatedWith(SPRING_BOOT_APPLICATION)
                && ownMethods(javaClass).allMatch(ArchitectureRules::isMainMethod);
    }

    private static boolean isPureConfiguration(JavaClass javaClass) {
        return javaClass.isAnnotatedWith(CONFIGURATION)
                && ownMethods(javaClass).allMatch(method -> method.isAnnotatedWith(BEAN));
    }

    private static boolean isPort(JavaClass javaClass) {
        return javaClass.isInterface()
                && ownMethods(javaClass)
                        .allMatch(method -> method.getModifiers().contains(JavaModifier.ABSTRACT));
    }

    private static boolean isExceptionWithOnlyConstructors(JavaClass javaClass) {
        return javaClass.isAssignableTo(Throwable.class)
                && ownMethods(javaClass).findAny().isEmpty();
    }

    private static boolean isRecordWithoutOwnMethods(JavaClass javaClass) {
        return javaClass.isRecord()
                && ownMethods(javaClass).allMatch(method -> isGeneratedRecordMethod(javaClass, method));
    }

    private static boolean isEnumWithoutOwnMethods(JavaClass javaClass) {
        return javaClass.isEnum() && ownMethods(javaClass).allMatch(ArchitectureRules::isGeneratedEnumMethod);
    }

    private static boolean isGeneratedRecordMethod(JavaClass record, JavaMethod method) {
        return GENERATED_RECORD_METHODS.contains(method.getName()) || isRecordAccessor(record, method);
    }

    private static boolean isRecordAccessor(JavaClass record, JavaMethod method) {
        return method.getRawParameterTypes().isEmpty()
                && record.tryGetField(method.getName())
                        .filter(field -> !field.getModifiers().contains(JavaModifier.STATIC))
                        .isPresent();
    }

    private static boolean isGeneratedEnumMethod(JavaMethod method) {
        return method.getModifiers().contains(JavaModifier.STATIC)
                && (isMethod(method, "values") || isMethod(method, "valueOf", String.class));
    }

    private static boolean isMainMethod(JavaMethod method) {
        return method.getModifiers().contains(JavaModifier.STATIC) && isMethod(method, "main", String[].class);
    }

    private static boolean isMethod(JavaMethod method, String name, Class<?>... parameterTypes) {
        return method.getName().equals(name)
                && method.getRawParameterTypes().stream()
                        .map(JavaClass::getName)
                        .toList()
                        .equals(Stream.of(parameterTypes).map(Class::getName).toList());
    }

    /** Declared methods written in the source code; constructors and synthetic methods (lambdas,
     * bridges, enum {@code $values}) are left out. */
    private static Stream<JavaMethod> ownMethods(JavaClass javaClass) {
        return javaClass.getMethods().stream()
                .filter(method -> !method.getModifiers().contains(JavaModifier.SYNTHETIC));
    }

    private static String layerPackage(String rootPackage, String layer) {
        return rootPackage + "." + layer + "..";
    }

    /** Assigns a class in {@code <root>.<sliced layer>.<slice>..} to the slice {@code <slice>}. */
    private record FeatureSliceAssignment(String rootPackage) implements SliceAssignment {

        @Override
        public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
            String prefix = rootPackage + ".";
            String packageName = javaClass.getPackageName();
            if (!packageName.startsWith(prefix)) {
                return SliceIdentifier.ignore();
            }
            String[] parts = packageName.substring(prefix.length()).split("\\.");
            if (parts.length < 2 || !SLICED_LAYERS.contains(parts[0]) || SHARED_SLICE.equals(parts[1])) {
                return SliceIdentifier.ignore();
            }
            return SliceIdentifier.of(parts[1]);
        }

        @Override
        public String getDescription() {
            return "feature slices below " + rootPackage + " (" + String.join(", ", SLICED_LAYERS) + ")";
        }
    }
}
