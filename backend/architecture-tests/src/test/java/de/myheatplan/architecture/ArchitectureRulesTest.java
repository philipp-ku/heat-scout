package de.myheatplan.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.EvaluationResult;
import com.tngtech.archunit.lang.ViolationHandler;
import de.myheatplan.archfixtures.adapters.search.ViolatingAdapterUsingApp;
import de.myheatplan.archfixtures.configuration.adapters.search.ViolatingConfigurationInAdapter;
import de.myheatplan.archfixtures.configuration.adapters.search.ViolatingConfigurationPropertiesInAdapter;
import de.myheatplan.archfixtures.domain.buildingcheck.ViolatingDomainUsingAdapter;
import de.myheatplan.archfixtures.domain.importing.ViolatingDomainUsingHibernate;
import de.myheatplan.archfixtures.domain.importing.ViolatingDomainUsingJakartaPersistence;
import de.myheatplan.archfixtures.domain.importing.ViolatingDomainUsingJts;
import de.myheatplan.archfixtures.domain.importing.ViolatingDomainUsingSpring;
import de.myheatplan.archfixtures.domain.leads.ViolatingDomainUsingUseCase;
import de.myheatplan.archfixtures.generated.ViolatingClassAnnotatedAsGenerated;
import de.myheatplan.archfixtures.generated.ViolatingClassWithMethodAnnotatedAsGenerated;
import de.myheatplan.archfixtures.testcoverage.ViolatingClassWithTestInOtherPackage;
import de.myheatplan.archfixtures.testcoverage.ViolatingClassWithoutTestClass;
import de.myheatplan.archfixtures.testcoverage.ViolatingConfigurationWithNonBeanMethod;
import de.myheatplan.archfixtures.testcoverage.ViolatingEnumWithOwnMethod;
import de.myheatplan.archfixtures.testcoverage.ViolatingExceptionWithOwnMethod;
import de.myheatplan.archfixtures.testcoverage.ViolatingInterfaceWithDefaultMethod;
import de.myheatplan.archfixtures.testcoverage.ViolatingInterfaceWithStaticMethod;
import de.myheatplan.archfixtures.testcoverage.ViolatingRecordWithOwnMethod;
import de.myheatplan.archfixtures.testcoverage.ViolatingSpringBootApplicationWithOwnMethod;
import de.myheatplan.archfixtures.usecases.importing.ViolatingUseCaseUsingJdbc;
import de.myheatplan.archfixtures.usecases.leads.ViolatingLeadsUsingSearchSlice;
import de.myheatplan.archfixtures.usecases.search.ViolatingUseCaseUsingAdapter;
import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Each rule is tested twice: it passes on the production classes, and it reports exactly the
 * deliberately broken classes in {@code de.myheatplan.archfixtures} (and none of the compliant
 * ones). The fixtures mirror the production layout {@code <layer>.<slice>}; classes named {@code
 * Compliant*} must never be reported, classes named {@code Violating*} are reported by the rule
 * named in their Javadoc. Production packages are nearly empty in the scaffolding ticket, so the
 * production checks allow empty results; the fixture tests prove that each rule actually fires.
 */
class ArchitectureRulesTest {

    private static final String PRODUCTION_ROOT = "de.myheatplan";
    private static final String FIXTURE_ROOT = "de.myheatplan.archfixtures";
    private static final String TEST_COVERAGE_FIXTURE_ROOT = FIXTURE_ROOT + ".testcoverage";
    // Own fixture roots, so the Spring and Generated annotations of the other fixtures stay out of scope.
    private static final String GENERATED_FIXTURE_ROOT = FIXTURE_ROOT + ".generated";
    private static final String CONFIGURATION_FIXTURE_ROOT = FIXTURE_ROOT + ".configuration";

    private static JavaClasses productionClasses;
    private static JavaClasses fixtureClasses;

    @BeforeAll
    static void importClasses() {
        productionClasses = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(PRODUCTION_ROOT);
        fixtureClasses = new ClassFileImporter().importPackages(FIXTURE_ROOT);
    }

    @Nested
    @DisplayName("Layer rule: domain -> nothing, use cases -> domain, adapters -> use cases and domain, apps -> all")
    class LayerDependencies {

        @Test
        void givenProductionClasses_whenCheckingLayers_thenNoViolation() {
            assertPassesOnProduction(ArchitectureRules.layerDependencies(PRODUCTION_ROOT));
        }

