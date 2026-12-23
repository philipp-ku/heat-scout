# Self-hosted base map

The web app shows a base map from OpenStreetMap data (DS-MAP-01 in
[data-sources.md](data-sources.md)) and serves all of its files itself, as
decided in [ADR-0006](adr/0006-base-map-and-vector-tiles.md). The files are
in `frontend/public/basemap/`:

| Path | Content | In git |
|---|---|---|
| `tiles.pmtiles` | Vector tiles, extract of a Protomaps build | No, created by `scripts/build-basemap.sh` |
| `fonts/` | Glyphs of the map labels | Yes |
| `sprites/` | Icons of the map style `light` | Yes |

Without `tiles.pmtiles` the map stays empty; the address search still works.

## Create the tile file

```bash
./scripts/build-basemap.sh            # the pinned build 20261222
./scripts/build-basemap.sh YYYYMMDD   # another build
```

The script needs Docker and Bash 4 or later. It runs
`protomaps/go-pmtiles:v1.31.2` in these steps:

1. **Overview:** zoom levels 0–9 of the whole map area
   (5.5–18.0 / 50.5–55.6, longitude / latitude).
2. **Cities:** zoom levels 10–15 of the two rectangles in
   `basemap/region.geojson`: Berlin (13.0–13.85 / 52.3–52.72) and Hamburg
   (9.65–10.4 / 53.35–53.8).
3. **Merge** both extracts into one file and **verify** it.
4. Move the file to `frontend/public/basemap/tiles.pmtiles` and print its
   build, size and SHA-256.

If a step fails, the script exits with 1 and an existing tile file stays
untouched.

The overview extract exists because users can zoom out until the map shows both
cities and the land between them. An extract of only the two city rectangles
leaves holes there. The overview fills them at low zoom levels; from zoom
level 10 on, the map has tiles only around the two cities.

## Measured sizes

Measured on 2026-12-23 with the build `20261222` (tileset version 4.15.2, OSM
data of 2026-12-22 04:00 UTC) and `go-pmtiles` 1.31.2.

The recipe above creates a file of **207,525,262 bytes** (198 MiB) with zoom
levels 0–15.

Extracts compared before the decision, without the overview:

| Area | Zoom levels | Size |
|---|---|---|
| Two city rectangles | 0–13 | 33 MB |
| Two city rectangles | 0–14 | 68 MB |
| Two city rectangles | 0–15 (maximum of the build) | 169 MB |
| One rectangle around both cities (dry run) | 0–15 | 538 MB |
| Rectangle around Germany (dry run) | 0–15 | 7.4 GB |

Zoom level 15 is included because house outlines need the high zoom levels.
MapLibre enlarges these tiles for closer views.

## Update the tiles

1. Choose a build from <https://maps.protomaps.com/builds>.
2. Run `./scripts/build-basemap.sh YYYYMMDD` with its date.
3. Start the web app and check both cities at low and high zoom levels.
4. Set the date as `DEFAULT_BUILD` in `scripts/build-basemap.sh` and as
   `PINNED_BUILD` in `scripts/test/build-basemap.bats`.
5. Update the build and the size in this file, and the build in the entry
   DS-MAP-01 of [data-sources.md](data-sources.md).

If the pinned build is no longer offered upstream, the script fails and asks
for a newer date.

## Fonts and sprites

Both come from
[protomaps/basemaps-assets](https://github.com/protomaps/basemaps-assets).

- **Glyphs:** Noto Sans Regular, Medium and Italic, each with the ranges
  0–255, 256–511, 512–767, 768–1023, 1024–1279, 7680–7935 and 8192–8447.
  They cover Latin, Greek and Cyrillic letters and general punctuation.
  Labels in other scripts, for example country names at low zoom levels,
  need further ranges.
- **Sprites:** `light` for normal and high-resolution (`@2x`) screens.

The license files must stay next to the published files:

| File | License |
|---|---|
| `fonts/OFL.txt` | SIL Open Font License 1.1, The Noto Project Authors |
| `sprites/LICENSE.md` | MIT, Copyright (c) 2017 Mapzen, from [tangrams/icons](https://github.com/tangrams/icons) |
