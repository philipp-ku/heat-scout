# ADR-0015: Building check data model and API

- **Status:** Accepted
- **Date:** 2026-12-24
- **Deciders:** Philipp
- **Related:** #101, #102, #103, #104, #108, #110, #113, #119, US-301, US-302,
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
| Geothermal permission, Berlin | DS-BER-03 | own areas, only a technical `id` | 1,632 |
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
  `br_gebaeudetyp` block and 99.7 % inside a `bs_baualter` block. Within 10 m,
  0.4 % and 0.9 % of the addresses see more than one value. For the geothermal
  permission, 0.1 % are outside a water protection area but within 10 m of one.
  Hamburg was not measured; #102 checks overlaps and boundaries there, and a
  different result reopens decision 4. Method: address points of DS-BER-02
  against the full layers in EPSG:25833, intersection and distance of at most
  10 m.

## Decision drivers

- A new fact must not change the behaviour of existing tables, endpoints or
  imports.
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

### Decision 5: where the suitability hint is derived

1. **In the backend domain, returned with the building check response.**
   - Pro: the rules of Q-013 are pure domain code with unit tests, and a
     later API for partners gets the same hint.
   - Con: a rule change needs a backend release.
2. **In the frontend, from the returned values.**
   - Pro: no additional API fields.
   - Con: a business rule in the UI layer, against the Clean Architecture
     rule of this project.

## Decision

**Option 2 in decision 2, option 1 in the other four decisions.** The
proposal for decision 2 was option 1; the developer chose option 2.
Every service keeps one entry in `data-sources.md`, and the existing imports
are adapted once for it (#119).

- **Domain** (`domain.shared.buildingcheck`, because the import slice needs the
  types, ADR-0008): one immutable type per fact
  (`HeatPumpPotential`, `BuildingType`, `BuildingAge`, `GeothermalPermission`,
  `HeatingMix`) behind a sealed interface. A missing value is explicit and
  never 0.
- **Storage:** `building_check_area` (data version, city, area key, kind,
  geometry in EPSG:4326) and one detail table per type of value. The kinds
  are `HEAT_PUMP_GROUND_SOURCE`, `HEAT_PUMP_AIR_SOURCE`, `BUILDING_TYPE`,
  `BUILDING_AGE`, `GEOTHERMAL_PERMISSION` and `HEATING_MIX`, one per source
  layer; both heat pump kinds share one detail table. Areas of different
  layers are stored separately, even if they share a key, because their
  geometries can differ. The area key is unique only within a data version
  and a kind; for DS-BER-03 it is the technical `id` of the layer (unique on
  2026-12-24). A new import replaces the whole version, so keys never have to
  be matched between versions. No keys are joined across sources; the location
  connects the facts.
- **Data versions:** `data_version` gets a data set column. At most one
  version is active per source ID and data set. The import lock, the cleanup
  of old versions and the maximum drop check use both values. The migration
  assigns the existing versions to the data set of their import.
- **Import:** the existing flow `DataVersionImport` with one import per
  service and topic: `hamburg-heat-pump-potential` (DS-HH-03),
  `berlin-buildings` (DS-BER-01, own data set next to the heat supply areas),
  `berlin-geothermal-permission` (DS-BER-03) and `hamburg-heating-mix`
  (DS-HH-01). An import with two layers fails if one of them is empty.
- **API:** `POST /api/v1/building-check/lookup` with the location and the
  city of the address in the body (ADR-0013). The city decides which facts
  the response contains; facts that do not exist for a city are left out.
  - Each fact has a status enum: a value, or `NO_INFORMATION`, for
    which the value fields are absent. This also applies if the location is
    in no area of the data set, or if the data set has no active version yet.
    The user sees the same text in all these cases. The two heat pump types
    are separate facts, so one can be missing alone.
  - A fact with a value carries its source ID, attribution text and data
    date.
  - An unknown city or an invalid location gives the problem response of
    ADR-0013. A location outside both cities cannot be recognised as such
    and gives `NO_INFORMATION` for every fact.
- **Hint:** derived in `domain.buildingcheck` by the rules of Q-013 and
  returned with the values and the rule it is based on. The sentence about
  a heat network at the address comes from the heat supply result, which the
  frontend already has, so the slices stay independent. The response fields
  of the hint are added with #108, after #107 has answered Q-013.
- **Boundaries:** the containing area, otherwise the nearest one within the
  same configured tolerance as the heat supply lookup.
- **Shared code:** `LookupLocation` and `BoundaryTolerance` move from
  `usecases.search` to `usecases.shared`, and the mapping of the request
  location from `adapters.search` to `adapters.shared`. ADR-0008 allows every
  slice to use `shared`. This is a pure refactoring: package names change,
  behaviour, API and database do not.

## Consequences

- Positive: the heat supply lookup and tiles stay as they are.
- Positive: one service has one source ID, however many data sets it provides.
- Positive: the imports follow one pattern. #102 creates the shared parts.
- Positive: a failing building check never hides the heat supply result.
- Negative: `data_version`, the import lock, the cleanup and the stores of the
  existing heat supply and address imports have to change before the first new
  import (#119).
- Negative: two requests per address, and two lookups in the database.
- Negative: every further kind of fact needs a migration and a new domain type.
- Negative: near a water protection area, the result can say that geothermal
  use can be permitted although a part of the property may be inside, because
  neighbouring areas are not shown (decision 4). The UI
  text must say that the water authority decides every case (US-305).
- Follow-up work, in this order:
  1. #119, data set column in `data_version`: migration and adaptation of the
     existing imports, without a change of their behaviour.
  2. #102, import of the heat pump potential (DS-HH-03): create
     `building_check_area`, the store and the first detail table; move the
     shared types.
  3. In any order: #103, import of the Berlin building type and age
     (DS-BER-01, own data set); #113, import of the geothermal permission
     (DS-BER-03); #110, import of the heating mix (DS-HH-01).
  4. #104, after #102 and #103: endpoint, OpenAPI contract and lookup test
     with real addresses. #111 and #114 add their facts to it.
  5. #108, after #104 and #107: rules and response fields of the hint.
