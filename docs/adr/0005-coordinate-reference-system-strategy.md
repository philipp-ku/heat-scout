# ADR-0005: Coordinate reference system strategy

- **Status:** Accepted
- **Date:** 2026-12-12
- **Deciders:** Philipp
- **Related:** US-104, US-101, US-102, US-201, US-202, US-205, Q-005, ADR-0002, ADR-0003, ADR-0004, ADR-0006

## Context

All sources deliver geometries in projected ETRS89 coordinate systems with
metres as unit (default CRS from the capabilities, see
[data-sources.md](../data-sources.md)):

| Source | Content | Default CRS |
|---|---|---|
| DS-BER-01 | Berlin heat supply areas | EPSG:25833 (ETRS89 / UTM zone 33N) |
| DS-BER-02 | Berlin address points | EPSG:25833 |
| DS-HH-01, DS-HH-04 | Hamburg heat supply areas | EPSG:25832 (ETRS89 / UTM zone 32N) |
| DS-HH-05 | Hamburg address points | EPSG:25832 |

The services also offer other CRS on request, among them EPSG:4326 and, for
Berlin, EPSG:3857.

Consumers of the geometries:

- **Lookup (US-202):** point-in-polygon of a geocoded address point
  (ADR-0003) against the heat supply areas (ADR-0004). Both come from the
  same official sources in the same ETRS89 frame.
- **Map (US-205):** MapLibre GL JS works in longitude/latitude (EPSG:4326)
  for GeoJSON and in Web Mercator (EPSG:3857) for vector tiles
  (ADR-0006).
- **API:** GeoJSON (RFC 7946) uses longitude/latitude.
- **Later:** distance to an area boundary (Q-005), areas in m², more
  cities in other UTM zones.

US-104 already asks for one common CRS (EPSG:4326). This ADR confirms or
corrects that and decides *where* the transformation happens. It is a
cross-cutting decision (CLAUDE.md: coordinate reference systems).

### Facts that matter for precision

