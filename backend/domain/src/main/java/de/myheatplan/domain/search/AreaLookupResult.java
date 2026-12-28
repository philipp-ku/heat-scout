package de.myheatplan.domain.search;

import java.util.List;
import java.util.Objects;

/**
 * Result of a heat supply area lookup (Q-005, #72 decision 3): the kind, whether the location lies at a boundary
 * between different categories, and the areas, primary area first.
 *
 * @param kind kind of the result; {@code NO_INFORMATION} if and only if there is no area
 * @param boundary whether a {@code NEARBY} area of a different category is part of the result
 * @param areas the primary area ({@code CONTAINS} or {@code NEAREST}, matching the kind), then {@code NEARBY} areas
 */
public record AreaLookupResult(LookupResultKind kind, boolean boundary, List<LookedUpArea> areas) {

    public AreaLookupResult {
        Objects.requireNonNull(kind, "kind must not be null");
        areas = List.copyOf(areas);
        requireAreasMatchingKind(kind, areas);
        requireBoundaryMatchingAreas(boundary, areas);
    }

    /** Returns the result for a location without any area within the boundary tolerance. */
    public static AreaLookupResult noInformation() {
        return new AreaLookupResult(LookupResultKind.NO_INFORMATION, false, List.of());
    }

    private static void requireAreasMatchingKind(LookupResultKind kind, List<LookedUpArea> areas) {
        if ((kind == LookupResultKind.NO_INFORMATION) != areas.isEmpty()) {
            throw new IllegalArgumentException("a result has areas if and only if its kind is not NO_INFORMATION");
        }
        if (!areas.isEmpty() && areas.getFirst().relation() != primaryRelationOf(kind)) {
            throw new IllegalArgumentException("the relation of the first area must match the result kind " + kind);
        }
    }

    private static void requireBoundaryMatchingAreas(boolean boundary, List<LookedUpArea> areas) {
        boolean hasNearbyArea = areas.stream().anyMatch(area -> area.relation() == AreaRelation.NEARBY);
        if (boundary != hasNearbyArea) {
            throw new IllegalArgumentException("a result is at a boundary if and only if it has a NEARBY area");
        }
    }

    private static AreaRelation primaryRelationOf(LookupResultKind kind) {
        return kind == LookupResultKind.INSIDE ? AreaRelation.CONTAINS : AreaRelation.NEAREST;
    }
}