        @Test
        void givenDomainUseCaseOrAdapterDependingOnAnOuterLayer_whenCheckingLayers_thenEachViolatingClassIsNamed() {
            assertReportsExactly(
                    ArchitectureRules.layerDependencies(FIXTURE_ROOT),
                    ViolatingDomainUsingUseCase.class,
                    ViolatingDomainUsingAdapter.class,
                    ViolatingUseCaseUsingAdapter.class,
                    ViolatingAdapterUsingApp.class);
        }
    }

    @Nested
    @DisplayName("Domain and use cases do not depend on Spring, JTS, GeoTools, Jakarta Persistence, Hibernate or JDBC")
    class FrameworkFreeDomainAndUseCases {

        @Test
        void givenProductionClasses_whenCheckingFrameworkDependencies_thenNoViolation() {
            assertPassesOnProduction(ArchitectureRules.domainAndUseCasesAreFrameworkFree(PRODUCTION_ROOT));
        }

        @Test
        void givenDomainOrUseCaseUsingAFramework_whenCheckingFrameworkDependencies_thenEachViolatingClassIsNamed() {
            assertReportsExactly(
                    ArchitectureRules.domainAndUseCasesAreFrameworkFree(FIXTURE_ROOT),
                    ViolatingDomainUsingSpring.class,
                    ViolatingDomainUsingJts.class,
                    ViolatingDomainUsingJakartaPersistence.class,
                    ViolatingDomainUsingHibernate.class,
                    ViolatingUseCaseUsingJdbc.class);
        }
    }

    @Nested
    @DisplayName("Feature slices do not depend on each other, only on shared")
    class IndependentFeatureSlices {

        @Test
        void givenProductionClasses_whenCheckingSlices_thenNoViolation() {
            assertPassesOnProduction(ArchitectureRules.featureSlicesAreIndependent(PRODUCTION_ROOT));
        }

        @Test
        void givenSliceDependingOnAnotherSlice_whenCheckingSlices_thenViolatingClassIsNamed() {
            assertReportsExactly(
                    ArchitectureRules.featureSlicesAreIndependent(FIXTURE_ROOT), ViolatingLeadsUsingSearchSlice.class);
        }
    }

    @Nested
    @DisplayName("Every top-level production class has a test class <ClassName>Test in the same package")
    class TestClassPerProductionClass {

        @Test
        void givenProductionClassesAndTheTestClassesOfTheirModules_whenCheckingTestClasses_thenNoViolation() {
            assertPassesOnProduction(ArchitectureRules.everyProductionClassHasATestClass(
                    PRODUCTION_ROOT, TestClassNames.fromSystemProperty()));
        }

        @Test
        void givenClassesWithoutTestClassInTheSamePackage_whenCheckingTestClasses_thenEachViolatingClassIsNamed() {
            Set<String> fixtureTestClassNames = fixtureClasses.stream()
                    .filter(javaClass -> javaClass.getSimpleName().endsWith("Test"))
                    .map(JavaClass::getName)
                    .collect(Collectors.toSet());

            assertReportsExactlyClasses(
                    ArchitectureRules.everyProductionClassHasATestClass(
                            TEST_COVERAGE_FIXTURE_ROOT, fixtureTestClassNames),
                    ViolatingClassWithoutTestClass.class,
                    ViolatingClassWithTestInOtherPackage.class,
                    ViolatingInterfaceWithDefaultMethod.class,
                    ViolatingInterfaceWithStaticMethod.class,
                    ViolatingRecordWithOwnMethod.class,
                    ViolatingEnumWithOwnMethod.class,
                    ViolatingConfigurationWithNonBeanMethod.class,
                    ViolatingExceptionWithOwnMethod.class,
                    ViolatingSpringBootApplicationWithOwnMethod.class);
        }
    }

    @Nested
    @DisplayName("No class or member is annotated with an annotation whose simple name contains Generated")
    class NoGeneratedAnnotations {

        @Test
        void givenProductionClasses_whenCheckingGeneratedAnnotations_thenNoViolation() {
            assertPassesOnProduction(ArchitectureRules.noGeneratedAnnotations(PRODUCTION_ROOT));
        }

