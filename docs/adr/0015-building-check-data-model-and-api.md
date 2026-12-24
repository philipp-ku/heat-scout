# ADR-0015: Building check data model and API

- **Status:** Proposed
- **Date:** 2026-12-24
- **Deciders:** Philipp
- **Related:** #101, #102, #103, #104, #108, #110, #113, US-301, US-302,
  US-303, US-304, US-305, Q-011, Q-013, R-011, ADR-0004, ADR-0005, ADR-0008,
  ADR-0010, ADR-0013

## Context

Epic 3 shows additional facts at an address. They come from four services,
and every fact describes an area:

| Fact | Source | Area | Areas |
|---|---|---|---|
| Heat pump potential, Hamburg | DS-HH-03, two layers | area unit, integer key `gebietskennung` | 26,150 per layer |
| Building type, Berlin | DS-BER-01, `br_gebaeudetyp` | RBS block, key `blocknr` | 14,079 |
| Building age, Berlin | DS-BER-01, `bs_baualter` | RBS block, key `blocknr` | 16,578 |
| Geothermal permission, Berlin | DS-BER-03 | own areas without a business key | 1,632 |
| Heating mix, Hamburg | DS-HH-01 | area unit, key `BG` + 5 digits | 26,150 |

What the existing code and data say (checked on 2026-12-24):

- The heat supply model of ADR-0004 consists of outlook statements for
  reference years. None of the facts above has a year or an outlook.
- `data_version` allows one active version per `source_id`, and the import
  lock uses the same ID. The heat supply import already uses `DS-BER-01`.
  A second import with this ID would supersede the heat supply data.
- Feature slices must not depend on each other (ADR-0008, ArchUnit). The
  slice `buildingcheck` exists in all layers and is empty. The location and
  tolerance types of the area lookup are in the slice `search`.
- The Berlin blocks of the two building layers have the same key, but in
  1,608 of 14,058 common blocks the geometry differs.
- In a random sample of 20,000 Berlin addresses, 93.1 % are inside a
  `br_gebaeudetyp` block and 99.7 % inside a `bs_baualter` block. Within
  10 m, 0.4 % and 0.9 % of the addresses see more than one value. For the
  geothermal permission, 0.1 % are outside a water protection area but
  within 10 m of one.

## Decision drivers

- A new fact must not change existing tables, endpoints or imports.
- Typed values: a wrong unit or an unknown value fails at import, not in the
  UI.
- Little repeated code for a single developer: import, lookup and data
  versions exist already.
- The heat supply result must stay available if the building check fails.
- The basis of the suitability hint must be visible (US-303), so every value
  needs its source and data date.

## Considered options

### Decision 1: data model and storage

1. **One table for areas, one typed detail table per kind of fact.**
   - Pro: one spatial index, one lookup query and one store for all sources;
     values have real columns and check constraints.
   - Pro: a new fact is a new detail table and a new domain type.
   - Con: the lookup joins several detail tables.
2. **One complete table per source.**
   - Pro: simplest single table.
   - Con: five geometry tables, five spatial lookups and five stores with
     almost the same code.
3. **One table with the values as JSON.**
   - Pro: no migration for new facts.
   - Con: the database checks neither types nor ranges.
4. **Extend `heat_supply_area` and its statements.**
   - Pro: no new tables.
   - Con: the facts have no reference year; the vector tiles, the boundary
     rule and the lookup would have to filter them out again.

### Decision 2: import sources and data versions

1. **One import source per service and topic, each with its own source ID.**
   The two layers of DS-HH-03 are one source, and the two Berlin building
   layers are one source. The Berlin building layers get their own entry
   `DS-BER-04` in `data-sources.md`, although the service is the same as
   DS-BER-01.
   - Pro: no change to `data_version`, lock, cleanup or refresh script.
   - Pro: layers that are shown together change together.
   - Con: one service has two entries in `data-sources.md`.
2. **Add a data set column to `data_version`,** unique together with
   `source_id`.
   - Pro: one entry per service.
   - Con: changes the table, the lock and all existing stores and queries.
3. **Import the building layers together with the heat supply areas.**
   - Pro: no new source.
   - Con: a problem in a building layer blocks new heat supply data, which is
     the core of the app.

### Decision 3: API

1. **Own endpoint `POST /api/v1/building-check/lookup`.**
   - Pro: independent failure and independent slices; the heat supply
     contract stays unchanged.
   - Con: the frontend sends two requests per address.
2. **Extend the response of `heat-supply-areas/lookup`.**
   - Pro: one request.
   - Con: couples the slices and lets an error in optional data break the
     main result.

### Decision 4: addresses on boundaries and in gaps

1. **The containing area, otherwise the nearest one within the tolerance**
   of the heat supply lookup (10 m), marked as nearest. Neighbours with other
   values are not shown.
   - Pro: simple; more than one value within 10 m is rare (see Context).
   - Con: an address right next to another area gets no hint about it.
2. **The full rules of R-005,** including neighbouring areas with other
   values.
   - Pro: same behaviour as the heat supply result.
   - Con: several values per fact make the result and the suitability hint
     hard to understand, for under 1 % of the addresses.
3. **Only the containing area.**
   - Pro: simplest.
   - Con: loses addresses that are just outside a block.

## Decision

Proposed: **option 1 in all four decisions.**

- **Domain** (`domain.buildingcheck`): one immutable type per fact
  (`HeatPumpPotential`, `BuildingType`, `BuildingAge`, `GeothermalPermission`,
  `HeatingMix`) behind a sealed interface. A missing value is explicit and
  never 0.
- **Storage:** `building_check_area` (data version, city, area key, kind,
  geometry in EPSG:4326) and one detail table per kind. Areas of different
  layers are stored separately, even if they share a key, because their
  geometries can differ. No keys are joined across sources; the location
  connects the facts.
- **Import:** the existing flow `DataVersionImport` with one source per
  service and topic: `hamburg-heat-pump-potential` (DS-HH-03),
  `berlin-buildings` (DS-BER-04), `berlin-geothermal-permission` (DS-BER-03)
  and `hamburg-heating-mix` (DS-HH-01). A source with two layers fails if one
  of them is empty.
- **API:** `POST /api/v1/building-check/lookup` with the location in the body
  (ADR-0013). Each fact is present, or marked as "no information"; facts that
  do not exist for the city are left out. Each fact carries its source ID,
  attribution text and data date. The hint of US-303 is added to this
  response with the values and the rule it is based on.
- **Boundaries:** the containing area, otherwise the nearest one within the
  same configured tolerance as the heat supply lookup.
- **Shared code:** the location and tolerance types move from the slice
  `search` to `shared`.

## Consequences

- Positive: the heat supply import, lookup and tiles stay as they are.
- Positive: #102, #103, #110 and #113 follow one pattern and can be done in
  any order after the first of them has created the shared parts.
- Positive: a failing building check never hides the heat supply result.
- Negative: two requests per address, and two lookups in the database.
- Negative: every further kind of fact needs a migration and a new domain type.
- Negative: near a water protection area, the result can say that geothermal
  use can be permitted although a part of the property may be inside. The UI
  text must say that the water authority decides every case (US-305).
- Follow-up work:
  - #102: create `building_check_area`, the store and the first detail table;
    move the shared types.
  - #103: add DS-BER-04 to `data-sources.md` and move the two building layers
    there; US-302 then names DS-BER-04.
  - #104: endpoint, OpenAPI contract and lookup test with real addresses.
