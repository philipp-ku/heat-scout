# ADR-0006: Base map and vector tile delivery

- **Status:** Proposed
- **Date:** 2026-12-12
- **Deciders:** Philipp
- **Related:** US-205, US-502, NFR-001, NFR-006, ADR-0002, ADR-0003, ADR-0004, ADR-0005

## Context

US-205 shows the searched location and the surrounding heat supply areas
on an interactive map with a legend, a base year switch for Berlin and
visible attributions. ADR-0002 chose MapLibre GL JS for the frontend and
left two decisions open:

1. **Base map:** where the background map (streets, buildings, labels)
   comes from.
2. **Heat supply layers:** how about 26,000 polygons per city (Berlin with
   five base years, ADR-0004) get to the browser.

Constraints:

- Privacy: ADR-0003 keeps the typed address inside our infrastructure.
  Tile requests reveal the map area the user looks at, which is close to
  the searched address, plus the user's IP address. The Google Fonts
  judgment of LG München I (20 January 2022, 3 O 17493/20) held that
  passing a visitor's IP address to a third party (Google) when loading
  web fonts without consent was unlawful and not covered by legitimate
  interest ([summary by IHK](https://www.ihk.de/bergische/recht-und-steuern/wettbewerbsrecht/google-fonts-5646176)).
  Whether this applies to map tiles from other providers was not
  researched; this ADR is not a legal assessment. The safest design sends
  no request to a third party on page load, including fonts (glyphs) and
  icons (sprites) of the map style.
- Cost: side project without revenue (ADR-0002).
- License: the base map attribution must be shown (NFR-006, US-502), and
  every source must be in [data-sources.md](../data-sources.md).
- Coverage: Berlin and Hamburg now, more German cities later.
- Operations: one EU VM with Docker Compose (ADR-0002).
- Data change a few times a year (R-004), so heat layer tiles can be
  cached for a long time.

License and attribution facts below were checked on 2026-12-12 against the
primary sources (Protomaps documentation and repositories, OSM Foundation
licence FAQ and attribution guideline, basemap.de pages and terms of use,
Geofabrik download pages); the results are recorded in issue #10. Prices
of commercial providers (option 5) come from third-party summaries.

## Decision drivers

1. No third-party request on page load (privacy, NFR-001).
2. Low fixed and variable cost.
3. Clear license and attribution, compatible with a commercial product
   (lead revenue).
4. Little to operate for one developer; few additional services.
5. Good-looking map for Germany with house-level detail around an
   address.
6. Heat layers: fast at about 26,000 polygons per city, base year switch
   without reloading, testable in the Java stack.

## Considered options

### Base map

1. **Self-hosted Protomaps basemap (PMTiles extract of OpenStreetMap)**
2. **Self-hosted copy of basemap.de Web Vektor (BKG)**
3. **basemap.de Web Vektor, used directly from the BKG servers**
4. **OpenFreeMap public instance**
5. **Commercial tile API (MapTiler Cloud as example)**
6. **OpenStreetMap standard tile server (`tile.openstreetmap.org`)**
7. **Self-built OSM tiles from a Geofabrik extract with Planetiler**

### Heat supply layers

- **A. Vector tiles from PostGIS via a Spring Boot endpoint (`ST_AsMVT`)**
- **B. Vector tiles from PostGIS via Martin**
- **C. Pre-generated PMTiles, built at import**
- **D. GeoJSON from the API for the visible area**

### Option 1: self-hosted Protomaps basemap

Protomaps publishes daily builds (version 4 channel at
`maps.protomaps.com/builds`, with BLAKE3 hashes) of an OpenStreetMap
basemap as a single PMTiles file, "distributed as an Open Database License
Produced Work (OpenStreetMap attribution required)", about 120 GB for the
planet at zoom 0 to 15. A region is cut out with `pmtiles extract`,
optionally with a lower `--maxzoom`; each zoom level roughly doubles the
size. Hotlinking is discouraged; the tileset should be copied to your own
storage ([Protomaps downloads](https://docs.protomaps.com/basemaps/downloads)).

Licenses ([protomaps/basemaps README](https://github.com/protomaps/basemaps),
[LICENSE_DATA.md](https://github.com/protomaps/basemaps/blob/main/LICENSE_DATA.md),
[protomaps/basemaps-assets](https://github.com/protomaps/basemaps-assets)):

- Tilesets: ODbL Produced Work of OpenStreetMap; web maps "must visibly
  attribute © OpenStreetMap" in a corner of the map. The OSM Foundation
  states that a tile service built from OSM data is "likely" a Produced
  Work ([OSMF licence FAQ](https://osmfoundation.org/wiki/Licence/Licence_and_Legal_FAQ)),
  so no share-alike obligation applies to the map as long as we do not
  extract and redistribute the data as a database.
- Further data in the tiles: Natural Earth (public domain, no credit
  needed), OSM water and land polygons (ODbL, covered by the OSM credit),
  and Daylight Landcover, which is CC BY 4.0 and needs credit only when the
  `landcover` layer is displayed.
- Styles: CC0; code: BSD-3-Clause. Protomaps asks (not requires) for a
  credit when the styles are used unmodified and asks that forks or
  commercial services based on modified styles use a different name.
- Glyphs (fonts): SIL Open Font License; sprites: derived from MIT-licensed
  `tangrams/icons`, whose copyright notice must be kept with copies. Both
  can be downloaded from `basemaps-assets` and served from our host.

A PMTiles file is served as a static file with HTTP range requests; the
`pmtiles` JavaScript library adds a protocol to MapLibre, so no tile server
is needed.

- Pro: no third-party request at runtime; tiles, glyphs and sprites come
  from our own host.
- Pro: no cost besides storage and traffic on our VM; no API key, no
  account.
- Pro: one file per update; extracts for more cities are a command-line
  step.
- Pro: commercial use allowed under ODbL with attribution; licenses of
  data, style, fonts and icons verified.
- Con: OSM data, not official data; quality in Berlin and Hamburg is
  generally good but not verified for this ADR.
- Con: we update the file ourselves (for example a few times a year);
  the extract size for Germany or for two city regions is not known yet.
- Con: style and label language must be configured by us.

### Option 2: self-hosted copy of basemap.de Web Vektor

basemap.de Web Vektor is the official German base map of the federal and
state surveying authorities, updated monthly, with official house numbers
and 3D buildings ([product page](https://basemap.de/produkte-und-dienste/web-vektor/)).

Terms of use ([PDF](https://sgx.geodatenzentrum.de/web_public/gdz/lizenz/deu/nutzungsbedingungen_basemapde.pdf),
read on 2026-12-12): the data are protected by copyright and provided free
of charge under CC BY 4.0; they may be shared, reproduced and adapted with
attribution. dl-de/by-2-0 can be used instead if CC BY 4.0 does not fit.
Every public display needs a clearly visible source note and, for
adaptations, a note of changes. The required source note is "© GeoBasis-DE /
BKG (year of last data retrieval) CC BY 4.0", with "BKG" linked to
<https://www.bkg.bund.de> and "CC BY 4.0" linked to
<https://creativecommons.org/licenses/by/4.0/>. The service's own style
uses "© (year) basemap.de / BKG | Datenquellen: © GeoBasis-DE".

basemap.de documents how to serve a local copy of the tiles, styles,
fonts and sprites from your own web server
([Web Vektor Hosting](https://basemap.de/produkte-und-dienste/web_vektor_hosting/)),
but it starts from "if you have a local copy". No official download of the
tile archive was found: the product page lists only the online tile URLs,
and the basemap.de open data download offers the underlying Basis-DLM as
GeoPackage, not as tiles. The license allows copying, so a copy could be
fetched from the online service, but how to do this without overloading
the BKG service (or whether the BKG provides a copy on request) is open.

- Pro: official data from the same public sector family as the heat and
  address data; designed for Germany; free.
- Pro: no third-party request at runtime, like option 1.
- Pro: a documented self-hosting path exists.
- Con: Germany only; a later expansion abroad would need another source.
- Con: no official way to obtain and update the copy (monthly) was found;
  needs a request to the BKG or our own fetch job (open point).
- Con: a note of changes is needed if we restyle the map.
- Con: a folder of tiles instead of one file; repackaging into PMTiles or
  MBTiles is our work.

### Option 3: basemap.de directly from the BKG servers

Tiles, styles and fonts are served from `sgx.geodatenzentrum.de`, with no
access restrictions listed in the metadata.

- Pro: zero effort and cost; official data; always current.
- Con: every map view sends the user's IP address and viewed area to a
  third party (a federal authority in Germany). Lower risk than a US
  provider, but it is still a transfer that the privacy notice must cover
  and that conflicts with driver 1.
- Con: no SLA found; availability depends on the BKG.

### Option 4: OpenFreeMap public instance

Free public instance with OSM data, "no limits on the number of map views
or requests", no registration, no API keys and no cookies; attribution to
OpenMapTiles and OpenStreetMap is required. Funded by donations and
sponsors, with no stated SLA. Self-hosting is offered with a deploy
script for a dedicated Ubuntu server
([OpenFreeMap README](https://github.com/hyperknot/openfreemap),
[openfreemap.org](https://openfreemap.org)).

- Pro: zero cost and setup; good OpenMapTiles styles.
- Con: third-party request on every map view (driver 1).
- Con: no guarantee; the operator "aims" to cover costs through donations.
- Con: self-hosting needs a whole server, more than a static file.

### Option 5: commercial tile API (MapTiler Cloud)

According to third-party summaries from late 2026, the free plan is for
testing and non-commercial use only and shows a MapTiler logo; the
cheapest commercial plan (Flex) costs about USD 30 per month with about
25,000 map sessions, plus overage
([Softwr review](https://www.softwr.com/software/maptiler),
[agentdeals summary](https://agentdeals.dev/vendor/maptiler-com)). The
official pricing page could not be checked.

- Pro: polished styles, satellite imagery, support, an SLA on paid plans.
- Con: third-party request with an API key on every map view; needs a
  data processing agreement and a privacy notice entry.
- Con: fixed monthly cost from the first commercial user; cost grows with
  traffic.

### Option 6: OpenStreetMap standard tile server

- Con: the OSM Foundation's tile servers have limited capacity, no SLA,
  and access can be blocked without notice; commercial services are
  advised to use an alternative or run their own
  ([OSM wiki: tile usage policy](https://wiki.openstreetmap.org/wiki/Tile_usage_policy)).
  Raster tiles only. Third-party request on every view. Not an option for
  a product.

### Option 7: self-built OSM tiles from a Geofabrik extract

Geofabrik offers daily OSM extracts under ODbL 1.0, for example
`berlin-latest.osm.pbf` (95.8 MB) and `hamburg-latest.osm.pbf` (51.9 MB) on
2026-12-12 ([Berlin](https://download.geofabrik.de/europe/germany/berlin.html),
[Hamburg](https://download.geofabrik.de/europe/germany/hamburg.html)).
Planetiler (Apache 2.0) turns such an extract into a PMTiles file
([planetiler README](https://github.com/onthegomap/planetiler)). The
Protomaps basemap build itself is a Planetiler profile in Java 21 (Maven
build in `protomaps/basemaps/tiles`), so the same tiles and styles as in
option 1 can be built from a Geofabrik extract. With the default
OpenMapTiles profile instead, maps must also credit OpenMapTiles (design
under CC BY 4.0).

- Pro: no dependency on Protomaps build hosting; only ODbL data from
  OpenStreetMap.
- Pro: Java tool, fits the stack; could run in the import process
  (ADR-0008).
- Pro: same client side as option 1 (PMTiles, same styles).
- Con: a build step and tool to maintain; needs memory and time on each
  update (not measured).

### Option A: Spring Boot endpoint with `ST_AsMVT`

An adapter in the backend answers `/tiles/heat-areas/{z}/{x}/{y}.mvt` with
one SQL query (`ST_AsMVTGeom` and `ST_AsMVT`, transforming from EPSG:4326
to EPSG:3857 as in ADR-0005). Each feature carries the domain category per
statement (for Berlin one property per base year), so MapLibre switches
the base year with a style expression and does not reload tiles. The URL
contains the import version, so tiles can be cached for a long time and
change when new data is imported.

- Pro: no extra service; fits the Java stack, Clean Architecture
  (adapter) and Testcontainers tests.
- Pro: always consistent with the database; nothing to rebuild.
- Pro: category mapping and properties are under our control and tested.
- Con: tile SQL and caching headers are our code.
- Con: database load per uncached tile (small at this data size).

### Option B: Martin

Martin (MapLibre project, current release line 2.x as of December 2026,
[releases](https://github.com/maplibre/martin/releases)) serves vector
tiles from PostGIS tables or functions, and also PMTiles, fonts, sprites
and styles from one instance.

- Pro: very fast, little code; could also serve the base map, glyphs and
  sprites.
- Con: one more service in Docker Compose to run and update.
- Con: tile content is defined by SQL views or functions outside the Java
  code base, so it is harder to cover with the existing test setup.

### Option C: pre-generated PMTiles

The import job writes a PMTiles file per city (for example with
Planetiler, a Java library, or Tippecanoe, a C++ tool), served statically
like the base map.

- Pro: no database load and no tile code at runtime; trivial caching.
- Con: an extra build step and tool in the import; the file must be
  rebuilt and swapped atomically after each import.
- Con: tools optimise geometries for display (simplification, dropping
  small features), which must be configured so no area disappears at
  relevant zoom levels.

### Option D: GeoJSON for the visible area

- Pro: simplest to build.
- Con: at low zoom thousands of polygons with full geometry are sent;
  slow on mobile. Fine for the single result area of US-202, not for the
  area map.

## Decision

Proposed:

- **Base map: option 1, a self-hosted Protomaps PMTiles extract** for
  the regions of Berlin and Hamburg (later Germany), served as a static
  file by our reverse proxy, with self-hosted glyphs, sprites and style.
  No request leaves our infrastructure when the map loads.
- **Heat supply layers: option A, a Spring Boot tile endpoint with
  PostGIS `ST_AsMVT`**, versioned by import and cached.
- **Option 7 is the fallback** if the Protomaps builds stop being
  available or suitable: same tiles and styles, built by us from a
  Geofabrik extract.
- **Option 2 (self-hosted basemap.de) stays the preferred alternative for
  official data.** Its license allows a local copy; it can replace option
  1 in a new ADR once there is a clean way to obtain and update the copy.
  The heat layers do not change.
- Option C (pre-generated PMTiles for the heat layers) and option B
  (Martin) are fallbacks if option A turns out too slow; the trigger is
  measured in the US-205 tickets (proposed: uncached tile responses above
  500 ms at the 95th percentile on the production VM).

Reasons: option 1 is self-hostable as a single file, free, licensed for
commercial use with one short attribution, verified against the primary
sources, and needs no tile server. Caveat: "no share-alike" rests on our
tile service being a Produced Work, which the OSMF licence FAQ calls
"likely", not certain; Protomaps distributes the tiles as a Produced
Work. Option A keeps the heat layers inside
the tested Java code base without adding a service.

## Consequences

- Positive: no third-party requests from the map; the privacy notice does
  not need a map provider.
- Positive: no running cost besides VM storage and traffic; no account or
  API key.
- Positive: one static file for the base map, one endpoint for the heat
  layers.
- Negative: we update the base map ourselves and own its style
  (including German labels and the colours the heat categories need to
  stand out).
- Negative: traffic for base map tiles is served by our VM; the VM size
  and traffic allowance must account for it (hosting decision).
- Follow-up work:
  - Add the base map as DS-MAP-01 to `data-sources.md` (done in this pull
    request as "proposed") and show "© OpenStreetMap" in a corner of the
    map, with "OpenStreetMap" linked to
    <https://www.openstreetmap.org/copyright> (US-502). This follows the
    [OSMF attribution guideline](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines):
    attribution must be to "OpenStreetMap", make clear that the data are
    under the ODbL (the link does this), and "© OpenStreetMap" is an
    accepted form. It must be visible without interaction; collapsing it
    is allowed only on map interaction or after five seconds, with the
    licence information still findable.
  - Do not display the Protomaps `landcover` layer, or add its CC BY 4.0
    credit if we do. Keep the MIT notice of the sprites and the OFL text
    of the fonts with the self-hosted assets.
  - US-205 tickets: produce and measure the extract (size, zoom levels),
    self-host glyphs and sprites, write the tile endpoint with tests
    (tile for a known area contains the expected categories; empty tile
    outside the cities; cache headers change with the import version),
    and a browser test that the page loads no resource from another
    origin. US-201/US-202 tickets get a mandatory near-edge lookup test
    (ADR-0005).
  - Reverse proxy and tile endpoint logs must not keep IP addresses or
    tile coordinates longer than needed, because tile requests to our own
    host still reveal the viewed area (NFR-001, NFR-002).
  - A later ADR may supersede only one part of this ADR (base map or heat
    layer delivery); the other part then stays in force.
  - Open points, tracked in issue #10 and recorded as `Q-xxx` once PR #8
    has merged:
    - basemap.de: whether the BKG provides a copy of the Web Vektor tiles
      for self-hosting, or how a copy may be fetched from the service, and
      its size (only relevant if we switch to option 2).
    - Legal check whether option 3 (BKG servers) would be acceptable
      without consent, in case self-hosting turns out too costly.
