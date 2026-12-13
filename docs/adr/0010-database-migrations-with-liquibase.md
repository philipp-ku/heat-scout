# ADR-0010: Database migrations with Liquibase

- **Status:** Proposed
- **Date:** 2026-12-13
- **Deciders:** Philipp
- **Related:** #23, US-101, ADR-0002, ADR-0005, ADR-0008

## Context

The PostGIS schema for heat supply areas (#23, US-101) is the first
database schema of HeatScout. The schema must be versioned, applied the
same way locally, in Testcontainers tests, in CI and on the VM, and it
must be in place before the API or the import application uses it
(ADR-0008). The backend runs on Spring Boot 4.2 with Gradle (ADR-0002).
Geometries are stored as `geometry(..., 4326)` with GiST indexes
(ADR-0005). The project is a side project of a single developer.

Facts checked on 2026-12-13:

- Spring Boot 4 moved both integrations into their own starters,
  `spring-boot-starter-liquibase` and `spring-boot-starter-flyway`. The
  Spring Boot 4.2.0 BOM manages Liquibase 5.0.4 and Flyway 12.11.0.
- Liquibase Community 5.0 and later is licensed under FSL-1.1-ALv2
  (Functional Source License with Apache 2.0 future license): free use is
  allowed for any purpose except a "Competing Use", that is offering the
  software in a competing commercial product or service; each version
  becomes Apache 2.0 two years after release. Paid "Liquibase Secure"
  adds, among others, targeted rollback of single changesets, drift
  detection and policy checks.
- The Flyway engine (Community) is licensed under Apache 2.0. Undo
  migrations, dry runs and cherry-picking need a paid edition; since May
  2025 Flyway Teams is sold only to existing customers, otherwise
  Enterprise. Since Flyway 10, PostgreSQL support needs the extra module
  `flyway-database-postgresql`.

Sources: Spring Boot 4.2.0 BOM on Maven Central
(<https://repo1.maven.org/maven2/org/springframework/boot/spring-boot-dependencies/4.2.0/spring-boot-dependencies-4.2.0.pom>),
Liquibase license text
(<https://github.com/liquibase/liquibase/blob/master/LICENSE.txt>),
Liquibase announcement of the license change
(<https://www.liquibase.com/blog/liquibase-community-for-the-future-fsl>),
Liquibase Community vs Secure
(<https://www.liquibase.com/community-vs-secure>), Flyway license text
(<https://github.com/flyway/flyway/blob/main/LICENSE.txt>), Flyway Teams
availability (reseller page, Redgate's own page was not reachable:
<https://www.componentsource.com/fr/product/flyway/licensing>), Flyway undo
requires Teams
(<https://productsupport.red-gate.com/hc/en-us/community/posts/24973588563101-Does-Flyway-Community-edition-supports-undo>).

## Decision drivers

1. Reliable, repeatable schema changes for PostGIS (geometry types, GiST
   indexes, extensions) with plain SQL.
2. Free features sufficient for a single developer, including a way to
   roll back during prototyping.
3. First-class Spring Boot 4 auto-configuration and easy use with
   Testcontainers.
4. A license that does not restrict the business model (free app, leads,
   later a paid API).
5. Low learning effort: the developer has good experience with Liquibase.

## Considered options

1. Liquibase with changelogs in the formatted SQL format
2. Liquibase with XML or YAML changelogs
3. Flyway Community with versioned SQL scripts

### Option 1: Liquibase, formatted SQL changelogs

- Pro: rollback by tag, count or date is free in Community; the rollback
  SQL is written in the changeset itself (`--rollback`).
- Pro: plain SQL, so PostGIS types, GiST indexes and `CREATE EXTENSION`
  work without abstraction gaps.
- Pro: contexts, labels and preconditions are available if needed later.
- Pro: the developer knows Liquibase.
- Con: FSL-1.1-ALv2 is not an OSI open source license. HeatScout does
  not offer a database change management product, so the "Competing
  Use" restriction does not apply. The planned paid API for real estate
  agents and banks offers heat plan data, not database change
  management, so it is not a competing use either.
- Con: more concepts than Flyway (changesets, `DATABASECHANGELOG` lock,
  contexts).

### Option 2: Liquibase, XML or YAML changelogs

- Pro: database-independent change types and automatic rollback for many
  of them.
- Con: the abstract change types do not model PostGIS geometry columns
  and GiST indexes well, so many changesets would fall back to `sql`
  blocks; database independence has no value with PostGIS only.

### Option 3: Flyway Community

- Pro: very simple model (`V1__…sql`), Apache 2.0.
- Pro: plain SQL, PostGIS works directly.
- Con: no undo in Community; mistakes are fixed forward only.
- Con: the paid editions are moving towards Enterprise only.

## Decision

Proposed: **Option 1, Liquibase with changelogs in the formatted SQL
format.** Decision input from Philipp on 2026-12-13.

- Dependency: `spring-boot-starter-liquibase`; the version comes from the
  Spring Boot BOM via the version catalog.
- Changelogs live in the module that owns persistence (`adapters`, path
  chosen in #23) under `db/changelog/`, with one master changelog that
  includes numbered SQL files.
- Every changeset has an author and id and a `--rollback` statement.
  For a change that cannot be rolled back, the changeset explains this in
  a comment instead.
- Applied changesets are never edited; changes are new changesets.
- Which application applies the migrations at startup (API, import or
  both with the Liquibase lock) is decided in #23.
- Testcontainers tests apply the same changelogs to a fresh PostGIS
  container.

## Consequences

- Positive: free rollback during prototyping, plain SQL for PostGIS, a
  tool the developer already knows.
- Negative: a source-available rather than OSI open source dependency;
  if Liquibase changes its license terms again, a later ADR may replace it
  (SQL changelogs keep a switch to Flyway cheap).
- Negative: Liquibase Secure features (targeted rollback, drift
  detection) are not available; not needed for the prototype.
- Follow-up work: #23 adds the starter, the master changelog and the
  first schema; `docs/` and CLAUDE.md list ADR-0010 once accepted.
