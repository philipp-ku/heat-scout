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

1. One summary per building, calculated during the import
2. Every roof side in a table of its own
3. A data set of its own with a summary per building

Yield for Berlin:

- A. A static table by direction and slope, created once with PVGIS
- B. A request to PVGIS for every lookup
- C. The table derived from the Hamburg data
- D. A flat rate per kWp

### Option 1: summary per building in the solar import

- Pro: a few nullable columns in `solar_potential`, no new areas, no change to
  the lookup.
- Pro: power and yield always belong to the same data version.
- Con: the solar imports read a second layer and take longer.
- Con: single roof sides need a new import if they are wanted later.

### Option 2: every roof side

- Pro: roof sides could be drawn on the map.
- Pro: a base for later features with an added value, such as choosing single
  roof sides for a calculation.
- Con: about 2.4 million more rows with geometry, while US-308 shows the user
  nothing more than with option 1.

### Option 3: data set of its own

- Pro: can be imported independently.
- Con: stores every building geometry twice, and power and yield can come from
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

Chosen: option 1 for the storage and option A for the yield in Berlin, accepted
by the developer on 2026-12-29.

The added value is in the calculation: a yield for Berlin, a rating that is
comparable in both cities, and a range. The effort goes there. Storing every
roof side would add effort but no value for US-308. If a later story uses single
sides, a new ADR can add them; the cities' services deliver them again with the
next import.

- **Stored per building:** compass direction and slope of the largest suitable
  roof side (no direction for a flat side), the yield per kWp of this side, the
  yield per kWp of the building weighted by power, and for Berlin whether this
  side is mostly shaded (more than half of its area in
  `verschattung_meist_anteil`). All values may be missing without affecting US-306.
- **Largest suitable side:** the suitable side with the most power. For equal
  power the one with the higher yield. Below 10° or without a slope a side is
  flat.
- **Suitable sides:** Hamburg classes 1 to 3
  ([R-041](../open-questions.md#r-041-q-041-solar-potential-of-hamburg-buildings)).
  In Berlin classes 1 and 2. The city does not document its classes; in the
  sample of R-042, class 2 is mostly south or flat, class 1 mostly east or west,
  and class 0 mostly north or too small. If a Berlin building has only sides of class 0 with
  a power, the largest of them is used, so that the shown power still gets a
  rating.
- **Yield per kWp of the building:** weighted over the sides that the shown
  power contains. These are classes 1 to 3 in Hamburg and all sides with a power
  in Berlin, including class 0. The cities differ here because their building
  values do.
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
- **Rating:** yield per kWp of the largest side compared with the best placed
  side of the same city without shading: very good from 90 %, good from 75 %,
  otherwise less good. A flat side is not rated by direction; the text says that
  modules can be aligned. The rating is derived in the backend domain, like the
  hint of ADR-0015. The limits are a choice and not a standard; in the Berlin
  sample of R-042 they put 23 %, 69 % and 8 % of the buildings into the three
  groups.
- **Table for Berlin:** created once, committed with the parameters of its
  creation, and used by the import. Its use depends on a clear license (Q-042).
  If the license does not allow it, this part needs a new decision.

## Consequences

- Positive: Hamburg shows values of the city, nothing is calculated there except
  the weighting.
- Positive: request, endpoint and lookup keep their form; the response gets
  optional fields.
- Negative: the calculated yield for Berlin is too high for shaded roofs. The
  app says so for roofs that are mostly shaded.
- Negative: the yield assumes that every counted roof side is covered, which is
  rarely the case. The text has to say so.
- Negative: the imports of both cities grow by 1.5 million and 0.9 million
  features to read. #192 and #194 measure duration and memory before the merge.
- Follow-up work: #192 (import Hamburg), #193 (API and app), #194 (import
  Berlin).
