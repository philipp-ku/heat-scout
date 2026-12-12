# ADR-0002: Geocoding with official address data

- **Status:** Proposed
- **Date:** 2026-12-12
- **Deciders:** Philipp
- **Related:** [Q-003](../open-questions.md), US-201, US-202, US-204, NFR-001, NFR-002, NFR-003, NFR-006, ADR-0001

## Context

US-201 needs an address to be resolved to a point in Berlin or Hamburg,
with a choice list for ambiguous input and a message when nothing is
found. The address must not be logged or stored permanently (NFR-001,
NFR-002). The result is used for a point-in-polygon lookup against the
heat supply areas (US-202).

Scope is two cities only. Both publish their official address points as
open WFS services (checked on 2026-12-12 via GetCapabilities,
DescribeFeatureType and GetFeature):

| | Berlin | Hamburg |
|---|---|---|
| Service | `https://gdi.berlin.de/services/wfs/adressen_rbs`, layer `adressen_rbs:adressen_rbs` ("Adressen Regionales Bezugssystem (RBS)") | `https://geodienste.hamburg.de/HH_WFS_DOG`, layer `dog:Hauskoordinaten` ("WFS Zentraler AdressService Hamburg") |
| Content | Address points of the Regional Reference System of the Amt für Statistik Berlin-Brandenburg | Joint address database of Statistikamt Nord and LGV Hamburg |
| Features | 404,355 | 302,550 |
| Relevant attributes | `strnam`, `hausnr`, `hausnrz`, `postleit`, `ot_name`, `bez_name`, `str_typ`, `blk`, point geometry | `iso19112:geographicIdentifier` (for example "Aalheitengraben 14, 22359 Hamburg (OT Volksdorf)"), point geometry |
| License | dl-de/zero-2-0 (`Fees` element) | dl-de/by-2-0, attribution "Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung" (`Fees` element) |
| Default CRS | EPSG:25833 | EPSG:25832 |
| Output formats | GML, JSON | GML only |

Both datasets are recorded as DS-BER-02 and DS-HH-05 in
[data-sources.md](../data-sources.md).

## Decision drivers

1. Privacy: the address the user types should ideally not leave our own
   infrastructure (NFR-001, NFR-002, GDPR).
2. Cost: free or near free at prototype traffic.
3. License: results may be stored or cached and combined with our data.
4. Quality: house-number precision in Berlin and Hamburg; type-ahead
   suggestions for a good search experience.
5. Low effort for a solo developer.
6. Consistency with the import architecture of E1 (batch import, no live
   dependency per request, NFR-004).

## Considered options

1. **Own address index built from the official address data of both
   cities**
2. **Public OpenStreetMap services (Nominatim or Photon public APIs)**
3. **Self-hosted OSM geocoder (Photon or Nominatim with a Germany or
   city extract)**
4. **Commercial geocoding API (Mapbox, Geoapify, Google)**

### Option 1: Own address index from official data

Import both address layers like the heat data (E1), store them in PostGIS
(ADR-0001) with a normalised search column, and serve search and type-ahead
with PostgreSQL full text and trigram search (`pg_trgm`).

- Pro: the typed address never leaves our system; no processor, no data
  transfer to third countries.
- Pro: free; both licenses allow storage and reuse.
- Pro: official house coordinates, the same authorities as the heat plan
  data.
- Pro: about 707,000 rows in total, small for PostgreSQL; fast lookups.
- Pro: no runtime dependency on an external service (NFR-004); reuses the
  import pipeline of E1.
- Pro: US-204 becomes simple: an address that is not in the index is
  outside the covered cities.
- Con: typo tolerance, abbreviations ("Str." vs "Straße") and ranking must
  be built and tested by us.
- Con: no points of interest or free-text places; addresses only.
- Con: new addresses appear only after our next import.
- Con: Hamburg service returns GML only, so the import parses GML.
- Con: Hamburg needs the attribution in the UI (NFR-006).

