# Recorded Berlin WFS responses

Real responses of `https://gdi.berlin.de/services/wfs/waermeplanung`
(GeoServer, WFS 2.0.0, GML 3.2), recorded on 2026-12-17 through
`GetFeature` requests. License of the data: Datenlizenz Deutschland –
Zero 2.0 (dl-de/zero-2-0), see `docs/data-sources.md`.

The content is unchanged except for line endings: the service sends CRLF,
the files use LF.

| File | Request |
| --- | --- |
| `ae-three-areas.xml` | `RESOURCEID=ae_waermeversorgungsgeb_2025.{0100980021000400,0100988021000000,0100990071000000}` (existing network, no values, planned extension) |
| `ae-multipart-with-holes.xml` | `RESOURCEID=ae_waermeversorgungsgeb_2025.1901686051000500` (the only area with several polygons and holes) |
| `aa-three-areas.xml` | `TYPENAMES=waermeplanung:aa_waermeversorgungsgeb_2045&PROPERTYNAME=schl5,wvg_2045_diff` with the same three keys as `ae-three-areas.xml` |
| `aa-page-with-next.xml` | `TYPENAMES=waermeplanung:aa_waermeversorgungsgeb_2045&PROPERTYNAME=schl5,wvg_2045_diff&SORTBY=schl5 ASC&COUNT=2&STARTINDEX=2` (paging attributes `next`, `previous`, `numberMatched`) |
| `exception-report-unknown-type.xml` | `TYPENAMES=waermeplanung:does_not_exist` (HTTP 400) |
