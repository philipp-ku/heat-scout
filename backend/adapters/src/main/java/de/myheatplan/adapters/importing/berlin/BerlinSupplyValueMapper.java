package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.Map;
import java.util.Optional;

/**
 * Maps the German values of the Berlin heat supply attributes ({@code wvg_*}, {@code wvg_2045_diff}) to
 * the domain model (ADR-0004). Values are compared exactly after trimming surrounding whitespace.
 */
public final class BerlinSupplyValueMapper {

    private static final Year STATUS_QUO_YEAR = Year.of(2025);
    private static final Map<Year, StatementKind> KIND_BY_YEAR = Map.of(
            STATUS_QUO_YEAR,
            StatementKind.STATUS_QUO,
            Year.of(2030),
            StatementKind.BASE_YEAR,
            Year.of(2035),
            StatementKind.BASE_YEAR,
            Year.of(2040),
            StatementKind.BASE_YEAR,
            Year.of(2045),
            StatementKind.BASE_YEAR);

    private static final Map<String, SupplyMapping> SUPPLY_MAPPINGS = Map.ofEntries(
            Map.entry("Wärmenetzgebiet - Bestand", SupplyMapping.of(HeatSupplyCategory.HEAT_NETWORK_EXISTING)),
            Map.entry("Wärmenetzgebiet - Erschließungsperspektive bis 2030", SupplyMapping.plannedUntil(2030)),
            Map.entry(
                    "Wärmenetzgebiet - Erschließungsperspektive zwischen 2025 und 2030",
                    SupplyMapping.plannedBetween(2025, 2030)),
            Map.entry(
                    "Wärmenetzgebiet - Erschließungsperspektive zwischen 2030 und 2035",
                    SupplyMapping.plannedBetween(2030, 2035)),
            Map.entry(
                    "Wärmenetzgebiet - Erschließungsperspektive zwischen 2035 und 2040",
                    SupplyMapping.plannedBetween(2035, 2040)),
            Map.entry(
                    "Wärmenetzgebiet - Erschließungsperspektive zwischen 2040 und 2045",
                    SupplyMapping.plannedBetween(2040, 2045)),
            Map.entry(
                    "Prüfgebiet - hohe Wärmenetzeignung", SupplyMapping.possible(HeatSupplyQualifier.HIGH_SUITABILITY)),
            Map.entry(
                    "Prüfgebiet - Wärmenetzeignung gegeben",
                    SupplyMapping.possible(HeatSupplyQualifier.SUITABILITY_GIVEN)),
            Map.entry("Gebiet der dezentralen Versorgung", SupplyMapping.of(HeatSupplyCategory.DECENTRALISED)),
            Map.entry(
                    "Gebiet ohne berechneten Wärmebedarf",
                    SupplyMapping.of(HeatSupplyCategory.NO_RELEVANT_HEAT_DEMAND)),
            Map.entry(
                    "Gebiet ohne relevanten Wärmeverbrauch",
                    SupplyMapping.of(HeatSupplyCategory.NO_RELEVANT_HEAT_DEMAND)));

    private static final SupplyMapping NO_INFORMATION = SupplyMapping.of(HeatSupplyCategory.NO_INFORMATION);
    private static final SupplyMapping UNKNOWN = SupplyMapping.of(HeatSupplyCategory.UNKNOWN);

