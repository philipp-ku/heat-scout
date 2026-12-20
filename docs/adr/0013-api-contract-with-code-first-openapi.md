# ADR-0013: API contract with code-first OpenAPI

- **Status:** Accepted
- **Date:** 2026-12-20
- **Deciders:** Philipp
- **Related:** #68, #71, #72, #73, #74, US-201, US-202, US-203, US-204,
  NFR-001, NFR-002, ADR-0002, ADR-0003, ADR-0006, ADR-0007, ADR-0008

## Context

Epic 2 adds the first HTTP endpoints of the backend that the frontend
calls: the address search (#71, US-201, US-204) and the heat supply area
lookup (#72, US-202, US-203). Vector tiles (#75) follow ADR-0006 and are
not part of this contract. ADR-0002 and ADR-0007 named the API contract
between backend and frontend as a separate decision (for example OpenAPI
with a generated client).

Constraints:

- Backend: Spring Boot 4.2.0 (`backend/gradle/libs.versions.toml`),
  Spring MVC (`spring-boot-starter-webmvc`).
- Frontend: TypeScript `~7.0.2` with React and Vite (`frontend/package.json`).
- Backend and frontend live in one repository and are released together
  (ADR-0007), so a change of the API and its consumer can land in one pull
  request.
- The typed address and the exact location of a user's home are personal
  data. They must not be logged or stored (NFR-001, NFR-002). Reverse
  proxies and servers log request URLs by default.
- The business model plans a later API for real estate agents and banks,
  so the contract should be publishable later.

Checked on 2026-12-20:

| Library | Version | License | Note |
|---|---|---|---|
| `org.springdoc:springdoc-openapi-starter-webmvc-api` | 3.3.0 (Maven Central, 2026-12-12) | Apache 2.0 | Parent POM is `spring-boot-starter-parent` 4.2.0; brings swagger-core 3.0.0 (Apache 2.0). The `-api` starter has no Swagger UI. |
| `openapi-typescript` (npm) | 7.13.0 | MIT | Peer dependency `typescript ^5.x`. |
| `@hey-api/openapi-ts` (npm) | 0.99.0 | MIT | Peer dependency allows TypeScript 6 and 7. |

TypeScript 7 (`typescript@7.0.2`) no longer exports the classic compiler
API from its main entry point; only a version module and `unstable/*`
entry points. Tested on 2026-12-20 with a small OpenAPI 3.1 document:

- `openapi-typescript` 7.13.0 cannot be installed next to TypeScript 7
  (npm `ERESOLVE` on the peer dependency); an npm `overrides` entry does
  not resolve it.
- `@hey-api/openapi-ts` 0.99.0 installs, but fails at start with
  `Cannot read properties of undefined (reading 'AnyKeyword')`, because it
  uses `ts.SyntaxKind` from TypeScript 7.
- Reproduction: a scratch package with `typescript` `~7.0.2` plus one
  generator as dev dependencies, `npm install`, then the generator's CLI
  on the document (`openapi-typescript spec.json -o out.d.ts`,
  `openapi-ts -i spec.json -o gen`).
- `openapi-typescript` 7.13.0 in a separate tool package with its own
  `typescript` 5.9.3 generates a `.d.ts` file that TypeScript 7.0.2
  compiles in strict mode; a wrong enum value is reported as a type error.

## Decision drivers

1. One source of truth: backend and frontend cannot drift apart unnoticed.
2. Low effort for a single developer; no hand-maintained duplicate types.
3. Privacy: no address or exact home location in URLs (NFR-001, NFR-002).
4. Few new dependencies, with clear licenses, that work with the pinned
   versions (Spring Boot 4.2, TypeScript 7).
5. A contract that can later be published for third parties.

## Considered options

1. **Code-first OpenAPI:** the Spring controllers are the source;
   springdoc generates the OpenAPI document; TypeScript types are
   generated from it.
2. **Contract-first OpenAPI:** a hand-written OpenAPI file is the source;
   server interfaces and the TypeScript client are generated from it.
3. **No OpenAPI:** REST/JSON with TypeScript types maintained by hand.

### Option 1: Code-first OpenAPI

- Pro: the code is the only source; the document cannot describe an
  endpoint that does not exist.
- Pro: little setup: one Spring starter, one type generator.
- Pro: Java records and Bean Validation annotations become schemas.
- Con: the document is only as good as the annotations; missing response
  cases or descriptions are easy to forget and must be reviewed.
- Con: the type generator does not run with TypeScript 7 in the frontend
  package and needs its own tool package (see Context).

### Option 2: Contract-first OpenAPI

- Pro: the contract is designed and reviewed before code.
- Pro: best fit for a public third-party API.
- Con: an OpenAPI generator for Spring server stubs adds a build step,
  generated code in the backend and its own template conventions.
- Con: more discipline for a single developer; two places change for
  every endpoint.

### Option 3: No OpenAPI, hand-written types

- Pro: no new dependencies.
- Con: mismatches show only at runtime or in end-to-end tests.
- Con: no document to publish for the later B2B API.

## Decision

Chosen option: **Option 1, code-first OpenAPI.** Decision input from Philipp on
2026-12-19 (decision card in the planning thread of Epic 2); accepted by
Philipp on 2026-12-20.

**Style**

- REST with JSON under the path prefix `/api/v1`. A breaking change for
  external consumers gets a new prefix; the own frontend moves with the
  backend in the same pull request.
- Field names in `camelCase`; dates as ISO 8601 strings; coordinates as
  `[longitude, latitude]` in EPSG:4326 (GeoJSON order, ADR-0005).
- Enumerations are upper-case string values that the schema lists.
- Errors use RFC 9457 problem details (`application/problem+json`) with
  Spring's `ProblemDetail`. Expected outcomes are not errors: "not found",
  "outside coverage" (US-204) and "no information" (US-202) are regular
  `200` responses with a result kind.

**Privacy**

- The typed address and the exact location of a searched address are
  never part of a URL path or query string. The address search and the
  area lookup are `POST` requests with a JSON body.
- Request bodies are not logged. No request or payload logging filter is
  enabled for these endpoints (for example Spring's
  `CommonsRequestLoggingFilter` or Tomcat access logs with body or query
  fields), and controllers and adapters do not log the address or the
  location. #71 and #72 each add a test that runs a search or lookup and
  asserts that the captured log output contains neither the typed text nor
  the coordinates.
- Vector tile URLs (ADR-0006) contain only tile coordinates; their logging
  rule stays as in ADR-0006.

**Backend**

- Dependency: `springdoc-openapi-starter-webmvc-api`, version in the
  version catalog (3.3.0 at the time of writing), only in `app-api` and
  the adapter module that contains the controllers. No Swagger UI.
- The OpenAPI document (OpenAPI 3.1, JSON) is committed as
  `api/openapi.json` in the repository root, next to `backend/` and
  `frontend/` (an addition to the layout of ADR-0007). The committed file
  is the only published form of the contract.
- A backend test starts the API context, reads the generated document and
  fails when it differs from `api/openapi.json`. Updating the committed
  file is one documented command; the implementation ticket (#71) chooses
  the exact mechanism.
- The document endpoint (`/v3/api-docs`) is disabled in production. The
  drift test enables it in its own test context, so neither the drift
  test nor the frontend code generation needs a running production API;
  the frontend generates its types from the committed file only.

**Frontend**

- `openapi-typescript` generates the types into a committed file
  `frontend/src/api/schema.d.ts`. It runs from its own tool package
  `frontend/tools/openapi-codegen/` with its own lockfile and a pinned
  TypeScript 5, because it does not run with TypeScript 7 (see Context).
  This tool package is also an addition to the layout of ADR-0007. An npm
  script in `frontend/` runs it.
- The frontend CI installs both packages with `npm ci` (in `frontend/` and
  in `frontend/tools/openapi-codegen/`). The repository has no automated
  dependency update tool today; if one is added, it must cover both
  lockfiles.
- The frontend CI regenerates the file and fails when it differs from the
  committed one.
- Requests use `fetch` with the generated types. A runtime client library
  is not part of this decision.

**CI**

- Changes to `api/openapi.json` run both the backend and the frontend CI
  jobs (`.github/scripts/detect-changed-areas.sh`).

## Consequences

- Positive: a changed endpoint either updates `api/openapi.json` and the
  frontend types in the same pull request, or CI fails.
- Positive: the committed document can later be published for the B2B
  API without new tooling.
- Positive: addresses and home locations stay out of access logs by
  design.
- Negative: `POST` responses are not cached by browsers or proxies; at
  prototype traffic this does not matter.
- Negative: the frontend has a second small npm package with TypeScript 5
  only for code generation. When `openapi-typescript` supports
  TypeScript 7, it moves into `frontend/package.json` without a new ADR.
- Negative: reviews must check that every response case of an endpoint is
  described.
- Option 2 (contract-first) is worth revisiting in a new ADR when the
  first external consumer of the B2B API is planned, because a public
  contract then changes more slowly than the code.
- Follow-up work:
  - #71 adds springdoc, `api/openapi.json`, the drift test, the
    production switch and the CI path rule.
  - #73 adds the tool package, the generated types and the frontend drift
    check.
  - CLAUDE.md lists ADR-0013 under the tech stack and the accepted ADRs
    in the pull request that accepts it; the regenerate commands follow
    under "Build, test and lint" with #71 and #73.
  - #71 adds a check for documented response cases to
    `.claude/agents/reviewer.md`.
