package de.heatscout.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import java.util.List;
import java.util.Set;

/**
 * Clean Architecture and feature slice rules (CLAUDE.md, ADR-0008).
 *
 * <p>Every rule is parameterised by the root package, so the same rule runs against the production
 * classes ({@code de.heatscout}) and against the deliberately broken fixtures ({@code
 * de.heatscout.archfixtures}). Below the root package the layout is {@code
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
     * @param testClassNames fully qualified names of the existing test classes
     */
    static ArchRule everyProductionClassHasATestClass(String rootPackage, Set<String> testClassNames) {
        // STUB (#34): written by the test-writer only so that the tests compile; the implementer
        // replaces it with the real rule.
        throw new UnsupportedOperationException("STUB (#34): everyProductionClassHasATestClass is not implemented yet");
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