    private static final Optional<NetworkKind> EXTENSION = Optional.of(NetworkKind.DISTRICT_HEATING_EXTENSION);
    private static final Optional<NetworkKind> NEW_NETWORK = Optional.of(NetworkKind.NEW_HEAT_NETWORK);
    private static final Map<String, Optional<NetworkKind>> NETWORK_KIND_BY_DIFF_VALUE = Map.ofEntries(
            Map.entry("Fernwärme-Erweiterungsgebiet bis 2030", EXTENSION),
            Map.entry("Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035", EXTENSION),
            Map.entry("Fernwärme-Erweiterungsgebiet zwischen 2035 und 2040", EXTENSION),
            Map.entry("Fernwärme-Erweiterungsgebiet zwischen 2040 und 2045", EXTENSION),
            Map.entry("Gebiet mit Wärmenetzneubau bis 2030", NEW_NETWORK),
            Map.entry("Gebiet mit Wärmenetzneubau zwischen 2030 und 2035", NEW_NETWORK),
            Map.entry("Gebiet mit Wärmenetzneubau zwischen 2035 und 2040", NEW_NETWORK),
            Map.entry("Gebiet mit Wärmenetzneubau zwischen 2040 und 2045", NEW_NETWORK),
            Map.entry("Fernwärmebestandsgebiet (2025)", Optional.empty()),
            Map.entry("Wärmenetzgebiet - Bestand", Optional.empty()),
            Map.entry("Gebiet der dezentralen Versorgung", Optional.empty()),
            Map.entry("Gebiet ohne berechneten Wärmebedarf", Optional.empty()),
            Map.entry("Gebiet ohne relevanten Wärmeverbrauch", Optional.empty()),
            Map.entry("Prüfgebiet - Wärmenetzeignung gegeben", Optional.empty()),
            Map.entry("Prüfgebiet - hohe Wärmenetzeignung", Optional.empty()));

    /**
     * Creates the statement for one reference year.
     *
     * @param referenceYear 2025 (status quo) or one of the base years 2030, 2035, 2040, 2045
     * @param sourceValue value of {@code wvg_<year>}; empty if the attribute was absent
     * @param networkKind network kind to set on the statement as given
     * @throws IllegalArgumentException if the year is not a Berlin reference year
     */
    public SupplyStatement toStatement(
            Year referenceYear, Optional<String> sourceValue, Optional<NetworkKind> networkKind) {
        SupplyMapping mapping =
                sourceValue.map(BerlinSupplyValueMapper::mappingOf).orElse(NO_INFORMATION);
        return new SupplyStatement(
                kindOf(referenceYear),
                referenceYear,
                mapping.category(),
                mapping.qualifier(),
                mapping.expectedPeriod(),
                networkKind);
    }

    /** Returns whether the value is in the mapping table; an absent value is known. */
    public boolean isKnownSupplyValue(Optional<String> sourceValue) {
        return sourceValue.map(String::strip).map(SUPPLY_MAPPINGS::containsKey).orElse(true);
    }

    /** Returns the network kind stated by a {@code wvg_2045_diff} value; empty if none or unknown. */
    public Optional<NetworkKind> networkKindOf(Optional<String> diffValue) {
        return diffValue
                .map(String::strip)
                .flatMap(value -> NETWORK_KIND_BY_DIFF_VALUE.getOrDefault(value, Optional.empty()));
    }

    /** Returns whether the {@code wvg_2045_diff} value is known; an absent value is known. */
    public boolean isKnownDiffValue(Optional<String> diffValue) {
        return diffValue
                .map(String::strip)
                .map(NETWORK_KIND_BY_DIFF_VALUE::containsKey)
                .orElse(true);
    }

    private static SupplyMapping mappingOf(String sourceValue) {
        return SUPPLY_MAPPINGS.getOrDefault(sourceValue.strip(), UNKNOWN);
    }

    private static StatementKind kindOf(Year referenceYear) {
        StatementKind kind = KIND_BY_YEAR.get(referenceYear);
        if (kind == null) {
            throw new IllegalArgumentException(referenceYear + " is not a reference year of the Berlin heat plan");
        }
        return kind;
    }

    private record SupplyMapping(
            HeatSupplyCategory category,
            Optional<HeatSupplyQualifier> qualifier,
            Optional<ExpectedPeriod> expectedPeriod) {

        static SupplyMapping of(HeatSupplyCategory category) {
            return new SupplyMapping(category, Optional.empty(), Optional.empty());
        }

        static SupplyMapping possible(HeatSupplyQualifier qualifier) {
            return new SupplyMapping(
                    HeatSupplyCategory.HEAT_NETWORK_POSSIBLE, Optional.of(qualifier), Optional.empty());
        }

        static SupplyMapping plannedUntil(int until) {
            return planned(Optional.empty(), until);
        }

        static SupplyMapping plannedBetween(int from, int until) {
            return planned(Optional.of(Year.of(from)), until);
        }

        private static SupplyMapping planned(Optional<Year> from, int until) {
            return new SupplyMapping(
                    HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                    Optional.empty(),
                    Optional.of(new ExpectedPeriod(from, Optional.of(Year.of(until)))));
        }
    }
}
