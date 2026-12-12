# Data sources

Every data source must be listed here with its license **before** it is used
in code. CRS and layer names below were taken from each service's
`GetCapabilities` response on 2026-12-12.

## DS-BER-01: Berlin heat planning WFS

| Field | Value |
|---|---|
| ID | DS-BER-01 |
| Owner | Senatsverwaltung für Stadtentwicklung, Bauen und Wohnen Berlin |
| URL | `https://gdi.berlin.de/services/wfs/waermeplanung` |
| Service type | OGC WFS 2.0.0 |
| License | Datenlizenz Deutschland – Zero – Version 2.0 (dl-de/zero-2-0), https://www.govdata.de/dl-de/zero-2-0 |
| Attribution text | Not required by the license. Voluntary credit: see [Q-008](open-questions.md). |
| CRS | Default `EPSG:25833`; also offered: `EPSG:25832`, `EPSG:4258`, `EPSG:4326`, `EPSG:3857` |
| Layers used | `waermeplanung:ae_waermeversorgungsgeb_2025` (base year 2025, status quo), `waermeplanung:ad_waermeversorgungsgeb_2030`, `waermeplanung:ac_waermeversorgungsgeb_2035`, `waermeplanung:ab_waermeversorgungsgeb_2040`, `waermeplanung:aa_waermeversorgungsgeb_2045` (heat supply areas per base year); `waermeplanung:br_gebaeudetyp` (predominant building type); `waermeplanung:bs_baualter` (predominant building age class, residential); `waermeplanung:bo_waermeerzeuger_waermepumpe` (number of decentralised heat pumps); `waermeplanung:bu_nahwaermenetz` (local heat networks) |
| Update frequency | Unknown, see [Q-004](open-questions.md) |
| Notes | Granularity is assumed to be the block segment (*Teilbaublock*), to be confirmed, see [Q-005](open-questions.md). The service offers further layers (consumption densities, energy carriers, potentials) that are not used yet. |

## DS-HH-01: Hamburg current heat supply WFS (municipal heat planning)

| Field | Value |
|---|---|
| ID | DS-HH-01 |
| Owner | Freie und Hansestadt Hamburg; service operated by LGV Hamburg |
| URL | `https://geodienste.hamburg.de/wfs_aktuelle_waermeversorgung_kwp` |
| Service type | OGC WFS 2.0.0 / 1.1.0 |
| License | Datenlizenz Deutschland – Zero – Version 2.0 (dl-de/zero-2-0) |
| Attribution text | Not required by the license. Voluntary credit: see [Q-008](open-questions.md). |
| CRS | Default `EPSG:25832`; also offered: `EPSG:25833`, `EPSG:4326`, `EPSG:4258`, `EPSG:31467`, `EPSG:3857`, `EPSG:3044`, `EPSG:3034`, `EPSG:3035` |
| Layers used | `de.hh.up:aktuelle_waermeversorgung_kwp` (current heat supply) |
| Update frequency | Unknown, see [Q-004](open-questions.md) |
| Notes | Shows the current state only. Whether planned target areas are available is open, see [Q-001](open-questions.md). Attributes and granularity not yet checked, see [Q-009](open-questions.md). Output formats include GeoJSON. |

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
| License | Datenlizenz Deutschland – Namensnennung – Version 2.0 (dl-de/by-2-0) |
| Attribution text | **Required:** "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft" |
| CRS | Default `EPSG:25832` |
| Layers used | `de.hh.up:erdwaermepumpenpotenzial` (ground-source heat pump potential), `de.hh.up:luftwaermepumpenpotenzial` (air-source heat pump potential); which ones are shown is open, see [Q-011](open-questions.md) |
| Update frequency | Unknown, see [Q-004](open-questions.md) |
| Notes | The attribution text is confirmed by the `Fees` element of the service capabilities. |

## Rules

- A new source is only added to this file together with its license.
- Attribution obligations from a license must appear in the UI (see US-502).
- The license of every source is checked again before each release.
