# Recorded Berlin address WFS responses

Real responses of `https://gdi.berlin.de/services/wfs/adressen_rbs`
(GeoServer, WFS 2.0.0, GML 3.2, DS-BER-02), recorded on 2026-12-20 through
`GetFeature` requests. License of the data: Datenlizenz Deutschland –
Zero 2.0 (dl-de/zero-2-0), see `docs/data-sources.md`.

The content is unchanged except for line endings: the service sends CRLF,
the files use LF.

| File | Request |
| --- | --- |
| `addresses-first-page.xml` | `TYPENAMES=adressen_rbs:adressen_rbs&PROPERTYNAME=adr_ident,strnam,hausnr,hausnrz,postleit,ot_name,bez_name,geom&SORTBY=adr_ident ASC&COUNT=2&STARTINDEX=0` (Werderstraße 20 without `hausnrz` element and Werderstraße 20 A, 13587 Hakenfelde, Spandau; `numberMatched="404378"`) |
| `address-rathausstrasse-15.xml` | `TYPENAMES=adressen_rbs:adressen_rbs&PROPERTYNAME=adr_ident,strnam,hausnr,hausnrz,postleit,ot_name,bez_name,geom&RESOURCEID=adressen_rbs.0000144008` (Rathausstraße 15, 10178 Mitte, Mitte; the Rotes Rathaus) |

A missing house number suffix is an absent `hausnrz` element, not an empty
one.
