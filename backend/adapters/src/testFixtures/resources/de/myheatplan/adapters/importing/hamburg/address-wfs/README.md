# Recorded Hamburg address WFS responses

Real responses of `https://geodienste.hamburg.de/HH_WFS_DOG` (deegree,
WFS 2.0.0, GML 3.2, DS-HH-05), recorded on 2026-12-21. License of the data:
Datenlizenz Deutschland – Namensnennung 2.0 (dl-de/by-2-0), attribution
"Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung",
see `docs/data-sources.md`.

The content is unchanged. The service sends LF line endings. In `GetFeature`
responses it sets `numberMatched="unknown"` and `numberReturned="0"` (see
the XML comment in the files); only `RESULTTYPE=hits` returns the count.

All requests use `SERVICE=WFS&VERSION=2.0.0&REQUEST=GetFeature`. The address
requests use `TYPENAMES=dog:Hauskoordinaten` and
`PROPERTYNAME=iso19112:position,dog:hausschluessel,dog:strassenname,dog:hausnummer,dog:hausnummernzusatz,dog:postleitzahl,dog:ortsteilname,dog:regierungsbezirk`.
The service still sends `iso19112:geographicIdentifier` and
`iso19112:locationType` in every feature. A missing house number suffix is
an absent `dog:hausnummernzusatz` element.

| File | Further parameters |
| --- | --- |
| `addresses-rathausmarkt.xml` | `FILTER` `dog:strassenname` = `Rathausmarkt`: 13 features of 20095 Hamburg-Altstadt, among them Rathausmarkt 1 (`02;1;01;102;0102;R0530;1`), Rathausmarkt 1 with suffix `a bahnhof`, and two features with `dog:hausnummer` `0` (suffixes `pav.2a`, `pav.4`; 6 such features in the whole layer on 2026-12-21) |
| `address-abbestrasse-44-hth.xml` | `FILTER` `dog:hausnummernzusatz` = `hth`, `COUNT=1` (Abbestraße 44 `hth`, 22765 Ottensen, Bezirk 2; 626 features with `hth` in the whole layer) |
| `address-gazellenkamp-74-a.xml` | `FILTER` `dog:hausnummernzusatz` = `a` and `dog:regierungsbezirk` = `3`, `COUNT=1` (Gazellenkamp 74 a, 22529 Lokstedt, Bezirk 3) |
| `addresses-hausbruch-irregular-identifier.xml` | `FILTER` `iso19112:geographicIdentifier` like `*(OT hthbruch)*`, `COUNT=2`: the identifier names "hthbruch", `dog:ortsteilname` says `Hausbruch,OT 0714` |
| `address-allermoeher-deich-33-identifier-without-street.xml` | `FILTER` `iso19112:geographicIdentifier` like `*,   Hamburg(OT*`, `COUNT=1`: identifier `" 33,   Hamburg(OT Allermöhe)"` without street and postcode, the structured fields say Allermöher Deich 33, 21037 |
| `hits.xml` | `RESULTTYPE=hits` without filter (`numberMatched="302573"`) |
| `boroughs.xml` | `TYPENAMES=dog:Regierungsbezirke&PROPERTYNAME=iso19112:geographicIdentifier,dog:regierungsbezirk`: the 7 Bezirke; the service ignores `PROPERTYNAME` for this layer and sends all attributes |
| `borough-hits.xml` | `TYPENAMES=dog:Regierungsbezirke&PROPERTYNAME=iso19112:geographicIdentifier,dog:regierungsbezirk&RESULTTYPE=hits` (`numberMatched="7"`) |
