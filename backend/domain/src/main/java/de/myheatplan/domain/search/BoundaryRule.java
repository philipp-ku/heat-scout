package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Boundary rules of Q-005 (#72, US-202): selects the areas of a lookup result from the candidates.
 *
 * <ol>
 *   <li>Candidates are ordered by distance rounded to 0.01 m, then source id, then area key, so the smallest
 *       identifier wins ties.
 *   <li>The first containing candidate is the primary area ({@code CONTAINS}); without one, the first candidate is
 *       ({@code NEAREST}).
 *   <li>Every further candidate whose category profile is not shown yet is added as {@code NEARBY}; candidates with
 *       a profile already shown are dropped.
 * </ol>
 */
public final class BoundaryRule {

    private static final double CENTIMETRES_PER_METRE = 100.0;

    private static final Comparator<AreaCandidate> ORDER = Comparator.comparingLong(BoundaryRule::roundedCentimetres)
            .thenComparing(candidate -> candidate.area().sourceRef().sourceId())
            .thenComparing(candidate -> candidate.area().sourceRef().areaKey());

    private BoundaryRule() {}

    /** Selects the result areas from the candidates of a lookup; their order does not matter. */
    public static AreaLookupResult select(List<AreaCandidate> candidates) {
        if (candidates.isEmpty()) {
            return AreaLookupResult.noInformation();
        }
        List<AreaCandidate> ordered = candidates.stream().sorted(ORDER).toList();
        AreaCandidate primary = ordered.stream()
                .filter(AreaCandidate::containsLocation)
                .findFirst()
                .orElse(ordered.getFirst());
        List<LookedUpArea> areas = new ArrayList<>();
        areas.add(lookedUp(primary.area(), primary.containsLocation() ? AreaRelation.CONTAINS : AreaRelation.NEAREST));
        areas.addAll(nearbyAreas(ordered, primary));
        LookupResultKind kind = primary.containsLocation() ? LookupResultKind.INSIDE : LookupResultKind.NEAREST;
        return new AreaLookupResult(kind, areas.size() > 1, areas);
    }

    private static List<LookedUpArea> nearbyAreas(List<AreaCandidate> ordered, AreaCandidate primary) {
        Set<CategoryProfile> shownProfiles = new HashSet<>();
        shownProfiles.add(CategoryProfile.of(primary.area()));
        List<LookedUpArea> nearby = new ArrayList<>();
        for (AreaCandidate candidate : ordered) {
            if (candidate != primary && shownProfiles.add(CategoryProfile.of(candidate.area()))) {
                nearby.add(lookedUp(candidate.area(), AreaRelation.NEARBY));
            }
        }
        return nearby;
    }

    private static LookedUpArea lookedUp(HeatSupplyArea area, AreaRelation relation) {
        return new LookedUpArea(area, relation, PlanningHorizon.uncoveredYears(area));
    }

    private static long roundedCentimetres(AreaCandidate candidate) {
        return Math.round(candidate.distanceMetres() * CENTIMETRES_PER_METRE);
    }
}
