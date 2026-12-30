# E3 Building check

## Goal

Give homeowners additional orientation about their building: heat pump
potential in Hamburg, building age and type and the permission for geothermal
use in Berlin, the solar potential of the building, and later a simple heat
pump suitability hint in Berlin.

## Scope

- Heat pump potential for Hamburg addresses
- Building age and building type for Berlin addresses
- Whether geothermal use can be permitted at Berlin addresses
- A simple, rule-based heat pump suitability hint for Berlin addresses (Could)
- The solar potential of the building, first for Berlin, then for Hamburg
  addresses
- The orientation of the roof and its yearly solar yield (Could)
- The current heating mix of Hamburg area units from DS-HH-01 (Could)

## Out of scope

- Individual energy advice or planning for a specific building
- A cost calculator with real prices
- Data entered by the user about their building

## Stories

### US-301: Show heat pump potential for Hamburg addresses

- **Epic:** E3 Building check
- **Priority:** Should
- **Effort:** M
- **Depends on:** US-201, US-104, US-105
- **Data source:** DS-HH-03

As a homeowner in Hamburg I want to see the potential for ground-source and
air-source heat pumps at my address so that I can judge whether a heat pump is
an option.

**Acceptance criteria**

1. **Given** a Hamburg address inside the data of DS-HH-03
   **When** the result is shown
   **Then** I see for each of the two types, in plain language, which share of
   the buildings in the area could theoretically be heated with it, and that
   this describes the area, not the individual building.
2. **Given** heat pump potential is shown
   **When** the result is shown
   **Then** the attribution "Freie und Hansestadt Hamburg, Behörde für Umwelt,
   Klima, Energie und Agrarwirtschaft" is visible in the sources of the result
   without opening anything (dl-de/by-2-0).
3. **Given** a Hamburg address without heat pump potential data, or with data
   for only one type
   **When** the result is shown
   **Then** I see for each missing value that no information is available.

**Notes:** Both layers of DS-HH-03 are shown, see Q-011. Values see R-011.
Missing values see Q-028.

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
   **Then** I see the predominant building age class (`ueberwiegendes_bj` in
   the layer `bs_baualter`) and the predominant building type
   (`hauptgebaeudetyp` in the layer `br_gebaeudetyp`) in plain language.
2. **Given** these values
   **When** they are shown
   **Then** it is stated that they describe the area, not the individual
   building.
3. **Given** a Berlin address without one or both of these data
   **When** the result is shown
   **Then** I see for each missing value that no information is available.

**Notes:** Both layers use RBS blocks (`blocknr`), not the block segments of
the heat supply areas. Values see R-011, meaning of the building types see
Q-027.

### US-303: Simple suitability hint for a heat pump

- **Epic:** E3 Building check
- **Priority:** Could
- **Effort:** M
- **Depends on:** US-302
- **Data source:** DS-BER-01

As a homeowner in Berlin I want a simple hint whether a heat pump could suit
my location so that I know whether it is worth talking to an installer.

**Acceptance criteria**

1. **Given** a Berlin address for which the rules of Q-013 give a level
   **When** the result is shown
   **Then** I see the level ("good conditions", "possible" or "more complex")
   and next to it what it is based on: building type and age class of the block.
   The explanations that I can open give a short reason and say that single
   buildings may differ. The source and its data date are visible in the sources
   of the result without opening anything.
2. **Given** the hint
   **When** it is shown
   **Then** it is marked as orientation, not advice (US-501).
3. **Given** a Berlin address for which the rules give no level
   **When** the result is shown
   **Then** no level is shown and the reason is stated.
4. **Given** a Berlin address with a level and an existing or planned heat
   network
   **When** the result is shown
   **Then** I also see that a connection to the heat network may be an
   alternative, and the level is the same as without the network.

**Notes:** Hamburg addresses get no hint; the shares of US-301 stand for
themselves. Levels, rules and reasons see R-013. There is no level
"unsuitable", because area data cannot rule out a heat pump.

### US-304: Show the current heating mix for Hamburg addresses

- **Epic:** E3 Building check
- **Priority:** Could
- **Effort:** M
- **Depends on:** US-201, US-104, US-105
- **Data source:** DS-HH-01

As a homeowner in Hamburg I want to see how the buildings around my address are
heated today so that I can compare my own heating with my neighbourhood.

**Acceptance criteria**

1. **Given** a Hamburg address inside the data of DS-HH-01
   **When** the result is shown
   **Then** I see the shares of buildings per heating type (heat network,
   electric, biogenic, fossil, unknown) in plain language.
2. **Given** the heating mix
   **When** it is shown
   **Then** it is stated that it describes the area today, not the individual
   building and not the heat plan.
3. **Given** a Hamburg address without these data
   **When** the result is shown
   **Then** I see that no information is available.

**Notes:** Attributes see R-009.

### US-305: Show whether geothermal use is permitted at Berlin addresses

- **Epic:** E3 Building check
- **Priority:** Should
- **Effort:** M
- **Depends on:** US-201, US-104, US-105
- **Data source:** DS-BER-03

As a homeowner in Berlin I want to see whether geothermal use can be permitted
at my address so that I know whether a ground-source heat pump is an option at
all.

**Acceptance criteria**

