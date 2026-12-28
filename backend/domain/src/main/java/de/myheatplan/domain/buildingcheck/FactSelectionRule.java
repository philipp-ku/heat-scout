package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Rule for the area of a fact, applied to each kind of the city independently.
 *
 * <p>Kinds that describe an area (ADR-0015, decision 4):
 *
 * <ol>
 *   <li>Areas that contain the location come first, then candidates are ordered by distance rounded to 0.01 m, source
 *       id and area key, so the smallest identifier wins ties.
 *   <li>The first candidate decides the fact. If it has no value, the fact is absent: the value of another area is
 *       never shown as the own one.
 * </ol>
 *
 * <p>Kinds that describe a single building (ADR-0016): the fact is present only if exactly one building contains the
 * location and this building has a value. A building nearby is never used instead.
 */
public final class FactSelectionRule {

    private static final double CENTIMETRES_PER_METRE = 100.0;

    private static final Comparator<FactCandidate> ORDER = Comparator.comparing(FactCandidate::containsLocation)
            .reversed()
            .thenComparingLong(FactSelectionRule::roundedCentimetres)
            .thenComparing(candidate -> candidate.source().sourceId())
            .thenComparing(FactCandidate::areaKey);

    private FactSelectionRule() {}

    /**
     * Selects the facts of the city from the candidates of a lookup; their order does not matter, and candidates of
     * other kinds are ignored.
     */
    public static BuildingCheckResult select(City city, List<FactCandidate> candidates) {
        Objects.requireNonNull(city, "city must not be null");
        Objects.requireNonNull(candidates, "candidates must not be null");
        List<LookedUpFact> facts = CityFacts.kindsOf(city).stream()
                .map(kind -> selectFact(kind, candidates))
                .flatMap(Optional::stream)
                .toList();
        return new BuildingCheckResult(city, facts);
    }

    private static Optional<LookedUpFact> selectFact(BuildingCheckKind kind, List<FactCandidate> candidates) {
        List<FactCandidate> candidatesOfKind = candidates.stream()
                .filter(candidate -> candidate.fact().kind() == kind)
                .toList();
        Optional<FactCandidate> deciding = kind.describesSingleBuilding()
                ? onlyContaining(candidatesOfKind)
                : candidatesOfKind.stream().min(ORDER);
        return deciding.filter(candidate -> candidate.fact().hasValue()).map(FactSelectionRule::lookedUp);
    }

    private static Optional<FactCandidate> onlyContaining(List<FactCandidate> candidates) {
        List<FactCandidate> containing =
                candidates.stream().filter(FactCandidate::containsLocation).toList();
        return containing.size() == 1 ? Optional.of(containing.getFirst()) : Optional.empty();
    }

    private static LookedUpFact lookedUp(FactCandidate candidate) {
        FactRelation relation = candidate.containsLocation() ? FactRelation.CONTAINS : FactRelation.NEAREST;
        return new LookedUpFact(candidate.fact(), relation, candidate.source());
    }

    private static long roundedCentimetres(FactCandidate candidate) {
        return Math.round(candidate.distanceMetres() * CENTIMETRES_PER_METRE);
    }
}
