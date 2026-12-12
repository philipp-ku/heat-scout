# ADR-0004: Unified domain model for heat supply areas

- **Status:** Accepted
- **Date:** 2026-12-12
- **Deciders:** Philipp
- **Related:** [Q-007](../open-questions.md), [Q-017](../open-questions.md), Q-019, Q-020, US-103, US-202, US-203, US-205, ADR-0002

## Context

US-103 asks for one domain model for heat supply areas that does not depend
on a city or data source. Every source category must map to exactly one
domain category, unmappable values go to an explicit "unknown" category,
and the domain has no dependency on WFS, storage or UI.

The sources describe the future very differently. All values below were
read from the services on 2026-12-12 (DescribeFeatureType and full
GetFeature downloads; counts are a snapshot).

### Berlin, DS-BER-01: one state per base year

Layer `ae_waermeversorgungsgeb_2025` carries `wvg_2025` (status quo) and
`wvg_2030` … `wvg_2045` ("expected heat supply area in base year …") for
each of the 26,397 block segments (`schl5`). Distinct values:

| Source value | 2025 | 2030 | 2035 | 2040 | 2045 |
|---|---|---|---|---|---|
| Wärmenetzgebiet - Bestand | 5,425 | 5,425 | 5,425 | 5,425 | 5,425 |
| Wärmenetzgebiet - Erschließungsperspektive bis 2030 | – | 828 | 828 | 828 | 828 |
| Wärmenetzgebiet - Erschließungsperspektive zwischen 2025 und 2030 | – | 502 | 502 | 502 | 502 |
| Wärmenetzgebiet - Erschließungsperspektive zwischen 2030 und 2035 | – | – | 360 | 360 | 360 |
| Wärmenetzgebiet - Erschließungsperspektive zwischen 2035 und 2040 | – | – | – | 339 | 339 |
| Wärmenetzgebiet - Erschließungsperspektive zwischen 2040 und 2045 | – | – | – | – | 383 |
| Prüfgebiet - hohe Wärmenetzeignung | 3,049 | 2,548 | 2,355 | 2,170 | 1,944 |
| Prüfgebiet - Wärmenetzeignung gegeben | 2,647 | 2,309 | 2,232 | 2,135 | 2,019 |
| Gebiet der dezentralen Versorgung | 5,473 | 5,273 | 5,285 | 5,349 | 5,321 |
| Gebiet ohne berechneten Wärmebedarf | 7,500 | 7,411 | 7,348 | 7,242 | 7,242 |
| Gebiet ohne relevanten Wärmeverbrauch | 1,305 | 1,104 | 1,066 | 1,053 | 1,040 |
| null | 998 | 997 | 996 | 994 | 994 |

Layer `aa_waermeversorgungsgeb_2045` adds `wvg_2045_diff`, which splits the
network areas into "Fernwärmebestandsgebiet (2025)" (existing district
heating), "Fernwärme-Erweiterungsgebiet …" (district heating extension)
and "Gebiet mit Wärmenetzneubau …" (new heat network), each with the same
periods as above.

Open points: "bis 2030" and "zwischen 2025 und 2030" both exist and differ
in `wvg_2045_diff` (Q-019). The difference between the two "no demand"
categories is not documented in the service (Q-020).

### Hamburg, DS-HH-04: one target state with a start year

