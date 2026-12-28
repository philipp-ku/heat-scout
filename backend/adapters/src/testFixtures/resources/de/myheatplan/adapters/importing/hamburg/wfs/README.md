# Recorded Hamburg WFS responses

Real responses of `https://geodienste.hamburg.de/wfs_zielszenario_kwp`
(WFS 2.0.0, GML 3.2, layer `de.hh.up:zielszenario`), recorded on 2026-12-18.
License of the data: Datenlizenz Deutschland – Namensnennung 2.0
(dl-de/by-2-0), attribution "Freie und Hansestadt Hamburg, Behörde für Umwelt,
Klima, Energie und Agrarwirtschaft", see `docs/data-sources.md` (DS-HH-04).

The content is unchanged. The service sends LF line endings. In `GetFeature`
responses it sets `numberMatched="unknown"` and `numberReturned="0"`
(see the XML comment in the files); only `RESULTTYPE=hits` returns the count.

All requests use `SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature`.

| File | Request |
| --- | --- |
| `target-one-area-per-value.xml` | `RESOURCEID=DE.HH.UP_ZIELSZENARIO_{52433,63927,55267,72740,75947,52770,52874,78480}`: one area for each of the seven `empfehlung` values and `EBG0010`, which has no `empfehlung` element |
| `target-multipart.xml` | `RESOURCEID=DE.HH.UP_ZIELSZENARIO_67538` (`BG19686`, two polygons) |
| `target-with-hole.xml` | `RESOURCEID=DE.HH.UP_ZIELSZENARIO_70856` (polygon with an interior ring) |
| `target-invalid-ring.xml` | `RESOURCEID=DE.HH.UP_ZIELSZENARIO_54663` (`BG06543`, ring self-intersection according to JTS `IsValidOp`, one of 34 such areas; recorded 2026-12-18) |
| `hits.xml` | `TYPENAMES=de.hh.up:zielszenario&RESULTTYPE=hits` (`numberMatched="26160"`) |
| `exception-report-unknown-type.xml` | `TYPENAMES=de.hh.up:does_not_exist` (HTTP 400) |
