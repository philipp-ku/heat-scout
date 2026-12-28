# MyHeatPlan

MyHeatPlan is a web app that shows municipal heat plans (*kommunale Wärmepläne*)
on a map. A user enters an address and sees whether district heating or a heat
network is planned there and from when, plus heat pump suitability and a
referral to qualified installers.

MyHeatPlan gives orientation only, not advice.

## Status

**Phase: prototype.** The scope is Berlin and
Hamburg. The tech stack is decided: a Java/Spring Boot backend, a TypeScript
frontend with React and MapLibre GL JS, and PostgreSQL/PostGIS (see
[ADR-0002](docs/adr/0002-tech-stack-for-the-prototype.md)). The repository is
scaffolded as a monorepo with `backend/` and `frontend/`
([ADR-0007](docs/adr/0007-monorepo-structure.md)).
The build, test and lint commands are listed in [CLAUDE.md](CLAUDE.md).

## Run the app locally

The database, the API and the data imports run in Docker. The frontend has no
container yet and runs with Node.js.

Prerequisites:

- Docker with Docker Compose, e.g. Docker Desktop
- Node.js 26 (see [frontend/.nvmrc](frontend/.nvmrc))
- Bash 4 or later; macOS ships 3.2, install a newer one with
  `brew install bash`

### First start

Run all steps from the repository root.

1. Start the database and the API and import all data:

   ```bash
   ./scripts/refresh-all-sources.sh
   ```

   The script builds the images and imports all sources. The address
   search needs `berlin-addresses` and `hamburg-addresses`, the results need
   `berlin` and `hamburg`. `berlin-buildings` and
   `hamburg-heat-pump-potential` provide the building check, and
   `berlin-geothermal-permission` the information on geothermal use in Berlin.
   `berlin-solar-potential` provides the solar potential of the buildings in
   Berlin, and `berlin-ground-source-yield` how much heat the ground gives
   there. `hamburg-heating-mix` provides how the buildings around an address in
   Hamburg are heated. `hamburg-solar-potential` provides the solar potential
   of the buildings in Hamburg. Run the script again whenever you want to
   refresh the data.

2. Create the tile file of the base map, about 200 MB (see
   [docs/basemap.md](docs/basemap.md)). Without it the map stays empty, but the
   address search still works:

   ```bash
   ./scripts/build-basemap.sh
   ```

3. Start the frontend:

   ```bash
   cd frontend
   npm ci
   npm run dev
   ```

4. Open <http://localhost:5173>.

### Start again and stop

```bash
docker compose up -d --wait db api  # start the database and the API
npm --prefix frontend run dev       # start the frontend
docker compose down                 # stop the containers, keep the data
```

After pulling changes, run `docker compose up -d --build --wait db api` to rebuild the
API and `npm ci` in `frontend/` to update the dependencies.

`docker compose down -v` also deletes the database, so all data has to be
imported again.

## Documentation

| Document | Content |
|---|---|
| [docs/vision.md](docs/vision.md) | Product vision, target users, scope |
| [docs/brand.md](docs/brand.md) | Name, claim, logo, colours and typeface |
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