### Option 2: Public OSM services

- Pro: no setup, free.
- Con: the public Nominatim server has a strict usage policy (very limited
  capacity, no client-side autocomplete, heavy users are asked to run their
  own instance; see the
  [OSM wiki summary](https://wiki.openstreetmap.org/wiki/Nominatim_usage_policy)
  and the [official policy](https://operations.osmfoundation.org/policies/nominatim/),
  which could not be fetched from the research environment).
- Con: the public Photon API is meant for reasonable use only; extensive
  use is throttled or banned ([komoot/photon](https://github.com/komoot/photon)).
- Con: the address is sent to a third party; not suitable for a product.
- Con: OSM data is ODbL; stored results carry share-alike obligations.

### Option 3: Self-hosted OSM geocoder

- Pro: type-ahead out of the box (Photon), typo tolerant, no third party.
- Con: another service to run (Java/OpenSearch for Photon), with several
  GB of RAM ([Photon README](https://github.com/komoot/photon)) on a
  side-project budget.
- Con: OSM house-number coverage is good in Berlin and Hamburg but not
  official; ODbL applies.
- Con: a second import pipeline next to E1.

### Option 4: Commercial API

Prices from public pages and third-party summaries as of 2026; check
before use.

- **Mapbox:** "temporary" geocoding with 100,000 free requests per month,
  then about USD 0.75 per 1,000; results may not be stored or cached.
  "Permanent" geocoding (storing allowed) has no free tier, from about
  USD 5 per 1,000
  ([Mapbox docs](https://docs.mapbox.com/help/dive-deeper/understand-temporary-vs-permanent-geocoding/),
  [Woosmap summary](https://www.woosmap.com/blog/mapbox-pricing)).
- **Geoapify:** free plan with 3,000 credits per day (1 credit per
  geocoding request), commercial use allowed with attribution
  ([Geoapify pricing](https://geoapify.com/pricing)).
- **Google Maps Platform:** pay as you go, a monthly free allowance per SKU
  and about USD 5 per 1,000 above it, according to a third-party summary
  ([Woosmap](https://www.woosmap.com/blog/google-maps-geocoding-api-pricing));
  official billing page:
  [Geocoding API usage and billing](https://developers.google.com/maps/documentation/geocoding/usage-and-billing).
  Display and caching terms not yet checked.

- Pro: best typo tolerance and ranking, no development effort.
- Con: the address goes to a processor, often outside the EU; needs a data
  processing agreement and a privacy notice entry.
- Con: storage and caching restrictions (Mapbox temporary, Google terms)
  conflict with caching and with a later API for agents and banks.
- Con: running cost grows with traffic; vendor lock-in.

## Decision

Proposed: **Option 1, an own address index built from DS-BER-02 and
DS-HH-05.**

Reasons: it is the only option where the address never leaves our
infrastructure, it costs nothing, its licenses allow storage, and it uses
the same import pipeline as the heat data. The effort for a decent search
(normalisation, trigram ranking, type-ahead) is moderate for about 707,000
addresses and is fully testable in the domain and adapter layers.

Fallback: if search quality turns out to be insufficient, option 3
(self-hosted Photon) is the next step, recorded in a new ADR.

## Consequences

- Positive: no external dependency or cost per search; GDPR simple.
- Positive: US-201 acceptance criterion 4 (no storing, no logging) is
  under our full control.
- Negative: search quality is our responsibility; it needs test cases with
  typical misspellings and abbreviations.
- Negative: addresses lag behind reality until the next import.
- Follow-up work:
  - US-201 tickets: address import (both cities), normalisation rules,
    search use case with type-ahead.
  - US-502: show the Hamburg attribution for DS-HH-05.
  - Check whether the Berlin block key `blk` in DS-BER-02 relates to the
    block segment key `schl5` of DS-BER-01; this could help with boundary
    cases (Q-005). Not verified.
