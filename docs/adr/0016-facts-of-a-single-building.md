# ADR-0016: Facts of a single building

- **Status:** Accepted
- **Date:** 2026-12-25
- **Deciders:** Philipp
- **Related:** #141, #145, #146, #147, US-306, Q-039, R-039, ADR-0003,
  ADR-0005, ADR-0013, ADR-0015

## Context

The solar potential (US-306) is the first fact of the building check that
describes one building. All facts of ADR-0015 describe an area with many
buildings.

ADR-0015 covers storage, data versions, imports and the endpoint for this fact
as well. Its
[decision 4](0015-building-check-data-model-and-api.md#decision-4-addresses-on-boundaries-and-in-gaps)
does not fit: an address in no area gets the value of
the nearest area within 10 m. For area data this is a good estimate, because
neighbouring blocks are often similar. For a building it would show the roof of
somebody else.

What the data say (all Berlin buildings and addresses, 2026-12-25, details in
[R-039](../open-questions.md#r-039-q-039-solar-potential-of-berlin-buildings)):

- 89.5 % of the address points are inside exactly one building, 10.5 % in
  none, 29 of 404,378 in two.
- 19,705 address points are in no building but within 10 m of one. For 25 % of
  them, this building carries another address.
- In a sample of Hamburg, 95.6 % of the addresses are inside exactly one
  building.

US-306 asks that no value of a neighbouring building is shown.

## Decision drivers

- A wrong value for a house is worse than no value.
- The same rule for Berlin and Hamburg.
- The request stays as it is: a location and a city (ADR-0013).
- Little additional code for a single developer.

## Considered options

1. Keep decision 4 of ADR-0015: containing building, otherwise the nearest one
   within 10 m
2. Only the building that contains the address point
3. The containing building, otherwise a building with the same address text

### Option 1: containing or nearest building

- Pro: no new rule.
- Con: shows the value of a building with another address in thousands of cases.

### Option 2: only the containing building

- Pro: simple, the same for both cities, no change to the request.
- Pro: a small addition to the existing selection rule.
- Con: 10.5 % of the Berlin addresses get no information, although some of
  them have a building in the data.

### Option 3: containing building, then address text

- Pro: covers 92.8 % of the Berlin addresses.
- Con: the request needs the address, and the import has to read texts such as
  "Courbièrestraße 10; Kleiststraße 3, 4, 5".
- Con: Hamburg has another text format and no street key.
- Con: a lot of code for 3.3 percentage points.

## Decision

Chosen option: "Option 2", because it is the simplest rule that never picks a
building the address point is not in. The developer chose it on 2026-12-25 with
the plan of #141.

- **Two scopes of facts:** every `BuildingCheckKind` describes either an area
  or a single building. Area facts keep decision 4 of ADR-0015 unchanged.
- **Rule for a single building:** the fact is returned only if exactly one
  building of the data set contains the location, including its boundary. If
  none or more than one contains it, the status is `NO_INFORMATION`. A building
  without a usable value also gives `NO_INFORMATION`; another building is never
  used instead.
- **Known remainder:** 0.6 % of the assigned Berlin addresses are inside a
  building whose address text differs. The location decides, because the text
  can be incomplete.
- **Everything else follows ADR-0015:** one row per building in
  `building_check_area`, a detail table for the values, an own data set and the
  existing endpoint.

ADR-0015 stays valid. This ADR only adds the rule for facts that ADR-0015 did
not consider.

## Consequences

- Positive: the user never sees the value of a building next door because of the
  tolerance.
- Positive: request, endpoint and tables keep their form.
- Negative: about one in ten Berlin addresses gets no solar potential.
- Negative: `building_check_area` grows from about 80,000 to about 610,000 rows
  with Berlin and to about one million with Hamburg. #146 measures the lookup
  time before the merge.
- Negative: an import of this size must not be held in memory as a whole, so
  the building check import has to work in batches (#146).
- Follow-up work: #146 (import), #141 (rule, API and display), #147 (Hamburg).
  Option 3 can be added later without changing stored data formats of other
  facts; it would need a new ADR because it changes the request.
