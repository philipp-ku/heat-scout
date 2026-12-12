# ADR-0007: Monorepo for backend, frontend and documentation

- **Status:** Proposed
- **Date:** 2026-12-12
- **Deciders:** Philipp
- **Related:** ADR-0001, ADR-0002, ADR-0008, scaffolding ticket (to be created)

## Context

ADR-0002 chose a Java/Spring Boot backend, a React/Vite/MapLibre frontend
in TypeScript and PostgreSQL/PostGIS, deployed with Docker Compose on one
EU VM. It proposed one repository with a multi-module backend and a
frontend folder but did not decide the repository layout. The scaffolding
ticket needs that decision.

Constraints:

- One developer.
- CLAUDE.md requires one branch and one pull request per ticket, with a
  review per pull request. Most user stories (for example US-202, US-205)
  touch backend and frontend.
- CLAUDE.md, the ADRs, `docs/`, the agents in `.claude/agents/` and the
  `@claude` workflows (ADR-0001) are the shared rules for all code.

## Decision drivers

1. One ticket leads to one pull request and one review.
2. One source of truth for rules, requirements and ADRs.
3. API changes and their consumers change together.
4. CI stays simple and fast.
5. Little overhead for one developer.

## Considered options

1. **Monorepo** with `backend/`, `frontend/` and shared documentation
2. **Separate repositories** for backend and frontend (and possibly docs)

### Option 1: Monorepo

- Pro: a story that touches backend and frontend is one pull request with
  one review, as CLAUDE.md requires.
- Pro: CLAUDE.md, ADRs, `docs/`, agents and workflows exist once.
- Pro: an API change and the frontend change that uses it land in the
  same commit.
- Pro: path filters in CI run Java jobs only when `backend/` changes and
  frontend jobs only when `frontend/` changes.
- Con: two toolchains (JDK with Maven or Gradle, Node.js) in one
  repository; CI and local setup must handle both.
- Con: repository access cannot be split by part (not needed now).

### Option 2: Separate repositories

- Pro: independent release cycles and access rights per repository.
- Con: one story needs two coordinated pull requests and two reviews.
- Con: rules, agents and workflows are duplicated or need a shared
  mechanism.
- Con: the API contract must be versioned and published between
  repositories from the start.

## Decision

Proposed: **Option 1, a monorepo.** Decision input from Philipp on
2026-12-12.

Layout (exact module and build file names are set in the scaffolding
ticket):

```text
backend/            Spring Boot, multi-module: domain, use-cases, adapters, app
frontend/           React + Vite + MapLibre GL JS (TypeScript)
docs/               requirements, ADRs, data sources, open questions
.github/            workflows (path-filtered CI, ADR-0001)
.claude/            agents
CLAUDE.md
docker-compose.yml  local and VM setup (ADR-0002)
```

- CI uses path filters: backend jobs on changes in `backend/`, frontend
  jobs on changes in `frontend/`, the docs check (ADR-0001) on changes in
  documentation.
- Later, an OpenAPI description of the backend API and a TypeScript client
  generated from it secure the contract between backend and frontend. The
  API contract is a separate decision.
- The backend is one codebase, run as an API process and a separate
  import process (ADR-0008); the module boundaries inside it are enforced
  with ArchUnit.

Separate repositories become worth reconsidering, in a new ADR, when
separate teams work on backend and frontend, when they need clearly
different release cycles, or when parts of the code must be shared with
different access rights (for example a public API client).

## Consequences

- Positive: one pull request per ticket across backend and frontend; one
  place for rules and documentation.
- Positive: atomic changes of API and frontend.
- Negative: the repository needs both toolchains; CI must be set up with
  path filters to stay fast.
- Follow-up work:
  - Scaffolding ticket: create `backend/` and `frontend/`, the build
    files, `docker-compose.yml` and path-filtered CI jobs, then add the
    build, test and lint commands to CLAUDE.md.
  - Separate ADR for the API contract (OpenAPI, generated client).
