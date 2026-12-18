# ADR-0012: Method coverage with JaCoCo

- **Status:** Proposed
- **Date:** 2026-12-18
- **Deciders:** Philipp
- **Related:** #35, #30, #34, ADR-0002, ADR-0008, ADR-0009

## Context

The "Testing rules (backend)" in `CLAUDE.md` (#30) require that every
public and protected method of production code is called and checked by
at least one test. The class-level part of the rule (one `<ClassName>Test`
per production class) is enforced by an ArchUnit test in
`architecture-tests` (#34). The method-level part is only checked by the
reviewer agent, which reads diffs and can miss a method.

A coverage tool measures which methods the tests execute and can fail the
build when a method is not executed. It is a new build tool with an
effect on every backend module, the CI workflow and every future pull
request, so it needs an ADR.

Constraints:

- Build: Gradle 9 with Kotlin DSL, convention plugins in
  `backend/build-logic`, all versions only in
  `backend/gradle/libs.versions.toml`.
- Java 25 (ADR-0002). JaCoCo officially supports Java 25 since 0.8.14;
  the current release is 0.8.16 (2026-10-24, Maven Central), which
  officially supports up to Java 27.
- Modules (ADR-0008): `domain`, `use-cases`, `adapters`, `app-api`,
  `app-import` (production) and `architecture-tests` (tests only).
- The exceptions in `CLAUDE.md` must not count as missing coverage.
- CI runs `./gradlew build` in `.github/workflows/backend.yml`, which is
  called from `ci.yml` (ADR-0009).

## Decision drivers

- Turn the method rule from a review check into an automatic check.
- No false failures for the exceptions in `CLAUDE.md`.
- Gradle-native, little custom build code, nothing to host.
- Fast enough for every build; no extra service or account.
- A report a developer and the reviewer agent can read.

## Considered options

1. JaCoCo with per-module verification of the method counter
   (missed methods = 0) and an aggregated report
2. JaCoCo report only, no build failure (review reads the report)
3. JaCoCo plus a custom verification task that reads the XML report and
   the class files and counts only public and protected methods
4. External coverage service (e.g. Codecov, SonarQube Cloud)

### Option 1: JaCoCo, per-module verification, aggregated report

Gradle's core `jacoco` plugin in a new convention plugin
`heatscout.jacoco-conventions`, applied to the five production modules.
`jacocoTestCoverageVerification` checks the `METHOD` counter per class
with `MISSEDCOUNT` maximum `0` and runs as part of `check`, so
`./gradlew build` fails. Gradle's core `jacoco-report-aggregation`
plugin in a small new module `coverage-report` (no sources) creates one
HTML and XML report for all production modules.

How the exceptions in `CLAUDE.md` are handled:

| Exception | Handling |
| --- | --- |
| `package-info.java`, `module-info.java` | contain no code, no counter |
| Interfaces without `default`/`static` methods | contain no code, no counter |
| Record accessors, `equals`, `hashCode`, `toString` | filtered by JaCoCo (compiler-generated) |
| Enum `values`, `valueOf` | filtered by JaCoCo |
| Private empty no-argument constructors | filtered by JaCoCo |
| Spring Boot application classes (only `main`) | excluded by class name pattern `**/*Application.class`; `main` is not run by the context test |
| Pure configuration classes (`@Bean` methods, `@ConfigurationProperties` records) | not excluded: the mandatory context test calls every `@Bean` method |
| Simple getters/setters, field-assigning constructors, exceptions with `super` constructors only | not excluded: they need no test **of their own**, but they must be executed by some test of the same module |
| Test fixtures, code under `src/test` | not instrumented as production code |

- Pro: uses only Gradle core plugins and the JaCoCo tool version from the
  version catalog; a few lines of build code.
- Pro: per-module verification matches the testing rule (the test lives
  in the same Gradle module); an adapter method covered only by an
  `app-api` test does not count.
- Pro: the aggregated report shows the whole backend in one place and
  can be uploaded as a CI artifact.
- Con: JaCoCo cannot filter by visibility. Private and package-private
  methods (including lambda bodies) count too. An unexecuted private
  method is dead code, which `CLAUDE.md` forbids anyway, so this is
  stricter than the rule but consistent with it.
- Con: a trivial getter, setter or constructor that no test executes
  fails the build. Such a member is unused by the tested code and is
  either dead or missing a test of the behaviour that uses it.

### Option 2: report only

- Pro: no build failure, no tightening of the rule.
- Con: the method rule stays a manual review check; the gap of #34
  remains.

### Option 3: custom verification on public and protected methods

- Pro: matches the wording of the rule exactly, private methods ignored.
- Con: custom build code (XML parsing, class file reading with ASM,
  detection of trivial accessors) that needs its own tests and
  maintenance.
- Con: the benefit over option 1 is small, because unexecuted private
  methods are dead code.

### Option 4: external coverage service

- Pro: trend graphs and pull request comments.
- Con: another account, token and data processor; free tiers and terms
  can change; not needed for a single developer.
- Con: it would still need JaCoCo to produce the data.

## Decision

Chosen option: "Option 1: JaCoCo with per-module verification of the
method counter and an aggregated report", because it makes the method
rule automatic with Gradle core plugins only, keeps the test in the same
module as the class, and the extra strictness (private methods, trivial
members must be executed) only catches dead code.

Details:

- **Version:** `jacoco = "0.8.16"` in `libs.versions.toml`, read by the
  convention plugin as `jacoco { toolVersion = … }`.
- **Convention plugin:** `heatscout.jacoco-conventions` in
  `build-logic`, applied through `heatscout.java-conventions` only to the
  production modules (not to `architecture-tests` and `coverage-report`).
- **Metric and threshold:** element `CLASS`, counter `METHOD`, value
  `MISSEDCOUNT`, maximum `0`. Line and branch coverage are reported but
  not enforced.
- **Exclusions:** class pattern `**/*Application.class` only. New
  exclusions need the developer's approval and are listed in the
  convention plugin with a reason.
- **Build:** `check` depends on `jacocoTestCoverageVerification` in each
  production module and on `testCodeCoverageReport` in
  `coverage-report`, so `./gradlew build` creates the report and fails on
  a missed method.
- **CI:** `backend.yml` uploads
  `backend/coverage-report/build/reports/jacoco/testCodeCoverageReport/`
  with `actions/upload-artifact` (also on failure), retention 14 days.
- **Known limit:** coverage proves that a method was executed, not that
  a test checked its result. Assertions stay a review topic (reviewer
  agent and developer). Mutation testing could close this gap later and
  would need its own ADR.

## Consequences

- Positive: a public or protected method without a test fails
  `./gradlew build` locally and in CI; the reviewer agent no longer has
  to find such methods by reading.
- Positive: one coverage report for the whole backend per CI run.
- Negative: slightly longer builds (instrumentation and report).
- Negative: unexecuted private methods and trivial members also fail the
  build; the fix is a test or removal of dead code.
- Negative: an annotation whose simple name contains `Generated` (with
  class or runtime retention) hides code from JaCoCo. Such annotations
  must not be used to bypass the check; the reviewer agent treats this
  as a Critical finding.
- Follow-up work (#35, after acceptance): version in the catalog,
  convention plugin, `coverage-report` module, wiring into `check`,
  CI artifact, tests added where existing classes miss methods, the
  "Testing rules (backend)" and the reviewer agent in `CLAUDE.md`
  updated to name the JaCoCo check and the `Generated` rule, and this
  ADR added to the list of accepted ADRs.
