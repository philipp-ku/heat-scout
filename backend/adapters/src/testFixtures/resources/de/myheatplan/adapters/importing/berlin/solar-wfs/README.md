# Recorded Berlin solar potential

Real features of
`https://gdi.berlin.de/services/wfs/ua_solarpotenzial_solarrechner`
(GeoServer, WFS 2.0.0, GML 3.2), recorded on 2026-12-25 through `GetFeature`
requests with `PROPERTYNAME`. License of the data: dl-de/zero-2-0, see
`docs/data-sources.md` (DS-BER-04).

The file holds three members of different responses of the layer
`ua_solarpotenzial_solarrechner:c_gebaeude`. The members are unchanged except
for line endings (LF). `numberMatched` and `numberReturned` are set to 3 and
the `next` link is removed; the bounding box and the time stamp of the
collection are those of one of the responses.

| File | Buildings |
| --- | --- |
| `c_gebaeude-three-buildings.xml` | 1 (100 modules), 187 (0 modules, area 6.0), 16271 (-1 module, power -0.4, monument) |