Layer `de.hh.up:zielszenario`, attribute `empfehlung`, 26,160 area units
(`gebietseinheit`), target year 2040, values from
[R-001](../open-questions.md#r-001-q-001-hamburg-target-areas):

| Source value | Count |
|---|---|
| Vorhandenes Wärmenetz und Wärmenetzverdichtung | 5,908 |
| Wärmenetzausbau ab 2026 | 804 |
| Wärmenetzausbau ab 2030 | 465 |
| Wärmenetzausbau ab 2035 | 944 |
| Wärmenetzausbau, Eigeninitiative notwendig | 503 |
| Für dezentral und Wärmenetz gleichwertig geeignet | 178 |
| Dezentrale Wärmeversorgung | 17,348 |
| (empty, urban development areas) | 10 |

### Hamburg, DS-HH-01: current heating mix, no category

`aktuelle_waermeversorgung_kwp` has no area category. It has five building
shares in percent (heat network, electric, biogenic, fossil, unknown), the
network operator, and a free-text suitability result
([R-009](../open-questions.md#r-009-q-009-attributes-of-ds-hh-01)).

### What follows

- Berlin says *what the state is in each base year*; Hamburg says *what the
  target state is and from when a network is expected*.
- Both need a notion of an expected period: Berlin "zwischen 2030 und
  2035" is a closed range, "bis 2030" has only an end, Hamburg "ab 2030"
  has only a start.
- Both have nuances of "a network is possible but not planned" (Berlin
  review areas, Hamburg "own initiative required" and "equally suited").

## Decision drivers

1. US-103 acceptance criteria: exactly one domain category per source
   value, explicit unknown, no infrastructure dependency.
2. Do not invent information: no per-year values for Hamburg that the
   source does not state (CLAUDE.md working rules).
3. Few categories for the user, legend and map styles (US-202, US-205),
   without losing details that matter for a decision (when, how sure).
4. Extensible to further cities, which will again publish different
   schemes.
5. Keep German source values at the adapter boundary (CLAUDE.md).

## Considered options

1. **Timeline per base year:** each area has a category for 2025, 2030,
   2035, 2040, 2045; Hamburg values are derived per year from the start
   year.
2. **Outlook statements:** each area has one or more statements, each with
   a domain category, an optional qualifier, an optional expected period
   and the kind and reference year of the statement.
3. **Coarse three-value model:** heat network / decentralised / unknown.
4. **No domain model:** keep source values and translate them only in the
   UI.

### Option 1: Timeline per base year

- Pro: matches Berlin directly and the US-203 timeline UI.
- Con: Hamburg values for 2025, 2030, … would have to be derived ("ab 2030"
  → planned before 2030, network from 2030 on). Hamburg does not state
  this, and it says its plan is not binding. Violates driver 2.
- Con: every new city with another time scheme forces new derivation rules.

### Option 2: Outlook statements (recommended)

- Pro: represents both sources without inventing values; Berlin produces
  five statements per area, Hamburg one.
- Pro: one small category set for the legend; nuances live in a qualifier
  and an expected period.
- Pro: US-203 can show what each source actually says and mark periods
  without information (acceptance criteria 2 and 3).
- Con: the UI must handle cities with one statement and cities with five.
- Con: slightly more model than option 1.

### Option 3: Coarse three-value model

- Pro: simplest legend.
- Con: loses "when" and "how sure", which is the core value for a
  homeowner planning a heating replacement.

### Option 4: No domain model

- Con: violates US-103 and NFR-009; city logic would leak into use cases
  and UI.

## Decision

Proposed: **Option 2, outlook statements.**

### Domain model (sketch, names final in the US-103 ticket)

- `HeatSupplyArea`: `id`, `city`, `sourceRef` (source ID and source area
  key, for example `DS-BER-01` / `schl5`), `outlook` (list of
  `SupplyStatement`). Geometry is held by the adapter or storage layer and
  referenced by `id`; the domain does not depend on a geometry library.
- `SupplyStatement`:
  - `kind`: `STATUS_QUO` | `BASE_YEAR` | `TARGET`
  - `referenceYear`: the base year (Berlin) or target year (Hamburg 2040)
  - `category`: `HeatSupplyCategory`
  - `qualifier`: optional `HeatSupplyQualifier`
  - `expectedPeriod`: optional, with an optional start year and an optional end year, at least
    one bound set
  - `networkKind`: optional `DISTRICT_HEATING_EXTENSION` |
    `NEW_HEAT_NETWORK` (Berlin 2045 only)
- `HeatSupplyCategory`:
  - `HEAT_NETWORK_EXISTING`: a heat network exists
  - `HEAT_NETWORK_PLANNED`: connection to a network is expected within
    `expectedPeriod`
  - `HEAT_NETWORK_POSSIBLE`: a network is possible but not planned; see
    qualifier
  - `DECENTRALISED`: each building needs its own heating
  - `NO_RELEVANT_HEAT_DEMAND`: no or negligible heat demand
  - `NO_INFORMATION`: the source has the area but no value
  - `UNKNOWN`: the source value is not in the mapping (reported by the
    import, US-103 criterion 2)
- `HeatSupplyQualifier` (only with `HEAT_NETWORK_POSSIBLE`):
  `HIGH_SUITABILITY`, `SUITABILITY_GIVEN`, `OWN_INITIATIVE_REQUIRED`,
  `EQUALLY_SUITED_FOR_DECENTRALISED`
- Hamburg's current heating mix (DS-HH-01) is a separate optional value
  `CurrentHeatingMix` (five shares in percent). It is not a category and
  not part of the mapping below.

### Mapping (adapters)

Berlin, `wvg_YYYY` → statement with `kind` `STATUS_QUO` (2025) or
`BASE_YEAR` (2030–2045), `referenceYear` YYYY:

| Source value | Category | Qualifier | Expected period |
|---|---|---|---|
| Wärmenetzgebiet - Bestand | HEAT_NETWORK_EXISTING | – | – |
| Wärmenetzgebiet - Erschließungsperspektive bis 2030 | HEAT_NETWORK_PLANNED | – | until 2030 (Q-019) |
| Wärmenetzgebiet - Erschließungsperspektive zwischen 2025 und 2030 | HEAT_NETWORK_PLANNED | – | 2025–2030 (Q-019) |
| Wärmenetzgebiet - Erschließungsperspektive zwischen 2030 und 2035 | HEAT_NETWORK_PLANNED | – | 2030–2035 |
| Wärmenetzgebiet - Erschließungsperspektive zwischen 2035 und 2040 | HEAT_NETWORK_PLANNED | – | 2035–2040 |
| Wärmenetzgebiet - Erschließungsperspektive zwischen 2040 und 2045 | HEAT_NETWORK_PLANNED | – | 2040–2045 |
| Prüfgebiet - hohe Wärmenetzeignung | HEAT_NETWORK_POSSIBLE | HIGH_SUITABILITY | – |
| Prüfgebiet - Wärmenetzeignung gegeben | HEAT_NETWORK_POSSIBLE | SUITABILITY_GIVEN | – |
| Gebiet der dezentralen Versorgung | DECENTRALISED | – | – |
| Gebiet ohne berechneten Wärmebedarf | NO_RELEVANT_HEAT_DEMAND | – | – (Q-020) |
| Gebiet ohne relevanten Wärmeverbrauch | NO_RELEVANT_HEAT_DEMAND | – | – (Q-020) |
| null | NO_INFORMATION | – | – |
| any other value | UNKNOWN | – | – |

`wvg_2045_diff` sets `networkKind` on the 2045 statement:
"Fernwärme-Erweiterungsgebiet …" → `DISTRICT_HEATING_EXTENSION`,
"Gebiet mit Wärmenetzneubau …" → `NEW_HEAT_NETWORK`.

Hamburg, `empfehlung` → one statement with `kind` `TARGET`,
`referenceYear` 2040:

| Source value | Category | Qualifier | Expected period |
|---|---|---|---|
| Vorhandenes Wärmenetz und Wärmenetzverdichtung | HEAT_NETWORK_EXISTING | – | – |
| Wärmenetzausbau ab 2026 | HEAT_NETWORK_PLANNED | – | from 2026 |
| Wärmenetzausbau ab 2030 | HEAT_NETWORK_PLANNED | – | from 2030 |
| Wärmenetzausbau ab 2035 | HEAT_NETWORK_PLANNED | – | from 2035 |
| Wärmenetzausbau, Eigeninitiative notwendig | HEAT_NETWORK_POSSIBLE | OWN_INITIATIVE_REQUIRED | – |
| Für dezentral und Wärmenetz gleichwertig geeignet | HEAT_NETWORK_POSSIBLE | EQUALLY_SUITED_FOR_DECENTRALISED | – |
| Dezentrale Wärmeversorgung | DECENTRALISED | – | – |
| empty | NO_INFORMATION | – | – |
| any other value | UNKNOWN | – | – |

This answers Q-007 and the mapping part of Q-017, once accepted.

## Consequences

- Positive: both cities fit without derived values; a new city adds an
  adapter and a mapping table, not a new model.
- Positive: the UI legend needs only five styled categories plus
  "no information" and "unknown".
- Negative: US-203 must render a five-step timeline for Berlin and a single
  target statement for Hamburg; the story's acceptance criterion 2 already
  allows this.
- Negative: the mapping of Berlin "bis 2030" vs "zwischen 2025 und 2030"
  and of the two "no demand" values may change once Q-019 and Q-020 are
  answered. The domain model stays the same; only the mapping table changes.
- Follow-up work:
  - US-103 ticket: implement the model and the two mapping tables in the
    adapters, with a test per source value, including null, empty and an
    unknown value.
  - Analyse the Berlin content description PDF (Q-018), which may answer
    Q-019 and Q-020.
  - Plain-language texts per category and qualifier are a UI concern
    (US-202), not part of the domain.
