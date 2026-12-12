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
2. Mature support for geodata: WFS import, CRS transformation, spatial
   index, point-in-polygon, vector tiles.
3. Familiarity of the developer with the backend language, and strong
   typing for a domain model that will grow (more cities, more sources).
4. Clean Architecture is easy to enforce (module boundaries, testable
   domain without framework code).
5. Portability: no lock-in to one cloud provider.
6. EU hosting for GDPR.

## Considered options

1. **Java/Spring Boot backend + TypeScript frontend + PostgreSQL/PostGIS,
   containers on an EU host**
2. **TypeScript end to end (Node.js/Fastify) + PostgreSQL/PostGIS**
3. **Python backend and import (FastAPI, GeoPandas) + TypeScript frontend +
   PostgreSQL/PostGIS**
4. **Static-first: pre-built vector tiles (PMTiles) on object storage +
   serverless functions for search and lookup, no database server**

Common to options 1, 2 and 3: the frontend is a single-page app with
React, Vite and [MapLibre GL JS](https://maplibre.org/) (BSD-3-Clause,
vector tiles, no vendor key needed), and the database is PostgreSQL with
PostGIS. The base map provider is a separate decision (US-205 requires an
ADR and an entry in `data-sources.md`).

### Option 1: Java/Spring Boot + TypeScript frontend + PostGIS

- Backend: Spring Boot (current 4.x line) on the current Java LTS, as the
  framework layer around plain-Java domain and use case modules.
- Import: a Spring Boot command-line job (or batch profile) in the same
  codebase. [GeoTools](https://geotools.org/) (LGPL) reads WFS and GML and
  transforms between EPSG:25833, EPSG:25832 and EPSG:4326; PostGIS can do
  the same in SQL (`ST_Transform`). The CRS strategy itself is a separate
  ADR (US-104).
- Persistence: PostGIS via Hibernate Spatial with JTS geometries, or plain
  SQL (Spring JDBC) for spatial queries where that is clearer. JTS types
  stay in the adapter layer; the domain does not depend on them
  (ADR-0004).
- Map data: vector tiles from PostGIS (`ST_AsMVT`) or pre-built PMTiles
  (decided when US-205 is planned).
- Tests: JUnit 5 for domain and use cases, Testcontainers with a PostGIS
  image for adapter integration tests, ArchUnit to enforce the dependency
  rule (Domain → Use Cases → Adapters → Frameworks) in the build. Frontend
  tests with Vitest.
- Repository: one repository with a multi-module backend build
  (`domain`, `use-cases`, `adapters`, `app`) and a `web` frontend folder.
  Maven or Gradle is chosen in the scaffolding ticket.
- Hosting: Docker images. Start with one EU VM with Docker Compose
  (backend + PostGIS + reverse proxy + static frontend), move to managed
  services later if needed.

- Pro: GeoTools and JTS are the most mature open-source geo libraries
  outside C/C++; WFS import and CRS handling do not depend on hand-written
  code.
- Pro: strong typing and multi-module builds make the Clean Architecture
  boundaries explicit; ArchUnit checks them automatically.
- Pro: Testcontainers with PostGIS gives realistic, repeatable integration
  tests, which fits the TDD process in CLAUDE.md.
- Pro: the developer prefers Java/Spring (decision input from Philipp on
  2026-12-12).
- Con: two languages and toolchains (Java backend, TypeScript frontend);
  API types are duplicated or generated (for example from an OpenAPI
  description).
- Con: higher memory use than Node.js; a JVM backend plus PostGIS needs a
  VM with more RAM than the smallest plans, which raises the fixed cost
  slightly.
- Con: GeoTools pulls in many dependencies; use only the modules needed.

### Option 2: TypeScript end to end + PostGIS

- Backend: Node.js (LTS) with Fastify. Import as a CLI in the same
  codebase; reprojection and spatial work in PostGIS.
- Tests: Vitest; dependency rules with a lint rule.

- Pro: one language and shared domain types between API and UI.
- Pro: smallest runtime footprint; cheapest VM.
- Con: the JavaScript geo ecosystem outside PostGIS (WFS clients,
  reprojection, topology) is weaker than Java's or Python's.
- Con: architecture boundaries are enforced by lint rules only, not by the
  type system or build modules.

### Option 3: Python backend and import + TypeScript frontend

- Backend: FastAPI. Import with GeoPandas, Shapely, pyproj, OWSLib.

- Pro: best library support for geodata analysis and WFS import.
- Pro: good for later data science (heat pump suitability rules, Q-013).
- Con: two languages; dynamic typing makes a growing domain model harder
  to keep consistent.

### Option 4: Static-first, serverless

- Import job produces PMTiles and a compact lookup index on object
  storage; search and lookup run in serverless functions or in the
  browser.

- Pro: almost no fixed cost and nothing to patch.
- Con: address search with typo tolerance and point-in-polygon without a
  database must be built by hand (conflicts with ADR-0003).
- Con: leads (E4) still need a database, so a second persistence model is
  added later.
- Con: ties the architecture to one serverless platform.

## Decision

Proposed: **Option 1, a Java/Spring Boot backend with a React/Vite/MapLibre
frontend in TypeScript and PostgreSQL/PostGIS, packaged as containers and
hosted in the EU.**

Reasons: Philipp prefers Java/Spring, and it covers the drivers well.
GeoTools and JTS give a mature geo stack for the WFS import, PostGIS does
the spatial queries and the address index from ADR-0003, and the
multi-module build plus ArchUnit make the Clean Architecture rules
enforceable. The cost is a second language in the frontend and a somewhat
larger VM.

Hosting is proposed as "one EU VM with Docker Compose" without naming a
provider here. Prices and availability of small VMs changed several times
in 2026 (for example Hetzner's cost-optimised plans were reported as
temporarily not orderable in October 2026, see
[Better Stack](https://betterstack.com/community/guides/web-servers/hetzner-cloud-review/)
and [Findstack](https://findstack.com/resources/hetzner-price-increase-2026)).
The provider is picked when the first deployment ticket is planned; it must
host in the EU, offer a data processing agreement and enough RAM for a JVM
next to PostGIS.

## Consequences

- Positive: mature geo libraries for import and CRS handling; one database.
- Positive: domain and use cases are plain Java modules, testable without
  Spring, database or GeoTools.
- Positive: architecture rules are checked by ArchUnit in every build.
- Negative: two toolchains (JDK with Maven or Gradle, Node.js for the
  frontend).
- Negative: the developer runs the VM (updates, backups, TLS) until managed
  services are introduced.
- Follow-up work:
  - CLAUDE.md: add build, test and lint commands once the repository is
    scaffolded, and link this ADR.
  - Separate ADRs: CRS strategy (US-104), map tile delivery and base map
    provider (US-205), hosting provider and deployment, API contract
    between backend and frontend (for example OpenAPI with generated
    TypeScript types).
  - Ticket: scaffold the multi-module backend and the frontend, with
    ArchUnit rules and CI.
