# Recorded Berlin building layers

Real features of `https://gdi.berlin.de/services/wfs/waermeplanung`
(GeoServer, WFS 2.0.0, GML 3.2), recorded on 2026-12-24 through `GetFeature`
requests. License of the data: Datenlizenz Deutschland – Zero 2.0
(dl-de/zero-2-0), see `docs/data-sources.md`.

Each file holds three members of the complete response of its layer. The
members are unchanged except for line endings (LF). `numberMatched` and
`numberReturned` are set to 3; the bounding box and the time stamp of the
collection are those of the complete response.

| File | Layer | Blocks |
| --- | --- | --- |
| `br_gebaeudetyp-three-blocks.xml` | `waermeplanung:br_gebaeudetyp` | 005643 (one polygon), 051090 (polygon with a hole), 103611 (two polygons) |
| `bs_baualter-three-blocks.xml` | `waermeplanung:bs_baualter` | 005643 (one polygon), 048039 (one polygon), 188630 (two polygons) |
