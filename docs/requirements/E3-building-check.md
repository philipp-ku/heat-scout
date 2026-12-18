# E3 Building check

## Goal

Give homeowners additional orientation about their building: heat pump
potential in Hamburg, building age and type in Berlin, and later a simple
heat pump suitability hint.

## Scope

- Heat pump potential for Hamburg addresses
- Building age and building type for Berlin addresses
- A simple, rule-based heat pump suitability hint (Could)
- The current heating mix of Hamburg area units from DS-HH-01 (story to be
  written)

## Out of scope

- Individual energy advice or calculations for a specific building
- A cost calculator with real prices
- Data entered by the user about their building

## Stories

### US-301: Show heat pump potential for Hamburg addresses

- **Epic:** E3 Building check
- **Priority:** Should
- **Effort:** M
- **Depends on:** US-201, US-104, US-105
- **Data source:** DS-HH-03

As a homeowner in Hamburg I want to see the heat pump potential at my address
so that I can judge whether a heat pump is an option.

**Acceptance criteria**

1. **Given** a Hamburg address inside the data of DS-HH-03
   **When** the result is shown
   **Then** I see the heat pump potential for that location in plain language.
2. **Given** heat pump potential is shown
   **When** the result is shown
   **Then** the attribution "Freie und Hansestadt Hamburg, Behörde für Umwelt,
   Klima, Energie und Agrarwirtschaft" is visible next to it (dl-de/by-2-0).
3. **Given** a Hamburg address without heat pump potential data
   **When** the result is shown
   **Then** I see that no information is available.

**Notes:** Which layers are shown see Q-011.

### US-302: Show building age and building type for Berlin addresses

- **Epic:** E3 Building check
- **Priority:** Should
- **Effort:** M
- **Depends on:** US-201, US-104, US-105
- **Data source:** DS-BER-01

As a homeowner in Berlin I want to see the predominant building age and
building type of my block so that I can relate the heat plan to buildings
like mine.

**Acceptance criteria**

1. **Given** a Berlin address
   **When** the result is shown
   **Then** I see the predominant building age class from `bs_baualter` and
   the predominant building type from `br_gebaeudetyp`.
2. **Given** these values
   **When** they are shown
   **Then** it is stated that they describe the area, not the individual
   building.
3. **Given** a Berlin address without these data
   **When** the result is shown
   **Then** I see that no information is available.

**Notes:** Granularity see Q-005.

### US-303: Simple suitability hint for a heat pump

- **Epic:** E3 Building check
- **Priority:** Could
- **Effort:** M
- **Depends on:** US-301, US-302
- **Data source:** DS-BER-01, DS-HH-03

As a homeowner I want a simple hint whether a heat pump could suit my
location so that I know whether it is worth talking to an installer.

**Acceptance criteria**

1. **Given** the defined rules and the available data for an address
   **When** the result is shown
   **Then** I see one of the defined hint levels with a short reason.
2. **Given** the hint
   **When** it is shown
   **Then** it is marked as orientation, not advice (US-501).
3. **Given** missing input data for the rules
   **When** the result is shown
   **Then** no hint is shown and the reason is stated.

**Notes:** Rules are not defined yet, see Q-013.