1. **Given** a Berlin address in an area where geothermal use is not permitted
   **When** the result is shown
   **Then** I see this, and that air-source heat pumps are not affected by it.
2. **Given** a Berlin address outside these areas
   **When** the result is shown
   **Then** I see that geothermal use can be permitted in principle, and which
   measures the authority asks for.
3. **Given** this information
   **When** it is shown
   **Then** it says that the water authority decides every case, and the source
   and its data date are visible.
4. **Given** a Berlin address without these data
   **When** the result is shown
   **Then** I see that no information is available.

**Notes:** The information does not change the hint level of US-303 (decided by
the developer on 2026-12-23). Values see R-011. Hamburg see Q-029.

### US-306: Show the solar potential of the building

- **Epic:** E3 Building check
- **Priority:** Should
- **Effort:** L
- **Depends on:** US-201, US-104, US-105
- **Data source:** DS-BER-04, DS-HH-06

As a homeowner I want to see the solar potential of my roof so that I can judge
whether my own electricity could supply part of a heat pump.

**Acceptance criteria**

1. **Given** an address inside exactly one building with a suitable roof area
   **When** the result is shown
   **Then** I see the possible power in kWp, the suitable roof area in m², that
   both describe the whole building, and a link to the city's solar calculator.
2. **Given** an address inside exactly one building without a suitable roof
   area
   **When** the result is shown
   **Then** I see that the data show no suitable roof area.
3. **Given** an address to which no building can be assigned with certainty
   **When** the result is shown
   **Then** I see that no information is available, and no value of a
   neighbouring building.
4. **Given** the solar potential
   **When** it is shown
   **Then** it is marked as a calculated estimate that does not replace advice,
   source and data date are visible, and a building marked as a monument has a
   note about the monument authority.
5. **Given** a building whose roof area in the data contradicts its power
   **When** the result is shown
   **Then** I see the power without the area, and the explanations that I can
   open include a note with the reason.
6. **Given** the result of an address
   **When** I select the tab "Photovoltaics"
   **Then** I see the solar potential with its source there, separate from the
   information on heat in the tab "Heat".

**Notes:** Berlin comes first (#141). Hamburg follows with its own source
(#159, #147). If its roof area contradicts the power, the result shows the
power without the area and a note, decided by the developer on 2026-12-26
(R-041). The assignment of a building
needs ADR-0016. Unit, values and measurements see R-039. The solar potential
does not change the hint level of US-303.

### US-307: Show how much heat the ground gives at Berlin addresses

- **Epic:** E3 Building check
- **Priority:** Could
- **Effort:** M
- **Depends on:** US-201, US-104, US-105, US-305
- **Data source:** DS-BER-05

As a homeowner in Berlin I want to see how much heat the ground at my address
can give so that I can judge how much drilling a ground-source heat pump would
need.

**Acceptance criteria**

1. **Given** a Berlin address where geothermal use can be permitted in
   principle
   **When** the result is shown
   **Then** I see the yield class of the ground in watts per metre of borehole
   and what it means.
2. **Given** a Berlin address where geothermal use is not permitted
   **When** the result is shown
   **Then** I see no yield, only that geothermal use is not permitted.
3. **Given** the yield
   **When** it is shown
   **Then** I see that it was calculated for a detached house with two
   boreholes of 100 metres each, that it does not replace planning by a
   specialist company, and the source and its data date.
4. **Given** a Berlin address without these data
   **When** the result is shown
   **Then** I see that no information is available.

**Notes:** One value is shown, for 2,400 operating hours per year (heating and
hot water) and 100 m, decided by the developer on 2026-12-25. The yield does
not change the hint level of US-303. Values and measurements see R-040, areas
with artesian groundwater see Q-040.

### US-308: Show the roof orientation and the yearly solar yield

- **Epic:** E3 Building check
- **Priority:** Could
- **Effort:** L
- **Depends on:** US-201, US-104, US-105, US-306
- **Data source:** DS-BER-04, DS-HH-06

As a homeowner I want to see how well my roof is placed for solar power and how
much electricity it could supply in a year so that I can judge whether asking a
specialist company is worthwhile.

**Acceptance criteria**

1. **Given** an address inside exactly one building with a suitable roof
   **When** the result is shown
   **Then** I see all roof sides that the possible power contains, grouped by
   direction, each group with slope, rating and share of the power, and flat
   sides without a direction.
2. **Given** a building with a possible power and a yield per kWp
   **When** the result is shown
   **Then** I see the yearly yield as a range that assumes that all suitable
   areas are covered, marked as a calculated estimate that does not replace a
   check of the roof, with source and data date.
3. **Given** a Berlin building with a mostly shaded roof side
   **When** the result is shown
   **Then** I see that the yield can be lower.
4. **Given** a building without these values
   **When** the result is shown
   **Then** I see the solar potential of US-306 without rating and yield.

**Notes:** The developer chose rating, yield and the display of all roof
sides on 2026-12-29. Storage, calculation, rating limits and range: ADR-0017. Hamburg comes first, because
the city publishes the yield (#192, #193); this part does not depend on Q-042.
Berlin follows (#194) and needs the answer to Q-042. Criterion 3 applies to
Berlin only, the others to both cities. Measurements see R-042.
