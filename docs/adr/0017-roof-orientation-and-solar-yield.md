# ADR-0017: Roof orientation and solar yield

- **Status:** Accepted
- **Date:** 2026-12-29
- **Deciders:** Philipp
- **Related:** #191, #192, #193, #194, US-306, US-308, Q-042, R-042, ADR-0008,
  ADR-0015, ADR-0016

## Context

US-308 shows how well a roof is placed for solar power and how much electricity
it could supply in a year. Both cities publish direction and slope of every
roof side in the services that US-306 already uses, about 2.4 million sides
together. Hamburg also publishes the yield per kWp, with the shading included.
Berlin does not.

What the data say
([R-042](../open-questions.md#r-042-q-042-roof-sides-and-solar-yield)):

- Errors of the angles matter little: 5° of slope or 10° of direction change
  the yield by at most 2.4 % for 95 % of the buildings.
- A flat rate per kWp is off by 10 % in the median.
- In Hamburg the power of the sides often does not add up exactly to the power
  of the building, which the app already shows.

Two questions affect several tickets: what is stored, and where the yield for
Berlin comes from.

## Decision drivers

- Orientation, not advice: no accuracy that the data do not have.
- No address or location leaves the system (ADR-0013).
- The values fit the power that US-306 shows.
- Added value over the published data. Code that turns the raw data into an
  answer the cities do not give raises the value of the app and is worth its
  effort (stated by the developer on 2026-12-29).
- No code or stored data without such a value. One person develops the app
  alone and has to test, understand and maintain every addition. Between
  solutions with the same value for the user, the one that extends the existing
  solar import and lookup is better than one with its own tables and queries.

## Considered options

Storage:

1. One summary per building with its largest suitable roof side
2. Every roof side that the shown power contains, without geometry
3. Every roof side with geometry
4. A data set of its own

Yield for Berlin:

- A. A static table by direction and slope, created once with PVGIS
- B. A request to PVGIS for every lookup
- C. The table derived from the Hamburg data
- D. A flat rate per kWp

### Option 1: summary with the largest side

- Pro: a few columns in `solar_potential`.
- Con: hides the other sides. For a roof with an east and a west side of similar
  size it shows only one of them, and a mean of both would be a wrong direction.
- Con: another choice of the shown side needs a new import.

### Option 2: every side without geometry, in the solar import

- Pro: the app can show the whole roof, and nothing is chosen for the user.
- Pro: a base for later features with an added value, such as choosing single
  roof sides for a calculation.
- Pro: sides and power always belong to the same data version, and the lookup of
  the building does not change.
- Con: a detail table with about 1.7 million small rows: 461,518 in Hamburg and
  an estimated 1.2 million in Berlin.
- Con: the solar imports read a second layer and take longer.

### Option 3: every side with geometry

- Pro: roof sides could be drawn on the map.
- Con: much more data for a display that US-308 does not have.

### Option 4: data set of its own

- Pro: can be imported independently.
- Con: stores every building geometry twice, and power and sides can come from
  different versions.

### Option A: static PVGIS table

- Pro: gives Berlin a yield that the city does not publish.
- Pro: values for Berlin, no request at runtime, easy to test.
- Con: one more source with a license and an attribution (Q-042).
- Con: does not include the shading of the single roof.

### Option B: PVGIS at runtime

- Pro: always the current values.
- Con: sends the location of the user's address to a third party and depends on
  its availability; the service was not available on 2026-12-29.

### Option C: Hamburg table

- Pro: no new source.
- Con: values for another city; the difference to Berlin is not known.

### Option D: flat rate

- Pro: simplest.
- Con: ignores the angles, which are the reason for the story, and adds hardly
  any value to the power that the app already shows.

## Decision

Chosen: option 2 for the storage and option A for the yield in Berlin. The
developer asked on 2026-12-29 to show either all roof sides or none, instead of
only the largest one.

- **Sides of a building:** all sides that its shown power contains. These are
  the sides of the classes 1 to 3 in Hamburg
  ([R-041](../open-questions.md#r-041-q-041-solar-potential-of-hamburg-buildings))
  and all sides with a power in Berlin, including class 0. The cities differ
  here because their building values do. This is intended: leaving out class 0
  would show less than the whole power. The class itself is neither stored nor
  shown; sides of class 0 are rated by their yield like all others.
- **All or none:** if one of these sides has an unusable value, the building gets
  no sides. US-306 is not affected.
- **Stored per side:** compass direction (none for a flat side), slope, power,
  yield per kWp, and for Berlin whether more than half of its area is mostly
  shaded (`verschattung_meist_anteil`). Below 10° or without a slope a side is
  flat.
- **Shown:** sides with the same of eight compass directions form one group, and
  flat sides form a group of their own. Every group is shown with its slope or
  range of slopes, its rating and its share of the power, the largest share
  first. The share is used because the power of the sides in Hamburg does not
  always add up to the power of the building. The grouping is derived in the
  backend domain.
- **Yield per kWp of the building:** the mean of all its sides, weighted by
  power. It is derived and not stored.
- **Hamburg yield attribute:** `ertkwp_ka` for sides with `aufstd` 1 (mounting
  frame recommended, nearly all flat sides), `ertkwp_k` for all others. The
  published yearly yield of a side with a frame equals its power ×
  `ertkwp_ka` in the median, which supports the inferred meaning of the names.
- **Flat sides in Berlin:** the mean of the table values for east and west at a
  slope of 10°, as for modules on frames in both directions. This is a cautious
  choice: a frame facing south yields more.
- **Yearly yield:** power of the building × its yield per kWp. It is shown as a
  range of ±15 %, rounded to 100 kWh. The range is an estimate and not a
  measured error.
- **Rating:** every group with a direction gets its own. It compares the yield
  per kWp of the group, weighted by power, with the best placed side of the same
  city without shading: very good from 90 %, good from 75 %, otherwise less good.
  A flat group has no rating; the text says that modules can be aligned. There is
  no rating of the whole roof: the yearly yield answers that. The rating is
  derived in the backend domain, like the hint of ADR-0015. The limits are a
  choice and not a standard.
- **Table for Berlin:** created once, committed with the parameters of its
  creation, and used by the import. Its use depends on a clear license (Q-042).
  If the license does not allow it, this part needs a new decision.

## Consequences

- Positive: the user sees the whole roof and no side is chosen by the app.
- Positive: Hamburg shows values of the city, nothing is calculated there except
  groups and weighting.
- Positive: request, endpoint and lookup keep their form; the response gets
  optional fields.
- Negative: the calculated yield for Berlin is too high for shaded roofs. The
  app says so if a side is mostly shaded.
- Negative: the yield assumes that every counted roof side is covered, which is
  rarely the case. The text has to say so.
- Negative: large buildings have many groups. In the Berlin sample of R-042, 90 %
  of the buildings have at most four groups, the largest number is eight.
- Negative: the imports of both cities grow by 1.5 million and 0.9 million
  features to read. #192 and #194 measure duration and memory before the merge.
- Follow-up work: #192 (import Hamburg), #193 (API and app), #194 (import
  Berlin).
