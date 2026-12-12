# ADR-0008: Modular monolith with a separate import process

- **Status:** Proposed
- **Date:** 2026-12-12
- **Deciders:** Philipp
- **Related:** ADR-0002, ADR-0003, ADR-0007, E1 (US-101 to US-106), E2, E3, E4, NFR-004, NFR-009

## Context

ADR-0002 chose a Spring Boot backend with the Clean Architecture modules
`domain`, `use-cases`, `adapters` and `app`, hosted with Docker Compose on
one EU VM. It describes the import as "a Spring Boot command-line job (or
batch profile) in the same codebase". It does not decide how the backend
is cut into deployable units: one application, several processes, or
microservices.

What the backend does:

- **Import (E1):** batch download of WFS data (heat supply areas, address
  points), transformation (ADR-0005) and storage in PostGIS. Runs a few
  times a year (R-004), takes minutes, needs much memory for parsing GML,
  and may fail when a source is down.
- **Search and lookup (E2, ADR-0003):** address search with type-ahead and
  point-in-polygon, under 2 seconds (NFR-003).
- **Building check (E3)** and **leads (E4):** small request/response
  features.
- **Map tiles (ADR-0006):** vector tiles of the heat layers.

One developer builds and runs everything on a small VM.

## Decision drivers

1. Little to operate for one developer: few deployments, no network
   calls between own services, simple logging.
2. Clear boundaries inside the code (NFR-009), so parts can be extracted
   later if needed.
3. The import must not slow down or crash the user-facing API, and an
   import failure must not affect it (NFR-004).
4. Memory budget of one small VM.

## Considered options

1. **Modular monolith, one process** for API and import
2. **Modular monolith with a separate import process** from the same
   codebase
3. **Microservices** (for example import, search, building check, leads
   as separate services)

### Option 1: one process

- Pro: simplest; one deployment.
- Con: an import competes with user requests for CPU and memory; an
  out-of-memory error during an import takes the API down (driver 3).

### Option 2: modular monolith with a separate import process

- Pro: one codebase, one build, one database; boundaries enforced in the
  build.
- Pro: import load and failures are isolated from the API; the import
  runs only when needed and uses no memory in between.
- Con: two Spring Boot entry points and two containers to configure.

### Option 3: microservices

- Pro: independent deployment and scaling per service.
- Con: solves problems of large teams that deploy independently, which
  do not exist here.
- Con: several deployments, network calls between services, distributed
  logging and tracing, API versioning between services, partial failures.
- Con: each service is another JVM on a small VM.

## Decision

Proposed: **Option 2, a modular monolith with a separate import
process.** Decision input from Philipp on 2026-12-12.

- **Layers:** the Clean Architecture modules of ADR-0002 (`domain`,
  `use-cases`, `adapters`, `app`) stay as they are.
- **Feature slices:** inside the layers, code is organised by feature
  area: `importing` (E1), `search` (E2: address search, lookup, map
  tiles), `buildingcheck` (E3) and `leads` (E4). Exact package names are
  set in the scaffolding ticket.
- **Rules, enforced by ArchUnit:** dependencies point inwards (CLAUDE.md);
  feature slices do not depend on each other's internals, only on shared
  domain types or explicit use case interfaces.
- **Two processes from one codebase:**
  - the **API application** (web, search, tiles, building check, leads),
    always running;
  - the **import application**, a second Spring Boot entry point (or
    profile, chosen in the scaffolding ticket) that runs an import and
    exits. It is started on demand or by a schedule (for example a
    scheduled container run on the VM) and writes to the same PostGIS
    database.
- **Data handover:** the import writes a new data version and switches to
  it only after a successful run, so the API keeps serving the last
  imported data when an import fails (NFR-004). Details are part of the
  US-101 tickets.
- **Consistent with ADR-0002:** ADR-0002 already describes the import as
  "a Spring Boot command-line job (or batch profile) in the same codebase"
  and does not require a single process; this ADR only fixes that choice.
  ADR-0007 (proposed in the same pull request) describes the backend as
  one codebase run as an API process and an import process. ADR-0002 is
  not changed or superseded.

A feature slice is extracted into its own service, in a new ADR, only when
there is a concrete reason, for example very different scaling needs, a
separate team, or the planned API for real estate agents and banks needing
separate operation.

## Consequences

- Positive: one build, one database, simple local setup; the API is
  protected from import load and failures.
- Positive: clean slices keep a later extraction possible.
- Negative: two entry points and containers to configure; shared code
  must stay free of web or batch specifics.
- Negative: the database is shared; the import must not hold long locks
  on tables the API reads (handled by the data version switch).
- Follow-up work:
  - Scaffolding ticket: create both entry points, the feature slice
    packages and ArchUnit rules for layers and slices, and add both
    containers to `docker-compose.yml`.
  - US-101 tickets: data version switch and how the import is scheduled.
