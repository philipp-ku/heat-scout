package de.myheatplan.domain.shared.heatsupply;

import java.time.Year;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Heat supply area of a city with its outlook statements; identified by its source reference. */
public record HeatSupplyArea(City city, SourceReference sourceRef, List<SupplyStatement> outlook) {

    public HeatSupplyArea {
        Objects.requireNonNull(city, "city must not be null");
        Objects.requireNonNull(sourceRef, "sourceRef must not be null");
        Objects.requireNonNull(outlook, "outlook must not be null");
        requireNoNullStatement(outlook, sourceRef);
        outlook = sortedByReferenceYear(outlook);
        requireNotEmpty(outlook, sourceRef);
        requireUniqueKindAndReferenceYear(outlook, sourceRef);
        requireAtMostOneStatusQuo(outlook, sourceRef);
    }

    private static List<SupplyStatement> sortedByReferenceYear(List<SupplyStatement> outlook) {
        return outlook.stream()
                .sorted(Comparator.comparing(SupplyStatement::referenceYear))
                .toList();
    }

    private static void requireNoNullStatement(List<SupplyStatement> outlook, SourceReference sourceRef) {
        if (outlook.stream().anyMatch(Objects::isNull)) {
            throw new NullPointerException("outlook of area " + sourceRef + " must not contain null statements");
        }
    }

    private static void requireNotEmpty(List<SupplyStatement> outlook, SourceReference sourceRef) {
        if (outlook.isEmpty()) {
            throw new IllegalArgumentException("outlook of area " + sourceRef + " must not be empty");
        }
    }

    private static void requireUniqueKindAndReferenceYear(List<SupplyStatement> outlook, SourceReference sourceRef) {
        Set<StatementKey> seen = new HashSet<>();
        for (SupplyStatement statement : outlook) {
            StatementKey key = new StatementKey(statement.kind(), statement.referenceYear());
            if (!seen.add(key)) {
                throw new IllegalArgumentException("outlook of area " + sourceRef + " contains duplicate " + key);
            }
        }
    }

    private static void requireAtMostOneStatusQuo(List<SupplyStatement> outlook, SourceReference sourceRef) {
        long statusQuoCount = outlook.stream()
                .filter(statement -> statement.kind() == StatementKind.STATUS_QUO)
                .count();
        if (statusQuoCount > 1) {
            throw new IllegalArgumentException(
                    "outlook of area " + sourceRef + " contains " + statusQuoCount + " STATUS_QUO statements");
        }
    }

    private record StatementKey(StatementKind kind, Year referenceYear) {}
}
