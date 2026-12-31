# MyHeatPlan

Web app that shows municipal heat plans (kommunale Wärmepläne) on a map.
A user enters an address and sees whether district heating or a heat
network is planned there and from when, plus heat pump suitability and
a referral to qualified installers.

## Language

- Everything on GitHub is in English: code, identifiers, code comments,
  commit messages, branch names, issues, pull requests, review comments
  and all files in this repository (including `docs/` and requirements).
- Conversation with the developer in the terminal is in **German**.
- German domain terms may appear in code only where they are official
  data fields (e.g. WFS attribute names such as `wvg_2025`). Map them to
  English names at the adapter boundary.
- User-facing texts of the web app are never written in components.
  They live in message catalogs: English is the source catalog
  (`frontend/src/i18n/locales/en.ts`), German and further languages are
  translations typed against it
  ([ADR-0014](docs/adr/0014-frontend-internationalisation-with-i18next.md)).
  Translation catalogs are the only non-English files of the frontend.
  German example texts and terms of the user interface are allowed in
  `docs/brand.md`.
  Texts in all languages do not address the user directly but use neutral
  wording (e.g. "diese Adresse", not "Ihre Adresse"), decided by the
  developer on 2026-12-28 and enforced by `neutralWording.test.ts`.
  English imperatives without a pronoun are allowed (e.g. "Please try
  again later.").

## Status

- Phase: requirements analysis, then prototype.
- Scope: Berlin and Hamburg only. Other cities and NRW come later.
- Side project of a single developer (maps, cloud).
- Tech stack: **decided**, see the accepted ADRs below. Do not introduce
  further frameworks, languages or infrastructure without asking first.
  Build, test and lint commands: see "Build, test and lint" below.
  - Backend: Java with Spring Boot, GeoTools, Hibernate Spatial/JTS;
    tests with JUnit, Testcontainers (PostGIS) and ArchUnit
    ([ADR-0002](docs/adr/0002-tech-stack-for-the-prototype.md))
  - Frontend: TypeScript with React, Vite and MapLibre GL JS (ADR-0002)
  - Database: PostgreSQL with PostGIS (ADR-0002)
  - Hosting: Docker containers on one EU VM, provider not chosen yet
    (ADR-0002)
  - Geocoding: own address index from the official address data of
    Berlin and Hamburg
    ([ADR-0003](docs/adr/0003-geocoding-with-official-address-data.md))
  - Domain model for heat supply areas: outlook statements
    ([ADR-0004](docs/adr/0004-unified-heat-supply-area-model.md))
  - Coordinate reference system: all geometries stored in EPSG:4326,
    transformed at import with PostGIS
    ([ADR-0005](docs/adr/0005-coordinate-reference-system-strategy.md))
  - Base map and tiles: self-hosted Protomaps PMTiles (OSM), heat layers
    via PostGIS `ST_AsMVT`
    ([ADR-0006](docs/adr/0006-base-map-and-vector-tiles.md))
  - Repository: monorepo with `backend/` and `frontend/`
    ([ADR-0007](docs/adr/0007-monorepo-structure.md))
  - Backend structure: modular monolith with a separate import process
    ([ADR-0008](docs/adr/0008-modular-monolith-with-separate-import-process.md))
  - Database migrations: Liquibase with SQL changelogs
    ([ADR-0010](docs/adr/0010-database-migrations-with-liquibase.md))
  - Test coverage: JaCoCo method check per module, diff-cover report for
    pull requests
    ([ADR-0012](docs/adr/0012-method-coverage-with-jacoco.md))
  - API contract: REST/JSON under `/api/v1`, code-first OpenAPI with
    springdoc, committed `api/openapi.json`, TypeScript types generated with
    openapi-typescript; addresses and locations only in POST bodies
    ([ADR-0013](docs/adr/0013-api-contract-with-code-first-openapi.md))
  - Internationalisation: i18next with react-i18next, English source
    catalog, German translation typed against it, language from the
    browser with English fallback
    ([ADR-0014](docs/adr/0014-frontend-internationalisation-with-i18next.md))
  - Building check: one area table with typed detail tables, data versions
    per source and data set, own lookup endpoint, suitability hint derived
    in the backend domain
    ([ADR-0015](docs/adr/0015-building-check-data-model-and-api.md))
  - Facts of a single building: shown only if the address point is inside
    exactly one building
    ([ADR-0016](docs/adr/0016-facts-of-a-single-building.md))
  - Roof orientation and solar yield: all roof sides without geometry in the
    solar import, yield of Hamburg from the city, of Berlin from a static table
    ([ADR-0017](docs/adr/0017-roof-orientation-and-solar-yield.md))
  - Security review: separate agent with structured result, published by a
    script; vulnerabilities on `main` only as private draft advisories
    ([ADR-0018](docs/adr/0018-separate-security-review.md))

## Data sources

Details are maintained in `docs/data-sources.md`.

- **Berlin:** WFS `https://gdi.berlin.de/services/wfs/waermeplanung`
  - License: Creative Commons Attribution 4.0 (CC BY 4.0),
    **attribution required**
  - CRS: EPSG:25833
  - Heat supply areas for 2025–2045 (layers `aa`–`ae`), plus building age,
    building type, heat generators, potentials.
- **Hamburg:**
  - WFS `https://geodienste.hamburg.de/wfs_aktuelle_waermeversorgung_kwp`
    (dl-de/zero-2-0)
  - Geothermal potential WFS (dl-de/zero-2-0)
  - Heat pump potential WFS (dl-de/by-2-0, **attribution required**)
  - Target scenario WFS `https://geodienste.hamburg.de/wfs_zielszenario_kwp`
    with the planned network expansion (DS-HH-04, dl-de/by-2-0,
    **attribution required**; answers Q-001)
  - Solar potential WFS
    `https://geodienste.hamburg.de/wfs_solarpotenzialanalyse` (DS-HH-06,
    dl-de/by-2-0, **attribution required**)
- Every new data source must be added to `docs/data-sources.md` with its
  license **before** it is used in code.

## Business model

- Free for end users.
- Revenue: leads for heating installers and energy consultants,
  municipal utilities (Stadtwerke), later an API for real estate agents
  and banks.
- The app gives orientation only, not advice. A liability disclaimer
  must be visible in the UI.

## Requirements

- Location: `docs/requirements/`, one file per epic (`E1-*.md`, `E2-*.md`, …).
- User story format:
  - ID `US-xxx`
  - "As a … I want … so that …"
  - Acceptance criteria as **Given / When / Then**
  - Fields: Epic, Priority (MoSCoW), Effort (S/M/L), Depends on, Data source
- Non-functional requirements: `docs/nfr.md`
- Open questions: `docs/open-questions.md` with IDs `Q-xxx`
- Product vision: `docs/vision.md`
- Brand basics (name, claim, logo, colours, typeface): `docs/brand.md`
- Stories will later be turned into GitHub issues by a script, so keep
  the format strict.

## Code and architecture

- **Clean Architecture:** Domain → Use Cases → Adapters → Frameworks.
  Dependencies point inwards only. The domain knows nothing about WFS,
  databases or the UI.
- **Clean Code:** small functions, meaningful names, no duplication,
  no dead code paths.
- **Conventional Commits** (`feat:`, `fix:`, `test:`, `refactor:`, `docs:`,
  `chore:`) with an issue reference, e.g. `feat(search): geocode address (#12)`.
- One branch and one pull request per ticket, named as described in
  "Branch naming" below.

## Branch naming

Mandatory for every branch, including Claude sessions and the Claude
GitHub Action.

- Format: `<type>/<issue-number>-<short-description>`,
  e.g. `feat/12-geocode-address`, `docs/13-q005-boundary-lookup`.
- `<type>` is one of `feat`, `fix`, `docs`, `refactor`, `test`, `chore`
  and matches the Conventional Commit type of the work. The Claude GitHub
  Action takes it from the issue's type label, see ADR-0001.
- `<short-description>`: English, lowercase, kebab-case, 2–5 words.
- Every branch needs a GitHub issue. If none exists, create it first.
- Never push auto-generated names such as `claude/...` or
  `project-thread-...`. If a session starts on such a branch, create and
  push a correctly named branch before the first commit is pushed.

## Build, test and lint

Prerequisites: JDK 25, Docker (for Testcontainers and Compose),
Node.js 26 (LTS, see `frontend/.nvmrc`).

Backend (in `backend/`): Gradle with Kotlin DSL, convention plugins in
`build-logic/`. All versions live only in the version catalog
`backend/gradle/libs.versions.toml`; never put a version into a
`build.gradle.kts`.

- `./gradlew build`: compile, all tests (unit, ArchUnit,
  Testcontainers), the JaCoCo method coverage check and report
  (ADR-0012) and `spotlessCheck`; must be green before a PR
- `./gradlew test`: tests only
- `./gradlew spotlessApply`: format the Java code (palantir-java-format)
- `./gradlew :app-api:test --tests '*OpenApiContractTest' -PupdateOpenApi`:
  regenerate the committed `api/openapi.json` after an intended API
  change (ADR-0013); the drift test fails if it is out of date

Local stack (in the repository root, `docker-compose.yml`):

- `docker compose up --build db api`: PostGIS and the API on port
  8080; health at `http://localhost:8080/actuator/health`
- `docker compose --profile import run --rm import --source=berlin`: one
  import run of one source (`berlin`, `berlin-addresses`,
  `berlin-buildings`, `berlin-geothermal-permission`,
  `berlin-ground-source-yield`, `berlin-solar-potential`, `hamburg`,
  `hamburg-addresses`, `hamburg-heat-pump-potential`, `hamburg-heating-mix`
  or `hamburg-solar-potential`); runs of different sources may run in
  parallel
- `./scripts/refresh-all-sources.sh`: refresh all sources with one step;
  builds the api and import images, starts db and api, runs one import
  per source in parallel, prints the exit status per source and exits
  with 1 if any source failed
- `./scripts/build-basemap.sh [YYYYMMDD]`: create the tile file of the
  self-hosted base map with Docker (see `docs/basemap.md`); the map is empty
  until the script has run
- `./scripts/create-hamburg-snapshot.sh <directory>`: store the responses of
  the Hamburg WFS as a snapshot, so that cloud sessions can run the Hamburg
  imports without access to the service (see `docs/hamburg-snapshot.md`);
  never commit a snapshot
- `docker compose down -v`: stop and delete the local database

Scripts (in `scripts/`; Bash 4 or later and shellcheck must be installed
locally):

- `npm ci`: install Bats
- `npm test`: Bats tests of the scripts; the snapshot replay tests need Docker
- `shellcheck refresh-all-sources.sh build-basemap.sh create-hamburg-snapshot.sh test/fake-bin/docker test/fake-bin-basemap/docker test/fake-bin-snapshot/curl ../.github/scripts/publish-security-review.sh test/fake-bin-security-review/gh`:
  lint

Frontend (in `frontend/`):

- `npm ci`: install dependencies
- `npm run dev`: development server
- `npm run lint`: oxlint
- `npm run knip`: unused files, exports and dependencies, and imported
  packages missing in `package.json`; exceptions are in `knip.jsonc`
- `npm run typecheck`: TypeScript check
- `npm test`: Vitest
- `npm run build`: production build
- `npx playwright install chromium` once, then `npm run test:e2e`: browser
  tests of the production build with a small tile fixture
- `npm ci --prefix tools/openapi-codegen` once, then `npm run generate:api`:
  regenerate `src/api/schema.d.ts` from `api/openapi.json` after an API
  change (ADR-0013); CI fails if the committed file is out of date

## Testing rules (backend)

Binding for all production code under `backend/*/src/main/java`.
The first rule (one test class per production class, with the
exceptions below) is checked automatically by an ArchUnit test in
`architecture-tests`. Method coverage is checked by the JaCoCo
verification in `./gradlew build` (ADR-0012): every method of a
production class must be executed by a test of the same module; only
`ApiApplication` and the `main` method of `ImportApplication` are
excluded. Whether a test also checks the result stays a review topic.

- **Reports:** per module in `build/reports/jacoco/test/html`, for the
  whole backend in
  `coverage-report/build/reports/jacoco/testCodeCoverageReport/html`.
- **No `Generated` annotations.** Annotations whose simple name contains
  `Generated` hide code from JaCoCo and are forbidden in production code
  (ArchUnit rule).
- **Configuration classes only in the application modules.** Classes
  with `@Configuration` (including meta-annotated ones such as
  `@SpringBootApplication`) or `@ConfigurationProperties` live only in
  `app-api` and `app-import`, where the context test executes them
  (ArchUnit rule).

- **One test class per production class.** Every production class has a
  test class named `<ClassName>Test` in the same package of the same
  Gradle module (`src/test/java`). Nested and anonymous classes are
  tested through their enclosing class; the public and protected methods
  of a nested class (e.g. a builder) still need a test there.
- **Every public and protected method is tested.** Each public and
  protected method, including constructors with logic (validation,
  normalisation), is called and checked by at least one test.
  Private and package-private methods are tested through the methods
  that use them, never made visible for testing.
- **Kind of test.** Domain and use case classes get plain unit tests
  without Spring, database or network. Adapter classes whose behaviour
  depends on PostGIS or another real system may be covered by an
  integration test (Testcontainers) in their `<ClassName>Test` class.
- **Abstract classes** are tested through a minimal concrete subclass in
  the test sources, or through the tests of one real subclass that
  covers all inherited public and protected methods.
- **"In the end" means per pull request.** Every pull request that adds
  or changes a production class leaves that class compliant with this
  rule, including classes that existed before this rule. The goal is
  that every backend class is compliant. In the TDD flow the confirmed
  plan names the classes and methods, and the test-writer covers them.

### Exceptions

The following need no test of their own. Anything else needs the
developer's explicit approval, recorded in the pull request description.

The pull request that adds a class exempted because a context test
covers it also adds that context test if it does not exist yet.

- `package-info.java` and `module-info.java`
- Spring Boot application classes (`@SpringBootApplication` with only
  `main`); covered by the context smoke test of their module, which is
  mandatory
- Pure configuration classes (`@Configuration` with only `@Bean`
  wiring, `@ConfigurationProperties` records without logic); covered by
  the context test of the application module that loads them, which is
  mandatory
- Members the compiler generates: record accessors, `equals`,
  `hashCode` and `toString` of records, enum `values` and `valueOf`.
  Hand-written methods in records and enums are not exempt.
- Simple getters and setters that only read or assign a field, and
  constructors that only assign their arguments to fields (including
  `super(...)` calls); they need no test of their own, but must be
  executed by a test of the same module. Accessors and constructors with
  logic (validation, normalisation, defensive copies, derived values)
  are not exempt.
- Interfaces without `default` or `static` methods (ports); they are
  tested through their implementations
- Exception classes whose constructors only pass arguments to `super`;
  they need no test of their own, but must be executed by a test of the
  same module
- Test fixtures and test support code under `src/test`

## Architecture decisions (ADRs)

Architecturally significant decisions are recorded as Architecture
Decision Records in `docs/adr/`.

- **When an ADR is required:** any decision that is hard to reverse or
  affects more than one ticket, in particular:
  - choosing or replacing a language, framework, library with broad
    impact, database, hosting or other infrastructure
  - changing layer boundaries, module structure or dependency rules
  - adding a new external data source or API integration pattern
    (in addition to the entry in `docs/data-sources.md`)
  - cross-cutting concerns: authentication, persistence, caching,
    coordinate reference systems, error handling, logging, deployment
  - deviating from a rule in this file or from an accepted ADR
- **Not required:** decisions local to one ticket that can be changed
  without touching other code (naming, internal helpers, test layout).
- **Format:** one Markdown file per decision,
  `docs/adr/NNNN-short-title-in-kebab-case.md`, numbered sequentially
  (`0001`, `0002`, …), based on `docs/adr/0000-template.md`
  (sections: Status, Context, Decision drivers, Considered options,
  Decision, Consequences).
- **Statuses:** `Proposed` → `Accepted` or `Rejected`; later
  `Deprecated` or `Superseded by ADR-NNNN`.
- **Immutability:** an accepted ADR is not rewritten. To change a
  decision, write a new ADR and set the old one to
  `Superseded by ADR-NNNN`. Only status changes and typo fixes are
  allowed in accepted ADRs.
- **Process:**
  1. Claude stops and asks the developer before making an architectural
     change (see "Tech stack" under Status). It presents the options
     with trade-offs and a recommendation.
  2. Claude writes the ADR with status `Proposed` and opens it as its
     own pull request (`docs(adr): …`), or as the first commit of the
     ticket's pull request if the decision is small.
  3. The developer decides. Only after the ADR is `Accepted` may code
     that depends on it be written.
  4. Implementation pull requests reference the ADR they rely on
     (e.g. "Implements ADR-0003").
- **Review:** a pull request that makes an architectural change without
  an accepted ADR, or contradicts an accepted ADR, is a **Critical**
  finding.
- Accepted ADRs:
  - [ADR-0001](docs/adr/0001-claude-github-action-and-docs-ci.md):
    Claude GitHub Action and docs CI
  - [ADR-0002](docs/adr/0002-tech-stack-for-the-prototype.md): tech stack
    for the prototype
  - [ADR-0003](docs/adr/0003-geocoding-with-official-address-data.md):
    geocoding with official address data
  - [ADR-0004](docs/adr/0004-unified-heat-supply-area-model.md): unified
    domain model for heat supply areas
  - [ADR-0005](docs/adr/0005-coordinate-reference-system-strategy.md):
    coordinate reference system strategy
  - [ADR-0006](docs/adr/0006-base-map-and-vector-tiles.md): base map and
    vector tile delivery
  - [ADR-0007](docs/adr/0007-monorepo-structure.md): monorepo for
    backend, frontend and documentation
  - [ADR-0008](docs/adr/0008-modular-monolith-with-separate-import-process.md):
    modular monolith with a separate import process
  - [ADR-0009](docs/adr/0009-run-claude-review-after-ci.md): run the
    Claude review only after CI has passed
  - [ADR-0010](docs/adr/0010-database-migrations-with-liquibase.md):
    database migrations with Liquibase
  - [ADR-0012](docs/adr/0012-method-coverage-with-jacoco.md): method
    coverage with JaCoCo
  - [ADR-0013](docs/adr/0013-api-contract-with-code-first-openapi.md):
    API contract with code-first OpenAPI
  - [ADR-0014](docs/adr/0014-frontend-internationalisation-with-i18next.md):
    frontend internationalisation with i18next
  - [ADR-0015](docs/adr/0015-building-check-data-model-and-api.md):
    building check data model and API
  - [ADR-0016](docs/adr/0016-facts-of-a-single-building.md):
    facts of a single building
  - [ADR-0017](docs/adr/0017-roof-orientation-and-solar-yield.md):
    roof orientation and solar yield
  - [ADR-0018](docs/adr/0018-separate-security-review.md):
    separate security review with private reporting of live findings

## Development process

1. **Story → tickets.** The developer and Claude pick a user story together
   and derive, in dialogue, tickets that Claude can solve on its own.
   Each ticket references its story (`US-xxx`) and has its own acceptance
   criteria. Tickets are created as GitHub issues.
2. **Planning per ticket.** Claude analyses the ticket, asks questions if
   anything is unclear and presents a plan. The plan **must** include the
   tests that verify the ticket (what is tested, on which level, which
   cases including edge cases) and must satisfy the
   "Testing rules (backend)" above. **No implementation starts without the
   developer's explicit confirmation.**
3. **Tests first (TDD).** The `test-writer` agent writes the tests according
   to the confirmed plan. The tests must fail before implementation starts.
4. **Implementation.** The `implementer` agent writes the code until all
   tests pass. It must **not** change tests silently. If a test change is
   needed, it stops, explains why and asks the developer. Every test
   change is also listed explicitly in the pull request description.
5. **Pull request.** Claude opens a PR that references the issue and
   contains a summary, the test results and a list of all test changes
   made after the test-writer phase (or "none").
6. **Review.** The `reviewer` agent reviews the PR and reports findings in
   three categories:
   - **Critical:** must be fixed before merge (bugs, security, violations
     of the architecture rules, missing or insufficient tests, including
     violations of the "Testing rules (backend)")
   - **Important:** should be fixed (maintainability, clean code violations)
   - **Note:** optional (style, ideas)

   It ends with a recommendation: **Approve**, **Approve with changes** or
   **Request changes**. The developer decides about the merge.
7. **Security review.** The `security-reviewer` agent judges the security of
   the PR in the context of the whole application, in parallel to step 6
   ([ADR-0018](docs/adr/0018-separate-security-review.md)). Its own comment
   shows one of the first three results; the alert is added if it applies:
   - **Not relevant:** the change does not affect security
   - **Approved:** only findings of severity Low or none
   - **Fix before merge:** a new finding of severity Medium, High or
     Critical; the job is red
   - **Security alert:** a vulnerability already exists on `main`; the
     details are only in a private draft security advisory

   A red job means "Fix before merge" or "Review failed" (no valid result,
   or the private report failed) or that the comment could not be posted;
   none of these is an approval, and neither is a green job without a
   comment. Vulnerabilities on `main` are never
   described in public: not in comments, issues, commit messages or branch
   names. If the workflow cannot run, Claude runs the agent by hand and
   tells the developer about live findings only in the conversation.

## Working rules

- Answer in German in the terminal; be concise and structured.
- Never invent data fields, licenses or API behaviour. Record anything
  unclear as a `Q-xxx` entry in `docs/open-questions.md`.
- Before changing code, name the ticket and story it belongs to.
- Never merge a pull request yourself.
