# Recorded Berlin ground-source yield layer

Real features of `https://gdi.berlin.de/services/wfs/ua_geothermisches_potenzial`
(GeoServer, WFS 2.0.0, GML 3.2), recorded on 2026-12-25 through `GetFeature`
requests. License of the data: dl-de/zero-2-0, see `docs/data-sources.md`.

`lb_geopot_2400100_fl-six-areas.xml` is the complete response of a request for
six areas (`CQL_FILTER=id IN (5,27,93,128,375,689)`,
`PROPERTYNAME=id,entzug,geom`, `SORTBY=id ASC`), unchanged except for line
endings (LF). The areas were chosen because they are small and together have
every class of `entzug` that occurs in the layer.

| Area (`id`) | `entzug` | Geometry |
| --- | --- | --- |
| 5 | > 30 - 35 | one polygon |
| 27 | > 35 - 40 | one polygon |
| 93 | ≤ 25 | one polygon |
| 128 | > 25 - 30 | polygon with a hole |
| 375 | > 30 - 35 | invalid: its only ring has just two distinct points |
| 689 | no element | one polygon |

`lb_geopot_2400100_fl-water-without-geometry.xml` is the complete response of a
request for the only area with the value `Gewässer`
(`CQL_FILTER=id IN (711)`, `PROPERTYNAME=id,entzug`), unchanged except for line
endings (LF). The geometry was not requested, because it has 506 polygons and
the response would be about 1.1 MB; the tests add the geometry of area 5.

The classes `> 40 - 45` and `> 45` do not occur in this layer, so the tests
derive areas with them from area 5.

Nine areas of the layer are invalid. In seven of them (362, 364, 375, 377, 382,
404 and 410) the only ring has just two distinct points, so nothing is left of
them after the repair. The areas 389 and 713 have such rings next to many valid
polygons and are too large to be recorded.
