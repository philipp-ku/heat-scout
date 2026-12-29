# Open questions

Anything unclear is recorded here instead of being assumed. IDs are never
reused. Status is `open`, `partly answered` or `answered`.

| ID | Question | Context | Owner | Status | Answer |
|---|---|---|---|---|---|
| Q-001 | Does Hamburg provide the target areas of its heat plan (planned network expansion) as a WFS? | DS-HH-01 only shows the current heat supply. Needed for US-203. | developer | answered | Yes. Hamburg publishes the target scenario of its heat plan (adopted by the Senate on 2026-06-16) as WFS `wfs_zielszenario_kwp`, layer `de.hh.up:zielszenario`, with network expansion categories "from 2026", "from 2030" and "from 2035". License dl-de/by-2-0 (attribution required). Recorded as DS-HH-04. Details: [R-001](#r-001-q-001-hamburg-target-areas). |
| Q-002 | Which tech stack (frontend, backend, hosting)? | Required ADRs (see CLAUDE.md). Decided in [ADR-0002](adr/0002-tech-stack-for-the-prototype.md). | developer | answered | Java/Spring Boot backend (GeoTools, Hibernate Spatial/JTS), TypeScript frontend with React, Vite and MapLibre GL JS, PostgreSQL/PostGIS, Docker containers on one EU VM (provider open). See [ADR-0002](adr/0002-tech-stack-for-the-prototype.md). |
| Q-003 | Which geocoding service (license, cost, GDPR)? | Needed for US-201. A new external service must be added to data-sources.md first. Decided in [ADR-0003](adr/0003-geocoding-with-official-address-data.md). | developer | answered | Own address index in PostGIS built from the official address data DS-BER-02 (Berlin, dl-de/zero-2-0) and DS-HH-05 (Hamburg, dl-de/by-2-0, attribution required); no external geocoding service. See [ADR-0003](adr/0003-geocoding-with-official-address-data.md). |
| Q-004 | How often are the heat plan data in Berlin and Hamburg updated? | Needed for US-106 and NFR-011. Not stated in the service capabilities. | developer | answered | No fixed schedule. All checked datasets declare maintenance frequency `asNeeded` in their ISO metadata. Legal minimum: the heat plan must be reviewed at least every five years (§ 25 WPG). Hamburg states that heat network data are updated at least once a year. Latest revisions: Berlin 2026-07-31, Hamburg 2026-06-15/18. Details: [R-004](#r-004-q-004-update-frequency). |
| Q-005 | What exactly is the granularity of the Berlin areas (block segment?) and what do we show for addresses on area boundaries? | DS-BER-01; affects US-202. | developer | answered | Facts: one feature per ISU5 block segment (`schl5`, 16 digits, 26,397 features in each of the five layers). Coverage is not gap-free; overlaps were not observed. Decision (2026-12-13): options 1, 3 and 4 combined. Use the area that contains the address point; if a neighbouring area with a different category lies within a tolerance, show both with a boundary hint; if no area contains the point, use the nearest area within the tolerance with a hint; otherwise report that no information is available. Option 2 (building footprint) must stay easy to add later. Details: [R-005](#r-005-q-005-berlin-granularity-and-boundaries). |
| Q-006 | What are the legal requirements for forwarding leads to installers (consent, contract)? | US-401, US-402, NFR-001. | developer | open | |
| Q-007 | How do we map the different area categories of Berlin and Hamburg to a common model? | US-103. Decided in [ADR-0004](adr/0004-unified-heat-supply-area-model.md). | developer | answered | Outlook statements: each area has one or more statements with a domain category, an optional qualifier and an optional expected period. Berlin yields one statement per base year, Hamburg one target statement (2040). Mapping tables per source are in [ADR-0004](adr/0004-unified-heat-supply-area-model.md). |
| Q-008 | Do we credit sources under dl-de/zero-2-0 in the UI voluntarily, and with which text? | dl-de/zero-2-0 does not require attribution. Affected sources: DS-BER-02, DS-BER-03, DS-BER-05, DS-HH-01, DS-HH-02. DS-BER-01 is no longer one of them: it is under CC BY 4.0, which requires attribution (#130). Affects US-502 and the README. | developer | answered | Yes, for sources whose values are shown (decided by the developer on 2026-12-25, #113), because otherwise the note under a result names only the license. Text: "Geoportal Berlin / (title of the dataset)", stored with the data version. First source: DS-BER-03. Sources whose values are not shown, such as the address points (DS-BER-02), get no credit. For Hamburg sources the text is the publisher and the title of the dataset (decided by the developer on 2026-12-25, #110); first Hamburg source: DS-HH-01. |
| Q-009 | Which attributes and which spatial granularity does the Hamburg layer `aktuelle_waermeversorgung_kwp` have? | DS-HH-01. Only GetCapabilities was checked; DescribeFeatureType and sample features still need to be analysed. Needed for US-102 and US-103. | developer | answered | 23 attributes per area unit (`gebietseinheit`, IDs `BG#####`, 26,150 features): five building shares by heat supply type, heat network operator and contact, result of the suitability check, links and styling fields. Geometry MultiPolygon. Details: [R-009](#r-009-q-009-attributes-of-ds-hh-01). |
| Q-010 | Do we use DS-HH-02 (deep and medium-deep geothermal potential) in the prototype, and for which story? | The layer describes deep geothermal potential, which is relevant for heat networks rather than for single buildings. No story uses it yet. | developer | open | |
| Q-011 | Which Hamburg heat pump potential layers do we show: ground-source, air-source or both? | DS-HH-03 offers `erdwaermepumpenpotenzial` and `luftwaermepumpenpotenzial`. US-301. | developer | answered | Both, decided by the developer on 2026-12-23 (#100). The air-source share is 100 % in most area units, so it hardly tells locations apart on its own. Details: [R-011](#r-011-q-011-and-q-013-building-check-data). |
| Q-012 | Is 2 seconds the right target for the address search result, and how is it measured (percentile, network conditions)? | NFR-003. | developer | open | |
| Q-013 | Which rules define the simple heat pump suitability hint, and which data feed it in Berlin, where no heat pump potential layer is listed? | US-303, #107. Available data: [R-011](#r-011-q-011-and-q-013-building-check-data). | developer | answered | Berlin: a level from the predominant building type and age of the block (DS-BER-01). Hamburg: no level, only the two shares of US-301. The table, the reasons and their basis are in [R-013](#r-013-q-013-rules-of-the-heat-pump-hint). Decided by the developer on 2026-12-23 (Berlin) and 2026-12-25 (Hamburg). |
| Q-014 | Where do the installers for the referral come from (own partner network, existing directory, utilities)? | US-401; affects the business model. | developer | open | |
| Q-015 | Who is the legal operator named in the imprint (private person, company)? | US-503, NFR-007. | developer | open | |
| Q-016 | How long are contact requests (address and personal data) retained, and who deletes them? | NFR-001, US-402; GDPR storage limitation. | developer | open | |
| Q-017 | Do we use DS-HH-04 (Hamburg target scenario) for US-203, and how do we map its categories to the time steps of Berlin? | Hamburg gives a start year per area ("from 2026/2030/2035") while Berlin gives a state per base year (2025 to 2045). DS-HH-04 is dl-de/by-2-0, so attribution is required (US-502). Related to Q-007. | developer | answered | Yes. DS-HH-04 is the Hamburg source of US-102 and US-203, because DS-HH-01 has no area category (R-009). The mapping is decided in [ADR-0004](adr/0004-unified-heat-supply-area-model.md): one statement of kind `TARGET` with reference year 2040 per area; "ab 2026/2030/2035" becomes an expected period with only a start. No values are derived for the Berlin base years; US-203 shows the target statement and notes the uncovered periods (criterion 2). Decided by the developer on 2026-12-18 (#49). |
| Q-018 | What do the Berlin documents "Inhaltliche Beschreibung" and "Datenformatbeschreibung" say about the area categories, the block segment geometry and updates? | Linked from the DS-BER-01 metadata record; both PDFs could not be read during the research for Q-005. | developer | answered | Both PDFs were read on 2026-12-17 and the service was checked against them. The format description lists the attributes of every layer with their meaning (e.g. `wvg_2045_diff` "differentiated display of the heat supply area"), but no value lists. The content description defines the categories (existing network, development perspective per period, decentralised supply, two review area types with their criteria). It says nothing about "bis 2030", the two "no demand" values, the values of `wvg_2045_diff` or updates, so Q-019 and Q-020 stay open. Details: [R-018](#r-018-q-018-berlin-attributes-and-values). |
| Q-019 | What is the difference between the Berlin values "Wärmenetzgebiet - Erschließungsperspektive bis 2030" and "… zwischen 2025 und 2030"? | DS-BER-01. Both appear from `wvg_2030` on (828 and 502 block segments). In `wvg_2045_diff` all "bis 2030" segments are district heating extensions, while "zwischen 2025 und 2030" also contains 51 new heat networks. Affects the expected period in ADR-0004. Not answered by the PDFs of Q-018 ([R-018](#r-018-q-018-berlin-attributes-and-values)). | developer | open | |
| Q-020 | What is the difference between the Berlin values "Gebiet ohne berechneten Wärmebedarf" and "Gebiet ohne relevanten Wärmeverbrauch"? | DS-BER-01. ADR-0004 maps both to `NO_RELEVANT_HEAT_DEMAND`; if they differ for the user (for example non-built land vs. buildings with very low demand), they need separate texts or categories. Not answered by the PDFs of Q-018 ([R-018](#r-018-q-018-berlin-attributes-and-values)). | developer | open | |
| Q-021 | Does the BKG provide a copy of the basemap.de Web Vektor tiles for self-hosting, or how may a copy be fetched from the online service without overloading it, and how large is it? | CC BY 4.0 allows copying; basemap.de documents serving a local copy but offers no tile archive download. Only relevant if we switch from Protomaps to basemap.de (ADR-0006 option 2). Research: #10. | developer | open | |
| Q-022 | Would using basemap.de directly from the BKG servers (no self-hosting) be lawful without user consent? | ADR-0006 option 3. The Google Fonts judgment of LG München I (3 O 17493/20) concerned fonts from Google; its applicability to map tiles from a German federal authority was not assessed. Needs a legal assessment, only if self-hosting turns out too costly. Research: #10. | developer | open | |
| Q-023 | How does the app tell an address outside Berlin and Hamburg (US-204) from an address that is not found (US-201)? | The address index of ADR-0003 only holds addresses of Berlin and Hamburg, so both cases return no match; ADR-0003 assumed that "not in the index" means "outside", which a typo breaks. Options: (1) postcode check against the postcodes in the index plus a coverage hint on "not found", (2) one combined message without detection, (3) a nationwide municipality or postcode dataset as a new data source. | developer | answered | Option 1, decided by the developer on 2026-12-20 (#67). An input whose postcode does not occur in the address index gets the "only Berlin and Hamburg are covered" message; every other unresolved input gets "address not found" with the same coverage hint. The covered postcodes are derived from the address index. Inputs with another city name but no postcode are treated as "not found". |
| Q-024 | What do the Hamburg house number suffix `hth`, the values `A` and `B` of `qualitaet`, and house number `0` with suffixes such as `pav.2a` mean in `dog:Hauskoordinaten`? | DS-HH-05, #70. None of them is documented in the service or its metadata. In a sample of 30,000 features (2026-12-20) `hth` occurs alone and in combinations (`a hth 1`), `qualitaet` is `A` for 28,143 and `B` for 1,857 features, and the live layer has 6 features with `hausnummer` 0 (e.g. Rathausmarkt "0pav.2a"). The import keeps every suffix as delivered, does not store `qualitaet` and skips features with house number 0 as `INVALID`; how the search matches multi-word suffixes is part of #71. | developer | open | |
| Q-025 | What does an existing heat network mean in the heat plans of Berlin and Hamburg: district heating only, or also local heat networks? | DS-BER-01, DS-HH-04, #97. The summary at the address names the kinds of network. | developer | answered | Berlin: district heating only; local heat networks are a separate layer. Hamburg: every heat network that is larger than a building network, including local and low-temperature networks. Details: [R-025](#r-025-q-025-meaning-of-an-existing-heat-network). |
| Q-026 | Should MyHeatPlan show the existing Berlin local heat networks of the layer `waermeplanung:bu_nahwaermenetz`? | DS-BER-01. 216 of its 634 block segments are not "Wärmenetzgebiet - Bestand" (210 review areas, 6 without relevant heat demand), so MyHeatPlan does not tell users there that a local network already exists ([R-025](#r-025-q-025-meaning-of-an-existing-heat-network)). | developer | open | |
| Q-027 | What separates `MFH` from `GMH` in the Berlin building types, and what does `Unbekannt` mean? | DS-BER-01, layer `br_gebaeudetyp`, US-302. The content description names apartment building (MFH) and large apartment building (GMH) without a boundary and does not mention `Unbekannt` (1,615 of 14,079 blocks). Affects the texts and the hint of US-303. | developer | open | |
| Q-028 | Why do some Hamburg area units have no heat pump potential, and which date do the data of DS-HH-03 describe? | US-301. 90 area units have no ground-source value and 66 have no air-source value (2026-12-23). The service explains neither the gaps nor the reference date. Until this is answered, a missing value is shown as "no information". | developer | open | |
| Q-029 | Is there an open data source that shows where geothermal use is permitted in Hamburg? | US-305 covers Berlin only (DS-BER-03). Not researched yet. | developer | open | |
| Q-030 | Does the decision helper name one kind of heating as the best for the house, or does it compare two or three suitable options? | US-602. The developer's idea of 2026-12-23 is an assessment of which kind of heating is best. Proposal by Claude: a comparison with reasons, open points and a next step, because the app gives orientation only (US-501) and a single recommendation may increase the liability risk. The liability question has not been checked legally. | developer | open | |
| Q-031 | Which questions does the decision helper ask, and which heating options does it assess? | US-601, US-602. First proposal by Claude, from general knowledge without a source: building type and year, living area, annual consumption, today's heating and its age, state of renovation, radiators or underfloor heating, space for an outdoor unit. The options are not collected yet; the data so far cover heat networks and heat pumps. | developer | open | |
| Q-032 | Which rules lead from the answers to the assessment, on which sources are they based, and who reviews them? | US-602, US-603. Would extend the rules of the heat pump hint (Q-013). Proposal by Claude: a review by an energy consultant before publication. The rules also have to respect the law in force at that time: according to web search results of 2026-12-23, a reform (Gebäudemodernisierungsgesetz) replaced the 65 % renewable energy rule for new heating systems in July 2026; the legal text was not read. | developer | open | |
| Q-033 | Are the answers of the decision helper stored? | US-604, US-605, NFR-001. Proposal by Claude: no, unless the user sends them with a contact request and gives consent. | developer | open | |
| Q-034 | Does the decision helper cover costs and funding, and who keeps the figures up to date? | US-602. Prices and funding change often and need a maintained source. Proposal by Claude: start without costs. A cost calculator with real prices is out of scope for the prototype (vision). | developer | open | |
| Q-035 | Does the product keep the name HeatScout, and is the name free to use? | US-701. Neither trademark registers (DPMA, EUIPO) nor domains have been checked; one web search on 2026-12-24 found no product of this name, which is no proof. Proposal by Claude: keep the name if the check finds no conflict. | developer | answered | No. Decided by the developer on 2026-12-28: the product is called MyHeatPlan. The domain `myheatplan.de` is registered; a search in DPMAregister found no entry for the name itself. The check has limits, and a lawyer has not checked the name. See [brand.md](brand.md#name). |
| Q-036 | What does HeatScout promise, what is its claim, and which character does the brand have? | US-701. Proposal by Claude: a neutral, calm and approachable guide that makes heat plans easy to understand; it must not look like a city authority or like a seller of heating systems. | developer | answered | Decided by the developer on 2026-12-28: a calm guide with the claim "District heating or heat pump? The heat plan at a glance." The promise is orientation, not advice. See [brand.md](brand.md#claim). |
| Q-037 | Who designs the logo, and which symbol does it use? | US-702. Options: drafts by Claude as SVG, a designer, or both in turn. Proposal by Claude: start with three drafts as SVG and decide then whether a designer refines one; ideas for the symbol are a map pin with warmth, a compass and a heat pipe as a route. | developer | answered | Decided by the developer on 2026-12-28: a draft by Claude, an M with two gables and a smaller orange H. See [brand.md](brand.md#logo). |
| Q-038 | Which brand colours and typeface does HeatScout use, may the colours of the map categories change, and is there a dark mode? | US-703. Today the controls are blue, the typeface is the system font and the map categories have their own colours (#77). Proposal by Claude: keep the map colours, choose a brand colour that differs from them, use an openly licensed typeface hosted by HeatScout, and leave out dark mode for the prototype. | developer | answered | Decided by the developer on 2026-12-28: brand blue `#174a8c`, orange `#ff9b63` only in the logo, typeface Source Sans 3, unchanged map colours, and a light appearance only for the prototype. See [brand.md](brand.md#colours). |
| Q-039 | In which unit does DS-BER-04 give the solar power, and how does an address find its building? | US-306, #141. Neither the schema nor the descriptions state a unit. An address point is not always inside a building. | developer | partly answered | Unit: kWp, inferred and not stated by the provider. Building: only if the address point is inside exactly one building, decided by the developer on 2026-12-25 in [ADR-0016](adr/0016-facts-of-a-single-building.md). See [R-039](#r-039-q-039-solar-potential-of-berlin-buildings). |
| Q-040 | What does the restriction for areas with artesian groundwater in DS-BER-05 (`restrikt_gespanntes`) mean for a permit? | US-307, #142. The schema describes the attribute as a restriction of geothermal use in areas with artesian (confined) groundwater. No measure of DS-BER-03 corresponds to it, and the consequence for a permit is not documented. | developer | open | Not shown until it is answered. See [R-040](#r-040-q-040-ground-source-yield-in-berlin). |
| Q-041 | Why does the suitable roof area (`pvarea`) of some Hamburg buildings in DS-HH-06 not match their power? | US-306, #159. The metadata define both values but do not explain the difference. The app shows the power without the area and a note (decided by the developer on 2026-12-26). | developer | open | Measurements: [R-041](#r-041-q-041-solar-potential-of-hamburg-buildings). |
| Q-042 | Which source and license does the yield table for Berlin roofs have? | US-308, #191, #194. The city publishes direction and slope of the roof sides, but no yield. Planned source: PVGIS of the European Commission (Joint Research Centre). On 2026-12-29 its calculation service redirected to a page about temporary unavailability, and its terms could not be opened. | developer | open | Needed before #194. Measurements: [R-042](#r-042-q-042-roof-sides-and-solar-yield). |

## Research notes

Findings behind the answers above. All requests were made on 2026-12-12.
Counts are a snapshot of that day.

### R-001: Q-001 Hamburg target areas

- The MetaVer catalogue lists about 20 WFS services for the Hamburg
  municipal heat planning. Three of them describe future supply:
  - **Zielszenario** (target scenario), WFS
    `https://geodienste.hamburg.de/wfs_zielszenario_kwp`, layer
    `de.hh.up:zielszenario`, metadata record
    `a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0`.
  - **Eignungsprüfung** (suitability check under § 14 WPG), WFS
    `https://geodienste.hamburg.de/wfs_kommunale_waermeplanung`, layer
    `de.hh.up:kommunale_waermeplanung`, record
    `af0b023b-ee01-4267-a6ea-aa2f5b0058c3`, published 2025-03-31.
    Values of `voraussicht_waermeversorgung`: "Fortlaufende Untersuchung im
    Rahmen der Wärmeplanung" (11,914), "Dezentrale Wärmeversorgung" (8,324),
    "Bestehende Wärmeversorgung über ein Wärme- oder Gebäudenetz" (5,931).
    It predates the adopted plan.
  - **Eignung Wärmenetzversorgung** (suitability for heat network supply in
    four levels), WFS
    `https://geodienste.hamburg.de/wfs_eignung_waermenetzversorgung_kwp`.
- A "WMS/WFS Entwurf Zielszenario" (draft) is also listed in MetaVer, but
  `https://geodienste.hamburg.de/wfs_entwurf_zielszenario_kwp` returned
  HTTP 404.
- The Hamburg Senate adopted the heat plan on 2026-06-16. The target
  scenario refers to the year 2040 and the plan is not legally binding
  (press release of BUKEA, 2026-06-16:
  <https://www.hamburg.de/politik-und-verwaltung/behoerden/bukea/aktuelles/pressemeldungen/senat-beschliesst-hamburger-waermeplan-1186252>).
- Values of `empfehlung` in `de.hh.up:zielszenario` (26,160 features):

  | Value | Count |
  |---|---|
  | Dezentrale Wärmeversorgung | 17,348 |
  | Vorhandenes Wärmenetz und Wärmenetzverdichtung | 5,908 |
  | Wärmenetzausbau ab 2035 | 944 |
  | Wärmenetzausbau ab 2026 | 804 |
  | Wärmenetzausbau, Eigeninitiative notwendig | 503 |
  | Wärmenetzausbau ab 2030 | 465 |
  | Für dezentral und Wärmenetz gleichwertig geeignet | 178 |
  | (empty; urban development areas such as Kleiner Grasbrook) | 10 |

- Further attributes: `betreiber` (current operator), `betreiber_vorschlag`
  (operator(s) that proposed an expansion), `kommentar` (explanatory text),
  links to operators and city pages, styling fields.

### R-004: Q-004 Update frequency

| Dataset | Maintenance frequency (ISO metadata) | Dates in metadata |
|---|---|---|
| DS-BER-01 Berlin heat planning (record `84450c5b-5e02-4b26-8478-5afbf34ecf89`) | `asNeeded` | publication 2026-06-15, revision 2026-07-31 |
| DS-HH-01 Hamburg current heat supply (record `d88d258f-60d4-4b6d-ae02-22448cb2cdba`) | `asNeeded` | publication 2025-08-01, revision 2026-06-18 |
| DS-HH-04 Hamburg target scenario (record `a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0`) | `asNeeded` | creation 2026-06-01, revision 2026-06-15 |
| Hamburg areas with heat network (record `77450A5E-789A-4E98-B1B1-39C07264CC34`) | `asNeeded` | creation 2025-10-01, revision 2026-06-15 |

- The Hamburg "Gebiete mit Wärmenetz" metadata states that heat network
  data are updated regularly, at least once a year.
- § 25 (1) WPG: the heat plan must be reviewed at least every five years and
  updated if needed (<https://www.gesetze-im-internet.de/wpg/__25.html>).
- Berlin adopted its heat plan on 2026-06-16 and says it will be updated
  continuously (press release of the Senate Chancellery:
  <https://www.berlin.de/rbmskzl/aktuelles/pressemitteilungen/2026/pressemitteilung.1682253.php>).
- Consequence for US-106 and NFR-011: there is no publication schedule to
  rely on. A refresh has to detect changes itself, for example via the
  metadata revision date or a content hash.

### R-005: Q-005 Berlin granularity and boundaries

Facts:

- Every layer `aa`–`ae` has a mandatory attribute `schl5`, documented in
  DescribeFeatureType as "ISU5-Teilblockschlüssel" (ISU5 block segment key).
  Values have 16 digits, for example `0100980011000100`.
- Each layer has 26,397 features. In `ae_waermeversorgungsgeb_2025`, every
  `schl5` occurs once.
- Layer `ae` carries the values of all base years (`wvg_2025` to
  `wvg_2045`, `betr_wn_2025`). Layer `aa` adds `wvg_2045_diff` (district
  heating vs. new heat network), `betr_wn_2045`, `kontk_betr`,
  `hinweise_2045` and `link_allg`.
- Values of `wvg_2045`: "Gebiet ohne berechneten Wärmebedarf" (7,242),
  "Wärmenetzgebiet - Bestand" (5,425), "Gebiet der dezentralen Versorgung"
  (5,321), "Prüfgebiet - Wärmenetzeignung gegeben" (2,019),
  "Prüfgebiet - hohe Wärmenetzeignung" (1,944), "Gebiet ohne relevanten
  Wärmeverbrauch" (1,040), null (994) and "Wärmenetzgebiet -
  Erschließungsperspektive …" for 2025–2030, until 2030, 2030–2035,
  2035–2040 and 2040–2045.
- The ISO metadata names ISU5 (reference geometry, as of 2021) as an input.
- Point intersection tests (FES `Intersects` with a point):
  - A point on the carriageway of Unter den Linden and a point on the
    river Spree each fall inside a feature with value "Gebiet ohne
    berechneten Wärmebedarf". Non-built areas are therefore at least
    partly covered.
  - Of 25 random points between latitude 52.45–52.57 and longitude
    13.28–13.53, 23 hit exactly one feature and
    2 hit none. Coverage has gaps. No point hit more than one feature,
    so overlaps were not observed (sample, not a full topology check).
  - A small bounding box (about 2 m) often returns two neighbouring
    features, so a geocoded point near a boundary can touch several areas.

Options considered for addresses on boundaries or in gaps (decision
below):

1. Use the feature that contains the geocoded point; if none, report "no
   data for this location".
2. Use the feature that contains the building footprint centroid instead
   of the address point (needs a building data source).
3. If several features are within a tolerance, show all of them and say
   that the address is near a boundary.
4. If no feature contains the point, use the nearest feature within a
   tolerance and say so.

Decision (developer, 2026-12-13): **options 1, 3 and 4 combined.**

- The area that contains the geocoded point is the result.
- If one or more areas with a **different** domain category lie within a
  tolerance of the point, the containing area and one area per further
  distinct category are shown, with the hint that the address lies on an
  area boundary. Neighbours with the same category are not shown
  separately, because they do not change the answer.
- If no area contains the point, the nearest area within the tolerance is
  shown with the hint that it is the nearest area.
  If several areas are equally near, the one with the smallest identifier
  is taken, so the result is deterministic. Further distinct categories
  within the tolerance are shown as in the boundary case.
- Otherwise the result says that no information is available for this
  location (US-202, criterion 2).
- The tolerance is a configuration value in metres, measured with
  `geography` (ADR-0005). Start value about 10 m, an estimate to be
  calibrated with real test addresses when US-202 is implemented.
- Option 2 (building footprint centroid instead of the address point) must
  stay easy to add later: the area lookup must not assume that the
  location of an address is always a point, so that a building footprint
  can be used as the location reference without changing the rules above.
  Option 2 needs a building data source, which must be added to
  `data-sources.md` first.

### R-009: Q-009 Attributes of DS-HH-01

Source: DescribeFeatureType and a full GetFeature download (GeoJSON,
without geometry for the statistics) of `de.hh.up:aktuelle_waermeversorgung_kwp`.

| Attribute | Type | Observation |
|---|---|---|
| `objectid` | string | Running number |
| `gebietseinheit` | string | Area unit ID, pattern `BG` + 5 digits, unique (26,150 features) |
| `beschreibung` | string | Same explanatory text for all features |
| `waermenetzgebundene_gebaeude` | integer | Share of buildings connected to a heat network |
| `gebaeude_waermeversorgung_elektrisch` | integer | Share of buildings heated electrically |
| `gebaeude_waermeversorgung_biogen` | integer | Share of buildings heated with biogenic fuels |
| `gebaeude_waermeversorgung_fossil` | integer | Share of buildings heated with fossil fuels |
| `gebaeude_waermeversorgung_unbekannt` | integer | Share of buildings with unknown heating |
| `waermenetzbetreiber` | string | Heat network operator (set for 5,814 features) |
| `kontakt_waermenetzbetreiber` | string | URL or e-mail of the operator |
| `link_gebiete_waermenetze` | string | Link to the Hamburg heat portal |
| `eignungspruefung` | string | Result text of the suitability check (2 distinct texts, empty for 5,915) |
| `link_waermenetzeignung` | string | Link to the heat portal |
| `luft_waermepumpenpotenzial` | string | Link to the heat portal (not a value) |
| `erd_waermepumpenpotenzial` | string | Link to the heat portal (not a value) |
| `link_waermepumpen`, `weitere_infos`, `faq`, `mail_beteiligung` | string | Links (`mail_beteiligung` always empty) |
| `farbcode`, `farbcode_schraffur`, `transparenz` | string | Styling |
| `geom` | MultiSurface | Polygons, GeoJSON type MultiPolygon |

- The five building fields add up to 100 for 26,143 of 26,150 features.
  They are therefore shares in percent. The service does not document the
  unit. The other 7 features have none of the five fields (`BG02923`,
  `BG17111`, `BG22721`, `BG22724`, `BG22792`, `BG22793`, `BG26178`); an
  earlier version of this note said that their sum is 0 (corrected on
  2026-12-25, #110).
- The [glossary of the Hamburg heat portal](https://www.hamburg.de/resource/blob/1202120/2e6d205fc48b5f7d1e87c1c74ed516b6/glossar-waermeportal-data.pdf)
  (section 1.3, page 5, read 2026-12-26) documents what the service does not:
  the data come mostly from the census 2022 ("ZENSUS 2022"), and the shares
  group these kinds of heating:

  | Group | Content |
  |---|---|
  | Heat network | for example a heat network or a building network |
  | Electric | heat pump, night storage heater |
  | Biogenic | wood pellets, biomethane, fireplace |
  | Fossil | natural gas, oil, coal |
  | Unknown | no information about the energy source |

  Even 100 % in one group does not tell the specific energy source. The
  electric share must therefore not be read as a share of heat pumps.
- The shares do not always match the target scenario (DS-HH-04): compared by
  area key on 2026-12-26, 150 of 5,908 areas with the value "Vorhandenes
  Wärmenetz und Wärmenetzverdichtung" have a heat network share of 0 % here.
- "Unknown" is a value of the source: it is 100 % for 239 features and at
  least 50 % for 860 (2026-12-25).
- The dataset metadata states that information is aggregated to small
  areas with similar building structure for data protection reasons, and
  that heating types are grouped for the same reason.
- `farbcode` encodes the dominant heating type: `#ffff00` fossil (20,156),
  `#ff0000` heat network (4,870), `#919191` unknown (873), `#6492b8`
  electric (202), `#00ff00` biogenic (42). This mapping is inferred from
  the data, not documented.
- The area units are not identical across Hamburg services: 26,150
  features in DS-HH-01, 26,160 in the target scenario and 26,169 in the
  suitability check, all with `BG` IDs. Joining by `gebietseinheit` needs
  a check for missing IDs.
- What `BG` stands for is not documented in the service.

### R-011: Q-011 and Q-013 building check data

Checked on 2026-12-23 against the services and the
[content description](https://gdi.berlin.de/data/waermeplanung/docs/Inhaltliche_Beschreibung_Waermeplanung.pdf)
of DS-BER-01.

**Hamburg heat pump potential (DS-HH-03).** Number of area units by the share
of buildings that could theoretically be heated with the heat pump type:

| Share of buildings | Ground-source | Air-source |
|---|---|---|
| 0 | 6,791 | 365 |
| 1–24 | 2,366 | 285 |
| 25–49 | 2,269 | 735 |
| 50–74 | 3,352 | 1,339 |
| 75–99 | 4,292 | 1,756 |
| 100 | 6,990 | 21,604 |
| no value | 90 | 66 |

The air-source share is 100 in 83 % of the area units, so on its own it hardly
tells locations apart. This is why both types are shown (Q-011).

**Berlin building type** (`br_gebaeudetyp`, attribute `hauptgebaeudetyp`,
heated buildings, 14,079 RBS blocks):

| Value | Meaning | Blocks |
|---|---|---|
| `NWG` | Non-residential building | 4,178 |
| `GMH` | Large apartment building | 3,674 |
| `EFH` | Detached house | 3,647 |
| `Unbekannt` | Not explained (Q-027) | 1,615 |
| `MFH` | Apartment building | 539 |
| `RH` | Terraced house | 426 |

**Berlin building age** (`bs_baualter`, attribute `ueberwiegendes_bj`,
residential buildings, 16,578 RBS blocks):

| Value | Blocks |
|---|---|
| `Gemischte Wohnbebauung diverser Baujahre` | 4,353 |
| `keine Wohngebäude` | 4,010 |
| `1919-1948` | 2,167 |
| `1949-1978` | 2,155 |
| `vor1919` | 1,929 |
| `1991-2000` | 574 |
| `1979-1990` | 571 |
| `2011-2019` | 390 |
| `2001-2010` | 354 |
| `2020 und später` | 75 |

- A block gets an age class if more than 50 % of its residential buildings
  belong to it; otherwise it is "Gemischte Wohnbebauung".
- The content description has one class 2001–2019, the service has two.
- 14,058 blocks occur in both layers, so a block can have one value without
  the other.

**Berlin geothermal permission.** Values of `typ` in
`b_geologie_rupelton_fl` (DS-BER-03), with the share in a random sample of
20,000 addresses of DS-BER-02:

| Value | Areas | Addresses |
|---|---|---|
| `kein weiteres Handlungserfordernis` | 190 | about 33 % |
| `geologische Begleitung mindestens der ersten Bohrung des Vorhabens erforderlich` | 190 | about 27 % |
| `geologische Begleitung sowie automatisierte Überwachung und Dokumentation der Abdichtung aller Bohrungen erforderlich` | 411 | about 24 % |
| `Erdwärmenutzung nicht zulässig (Wasserschutzgebiete)` | 220 | about 17 % |
| `Gewässer` | 621 | about 0.1 % |

The older layer `cd_hinweise_geothermie` of DS-BER-01 (data from 2011) knows
only "permitted in principle", "in parts of the block" and "not permitted" per
block segment. Both layers agree for most of the sampled addresses.

### R-013: Q-013 Rules of the heat pump hint

Decided by the developer on 2026-12-23 (Berlin) and 2026-12-25 (Hamburg,
wording of the note in rule B2), see
[#107](https://github.com/philipp-ku/myheatplan/issues/107).

**Levels**

| Level | Meaning |
|---|---|
| `GOOD_CONDITIONS` | A heat pump is usually a realistic option here |
| `POSSIBLE` | Possible, but the building needs a closer look |
| `MORE_COMPLEX` | More effort is likely; have it checked individually |
| no level | The data do not support a statement; the reason is shown |

There is no level "unsuitable", because area data cannot rule out a heat pump.
Texts for `MORE_COMPLEX` must not sound like one. The texts of the app are
written in the message catalogs (ADR-0014), not copied from here.

**Berlin.** Inputs are the building type (`br_gebaeudetyp`) and the age class
(`bs_baualter`) of DS-BER-01 at the address. The first matching rule applies.

- "Older": `vor1919`, `1919-1948`, `1949-1978` and
  `Gemischte Wohnbebauung diverser Baujahre`
- "From 1979": `1979-1990`, `1991-2000`, `2001-2010`, `2011-2019` and
  `2020 und später`

| Rule | Building type | Age class | Result | Reason | Addresses |
|---|---|---|---|---|---|
| B1 | `EFH`, `RH` | from 1979 | `GOOD_CONDITIONS` | Mostly houses, mostly built from 1979 on | 25,194 (6.2 %) |
| B2 | `EFH`, `RH` | older | `GOOD_CONDITIONS` | Mostly houses, older or of various ages; check radiators and flow temperature first | 119,619 (29.6 %) |
| B3 | `MFH`, `GMH` | from 1979 | `POSSIBLE` | Mostly apartment buildings, mostly built from 1979 on | 14,870 (3.7 %) |
| B4 | `MFH`, `GMH` | older | `MORE_COMPLEX` | Mostly apartment buildings, older or of various ages; more planning is likely | 96,196 (23.8 %) |
| B5 | `NWG` | any or missing | no level | Mostly non-residential buildings | 89,896 (22.2 %) |
| B6 | `Unbekannt` or missing | any or missing | no level | Building type unknown | 57,742 (14.3 %) |
| B7 | `EFH`, `RH`, `MFH`, `GMH` | `keine Wohngebäude` or missing | no level | Building age unknown | 861 (0.2 %) |

The counts are the 404,378 addresses of DS-BER-02 on 2026-12-23, assigned to
blocks with the attribute `blk`. The app uses the location instead, so its
numbers can differ slightly.

**Hamburg.** There is no level; the result shows only the shares of US-301.
With the higher of both shares and a threshold of 75, 23,505 of 26,150 area
units (89.9 %) would have had the best level, so it would hardly tell
addresses apart (numbers from
[#107](https://github.com/philipp-ku/myheatplan/issues/107)).

**Heat network at the address.** An existing or planned heat network does not
change the level, because it says nothing about technical suitability. It adds
a sentence that a connection may be an alternative. The geothermal permission
(US-305) does not change the level either.

**Basis.** Assigning types and ages to levels, the boundary at 1979 and treating
mixed ages as older are our own assumptions. The sources, read on 2026-12-25, do not contradict it:

- **Houses (B1, B2):** Fraunhofer ISE measured 77 heat pumps in one- to
  three-family houses. The mean seasonal performance factor was 3.4 (air) and
  4.3 (ground), without a correlation with the year of construction. Large
  enough radiators ran at temperatures similar to those of underfloor heating
  ([press release, 2025-11-03](https://www.ise.fraunhofer.de/de/presse-und-medien/presseinformationen/2025/waermepumpen-heizen-auch-im-altbau-klimafreundlich-forschungsprojekt-des-fraunhofer-ise-abgeschlossen.html)).
- **Note in B2:** According to a report for the city of Hamburg, insulation
  remains useful but is no longer a precondition for a heat pump
  ([summary](https://www.hamburg.de/politik-und-verwaltung/behoerden/behoerde-fuer-stadtentwicklung-und-wohnen/projekte-und-kampagnen/energetisch-sanieren/waermepumpen-neues-gutachten-zeigt-einbau-lohnt-sich-schon-vor-energetischer-sanierung-967196)).
  So the note names radiators and flow temperature, not insulation.
- **Apartment buildings (B3, B4):** Fraunhofer ISE calls the required output,
  high flow temperatures and dense surroundings a challenge, but heat pumps
  possible in general
  ([news, 2023-09-19](https://www.ise.fraunhofer.de/de/presse-und-medien/news/2023/handreichung-so-funktionieren-waermepumpen-im-bestand.html)).
- **1979:** The first thermal insulation ordinance applied to building
  applications from 1977-11-01
  ([leaflet](https://www.thueringerenergie.de/Content/Documents/teag_kp003_merkblatt_waermeschutzverordnung.pdf));
  1979 is the closest class boundary in the data.

Not read in full: the final report of the ISE field test (protected PDF), the
ISE guide on apartment buildings and the Hamburg report (only the linked web
pages), and the leaflet (only search excerpts).

### R-018: Q-018 Berlin attributes and values

Checked on 2026-12-17 against the WFS (GetCapabilities,
DescribeFeatureType, GetFeature on all features) and the two PDFs
linked from the metadata record.

- Layer attributes (DescribeFeatureType, matches the format
  description):
  - `ae_waermeversorgungsgeb_2025`: `wvg_2025`, `betr_wn_2025` (network
    operator 2025), `wvg_2030` to `wvg_2045`, `schl5`, `geom`
  - `ad_…_2030`, `ac_…_2035`, `ab_…_2040`: `wvg_2025` to `wvg_2045`,
    `schl5`, `geom`
  - `aa_waermeversorgungsgeb_2045`: `wvg_2045`, `wvg_2045_diff`,
    `betr_wn_2045`, `kontk_betr` (operator contact), `hinweise_2045`
    (notes on supply options), `link_allg` (further information),
    `schl5`, `geom`
- All five layers contain the same 26,397 `schl5` values. The values of
  `wvg_2025` to `wvg_2045` are identical in layers `ab` to `ae` (no
  mismatch), and `wvg_2045` in `aa` equals `wvg_2045` in `ae`. The import
  still reads each base year from its own layer (decision of 2026-12-18),
  so a future divergence of the layers cannot go unnoticed or break it.
- Missing values: 994 to 998 block segments per year have no `wvg_*`
  element at all (the element is absent, not empty); the same 994 have no
  `wvg_2045_diff`.
- `wvg_2045_diff` values and counts (layer `aa`): Fernwärme-
  Erweiterungsgebiet bis 2030 (1,280), … zwischen 2030 und 2035 (326),
  … zwischen 2035 und 2040 (330), … zwischen 2040 und 2045 (344);
  Gebiet mit Wärmenetzneubau bis 2030 (51), … zwischen 2030 und 2035
  (33), … zwischen 2035 und 2040 (9), … zwischen 2040 und 2045 (39);
  Fernwärmebestandsgebiet (2025) (5,424); Wärmenetzgebiet - Bestand (1);
  and the non-network categories repeated from `wvg_2045` (dezentrale
  Versorgung 5,321, ohne berechneten Wärmebedarf 7,242, ohne relevanten
  Wärmeverbrauch 1,040, Prüfgebiet Wärmenetzeignung gegeben 2,019,
  Prüfgebiet hohe Wärmenetzeignung 1,944). "Fernwärme-Erweiterungsgebiet
  bis 2030" combines `wvg_2045` "Erschließungsperspektive bis 2030" (828)
  and "zwischen 2025 und 2030" (451), plus one segment with "zwischen 2030
  und 2035".
- Geometry: always present, `gml:MultiSurface` in EPSG:25833
  (`urn:ogc:def:crs:EPSG::25833`), only polygons (no curves); 26 block
  segments have several polygons, 335 have holes.
- Service behaviour: GeoServer; GetFeature output only GML 3.2
  (`application/gml+xml; version=3.2`). Paging with `COUNT` and
  `STARTINDEX` is supported (`ImplementsResultPaging`, `CountDefault`
  1,000,000) but not transaction safe (`PagingIsTransactionSafe` FALSE),
  so pages are requested sorted by `schl5`. Responses carry
  `numberMatched`, `numberReturned` and `next`/`previous` links. An
  unknown type name returns HTTP 400 with an `ows:ExceptionReport`. The
  whole layer `ae` with geometry is about 45 MB.
- The content description defines the categories as follows: existing
  network = segments with at least one district heating connection by one
  of five named operators; development perspective = segments without a
  network today for which an operator plans a connection by the given
  year; decentralised supply = heat density below 400 MWh/(ha·a), no
  network and no property above 1 GWh/a or no "seed" property; review
  areas = suitable for a network by those criteria, "high suitability"
  additionally close to waste heat or renewable sources. It does not
  explain "bis 2030" (Q-019) or the two "no demand" values (Q-020).

### R-025: Q-025 Meaning of an existing heat network

Checked on 2026-12-23.

- **Berlin**, "Wärmenetzgebiet - Bestand": block segments with at least one
  district heating connection ("Fernwärmeanschluss") of one of five named
  operators
  ([content description](https://gdi.berlin.de/data/waermeplanung/docs/Inhaltliche_Beschreibung_Waermeplanung.pdf),
  page 2).
- Berlin publishes local heat networks ("Nahwärmenetze") as a separate layer
  `waermeplanung:bu_nahwaermenetz` with 634 block segments, in which some of
  the buildings are supplied by such a network (same document, page 5). By
  `wvg_2025` they are 418 "Bestand", 210 review areas and 6 without relevant
  heat demand. The texts must therefore not say that a review area has no
  heat network today. See Q-026.
- **Hamburg**, "Vorhandenes Wärmenetz und Wärmenetzverdichtung": the report
  on the heat plan uses the definition of the heat planning act (WPG): a
  heat network is every piped heat supply that is not a building network
  ("Gebäudenetz", 2 to 16 buildings and up to 100 dwellings). It names
  district heating and local heating as classic heat networks and adds
  hundreds of small networks, many of them run by building owners
  ([report](https://www.hamburg.de/resource/blob/1177442/ab152a7d2cdaefc84d41abf2a8a8e6af/d-bericht-zum-waermeplan-final-data.pdf),
  page 25). The glossary of the Hamburg heat portal counts low-temperature
  networks ("kalte Nahwärmenetze") as supply through a heat pipe as well
  ([glossary](https://www.hamburg.de/resource/blob/1202120/2e6d205fc48b5f7d1e87c1c74ed516b6/glossar-waermeportal-data.pdf),
  section 2.24).
- One connected building is enough in both cities: Berlin counts segments
  with at least one connection, and the Hamburg glossary defines areas with
  a heat network as areas with at least one connected building (section
  1.15). An area with a network does not mean that a certain building is
  connected.

### R-039: Q-039 Solar potential of Berlin buildings

Checked on 2026-12-25. All 529,946 buildings of the layer `c_gebaeude`
(DS-BER-04) were compared with all 404,378 address points of DS-BER-02 in
EPSG:25833.

**Unit.** The service states none. kWp is an inference from two facts:
`potenzielle_leistung` is exactly 0.4 per module for every building with
modules, and the program code of the
[city's calculator](https://solarrechner.berlin.de/) uses the same field name
and shows power in kWp. Hamburg states kWp for its own data in the
[metadata](https://metaver.de/trefferanzeige?docuuid=57A1D605-A216-4E42-8F2D-BBCF8BF3ADA9).
The unit m² of `geeignete_flaeche` is an inference as well: compared with the
footprint in m², the values have the expected size (see below).

**Assignment of addresses**

| Address point | Addresses | Share |
|---|---|---|
| inside exactly one building | 361,897 | 89.5 % |
| inside two buildings | 29 | 0.01 % |
| in no building | 42,452 | 10.5 % |

- 19,705 of the addresses in no building have one within 10 m. For 4,894 of
  them (25 %) this building carries another address, for 5,098 it carries no
  house number.
- The address text (`strasse_schluessel` and the numbers in `lage`) would
  assign a building within 100 m to 13,495 further addresses (3.3 % of all).
- Of the addresses inside exactly one building, 330,808 have the same address
  text as the building, 28,771 are in a building without a house number and
  2,318 (0.6 %) are in a building with another address text.
- 31,790 buildings contain more than one address point.

**Values**

- 40,761 buildings have 0 modules and a power of 0; 17,362 of them have an
  area above 0. 2,380 of the assigned addresses are in such a building.
- 164 buildings have -1 module and a power of -0.4, which is no usable value
  (16 assigned addresses).
- No potential field is missing, every `id` is unique, and every geometry is
  a valid multipolygon.
- For half of the buildings `geeignete_flaeche` is at least 94 % of the
  footprint, so the value is generous. The texts must not promise it.
- 46,256 of the assigned addresses (12.8 %) are in a building with
  `ist_denkmal` = true.

**Hamburg.** In ten squares of 1 km², 4,454 of 4,660 addresses of DS-HH-05
(95.6 %) are inside exactly one building of the Hamburg solar data, 200 in
none and 6 in two.

### R-040: Q-040 Ground-source yield in Berlin

Checked on 2026-12-25 with the complete layers of DS-BER-05 and a random
sample of 20,000 of the 404,378 address points of DS-BER-02 in EPSG:25833.

**Values** of `entzug` in `lb_geopot_2400100_fl` (2,400 operating hours per
year, 100 m), in W/m, with the share of the sampled addresses outside water
protection areas:

| Value | Areas | Addresses |
|---|---|---|
| `≤ 25` | 20 | 0.02 % |
| `> 25 - 30` | 158 | 4.0 % |
| `> 30 - 35` | 182 | 69.0 % |
| `> 35 - 40` | 309 | 26.8 % |
| `Gewässer` | 1 | about 0.2 % together with the next row and addresses in no area |
| no value | 21 | see above |

- The classes `> 40 - 45` and `> 45` occur only in the layers for 1,800
  operating hours. There the value is always one or two classes higher in the
  sample, so a second value would not tell addresses apart better.
- 2.2 % of the sampled addresses have more than one class within 10 m.
- About 17 % of the addresses are in a water protection area, where geothermal
  use is not permitted (DS-BER-03). The layer has values there as well.

**Restrictions.** The attributes for the deeper aquifers (`restrikt_gwl2`,
`restrikt_gwl34`) match the strictest measure of DS-BER-03 for practically all
sampled addresses. The areas with artesian groundwater match none: 342 of the
20,000 addresses are in one, and for 110 of them DS-BER-03 names no further
measures.

### R-041: Q-041 Solar potential of Hamburg buildings

Checked on 2026-12-25 with all 384,908 buildings of the layer `gebaeude`
(DS-HH-06) and the first 45,858 address points that DS-HH-05 delivered (15 %
of all, not a random sample), in EPSG:25832.

**Assignment of addresses.** 43,155 addresses (94.1 %) are inside exactly one
building, 2,684 (5.9 %) in none and 19 in two.

**Class and power.** `eignung` and `power` match for every building:

| Class in `eignung` | Buildings | `power` | Assigned addresses |
|---|---|---|---|
| 1, 2, 3: suitable | 278,674 | above 0 | 39,404 (91.3 %) |
| 6: low irradiation, less suitable, to be checked on site | 96,839 | 0 | 3,648 (8.5 %) |
| 8: no building recognised | 9,070 | 0 | 99 (0.2 %) |
| 0: insufficient data quality | 325 | 0 | 4 |

**Area and power.**

- 3,703 buildings have a power but an area of 0. A further 9,572 have more
  than 0.25 kWp per m². Half of all buildings with a power are at 0.14 kWp per
  m² or below. Together 580 of the assigned addresses (1.3 %) are affected.
- For four such buildings the roof sides were read as well. Their area for
  solar thermal use (`pvareat`) is much larger and fits the power. So the
  power is probably right and the area wrong; this is an inference.
- 41,881 buildings of class 6 have an area above 0 without any power.

**Other findings.**

- Ten building ids occur twice, with equal values and different polygons.
- `calcurl_pv` is filled for exactly the buildings with a power and always
  starts with `https://hamburg.o.geoplex.de/solar/app`. One link was opened: it
  leads to `hamburg.plexmap.de` with the building already selected.
- The layer has no monument flag and no module count, although the metadata
  mention a module count.

### R-042: Q-042 Roof sides and solar yield

Checked on 2026-12-29. Both solar services have a layer with single roof sides.

| | Berlin (DS-BER-04) | Hamburg (DS-HH-06) |
|---|---|---|
| Layer | `d_photovoltaik_potenzial` | `dachseiten` |
| Roof sides | 1,482,626 (2026-12-25) | 872,502 |
| Direction, slope | `ausrichtung`, `neigung` | `aspect`, `slope` |
| Shading | shares of the area that are rarely, often and mostly shaded | one percentage |
| Yield | none | per kWp and year, and per year, with and without a mounting frame |
| Key of the building | none that the building layer has | `buildingid` |

**Berlin, direction and slope.** 60,000 roof sides (four blocks of 15,000 in
the order of the ids, not a random sample) and three squares of 1 km² were read.

- `ausrichtung` is 0 in the south, and positive values point **east**. The
  service does not document this. It was found by comparison with the city's 3D
  building model (LoD2), for about 1,320 pitched roof sides: the direction
  differs by less than 5° for 82 % and by less than 20° for 96 %. With the
  opposite sign, 93 % differ by 20° or more.
- The slope differs by at most about 6° for 90 % of these sides.
- About 21 % of the sides have no direction and slope, but they hold less than
  1 % of the power.
- `flaeche` is the area of the footprint, not of the slope. The areas and
  probably the power of steep roofs are therefore on the low side; this is an
  inference.

**Berlin, assignment to the building.** In the three squares, 6,769 of 6,773
sides are inside exactly one building. For 2,327 of 2,369 buildings (98 %) the
power of the sides adds up to the power of the building. This power includes
sides of the lowest suitability class 0, which hold 18 % of the power in the
sample of 60,000 sides.

**Hamburg, yield.** All 872,502 sides were read.

- `ertkwp_k` (kWh per kWp and year) already includes the shading: for south
  roofs with a slope of 30° to 45° it falls by about 1 % per percent of shading.
- `aufstd` is 1 for nearly all sides below 10° and marks a recommended mounting
  frame. `ertkwp_ka` is the yield with this frame. The meaning of the suffixes
  is an inference from the metadata, which describe both variants. In the median, the yearly yield
  `ertkwha_ka` of a side with a frame equals `power` × `ertkwp_ka`.
- For the first 40,000 buildings of the layer, the sum of the suitable sides
  differs from the power of the building for about 40 %, by more than 1 % and
  0.15 kWp. For half of all buildings the ratio is between 0.99 and 1.04.
- The yield per kWp of these buildings, weighted by power, is between 743 and
  918 kWh for 90 % of them.

Median yield of sides without shading, in kWh per kWp and year:

| Slope | N | NE | E | SE | S | SW | W | NW |
|---|---|---|---|---|---|---|---|---|
| 10° | 747 | 773 | 821 | 863 | 883 | 864 | 822 | 774 |
| 20° | 676 | 712 | 806 | 885 | 923 | 891 | 803 | 714 |
| 30° | 601 | 661 | 789 | 898 | 947 | 904 | 787 | 662 |
| 40° | 534 | 614 | 765 | 902 | 951 | 899 | 765 | 613 |
| 50° | 471 | 575 | 736 | 878 | 929 | 884 | 738 | 575 |

**Accuracy.** Calculated for 2,140 Berlin buildings with this Hamburg table:

- A slope that is wrong by 5° or a direction that is wrong by 10° changes the
  yield by at most 2.4 % for 95 % of the buildings.
- A flat rate of 900 kWh per kWp differs from this calculation by 10 % in the
  median and by 24 % or more for one in twenty of the 1,521 buildings below
  30 kWp.
- The Berlin shares of shaded area cannot be turned into a loss with the
  published data, so a calculated yield is too high for shaded roofs.

**Sides per building.** In the three squares, 2,141 Berlin buildings have sides
with a power. If sides with the same of eight compass directions form a group and
flat sides (below 10° or without a slope) another one, 43 % of the buildings have
one group, 90 % at most four and the largest number is eight. In the sample of
60,000 sides, 48,326 have a power, which is about 1.2 million of all Berlin
sides. Hamburg has 461,518 sides of the classes 1 to 3, all with a power, a slope
and a yield between 705 and 969 kWh per kWp. 3,505 of the 278,672 Hamburg
buildings with a power (1.3 %) have no such side.
