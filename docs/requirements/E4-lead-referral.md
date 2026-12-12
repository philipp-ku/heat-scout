# E4 Lead referral

## Goal

Let homeowners contact a qualified installer for their address, with explicit
consent, as the basis for the revenue model.

## Scope

- A contact request to an installer for the searched address
- Explicit consent before personal data is stored or forwarded

## Out of scope

- User accounts
- Payment and billing with installers
- An installer portal

## Stories

### US-401: Send a contact request to an installer for my address

- **Epic:** E4 Lead referral
- **Priority:** Could
- **Effort:** L
- **Depends on:** US-201, US-402
- **Data source:** none

As a homeowner I want to send a contact request to a qualified installer for
my address so that I get professional advice on my heating.

**Acceptance criteria**

1. **Given** a search result and given consent (US-402)
   **When** I submit the contact form with the required fields
   **Then** the request is stored and forwarded to an installer.
2. **Given** missing required fields
   **When** I submit the form
   **Then** the request is not sent and the missing fields are marked.
3. **Given** a submitted request
   **When** it is processed
   **Then** I see a confirmation, and no personal data appears in logs
   (NFR-002).

**Notes:** Effort L: split into tickets before planning. Installer source see
Q-014; legal requirements see Q-006; retention see Q-016.

### US-402: Explicit consent before personal data is stored or forwarded

- **Epic:** E4 Lead referral
- **Priority:** Could
- **Effort:** M
- **Depends on:** none
- **Data source:** none

As a homeowner I want to give explicit consent before my data is stored or
forwarded so that I stay in control of my personal data.

**Acceptance criteria**

1. **Given** the contact form
   **When** it is shown
   **Then** the consent checkbox is not preselected and links to the privacy
   notice.
2. **Given** consent is not given
   **When** I submit the form
   **Then** no personal data is stored or forwarded.
3. **Given** consent is given
   **When** the request is stored
   **Then** the time and the text version of the consent are stored with it.

**Notes:** Legal requirements see Q-006; retention see Q-016.
