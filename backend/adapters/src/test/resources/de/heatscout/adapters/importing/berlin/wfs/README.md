# Recorded Berlin WFS responses

Real responses of `https://gdi.berlin.de/services/wfs/waermeplanung`
(GeoServer, WFS 2.0.0, GML 3.2), recorded on 2026-12-17 and 2026-12-18 through
`GetFeature` requests. License of the data: Datenlizenz Deutschland –
Zero 2.0 (dl-de/zero-2-0), see `docs/data-sources.md`.

The content is unchanged except for line endings: the service sends CRLF,
the files use LF.

| File | Request |
| --- | --- |
| `ae-three-areas.xml` | `RESOURCEID=ae_waermeversorgungsgeb_2025.{0100980021000400,0100988021000000,0100990071000000}` (existing network, no values, planned extension) |
| `ae-multipart-with-holes.xml` | `RESOURCEID=ae_waermeversorgungsgeb_2025.1901686051000500` (the only area with several polygons and holes) |
| `ad-three-areas.xml` | `TYPENAMES=waermeplanung:ad_waermeversorgungsgeb_2030&PROPERTYNAME=schl5,wvg_2030` with the same three keys as `ae-three-areas.xml` (2026-12-18) |
| `ac-three-areas.xml` | `TYPENAMES=waermeplanung:ac_waermeversorgungsgeb_2035&PROPERTYNAME=schl5,wvg_2035`, same keys (2026-12-18) |
| `ab-three-areas.xml` | `TYPENAMES=waermeplanung:ab_waermeversorgungsgeb_2040&PROPERTYNAME=schl5,wvg_2040`, same keys (2026-12-18) |
| `aa-three-areas.xml` | `TYPENAMES=waermeplanung:aa_waermeversorgungsgeb_2045&PROPERTYNAME=schl5,wvg_2045,wvg_2045_diff`, same keys (2026-12-18) |
| `aa-page-with-next.xml` | `TYPENAMES=waermeplanung:aa_waermeversorgungsgeb_2045&PROPERTYNAME=schl5,wvg_2045_diff&SORTBY=schl5 ASC&COUNT=2&STARTINDEX=2` (paging attributes `next`, `previous`, `numberMatched`) |
| `exception-report-unknown-type.xml` | `TYPENAMES=waermeplanung:does_not_exist` (HTTP 400) |
