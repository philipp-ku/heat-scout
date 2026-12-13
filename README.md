# HeatScout

HeatScout is a web app that shows municipal heat plans (*kommunale Wärmepläne*)
on a map. A user enters an address and sees whether district heating or a heat
network is planned there and from when, plus heat pump suitability and a
referral to qualified installers.

HeatScout gives orientation only, not advice.

## Status

**Phase: requirements analysis.** A prototype follows. The scope is Berlin and
Hamburg. The tech stack is decided: a Java/Spring Boot backend, a TypeScript
frontend with React and MapLibre GL JS, and PostgreSQL/PostGIS (see
[ADR-0002](docs/adr/0002-tech-stack-for-the-prototype.md)). The repository is
scaffolded as a monorepo with `backend/` and `frontend/`
([ADR-0007](docs/adr/0007-monorepo-structure.md)); there are no features yet.
The build, test and lint commands are listed in [CLAUDE.md](CLAUDE.md).

## Documentation

| Document | Content |
|---|---|
| [docs/vision.md](docs/vision.md) | Product vision, target users, scope |
| [docs/requirements/](docs/requirements/README.md) | Epics and user stories |
| [docs/nfr.md](docs/nfr.md) | Non-functional requirements |
| [docs/data-sources.md](docs/data-sources.md) | Data sources and licenses |
| [docs/open-questions.md](docs/open-questions.md) | Open questions (`Q-xxx`) |
| [docs/glossary.md](docs/glossary.md) | German domain terms and English code names |
| [docs/adr/](docs/adr/) | Architecture Decision Records |

## Development process

The development process (story → tickets → plan → tests first → implementation
→ pull request → review), the architecture rules and the commit conventions are
described in [CLAUDE.md](CLAUDE.md).

## Data attribution

<!-- TODO: Final attribution texts, see docs/data-sources.md and US-502. -->

*Placeholder.* The attribution texts for all data sources will be listed here
according to their licenses. Details are maintained in
[docs/data-sources.md](docs/data-sources.md).
