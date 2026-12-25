# E2 Address search and map

## Goal

A user enters an address in Berlin or Hamburg and sees the heat supply area
that applies there, how it develops over time, and where it lies on a map.

## Scope

- Address search for Berlin and Hamburg
- Display of the heat supply area and its development over the base years
- A clear message for addresses outside the covered cities
- An interactive map with the areas and the searched location
- Selecting an address with a click on the map

## Out of scope

- Other cities and NRW
- Building-level information (see E3)
- Saving searches or user accounts

## Stories

### US-201: Search an address in Berlin or Hamburg

- **Epic:** E2 Address search and map
- **Priority:** Must
- **Effort:** M
- **Depends on:** none
- **Data source:** DS-BER-02, DS-HH-05

As a homeowner I want to enter my address so that I can find out what the
heat plan says about my location.

**Acceptance criteria**

1. **Given** a valid address in Berlin or Hamburg
   **When** I search for it
   **Then** the address is resolved to a single location.
2. **Given** an ambiguous input
   **When** I search for it
   **Then** I can choose from a list of matching addresses.
3. **Given** an input that cannot be resolved
   **When** I search for it
   **Then** I see a message that the address was not found.
4. **Given** any search
   **When** it is processed
   **Then** the address is not written to logs and not stored permanently
   (NFR-001, NFR-002).

**Notes:** Addresses are resolved with our own address index built from
the official address points of Berlin (DS-BER-02) and Hamburg (DS-HH-05),
decided in ADR-0003 (Q-003). No external geocoding service is used.

### US-202: Show the heat supply area for the address

- **Epic:** E2 Address search and map
- **Priority:** Must
- **Effort:** S
- **Depends on:** US-201, US-103
- **Data source:** DS-BER-01, DS-HH-04

As a homeowner I want to see which heat supply area applies to my address so
that I know whether district heating or a heat network is planned there.

**Acceptance criteria**

1. **Given** a resolved address inside an imported area
   **When** the result is shown
   **Then** I see the domain category of the area in plain language.
2. **Given** a resolved address inside the city, in no imported area and
   with no area within the boundary tolerance
   **When** the result is shown
   **Then** I see that no information is available for this location.
3. **Given** a resolved address inside an area and one or more areas with
   a different domain category within the boundary tolerance
   **When** the result is shown
   **Then** I see the area of the address and one area for each further
   distinct category, and a hint that my address lies on an area boundary.
4. **Given** a resolved address inside an area and only areas with the same
   domain category within the boundary tolerance
   **When** the result is shown
   **Then** I see one area and no boundary hint.
5. **Given** a resolved address in no imported area but with an area within
   the boundary tolerance
   **When** the result is shown
   **Then** I see the nearest area and a hint that it is the nearest area,
   not the area of the address itself; if several areas are equally near,
   the one with the smallest identifier is shown; further distinct
   categories within the tolerance are shown as in criterion 3.

**Notes:** Boundary and gap behaviour decided in Q-005 (R-005). The
tolerance is configurable in metres (start value about 10 m, to be
calibrated with test addresses). The lookup must not assume that an
address location is always a point, so that a building footprint
(R-005, option 2) can be added later without changing these criteria.

### US-203: Show the development of the area from 2025 to 2045

- **Epic:** E2 Address search and map
- **Priority:** Must
- **Effort:** M
- **Depends on:** US-202, US-101, US-102
- **Data source:** DS-BER-01, DS-HH-04

As a homeowner I want to see how the heat supply of my area develops until
2045 so that I can plan when to replace my heating.

**Acceptance criteria**

1. **Given** a Berlin address
   **When** the result is shown
   **Then** I see a summary with the latest state, and the state in 2025 and
   every later change until 2045, each once.
2. **Given** a Hamburg address
   **When** the result is shown
   **Then** I see the available information and a note on which time periods
   are not covered.
3. **Given** a Berlin base year without data for the address
   **When** the result is shown
   **Then** the summary says that there is no information for that year.

**Notes:** Hamburg target areas see Q-001 and Q-017: DS-HH-04 gives one
target statement for 2040 per area, no values per base year (ADR-0004).
Criteria 1 and 3 were changed with #97: about 90 % of the Berlin areas have
the same value in all five years, so a list of years repeated itself. What
an existing heat network means in each city: R-025.

### US-204: Show a clear message for addresses outside the covered cities

- **Epic:** E2 Address search and map
- **Priority:** Must
- **Effort:** S
- **Depends on:** US-201
- **Data source:** DS-BER-02, DS-HH-05

As a user outside Berlin and Hamburg I want a clear message so that I know
the app does not cover my location yet.

**Acceptance criteria**

1. **Given** an input with a postcode that does not occur in the address
   index of Berlin and Hamburg
   **When** I search for it
   **Then** I see a message that only Berlin and Hamburg are covered so far.
2. **Given** an input that cannot be resolved and whose postcode, if any,
   occurs in the address index
   **When** I search for it
   **Then** I see that the address was not found, together with the hint
   that only Berlin and Hamburg are covered so far.
