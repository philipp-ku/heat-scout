# Recorded Berlin geothermal permission layer

Real features of `https://gdi.berlin.de/services/wfs/geologie_rupelton`
(GeoServer, WFS 2.0.0, GML 3.2), recorded on 2026-12-25 through a `GetFeature`
request. License of the data: dl-de/zero-2-0, see `docs/data-sources.md`.

The file is the complete response of a request for six areas
(`CQL_FILTER=id IN (7,416,604,862,1314,1443)`, `PROPERTYNAME=id,typ,geom`,
`SORTBY=id ASC`), unchanged except for line endings (LF). The areas were chosen
because they are small and together have all five values of `typ`.

| Area (`id`) | `typ` | Geometry |
| --- | --- | --- |
| 7 | geologische Begleitung sowie automatisierte Überwachung und Dokumentation der Abdichtung aller Bohrungen erforderlich | one polygon |
| 416 | geologische Begleitung mindestens der ersten Bohrung des Vorhabens erforderlich | one polygon |
| 604 | Erdwärmenutzung nicht zulässig (Wasserschutzgebiete) | one polygon |
| 862 | Gewässer | one polygon |
| 1314 | Gewässer | polygon with a hole |
| 1443 | kein weiteres Handlungserfordernis | one polygon |
