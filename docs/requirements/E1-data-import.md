# E1 Data import

## Goal

Import the heat plan data of Berlin and Hamburg into one consistent,
city-independent model, together with the source metadata needed for
licensing and data freshness.

## Scope

- Import of the heat supply areas from DS-BER-01 (all base years) and the
  target scenario from DS-HH-04
- A unified domain model for heat supply areas across cities
- Transformation of geometries to a common CRS for the map
- Source metadata (license, attribution, data date) per record
- A repeatable refresh of the imported data

## Out of scope

- Cities other than Berlin and Hamburg
- Building data and heat pump potential (see E3)
- The current heating mix of Hamburg from DS-HH-01 (see E3)
- Real-time queries against the WFS for every user request (decided by ADR)

## Stories

### US-101: Import Berlin heat supply areas for all base years

- **Epic:** E1 Data import
- **Priority:** Must
- **Effort:** M
- **Depends on:** US-103
- **Data source:** DS-BER-01

As a product owner I want the Berlin heat supply areas of all base years
(2025, 2030, 2035, 2040, 2045) to be imported so that users can see how the
supply of their area develops until 2045.

**Acceptance criteria**

1. **Given** the WFS DS-BER-01 is reachable
   **When** the import runs
   **Then** the features of the layers `aa_waermeversorgungsgeb_2045` to
   `ae_waermeversorgungsgeb_2025` are stored, each linked to its base year.
2. **Given** an imported feature
   **When** it is mapped to the domain model
   **Then** German WFS attribute names are mapped to English names at the
   adapter boundary.
3. **Given** the WFS is not reachable or returns an error
   **When** the import runs
   **Then** the previously imported data is kept and the failure is reported.

**Notes:** Attribute names are not yet analysed; granularity see Q-005.

### US-102: Import Hamburg target scenario heat supply areas

- **Epic:** E1 Data import
- **Priority:** Must
- **Effort:** M
- **Depends on:** US-103
- **Data source:** DS-HH-04

As a product owner I want the heat supply areas of the Hamburg target
scenario to be imported so that Hamburg addresses can be answered.

**Acceptance criteria**

1. **Given** the WFS DS-HH-04 is reachable
   **When** the import runs
   **Then** the features of the layer `zielszenario` are stored, each as one
   area with one target statement for the target year 2040.
2. **Given** an imported feature
   **When** it is mapped to the domain model
   **Then** German WFS attribute names are mapped to English names at the
   adapter boundary.
3. **Given** the WFS is not reachable or returns an error
   **When** the import runs
   **Then** the previously imported data is kept and the failure is reported.

**Notes:** Source and mapping see Q-001, Q-017 and ADR-0004. DS-HH-01 has
no area category, only the current heating mix in percent (R-009); its
import is not part of this story and comes with E3.

### US-103: Unified domain model for heat supply areas across cities

- **Epic:** E1 Data import
- **Priority:** Must
- **Effort:** M
- **Depends on:** none
- **Data source:** DS-BER-01, DS-HH-04

As a developer I want one domain model for heat supply areas that does not
depend on a city or a data source so that the use cases and the UI work the
same way for Berlin and Hamburg.

**Acceptance criteria**

1. **Given** the area categories of Berlin and Hamburg
   **When** the domain model is defined
   **Then** every source category is mapped to exactly one domain category,
   and the mapping is documented.
2. **Given** a source category that cannot be mapped
   **When** data is imported
   **Then** the record is assigned to an explicit "unknown" category and is
   reported, not dropped silently.
3. **Given** the domain model
   **When** its code is inspected
   **Then** it has no dependency on WFS, storage or UI code.

**Notes:** Mapping see Q-007.

### US-104: Transform geometries to a common CRS for the map

- **Epic:** E1 Data import
- **Priority:** Must
- **Effort:** S
- **Depends on:** US-101, US-102
- **Data source:** DS-BER-01, DS-HH-04

As a developer I want all geometries in one common CRS (EPSG:4326) so that
areas from both cities can be shown on the same map.

**Acceptance criteria**

1. **Given** a Berlin geometry in EPSG:25833
   **When** it is transformed
   **Then** it is stored in EPSG:4326.
2. **Given** a Hamburg geometry from DS-HH-04 in EPSG:25832
   **When** it is transformed
   **Then** it is stored in EPSG:4326.
3. **Given** a known reference point
   **When** it is transformed
   **Then** the result deviates by less than a defined tolerance from the
   expected coordinate.

**Notes:** The CRS strategy is a cross-cutting concern and requires an ADR
before implementation (see CLAUDE.md). The tolerance is defined in the ticket.

### US-105: Store source metadata per record

- **Epic:** E1 Data import
- **Priority:** Must
- **Effort:** S
- **Depends on:** US-101, US-102
- **Data source:** DS-BER-01, DS-HH-04

As a product owner I want license, attribution text and data date to be
stored for every imported record so that the UI can credit sources correctly
and show how current the data is.

**Acceptance criteria**

1. **Given** an imported record
   **When** it is stored
   **Then** it references its source ID (e.g. DS-BER-01), license, attribution
   text and data date.
2. **Given** a source whose data date is not provided by the service
   **When** a record is stored
   **Then** the import date is stored and marked as import date.

**Notes:** Data date availability see Q-004.

### US-106: Repeatable refresh of imported data

- **Epic:** E1 Data import
- **Priority:** Should
- **Effort:** M
- **Depends on:** US-101, US-102, US-105
- **Data source:** DS-BER-01, DS-HH-04

As a product owner I want to refresh the imported data with one repeatable
step so that the app shows current heat plans without manual data work.

**Acceptance criteria**

1. **Given** data was imported before
   **When** the refresh runs again with unchanged source data
   **Then** the stored data is the same as before (idempotent).
2. **Given** the source data has changed
   **When** the refresh runs
   **Then** the stored data and the data date reflect the new state.
3. **Given** the refresh fails for one source
   **When** it ends
   **Then** the data of that source stays at its last successful state and the
   data of the other sources is still refreshed.

**Notes:** Update frequency see Q-004.