3. **Given** one of these messages
   **When** it is shown
   **Then** no heat supply area and no building data are shown.

**Notes:** The address index only holds addresses of Berlin and Hamburg, so
an address elsewhere cannot be told apart from a mistyped address by the
index alone. The postcode check and the hint on "not found" were decided in
Q-023. The set of covered postcodes is taken from the address index, not
maintained by hand. An input that names another city but has no postcode
is searched like any other input, so it may return similar addresses of
Berlin or Hamburg as candidates; the city names Berlin and Hamburg in an
input restrict the search to that city (#71). The length rule of 3 to 100
characters applies to the input without these city names.

### US-205: Interactive map with the areas and the searched location

- **Epic:** E2 Address search and map
- **Priority:** Must
- **Effort:** L
- **Depends on:** US-104, US-201
- **Data source:** DS-BER-01, DS-HH-04, DS-MAP-01

As a homeowner I want to see my location and the surrounding heat supply
areas on a map so that I understand the situation in my neighbourhood.

**Acceptance criteria**

1. **Given** a resolved address
   **When** the map is shown
   **Then** it is centred on the location and the location is marked.
2. **Given** the map
   **When** heat supply areas are shown
   **Then** each domain category has its own style and a legend explains them.
3. **Given** a selected heat plan
   **When** I select one of its base years
   **Then** the map shows the areas of that base year.
4. **Given** the map
   **When** it is shown
   **Then** the attributions of the base map and of all shown data sources are
   visible.
5. **Given** areas with a planned heat network
   **When** the map is zoomed in to street level
   **Then** each shows the expected period of the selected year.
6. **Given** a zoom level without heat supply areas
   **When** the map is shown
   **Then** a hint tells the user to zoom in.
7. **Given** the map
   **When** I select a heat plan (Berlin or Hamburg)
   **Then** only the base years of this plan can be selected, and the selected
   year stays if the plan has it, otherwise it changes to 2040.
8. **Given** any map position
   **When** I select another heat plan
   **Then** the map moves to the area of this plan at a zoom level that shows
   heat supply areas, and a selected address is removed together with its marker
   and result.
9. **Given** a selected heat plan
   **When** I select an address in the other city
   **Then** the heat plan of the address is selected and the map moves to the
   address.
10. **Given** a selected heat plan
    **When** the map shows heat supply areas
    **Then** only the areas of this plan are drawn.
11. **Given** no selected address
    **When** the page is opened
    **Then** the heat plan of Berlin and the year 2040 are selected and the map
    shows Berlin.
12. **Given** the map at street level
    **When** heat supply areas are shown
    **Then** the outlines of the buildings are visible on top of the areas.

**Notes:** Effort L: split into tickets #75 (vector tiles), #76 (base map
and attributions), #77 (area styling, legend, year selector, marker)
and #96 (heat plan selection, AC7 to AC11).
Map library, base map and tile delivery are decided in ADR-0002 and
ADR-0006: MapLibre GL JS, a self-hosted Protomaps PMTiles base map
(DS-MAP-01) and heat layers served with PostGIS `ST_AsMVT`.
Ticket #135 (AC12, requested by the developer on 2026-12-25) draws the
building outlines from the base map, from zoom 15.
Ticket #140 changed AC8 (decided by the developer on 2026-12-25): before, a
selected address stayed selected when another heat plan was selected.

### US-206: Select an address on the map

- **Epic:** E2 Address search and map
- **Priority:** Should
- **Effort:** M
- **Depends on:** US-202, US-205
- **Data source:** DS-BER-02, DS-HH-05

As a homeowner I want to click on my house on the map so that I see its heat
supply without typing the address.

**Acceptance criteria**

1. **Given** the map at street level with an address near a place
   **When** I click or tap on this place
   **Then** the nearest address is selected, as if I had chosen it in the
   address search: it is shown in the search field, marked on the map, and its
   heat supply result is shown.
2. **Given** an address selected with a click
   **When** its result is shown
   **Then** the map keeps its zoom level and moves only if a card would cover
   the marker.
3. **Given** the map zoomed out further than street level
   **When** I click or tap on it
   **Then** the map zooms in to this place and no address is selected.
4. **Given** a place without an address nearby
   **When** I click or tap on it
   **Then** a message says so, and an address selected before stays selected.
5. **Given** the map
   **When** I drag, zoom or double-click it
   **Then** no address is selected.
6. **Given** any click on the map
   **When** it is processed
   **Then** neither the place nor the address is written to logs or stored
   permanently (NFR-001, NFR-002).

**Notes:** Requested by the developer on 2026-12-24, tickets #123 (nearest
address in the API) and #124 (map). "Nearby" means at most 50 m, configurable;
street level starts at zoom 15, where one pixel is about 1.5 m. The click finds
the nearest address point, not the building: neighbouring address points are
about 16 m apart in Berlin and 13 m in Hamburg (median, 2026-12-24). In Hamburg
allotment gardens many addresses share one point; the click then returns the
first one in a fixed order.
