# ADR-0002: Tech stack for the prototype

- **Status:** Proposed
- **Date:** 2026-12-12
- **Deciders:** Philipp
- **Related:** [Q-002](../open-questions.md), NFR-001 to NFR-011, US-101 to US-106, US-201 to US-205, ADR-0003, ADR-0004

## Context

HeatScout needs a language, a frontend, a backend, a database and a hosting
model before any code can be written (CLAUDE.md, "Tech stack: not decided
yet").

What the prototype has to do:

- **Import (E1):** read about 5 × 26,397 Berlin features (DS-BER-01) and
  about 26,000 Hamburg features each from DS-HH-01 and DS-HH-04 via WFS,
  reproject from EPSG:25833 and EPSG:25832, and store them with source
  metadata. Data change "as needed", at most a few times a year
  ([R-004](../open-questions.md#r-004-q-004-update-frequency)), so a batch
  import is enough. Live WFS queries per user request are out of scope
  (E1).
- **Lookup (E2):** resolve an address to a point (ADR-0003) and find the
  area that contains it (point-in-polygon). Target under 2 seconds
  (NFR-003).
- **Map (US-205):** show about 26,000 polygons per city and base year
  around the searched address, with a legend and attributions.
- **Leads (E4):** store contact requests with consent (NFR-001). Small
  volume.

Constraints:

- One developer in spare time, with a background in maps and cloud.
- Clean Architecture with a test-covered domain (NFR-009, NFR-010).
- Low fixed cost. No revenue yet.
- Personal data (addresses, leads) must stay in the EU and out of logs
  (NFR-001, NFR-002).

## Decision drivers

1. Little to operate and low fixed cost (side project).
2. Mature support for geodata: CRS transformation, spatial index,
   point-in-polygon, vector tiles.
3. One language across domain, import, backend and frontend, so the solo
   developer switches context less and domain types are shared.
4. Clean Architecture is easy to enforce (module boundaries, testable
   domain without framework code).
5. Portability: no lock-in to one cloud provider.
6. EU hosting for GDPR.

## Considered options

1. **TypeScript end to end + PostgreSQL/PostGIS, containers on an EU host**
2. **Python backend and import + TypeScript frontend + PostgreSQL/PostGIS**
3. **Static-first: pre-built vector tiles (PMTiles) on object storage +
   serverless functions for search and lookup, no database server**
4. **JVM (Kotlin/Spring Boot, GeoTools) + TypeScript frontend + PostGIS**

Common to options 1, 2 and 4: the frontend is a single-page app with
[MapLibre GL JS](https://maplibre.org/) (BSD-3-Clause, vector tiles,
no vendor key needed). The base map provider is a separate decision
(US-205 requires an ADR and an entry in `data-sources.md`).

### Option 1: TypeScript end to end + PostGIS

- Frontend: React + Vite + MapLibre GL JS.
- Backend: Node.js (LTS) with a small HTTP framework (Fastify), as a thin
  framework layer around the use cases.
- Import: a CLI in the same codebase. Reprojection and spatial operations
  run in PostGIS (`ST_Transform`, `ST_Contains`, GiST index), so the
  language does not need its own geo stack.
- Map data: vector tiles from PostGIS (`ST_AsMVT`) or pre-built PMTiles
  (decided when US-205 is planned).
- Tests: Vitest for domain and use cases; integration tests against a
  PostGIS container.
- Repository: one monorepo with packages `domain`, `use-cases`, `adapters`,
  `web`, `api`; dependency rules checked by a lint rule (for example
  `eslint-plugin-boundaries` or `dependency-cruiser`).
- Hosting: Docker images. Start with one EU VM with Docker Compose
  (app + PostGIS + reverse proxy), move to managed services later if
  needed.

- Pro: one language and shared domain types between API and UI.
- Pro: PostGIS is the reference for spatial SQL; CRS handling, spatial
  index and vector tiles come from one component.
- Pro: very large ecosystem for web map frontends.
- Pro: a single VM is cheap and simple; containers keep it portable.
- Con: the JavaScript geo ecosystem outside PostGIS (reprojection,
  topology) is weaker than Python's; heavy analysis would need workarounds.
- Con: a self-managed VM means backups, updates and TLS are the developer's
  job.

### Option 2: Python backend and import + TypeScript frontend

- Backend: FastAPI. Import with GeoPandas, Shapely, pyproj, OWSLib.
- Same frontend and database as option 1.

- Pro: best library support for geodata analysis and WFS import.
- Pro: good for later data science (heat pump suitability rules, Q-013).
- Con: two languages and two toolchains; domain types are duplicated or
  generated between API and UI.
- Con: more for one developer to keep up to date.

### Option 3: Static-first, serverless

- Import job produces PMTiles (for example with tippecanoe) and a compact
  lookup index, uploaded to object storage.
- Search and lookup run in serverless functions or in the browser.

- Pro: almost no fixed cost and nothing to patch.
- Pro: scales without effort.
- Con: address search with typo tolerance and point-in-polygon without a
  database must be built by hand.
- Con: leads (E4) still need a database, so a second persistence model is
  added later.
- Con: ties the architecture to the capabilities of one serverless
  platform.

### Option 4: JVM + TypeScript frontend

- Pro: GeoTools is mature; strong typing; good structure for Clean
  Architecture.
- Con: heaviest setup and runtime for a side project; two languages.
- Con: slower iteration in the prototype phase.

## Decision

Proposed: **Option 1, TypeScript end to end with PostgreSQL/PostGIS,
packaged as containers and hosted in the EU.**

Reasons: it covers all drivers with the least moving parts. PostGIS takes
over the geodata work (reprojection, spatial index, point-in-polygon,
vector tiles, and the address index from ADR-0003), so the weaker geo
ecosystem of Node.js matters little. One language keeps the solo workload
small, and containers keep hosting portable.

Hosting is proposed as "one EU VM with Docker Compose" without naming a
provider here. Prices and availability of small VMs changed several times
in 2026 (for example Hetzner's cost-optimised plans were reported as
temporarily not orderable in October 2026, see
[Better Stack](https://betterstack.com/community/guides/web-servers/hetzner-cloud-review/)
and [Findstack](https://findstack.com/resources/hetzner-price-increase-2026)).
The provider is picked when the first deployment ticket is planned; it must
host in the EU and offer a data processing agreement.

If Philipp prefers Python for the import, a hybrid is possible: option 1
for API and UI, a Python import job that writes into the same PostGIS
schema. That would be recorded in its own ADR.

## Consequences

- Positive: one toolchain (Node.js, npm, Vitest, ESLint) and one database.
- Positive: domain and use cases are plain TypeScript and testable without
  database or framework.
- Negative: the developer runs the VM (updates, backups, TLS) until managed
  services are introduced.
- Negative: geodata processing beyond SQL needs care in TypeScript.
- Follow-up work:
  - CLAUDE.md: add build, test and lint commands once the repository is
    scaffolded, and link this ADR.
  - Separate ADRs: CRS strategy (US-104), map tile delivery and base map
    provider (US-205), hosting provider and deployment.
  - Ticket: scaffold the monorepo with dependency rules enforced in CI.
