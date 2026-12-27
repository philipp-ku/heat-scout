# E5 Legal and trust

## Goal

Make the app legally compliant and trustworthy: a visible disclaimer,
correct attribution of all data sources, and the required legal pages.

## Scope

- A visible disclaimer "orientation, not advice"
- Attribution of all data sources according to their licenses
- Privacy notice and imprint pages

## Out of scope

- Writing the legal texts themselves (provided by the developer or a lawyer)
- Cookie consent management beyond what the chosen stack requires

## Stories

### US-501: Visible disclaimer "orientation, not advice"

- **Epic:** E5 Legal and trust
- **Priority:** Must
- **Effort:** S
- **Depends on:** none
- **Data source:** none

As a product owner I want a visible disclaimer that the app gives orientation,
not advice, so that users do not take the results as binding advice and the
liability risk stays low.

**Acceptance criteria**

1. **Given** any search result
   **When** it is shown
   **Then** the disclaimer is visible without further interaction.
2. **Given** the start page
   **When** it is shown
   **Then** the disclaimer or a link to it is visible.

**Notes:** NFR-005.

### US-502: Attribution of all data sources according to their licenses

- **Epic:** E5 Legal and trust
- **Priority:** Must
- **Effort:** S
- **Depends on:** US-105
- **Data source:** DS-BER-01, DS-BER-02, DS-BER-03, DS-BER-04, DS-BER-05, DS-HH-01, DS-HH-02, DS-HH-03, DS-HH-04, DS-HH-05, DS-HH-06, DS-MAP-01

As a product owner I want all data sources to be credited according to their
licenses so that the app complies with the license terms.

**Acceptance criteria**

1. **Given** data from a source with attribution obligation (e.g. DS-BER-01, DS-HH-03, DS-HH-04)
   **When** it is shown
   **Then** its attribution text from data-sources.md is visible.
2. **Given** the app
   **When** a user opens the sources page
   **Then** all used data sources are listed with owner, license and link.
3. **Given** a new release
   **When** it is prepared
   **Then** the licenses in data-sources.md have been checked again.

**Notes:** Voluntary credit for dl-de/zero-2-0 sources see Q-008. NFR-006.
Criterion 2 is met by the page `/sources.html` (#162).

### US-503: Privacy notice and imprint pages

- **Epic:** E5 Legal and trust
- **Priority:** Must
- **Effort:** S
- **Depends on:** none
- **Data source:** none

As a user I want to find the privacy notice and the imprint so that I know who
operates the app and how my data is handled.

**Acceptance criteria**

1. **Given** any page of the app
   **When** it is shown
   **Then** links to the imprint and the privacy notice are visible.
2. **Given** the privacy notice
   **When** it is shown
   **Then** it describes the handling of searched addresses and contact
   requests.

**Notes:** Legal operator see Q-015. NFR-007.
