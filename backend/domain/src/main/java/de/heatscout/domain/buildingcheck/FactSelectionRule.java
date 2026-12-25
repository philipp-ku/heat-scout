package de.heatscout.domain.buildingcheck;

import de.heatscout.domain.shared.buildingcheck.BuildingCheckKind;
import de.heatscout.domain.shared.heatsupply.City;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Rule for the area of a fact (ADR-0015, decision 4), applied to each kind of the city independently.
 *
 * <ol>
 *   <li>Areas that contain the location come first, then candidates are ordered by distance rounded to 0.01 m, source
 *       id and area key, so the smallest identifier wins ties.
 *   <li>The first candidate decides the fact. If it has no value, the fact is absent: the value of another area is
 *       never shown as the own one.
 * </ol>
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
        return candidates.stream()
                .filter(candidate -> candidate.fact().kind() == kind)
                .min(ORDER)
                .filter(candidate -> candidate.fact().hasValue())
                .map(FactSelectionRule::lookedUp);
    }

    private static LookedUpFact lookedUp(FactCandidate candidate) {
        FactRelation relation = candidate.containsLocation() ? FactRelation.CONTAINS : FactRelation.NEAREST;
        return new LookedUpFact(candidate.fact(), relation, candidate.source());
    }

    private static long roundedCentimetres(FactCandidate candidate) {
        return Math.round(candidate.distanceMetres() * CENTIMETRES_PER_METRE);
    }
}