        @Test
        void givenClassOrMethodAnnotatedAsGenerated_whenCheckingGeneratedAnnotations_thenEachViolatingClassIsNamed() {
            assertReportsExactlyOwners(
                    ArchitectureRules.noGeneratedAnnotations(GENERATED_FIXTURE_ROOT),
                    ViolatingClassAnnotatedAsGenerated.class,
                    ViolatingClassWithMethodAnnotatedAsGenerated.class);
        }
    }

    @Nested
    @DisplayName("@Configuration and @ConfigurationProperties classes reside only in the application modules")
    class ConfigurationClassesOnlyInApplicationModules {

        @Test
        void givenProductionClasses_whenCheckingConfigurationClasses_thenNoViolation() {
            assertPassesOnProduction(ArchitectureRules.configurationClassesOnlyInApplicationModules(PRODUCTION_ROOT));
        }

        @Test
        void
                givenConfigurationClassesOutsideTheAppLayer_whenCheckingConfigurationClasses_thenEachViolatingClassIsNamed() {
            assertReportsExactlyOwners(
                    ArchitectureRules.configurationClassesOnlyInApplicationModules(CONFIGURATION_FIXTURE_ROOT),
                    ViolatingConfigurationInAdapter.class,
                    ViolatingConfigurationPropertiesInAdapter.class);
        }
    }

    private static void assertPassesOnProduction(ArchRule rule) {
        rule.allowEmptyShould(true).check(productionClasses);
    }

    private static void assertReportsExactly(ArchRule rule, Class<?>... expectedViolators) {
        assertReportsExactly(rule, ArchitectureRulesTest::violatingOriginClasses, expectedViolators);
    }

    /** Variant for class-level rules, whose violations are reported as {@link JavaClass} objects. */
    private static void assertReportsExactlyClasses(ArchRule rule, Class<?>... expectedViolators) {
        assertReportsExactly(rule, ArchitectureRulesTest::violatingClasses, expectedViolators);
    }

    /**
     * Variant for rules on classes and members: a violating class counts itself, a violating method,
     * constructor or field counts its declaring class.
     */
    private static void assertReportsExactlyOwners(ArchRule rule, Class<?>... expectedViolators) {
        assertReportsExactly(rule, ArchitectureRulesTest::violatingOwnerClasses, expectedViolators);
    }

    private static void assertReportsExactly(
            ArchRule rule, Function<EvaluationResult, Set<String>> violators, Class<?>... expectedViolators) {
        EvaluationResult result = rule.evaluate(fixtureClasses);

        assertThat(result.hasViolation()).as("rule fires on the fixtures").isTrue();
        assertThat(violators.apply(result))
                .as("classes reported as origin of a violation")
                .containsExactlyInAnyOrderElementsOf(
                        Stream.of(expectedViolators).map(Class::getName).toList());
        String report = String.join("\n", result.getFailureReport().getDetails());
        for (Class<?> violator : expectedViolators) {
            assertThat(report).as("failure message names the violating class").contains(violator.getName());
        }
    }

    private static Set<String> violatingOriginClasses(EvaluationResult result) {
        Set<String> origins = new TreeSet<>();
        result.handleViolations(new ViolationHandler<Dependency>() {
            @Override
            public void handle(Collection<Dependency> violatingObjects, String message) {
                violatingObjects.forEach(
                        dependency -> origins.add(dependency.getOriginClass().getName()));
            }
        });
        return origins;
    }

    private static Set<String> violatingClasses(EvaluationResult result) {
        Set<String> classes = new TreeSet<>();
        result.handleViolations(new ViolationHandler<JavaClass>() {
            @Override
            public void handle(Collection<JavaClass> violatingObjects, String message) {
                violatingObjects.forEach(javaClass -> classes.add(javaClass.getName()));
            }
        });
        return classes;
    }

    private static Set<String> violatingOwnerClasses(EvaluationResult result) {
        Set<String> owners = new TreeSet<>();
        result.handleViolations(new ViolationHandler<Object>() {
            @Override
            public void handle(Collection<Object> violatingObjects, String message) {
                violatingObjects.forEach(violatingObject -> owners.add(ownerClassName(violatingObject)));
            }
        });
        return owners;
    }

    private static String ownerClassName(Object violatingObject) {
        return switch (violatingObject) {
            case JavaClass javaClass -> javaClass.getName();
            case JavaMember member -> member.getOwner().getName();
            case Dependency dependency -> dependency.getOriginClass().getName();
            default -> throw new IllegalStateException("Unexpected violating object: " + violatingObject);
        };
    }
}
