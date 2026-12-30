# Data sources

Every data source must be listed here with its license **before** it is used
in code. CRS and layer names below were taken from each service's
`GetCapabilities` response on 2026-12-12.

## DS-BER-01: Berlin heat planning WFS

| Field | Value |
|---|---|
| ID | DS-BER-01 |
| Owner | Senatsverwaltung für Mobilität, Verkehr, Klimaschutz und Umwelt Berlin (data); Senatsverwaltung für Stadtentwicklung, Bauen und Wohnen Berlin (metadata contact, geoportal) |
| URL | `https://gdi.berlin.de/services/wfs/waermeplanung` |
| Service type | OGC WFS 2.0.0 |
| License | Creative Commons Namensnennung 4.0 International Public License (cc-by/4.0), <https://creativecommons.org/licenses/by/4.0/legalcode.de> (checked 2026-12-25) |
| Attribution text | **Required:** "Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz, restliche Daten: Geoportal / Wärmeplanung"; changes to the data must be indicated |
| CRS | Default `EPSG:25833`; also offered: `EPSG:25832`, `EPSG:4258`, `EPSG:4326`, `EPSG:3857` |
| Layers used | `waermeplanung:ae_waermeversorgungsgeb_2025` (base year 2025, status quo), `waermeplanung:ad_waermeversorgungsgeb_2030`, `waermeplanung:ac_waermeversorgungsgeb_2035`, `waermeplanung:ab_waermeversorgungsgeb_2040`, `waermeplanung:aa_waermeversorgungsgeb_2045` (heat supply areas per base year; the import reads each year from its own layer, see Notes); `waermeplanung:br_gebaeudetyp` (predominant building type); `waermeplanung:bs_baualter` (predominant building age class, residential); both building layers are used by the import of the building type and age since #103 (US-302); `waermeplanung:bo_waermeerzeuger_waermepumpe` (number of decentralised heat pumps); `waermeplanung:bu_nahwaermenetz` (local heat networks) |
| Metadata | Dataset page <https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/84450c5b-5e02-4b26-8478-5afbf34ecf89>; ISO record <https://gdi.berlin.de/geonetwork/srv/ger/csw?service=CSW&request=GetRecordById&version=2.0.2&outputschema=http://www.isotc211.org/2005/gmd&elementsetname=full&id=84450c5b-5e02-4b26-8478-5afbf34ecf89> |
| Update frequency | As needed (ISO metadata `asNeeded`); publication 2026-06-15, revision 2026-07-31. Heat plan review at least every five years (§ 25 WPG). See [R-004](open-questions.md#r-004-q-004-update-frequency). |
| Notes | License and attribution text as stated in the `Fees` element of the capabilities and in the metadata record. This document listed dl-de/zero-2-0 before #130; whether the provider changed the license is not known. Granularity of the heat supply layers `aa`–`ae`: one feature per ISU5 block segment, key `schl5`, 26,397 features per layer (2026-12-12). Granularity of the building layers: one feature per RBS block, key `blocknr`, 14,079 features in `br_gebaeudetyp` (attribute `hauptgebaeudetyp`) and 16,578 in `bs_baualter` (attribute `ueberwiegendes_bj`) (both layers read completely on 2026-12-24, 23 MB and 28 MB of GML). Building import (#103): every block has a value, a valid geometry and a unique key, although the schema allows a missing value and a missing geometry; 21 blocks occur only in `br_gebaeudetyp` and 2,520 only in `bs_baualter` (2,235 of them `keine Wohngebäude`), which is normal in the source; pages are requested sorted by `blocknr`; values: [R-011](open-questions.md#r-011-q-011-and-q-013-building-check-data). Coverage has gaps; boundary handling is open, see [Q-005](open-questions.md) and [R-005](open-questions.md#r-005-q-005-berlin-granularity-and-boundaries). Content and format descriptions: <https://gdi.berlin.de/data/waermeplanung/docs/Inhaltliche_Beschreibung_Waermeplanung.pdf> and <https://gdi.berlin.de/data/waermeplanung/docs/Datenformatbeschreibung_Waermeplanung.pdf> (analysed, see [R-018](open-questions.md#r-018-q-018-berlin-attributes-and-values)). Heat supply import (#24): every base-year layer carries `wvg_2025` to `wvg_2045` (identical on 2026-12-17), but the import reads each year only from its own layer (`ae` 2025 with geometry, `ad` 2030, `ac` 2035, `ab` 2040, `aa` 2045 with `wvg_2045_diff`), so it does not depend on the layers staying identical; missing values are absent elements; pages are requested sorted by `schl5` (paging is not transaction safe); output is GML 3.2 only. Attributes and values: [R-018](open-questions.md#r-018-q-018-berlin-attributes-and-values). The service offers further layers (consumption densities, energy carriers, potentials) that are not used yet. |

## DS-HH-01: Hamburg current heat supply WFS (municipal heat planning)

| Field | Value |
|---|---|
| ID | DS-HH-01 |
| Owner | Freie und Hansestadt Hamburg; service operated by LGV Hamburg |
| URL | `https://geodienste.hamburg.de/wfs_aktuelle_waermeversorgung_kwp` |
| Service type | OGC WFS 2.0.0 / 1.1.0 |
| License | Datenlizenz Deutschland – Zero – Version 2.0 (dl-de/zero-2-0), <https://www.govdata.de/dl-de/zero-2-0> (from the `Fees` element of the capabilities) |
| Attribution text | **Voluntary:** "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft / Aktuelle Wärmeversorgung - kommunale Wärmeplanung Hamburg" (not required by the license; publisher and title of the dataset, decided by the developer on 2026-12-25, see [Q-008](open-questions.md)) |
| CRS | Default `EPSG:25832`; also offered: `EPSG:25833`, `EPSG:4326`, `EPSG:4258`, `EPSG:31467`, `EPSG:3857`, `EPSG:3044`, `EPSG:3034`, `EPSG:3035` |
| Layers used | `de.hh.up:aktuelle_waermeversorgung_kwp` (current heat supply, no area category), used by the import of the heating mix since #110 and shown since #111 (US-304); attributes `gebietseinheit` (key), `waermenetzgebundene_gebaeude`, `gebaeude_waermeversorgung_elektrisch`, `gebaeude_waermeversorgung_biogen`, `gebaeude_waermeversorgung_fossil`, `gebaeude_waermeversorgung_unbekannt`, `geom` |
| Metadata | MetaVer dataset record `d88d258f-60d4-4b6d-ae02-22448cb2cdba`, <https://metaver.de/trefferanzeige?docuuid=d88d258f-60d4-4b6d-ae02-22448cb2cdba> (checked 2026-12-25) |
| Update frequency | As needed (ISO metadata `asNeeded`); publication 2025-08-01, revision 2026-06-18. See [R-004](open-questions.md#r-004-q-004-update-frequency). |
| Notes | Shows the current state only; planned areas are in DS-HH-04. Granularity: area units `gebietseinheit` (`BG` + 5 digits), 26,150 features (2026-12-12), aggregated for data protection. Building counts per heating type are percentages. Read completely on 2026-12-25: the five shares are integers and add up to exactly 100 for 26,143 area units and are absent for the other 7, which are stored without shares; keys are unique and every feature has a geometry, whose coordinates are identical to those of DS-HH-03. The sum may differ from 100 by a configurable tolerance, which is 0.0 for now. The import requests only the listed attributes (about 55 MB of GML instead of 115 MB), so the network operator and contact data are not read. According to the [glossary of the Hamburg heat portal](https://www.hamburg.de/resource/blob/1202120/2e6d205fc48b5f7d1e87c1c74ed516b6/glossar-waermeportal-data.pdf) (section 1.3, page 5, read 2026-12-26), the data come mostly from the census 2022, and each share groups several kinds of heating, so "electric" contains heat pumps and night storage heaters. Attribute list and content of the groups: [R-009](open-questions.md#r-009-q-009-attributes-of-ds-hh-01). Output formats include GeoJSON. |

## DS-HH-02: Hamburg geothermal potential WFS (municipal heat planning)

| Field | Value |
|---|---|
| ID | DS-HH-02 |
| Owner | Freie und Hansestadt Hamburg; service operated by LGV Hamburg |
| URL | `https://geodienste.hamburg.de/wfs_geothermie_kwp` |
| Service type | OGC WFS |
| License | Datenlizenz Deutschland – Zero – Version 2.0 (dl-de/zero-2-0) |
| Attribution text | Not required by the license. Voluntary credit: see [Q-008](open-questions.md). |
| CRS | Default `EPSG:25832` |
| Layers used | None yet. Available: `de.hh.up:geothermiepotenzial_tief_mitteltief` (deep and medium-deep geothermal potential) |
| Update frequency | Unknown, see [Q-004](open-questions.md) |
| Notes | Covers deep and medium-deep geothermal potential, not near-surface geothermal. Its use in the product is open, see [Q-010](open-questions.md). |

## DS-HH-03: Hamburg heat pump potential WFS

| Field | Value |
|---|---|
| ID | DS-HH-03 |
| Owner | Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft; service operated by LGV Hamburg |
| URL | `https://geodienste.hamburg.de/wfs_waermepumpenpotenzial` |
| Service type | OGC WFS |
| License | Datenlizenz Deutschland – Namensnennung – Version 2.0 (dl-de/by-2-0), <https://www.govdata.de/dl-de/by-2-0> |
| Attribution text | **Required:** "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft" |
| CRS | Default `EPSG:25832` |
| Layers used | `de.hh.up:erdwaermepumpenpotenzial` (ground-source heat pump potential), `de.hh.up:luftwaermepumpenpotenzial` (air-source heat pump potential); both are used by the import of the heat pump potential since #102 (US-301), see [Q-011](open-questions.md) |
| Metadata | MetaVer dataset record `d4a3dd14-92ef-43ed-8f0d-7ffd2a807cae`, <https://metaver.de/trefferanzeige?docuuid=d4a3dd14-92ef-43ed-8f0d-7ffd2a807cae> (checked 2026-12-25) |
| Update frequency | Unknown, see [Q-004](open-questions.md) |
| Notes | The attribution text is confirmed by the `Fees` element of the service capabilities. Granularity: 26,150 area units per layer with the same integer key `gebietskennung` in both. `potenzial_erdwaermepumpen` and `potenzial_luftwaermepumpen` give the share of buildings in the area unit (0 to 100) that could theoretically be heated with such a heat pump; the attribute is absent for 90 (ground-source) and 66 (air-source) area units ([Q-028](open-questions.md)), which are stored without a value, never as 0. All other values are integers from 0 to 100. According to the source, a low potential does not rule out a heat pump, and the values do not replace planning by a specialist. Geometry `geom` is a GML `MultiSurface` in EPSG:25832 for every feature, identical in both layers (12 with several polygons, 145 with holes). A full `GetFeature` (GML 3.2, all attributes) is about 77 MB per layer (both layers read completely on 2026-12-24). The service declares `ImplementsResultPaging` FALSE; `GetFeature` responses carry `numberMatched="unknown"` and `numberReturned="0"`, `RESULTTYPE=hits` returns the count (checked 2026-12-23). Values: [R-011](open-questions.md#r-011-q-011-and-q-013-building-check-data). |

## DS-HH-04: Hamburg target scenario WFS (municipal heat planning)

| Field | Value |
|---|---|
| ID | DS-HH-04 |
| Owner | Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft; service operated by LGV Hamburg |
| URL | `https://geodienste.hamburg.de/wfs_zielszenario_kwp` |
| Service type | OGC WFS 2.0.0 |
| License | Datenlizenz Deutschland – Namensnennung – Version 2.0 (dl-de/by-2-0), <https://www.govdata.de/dl-de/by-2-0> |
| Attribution text | **Required:** "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft" (from the `Fees` element of the capabilities and the metadata record) |
| CRS | Default `EPSG:25832`; also offered: `EPSG:25833`, `EPSG:4326`, `EPSG:4258`, `EPSG:31467`, `EPSG:3857`, `EPSG:3044`, `EPSG:3034`, `EPSG:3035` |
| Layers used | `de.hh.up:zielszenario` (target scenario of the heat plan adopted on 2026-06-16, target year 2040), used by the import (US-102) |
| Metadata | MetaVer dataset record `a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0`, <https://metaver.de/trefferanzeige?docuuid=a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0> |
| Update frequency | As needed (ISO metadata `asNeeded`); creation 2026-06-01, revision 2026-06-15 |
| Notes | Hamburg source of US-102 and US-203, see [Q-001](open-questions.md), [R-001](open-questions.md#r-001-q-001-hamburg-target-areas) and [Q-017](open-questions.md). Same area units (`gebietseinheit`) as DS-HH-01, but 26,160 instead of 26,150 features: 26,150 keys `BG` + 5 digits and 10 keys `EBG` + 4 digits (urban development areas, without `empfehlung`); all keys unique. Geometry `geom` is a GML `MultiSurface` in EPSG:25832 for every feature (12 with several polygons, 145 with holes). Output formats include GML 3.1/3.2, GeoJSON and CSV. The service declares `ImplementsResultPaging` FALSE; `GetFeature` responses carry `numberMatched="unknown"` and `numberReturned="0"`, only `RESULTTYPE=hits` returns the count. A full `GetFeature` (GML 3.2, all attributes) is about 76 MB and took about one minute (checked 2026-12-18). Not legally binding according to the city. Cloud sessions cannot reach the service; a stored snapshot of the responses can replace it for development, see [hamburg-snapshot.md](hamburg-snapshot.md). |

## DS-BER-02: Berlin address points (RBS) WFS

| Field | Value |
|---|---|
| ID | DS-BER-02 |
| Owner | Amt für Statistik Berlin-Brandenburg (data, Regional Reference System RBS); service provider Senatsverwaltung für Stadtentwicklung, Bauen und Wohnen Berlin |
| URL | `https://gdi.berlin.de/services/wfs/adressen_rbs` |
| Service type | OGC WFS 2.0.0 |
| License | Datenlizenz Deutschland – Zero – Version 2.0 (dl-de/zero-2-0), <https://www.govdata.de/dl-de/zero-2-0> (from the `Fees` element of the capabilities) |
| Attribution text | Not required by the license. Voluntary credit: see [Q-008](open-questions.md). |
| CRS | Default `EPSG:25833`; also offered: `EPSG:25832`, `EPSG:4326`, `EPSG:3857`, `EPSG:4258` |
| Layers used | `adressen_rbs:adressen_rbs` (address points, 404,378 features on 2026-12-20), used by the import of the address index (US-201, #69) as chosen for geocoding per ADR-0003; attributes `adr_ident` (key), `strnam`, `hausnr`, `hausnrz`, `postleit`, `ot_name`, `bez_name`, `geom` (point) |
| Metadata | <https://gdi.berlin.de/geonetwork/srv/ger/csw?service=CSW&request=GetRecordById&version=2.0.2&outputschema=http://www.isotc211.org/2005/gmd&elementsetname=full&id=3754c6e2-7abe-4b2c-bd80-1772fa5d5a61> |
| Update frequency | Unknown |
| Notes | Attributes include `strnam`, `hausnr`, `hausnrz`, `postleit`, `ot_name`, `bez_name`, `str_typ`, `blk`. Also contains objects that are not buildings (attribute `str_typ`, for example waters or allotments). Output formats include JSON. |

## DS-BER-03: Berlin drilling depths and geothermal permission WFS

| Field | Value |
|---|---|
| ID | DS-BER-03 |
| Owner | Senatsverwaltung für Mobilität, Verkehr, Klimaschutz und Umwelt Berlin; metadata also name the Senatsverwaltung für Stadtentwicklung, Bauen und Wohnen Berlin |
| URL | `https://gdi.berlin.de/services/wfs/geologie_rupelton` |
| Service type | OGC WFS 2.0.0 |
| License | Datenlizenz Deutschland – Zero – Version 2.0 (dl-de/zero-2-0), <https://www.govdata.de/dl-de/zero-2-0> (from the `Fees` element of the capabilities) |
| Attribution text | **Voluntary:** "Geoportal Berlin / Bohrtiefen der oberflächennahen Geothermie und Informationen zum wasserbehördlichen Vollzug" (not required by the license; our own wording from the portal and the title of the dataset, see [Q-008](open-questions.md)) |
| CRS | Default `EPSG:25833`; also offered: `EPSG:25832`, `EPSG:4326`, `EPSG:4258`, `EPSG:3857` |
| Layers used | `geologie_rupelton:b_geologie_rupelton_fl` (information on enforcement by the water authority, 1,632 areas on 2026-12-25), used by the import of the geothermal permission since #113 (US-305); attributes `id`, `typ`, `geom` (GML `MultiSurface`) |
| Metadata | Dataset page <https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/d4edbb04-512a-4079-9b14-bf6388b23fb9>; ISO record <https://gdi.berlin.de/geonetwork/srv/ger/csw?service=CSW&request=GetRecordById&version=2.0.2&outputschema=http://www.isotc211.org/2005/gmd&elementsetname=full&id=d4edbb04-512a-4079-9b14-bf6388b23fb9> |
| Update frequency | As needed (ISO metadata `asNeeded`); creation 2025-07-01, publication 2025-11-07 |
| Notes | Title of the dataset: "Bohrtiefen der oberflächennahen Geothermie und Informationen zum wasserbehördlichen Vollzug". Geothermal use is not permitted in water protection areas; elsewhere the layer names the measures the authority asks for. Values of `typ`: [R-011](open-questions.md#r-011-q-011-and-q-013-building-check-data). The areas have their own boundaries and no block key; their key is the technical `id`. Read completely on 2026-12-25: every area has a value, a geometry and a unique `id`, although the schema allows a missing value and a missing geometry; one geometry is invalid (`id` 820, self-intersection); the areas do not overlap. According to the metadata, the water protection areas in the layer are from 2009 and the map of the top of the Rupel clay from 2016; whether the protection areas have changed since then is not known. The layer `cd_hinweise_geothermie` of DS-BER-01 answers a similar question, but per block segment and with data from 2011. Content description: <https://gdi.berlin.de/data/geologie_rupelton/docs/Inhaltliche_Beschreibung_Rupelton.pdf> |

## DS-BER-04: Berlin solar potential WFS (solar calculator)

| Field | Value |
|---|---|
| ID | DS-BER-04 |
| Owner | Senatsverwaltung für Wirtschaft, Energie und Betriebe Berlin (contact of the dataset); service operated by Senatsverwaltung für Stadtentwicklung, Bauen und Wohnen Berlin |
| URL | `https://gdi.berlin.de/services/wfs/ua_solarpotenzial_solarrechner` |
| Service type | OGC WFS 2.0.0 / 1.1.0 / 1.0.0 |
| License | Datenlizenz Deutschland – Zero – Version 2.0 (dl-de/zero-2-0), <https://www.govdata.de/dl-de/zero-2-0> (from the `Fees` element of the capabilities and the metadata record) |
| Attribution text | Not required by the license. Voluntary credit, decided by the developer on 2026-12-25: "Geoportal Berlin / Solarpotenzial - Solarrechner (Umweltatlas)" |
| CRS | Default `EPSG:25833`; also offered: `EPSG:25832`, `EPSG:4326`, `EPSG:4258`, `EPSG:3857` |
| Layers used | `ua_solarpotenzial_solarrechner:c_gebaeude` (solar potential, used by the import since #146 for US-306; one feature per building, 529,946 on 2026-12-25), attributes `id` (key), `geeignete_flaeche`, `anzahl_standardmodule`, `potenzielle_leistung`, `ist_denkmal`, `solarrechner_link`, `geom` (GML `MultiSurface`); names and types from `DescribeFeatureType`, values from the complete layer |
| Metadata | <https://gdi.berlin.de/geonetwork/srv/ger/csw?service=CSW&request=GetRecordById&version=2.0.2&outputschema=http://www.isotc211.org/2005/gmd&elementsetname=full&id=d721672d-e309-4fcf-8159-92e405637d1a> |
| Update frequency | As needed (ISO metadata `asNeeded`); creation 2025-09-17, publication 2026-02-17. The date of the calculation is not stated. |
| Notes | Title of the dataset: "Solarpotenzial - Solarrechner (Umweltatlas)". Calculated by the city from the cadastre (ALKIS) and 3D building models (LoD2); the provider states that the data do not replace an expert assessment of the building. The service states no unit for the power and the area; unit, unusable values and the assignment of addresses: [R-039](open-questions.md#r-039-q-039-solar-potential-of-berlin-buildings). The layer `d_photovoltaik_potenzial` with single roof sides (1,482,626 features) is planned for US-308 (#194), with the attributes `ausrichtung`, `neigung`, `potenzielle_leistung`, `eignung` and `verschattung_meist_anteil`; `ausrichtung` is 0 in the south and positive towards the east (found by comparison, not documented by the service); meaning and measurements: [R-042](open-questions.md#r-042-q-042-roof-sides-and-solar-yield). Content and format descriptions: <https://gdi.berlin.de/data/ua_solarpotenzial_solarrechner/docs/inhaltliche_beschreibung_solarpotenzial_solarrechner.pdf> and <https://gdi.berlin.de/data/ua_solarpotenzial_solarrechner/docs/Datenformatbeschreibung_solarpotenzial_solarrechner.pdf> |

## DS-BER-05: Berlin geothermal potential WFS

| Field | Value |
|---|---|
| ID | DS-BER-05 |
| Owner | Senatsverwaltung für Mobilität, Verkehr, Klimaschutz und Umwelt Berlin (contact of the dataset); service operated by Senatsverwaltung für Stadtentwicklung, Bauen und Wohnen Berlin |
| URL | `https://gdi.berlin.de/services/wfs/ua_geothermisches_potenzial` |
| Service type | OGC WFS 2.0.0 / 1.1.0 / 1.0.0 |
| License | Datenlizenz Deutschland – Zero – Version 2.0 (dl-de/zero-2-0), <https://www.govdata.de/dl-de/zero-2-0> (from the `Fees` element of the capabilities and the metadata record) |
| Attribution text | **Voluntary:** "Geoportal Berlin / Geothermisches Potenzial (Umweltatlas)" (not required by the license; portal and title of the dataset, as decided in [Q-008](open-questions.md)) |
| CRS | Default `EPSG:25833`; also offered: `EPSG:25832`, `EPSG:4326`, `EPSG:4258`, `EPSG:3857` |
| Layers used | `ua_geothermisches_potenzial:lb_geopot_2400100_fl` (specific heat extraction in W/m for boreholes of 100 m and 2,400 operating hours per year, 691 areas on 2026-12-25), used by the import of the ground-source yield since #144 (US-307); attributes `id`, `entzug`, `geom` (GML `MultiSurface`) |
| Metadata | Dataset page <https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/0f6b8dd9-8cf9-3d5c-8af5-a1d4911ad519>; ISO record <https://gdi.berlin.de/geonetwork/srv/ger/csw?service=CSW&request=GetRecordById&version=2.0.2&outputschema=http://www.isotc211.org/2005/gmd&elementsetname=full&id=0f6b8dd9-8cf9-3d5c-8af5-a1d4911ad519> |
| Update frequency | No update planned (ISO metadata `notPlanned`); publication 2018-10-01, revision 2026-04-15. The borehole data are from 2018. |
| Notes | Title of the dataset: "Geothermisches Potenzial (Umweltatlas)". 2,400 hours per year stand for heating with hot water; the layers for 1,800 hours (heating only) and for depths of 40, 60 and 80 m are not used. The city calculated the values for a detached house with two boreholes of 100 m each and calls the maps an orientation aid that must not be used for concrete planning ([map description](https://www.berlin.de/umweltatlas/wasser/geothermisches-potenzial/fortlaufend-aktualisiert/kartenbeschreibung/)). Values and measurements: [R-040](open-questions.md#r-040-q-040-ground-source-yield-in-berlin). The layer also has values inside water protection areas, so a value says nothing about the permission (DS-BER-03). The restriction attributes `restrikt_wsg`, `restrikt_gespanntes`, `restrikt_gwl2` and `restrikt_gwl34` are not imported, see [Q-040](open-questions.md). Read completely on 2026-12-25: every area has a geometry and a unique `id`; 21 areas have no value; the areas do not overlap; nine geometries are invalid (`id` 362, 364, 375, 377, 382, 389, 404, 410 and 713), because they contain a ring with only two different points. All but 389 and 713 consist only of such a ring, so their stored geometry is empty. |

## DS-HH-05: Hamburg house coordinates WFS (central address service)

| Field | Value |
|---|---|
| ID | DS-HH-05 |
| Owner | Statistikamt Nord and Landesbetrieb Geoinformation und Vermessung (LGV) Hamburg; service operated by LGV Hamburg |
| URL | `https://geodienste.hamburg.de/HH_WFS_DOG` |
| Service type | OGC WFS 2.0.0 / 1.1.0 |
| License | Datenlizenz Deutschland – Namensnennung – Version 2.0 (dl-de/by-2-0), <https://www.govdata.de/dl-de/by-2-0> |
| Attribution text | **Required:** "Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung" (from the `Fees` element of the capabilities) |
| CRS | Default `EPSG:25832`; also offered: `EPSG:4258`, `EPSG:4839`, `EPSG:4326`, `EPSG:8395`, `EPSG:25833`, `EPSG:3044`, `EPSG:3045` |
| Layers used | `dog:Hauskoordinaten` (house coordinates, 302,573 features on 2026-12-20; 302,550 on 2026-12-12), used by the import of the address index (US-201, #70) as chosen for geocoding per ADR-0003; attributes `hausschluessel` (key, e.g. `02;1;01;102;0102;R0530;1`), `strassenname`, `hausnummer`, `hausnummernzusatz`, `postleitzahl`, `ortsteilname` (`<name>,OT dddd`), `regierungsbezirk` (borough code 1–7) in namespace `dog`, and `iso19112:position` (point). `dog:Regierungsbezirke` (7 boroughs), read in every import run for the borough names: code `dog:regierungsbezirk` and display name `iso19112:geographicIdentifier` (e.g. `Hamburg-Mitte`, `Eimsbüttel`) |
| Metadata | MetaVer record `965FE8FF-6A47-403D-B252-C545DCC2A7E0` (linked from the capabilities), <https://metaver.de/trefferanzeige?docuuid=965FE8FF-6A47-403D-B252-C545DCC2A7E0> |
| Update frequency | Unknown |
| Notes | Features follow ISO 19112; the address is also in `iso19112:geographicIdentifier` (for example "Aalheitengraben 14, 22359 Hamburg (OT Volksdorf)"), the point in `iso19112:position` (an XML comment, then a `gml:Point` in EPSG:25832). Output formats GML 3.2.1 and 3.1.1 only. The service declares `ImplementsResultPaging` FALSE (paging is not advertised); every `GetFeature` response carries `numberMatched="unknown"` and `numberReturned="0"`, only `RESULTTYPE=hits` returns the count, so the import fetches the layer with one `GetFeature` (only the needed properties, about 425 MB extrapolated) into a temporary file and checks the parsed count against the hits count (checked 2026-12-20). The import uses the structured fields, not `geographicIdentifier`: in a sample of 30,000 features 142 (0.47 %) identifiers do not follow `<street> <nr><suffix>, <plz> Hamburg (OT <name>)`, some have no street and no postcode (e.g. "33,   Hamburg(OT Allermöhe)"), multi-word suffixes are glued to the number and one names the district "hthbruch" instead of Hausbruch, while the structured fields are complete in all these cases. `regierungsbezirk` is the borough code; its name is only in `dog:Regierungsbezirke` (`regierungsbezirksname_normalisiert` is upper case without umlauts and not usable for display). Suffixes are kept as delivered (single letters, but also `hth`, `haus 3`, `a bahnhof`); their meaning is open, see [Q-024](open-questions.md). 6 live features have `hausnummer` 0 with a suffix (e.g. Rathausmarkt "0pav.2a"); the import skips them as `INVALID`, see [Q-024](open-questions.md). The service also offers streets, postcode areas and districts. Cloud sessions cannot reach the service; a stored snapshot of the responses can replace it for development, see [hamburg-snapshot.md](hamburg-snapshot.md). |

## DS-HH-06: Hamburg solar potential WFS

| Field | Value |
|---|---|
| ID | DS-HH-06 |
| Owner | Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV) |
| URL | `https://geodienste.hamburg.de/wfs_solarpotenzialanalyse` |
| Service type | OGC WFS 2.0.0 / 1.1.0 |
| License | Datenlizenz Deutschland – Namensnennung – Version 2.0 (dl-de/by-2-0), <https://www.govdata.de/dl-de/by-2-0> (from the `Fees` element of the capabilities and the metadata record) |
| Attribution text | **Required:** "Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)" |
| CRS | Geometries delivered in `EPSG:25832` |
| Layers used | `de.hh.up:gebaeude` (solar potential, import with #159 for US-306; one polygon per feature, 384,908 on 2026-12-25), attributes `buildingid` (key), `eignung`, `power`, `pvarea`, `calcurl_pv`, `geom` (GML `Polygon`); names and types from `DescribeFeatureType`, values from the complete layer |
| Metadata | MetaVer record `57A1D605-A216-4E42-8F2D-BBCF8BF3ADA9`, <https://metaver.de/trefferanzeige?docuuid=57A1D605-A216-4E42-8F2D-BBCF8BF3ADA9> |
| Update frequency | Not stated; publication 2024-01-01, based on aerial images of spring 2022 (checked 2026-12-25) |
| Notes | Title of the dataset: "Solarpotenzialflächen Hamburg". The metadata state the power of all suitable roof sides in kWp and the suitable area in m². Values, repeated building ids and areas that contradict the power: [R-041](open-questions.md#r-041-q-041-solar-potential-of-hamburg-buildings). The service declares `ImplementsResultPaging` FALSE, so the layer is fetched with one request (about 450 MB of GML); `RESULTTYPE=hits` returns the count. The layer `de.hh.up:dachseiten` with single roof sides (872,502 on 2026-12-29) is imported for US-308 (#192), with the attributes `buildingid`, `aspect`, `slope`, `eignung`, `power`, `aufstd`, `ertkwp_k` and `ertkwp_ka` (yield without and with a mounting frame, inferred from the metadata); meaning and measurements: [R-042](open-questions.md#r-042-q-042-roof-sides-and-solar-yield). |

## DS-MAP-01: OpenStreetMap base map (Protomaps basemap)

| Field | Value |
|---|---|
| ID | DS-MAP-01 |
| Status | In use as the base map of the web app (US-205, #76), as decided in [ADR-0006](adr/0006-base-map-and-vector-tiles.md) |
| Owner | OpenStreetMap contributors (data); Protomaps (tileset build, styles, fonts and sprites) |
| URL | Daily builds (version 4) at `https://maps.protomaps.com/builds`, see <https://docs.protomaps.com/basemaps/downloads>; an extract is self-hosted on our own server. Fallback: own build from a Geofabrik extract (ODbL 1.0) with the Planetiler-based Protomaps profile. Fonts and sprites: <https://github.com/protomaps/basemaps-assets> |
| Service type | PMTiles file (vector tiles), served by our own reverse proxy |
| License | Tiles: Open Database License (ODbL), distributed as a "Produced Work" of OpenStreetMap; included Natural Earth data public domain; Daylight Landcover layer CC BY 4.0 (not displayed). Styles: CC0. Code: BSD-3-Clause. Fonts: SIL Open Font License. Sprites: MIT (from `tangrams/icons`, keep the notice). |
| Attribution text | **Required:** "© OpenStreetMap" visible in a corner of the map, with "OpenStreetMap" linked to <https://www.openstreetmap.org/copyright> ([OSMF attribution guideline](https://osmfoundation.org/wiki/Licence/Attribution_Guidelines)). Shown on the map as "© OpenStreetMap" with this link, always visible. Optional: credit Protomaps (requested, not required; not shown). |
| CRS | EPSG:3857 (Web Mercator tiles) |
| Layers used | `earth`, `landuse`, `roads`, `water`, `buildings`, `boundaries`, `places` (Protomaps flavour `light`); `landcover` and `pois` (points of interest) are not displayed. Extract of the build `20261222` (OSM data of 2026-12-22 04:00 UTC), see [basemap.md](basemap.md) |
| Metadata | <https://github.com/protomaps/basemaps>, [LICENSE_DATA.md](https://github.com/protomaps/basemaps/blob/main/LICENSE_DATA.md) |
| Update frequency | Daily builds upstream; we update our extract as needed |
| Notes | Licenses verified on 2026-12-12 against the Protomaps documentation and repositories and the OSMF licence FAQ (issue #10). The OSMF FAQ says a tile service built from OSM data is "likely" a Produced Work; no share-alike applies as long as the data are not extracted and redistributed as a database. |

## Rules

- A new source is only added to this file together with its license.
- Attribution obligations from a license must appear in the UI (see US-502).
- A used source also needs an entry in
  `frontend/src/sourcesPage/sourceGroups.ts`, so that the sources page lists
  it; a test compares the page with this file.
- The license of every source is checked again before each release.