- ETRS89 and WGS 84 differ by less than about one metre. EPSG's standard
  transformation "ETRS89 to WGS 84 (1)" (EPSG:1149) is a null
  transformation with an accuracy of about 1 m
  ([epsg.io/3035-1149](https://epsg.io/3035-1149)). PROJ (used by PostGIS)
  and GeoTools both apply it by default. In practice "EPSG:4326" in our
  database means ETRS89 longitude/latitude. This is fine as long as all of
  our own geometries go through the same transformation, because the
  point-in-polygon test compares our data with our data.
- The transformation from UTM to longitude/latitude is exact to well below
  a millimetre; the remaining question is how polygon edges between
  vertices are interpreted. PostGIS `geometry` treats edges as straight
  lines in the stored CRS. For block segments of a few hundred metres the
  difference between a straight edge in UTM and in longitude/latitude is
  far below the positional accuracy of the source data (not measured yet;
  checked in the US-104 ticket).
- A double in degrees resolves about 0.01 mm. No coordinate rounding is
  needed or wanted at storage time. Vector tiles quantise geometries for
  display only (ADR-0006).
- GeoTools follows the EPSG database for EPSG:4326, which defines the axis
  order latitude, longitude. Code must force longitude first or check the
  axis order, or coordinates are swapped silently
  ([GeoTools axis order guide](https://docs.geotools.org/latest/userguide/library/referencing/order.html)).
  PostGIS always uses x = longitude, y = latitude.

## Decision drivers

1. Correct point-in-polygon results; address points and areas must be in
   the same CRS and go through the same transformation.
2. One table and one spatial index for all cities (ADR-0004 has one
   model for all cities).
3. Direct use in the map and API without per-request reprojection of the
   whole dataset.
4. Simple to test in the TDD process (US-104 criterion 3: reference point
   within a tolerance).
5. Extensible to cities in other UTM zones.
6. Few moving parts and no hidden axis-order bugs.

## Considered options

Storage CRS:

1. **Store everything in EPSG:4326**, transformed once at import.
2. **Store in the native CRS of each source** (25833 for Berlin, 25832 for
   Hamburg) and transform at query or tile time.
3. **Store everything in one metric CRS** (EPSG:25832 for all of Germany,
   as used by the BKG for nationwide products).
4. **Store in EPSG:3857**, the CRS of the map tiles.

Where the transformation happens (for options 1, 3 and 4):

- **A. PostGIS `ST_Transform` when writing** (the import adapter inserts
  the source geometry with its source SRID and PostGIS transforms it).
- **B. GeoTools in the Java import adapter** before writing.
- **C. Ask the WFS for the target CRS** (`srsName=EPSG:4326`) and do no
  transformation ourselves.

### Option 1: EPSG:4326 for everything

- Pro: matches US-104, GeoJSON and MapLibre directly; the API returns
  stored coordinates without transformation.
- Pro: one geometry column with a fixed SRID for all cities; any future
  city fits regardless of its UTM zone.
- Pro: metric questions remain easy with the `geography` type (for
  example `ST_DWithin(a::geography, b::geography, 10)` for "within 10 m of
  a boundary", Q-005) or with an on-the-fly `ST_Transform` to UTM.
- Con: `geometry` functions that measure (`ST_Area`, `ST_Distance`) return
  degrees; code must use `geography` or transform for metric results. A
  test should guard this.
- Con: vector tiles need `ST_Transform` to EPSG:3857 per tile request
  (cheap for about 26,000 polygons per city with a spatial index; can be
  replaced by a derived column if profiling shows a need).

### Option 2: native CRS per source

- Pro: no transformation of the source data at all; metric functions work
  directly.
- Con: one geometry column cannot hold two SRIDs with a constraint; it
  needs one table per CRS or an unconstrained column, which breaks
  driver 2 and makes queries city-specific.
- Con: every map and API request transforms; city logic leaks into
  queries.

### Option 3: one metric CRS (EPSG:25832) for everything

- Pro: metres everywhere; one SRID; a common choice for Germany-wide
  data.
- Con: Berlin lies outside zone 32 (6° E to 12° E), so it has a larger, if
  small, scale distortion. Cities outside Germany or far east would need
  another decision later.
- Con: map and API still need a transformation for every response.

### Option 4: EPSG:3857 for everything

- Pro: no transformation for tiles.
- Con: strong scale distortion (about factor 1.6 at Berlin's latitude),
  not suitable for metric work; GeoJSON and the API need longitude/latitude
  anyway.

### Transformation A: PostGIS `ST_Transform` on write

- Pro: PROJ handles the transformation with x = longitude; no axis-order
  trap.
- Pro: one SQL expression in the persistence adapter, for example
  `ST_Transform(ST_SetSRID(ST_GeomFromWKB(?), :sourceSrid), 4326)`.
- Pro: tested with Testcontainers and a PostGIS image, which ADR-0002
  already plans for adapter tests.
- Con: the transformation is not unit-testable without a database; it is
  covered by integration tests only.

### Transformation B: GeoTools in the import adapter

- Pro: unit-testable without a database.
- Con: needs the GeoTools EPSG database module and explicit
  longitude-first handling; a missed setting swaps coordinates without an
  error.
- Con: a second transformation implementation next to PostGIS, which is
  still used for tiles and metric queries.

### Transformation C: let the WFS transform

- Pro: no transformation code at all.
- Con: we depend on each server's implementation and its axis order for
  EPSG:4326 in WFS 2.0, which varies by server and request syntax.
- Con: address points and areas from different servers could be
  transformed differently; not under our control or test.

## Decision

Proposed: **Option 1 with transformation A.** The developer chose
EPSG:4326 as the unified CRS (decision input from Philipp on 2026-12-12);
this ADR records that choice and how it is implemented.

- All geometries (heat supply areas and address points) are stored in
  PostGIS as `geometry` with SRID 4326 (longitude, latitude).
- The import requests each WFS in its default CRS (25833 or 25832) and
  keeps the source SRID with the parsed geometry. The persistence adapter
  writes it with `ST_Transform(…, 4326)`. GeoTools is used to read GML, not
  to transform.
- The source CRS is recorded per imported dataset in the source metadata
  (E1), so the transformation is traceable.
- Point-in-polygon uses `ST_Covers(area, point)`, so a point exactly on a
  boundary counts as inside; what to show when several areas or none
  match stays open in Q-005.
- Metric calculations use `geography` or an explicit `ST_Transform` to a
  UTM zone; they never use `geometry` measurements in SRID 4326.
- Vector tiles transform to EPSG:3857 at tile generation (ADR-0006). A
  stored 3857 column is added only if profiling shows a need.
- The source geometry in its native CRS is not stored; provenance is kept
  by the source ID, the source area key (ADR-0004) and the recorded source
  CRS. This step is one-way: the only way back to the native geometries
  is a re-import from the source. If a later story needs exact
  metric work on the original geometries, a native-CRS column can be added
  then.
- The domain does not know about CRS or geometries (ADR-0004); all of
  this lives in the adapters.

Reasons: one SRID for all cities keeps queries and the model city-neutral,
the map and API get their coordinates without transformation, and the only
transformation runs in PostGIS with a predictable axis order. Because
address points and areas pass through the same transformation, the
lookup compares like with like, and the about 1 m difference between
ETRS89 and WGS 84 does not affect it.

## Consequences

- Positive: US-104 stays as written (EPSG:4326).
- Positive: one transformation path, covered by integration tests.
- Positive: new cities in other UTM zones only need their source SRID.
- Negative: transformation tests need a PostGIS container.
- Negative: developers must remember that metric functions need
  `geography`; a test for the boundary distance (Q-005) will guard this.
- Negative: stored coordinates are ETRS89-based. Data from a source in
  true WGS 84 (for example GPS positions, if ever needed) could be offset
  by up to about a metre.
- Follow-up work:
  - US-104 ticket: define the tolerance for criterion 3 (proposed: 1 cm
    against reference values computed independently with PROJ `cs2cs`
    for one point per city). This test guards the projection and the
    axis order, not the datum: PROJ and `cs2cs` apply the same null
    ETRS89 to WGS 84 transformation. Add a test that a Berlin and a Hamburg
    geometry are stored with SRID 4326 and valid (`ST_IsValid`; repair
    with `ST_MakeValid` only if the import finds invalid geometries, and
    report them).
  - US-201 and US-202 tickets: import the address points the same way,
    so that lookup tests use transformed data on both sides, and include
    a point a few metres from an area edge to check the straight-edge
    assumption above.
