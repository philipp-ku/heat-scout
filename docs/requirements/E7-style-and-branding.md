# E7 Style and branding

## Goal

MyHeatPlan is recognisable as a product of its own: it has a clear promise, a
logo, one visual style and one voice. Homeowners understand at first sight what
the app does and trust what it shows.

## Scope

- Brand basics: name, promise, claim and character
- Logo and app icon
- One visual style for all parts of the app: colours, typeface, spacing, icons
- The first impression of the start page
- The tone of the texts in English and German
- Browser title and link preview

## Out of scope

- Marketing campaigns, social media accounts and printed material
- A separate marketing website
- The content of the disclaimer, imprint and privacy notice (see E5)
- Branded versions for partners such as municipal utilities

## Stories

### US-701: Define the brand basics

- **Epic:** E7 Style and branding
- **Priority:** Should
- **Effort:** S
- **Depends on:** none
- **Data source:** none

As a product owner I want the name, promise and character of MyHeatPlan to be
written down so that logo, style and texts follow the same idea.

**Acceptance criteria**

1. **Given** the brand basics
   **When** they are written down
   **Then** `docs/brand.md` names the target users, the promise, a short claim
   in English and German and the character of the brand.
2. **Given** the name MyHeatPlan
   **When** the brand basics are accepted
   **Then** the result of a check for existing trademarks and domains is
   recorded, and the developer has confirmed the name.
3. **Given** the promise and the claim
   **When** they are worded
   **Then** they promise orientation, not advice, and do not give the
   impression that MyHeatPlan is an official service of a city.

**Notes:** Decided on 2026-12-28, see [brand.md](../brand.md), Q-035 and Q-036.
The target users come from the [vision](../vision.md).

### US-702: Recognise MyHeatPlan by its logo

- **Epic:** E7 Style and branding
- **Priority:** Should
- **Effort:** M
- **Depends on:** US-701
- **Data source:** none

As a user I want MyHeatPlan to have its own logo so that I recognise the app in
the page, in my browser tabs and on my home screen.

**Acceptance criteria**

1. **Given** the app on a desktop or a phone
   **When** the page is opened
   **Then** the logo is visible and covers neither the search nor the credits
   of the map.
2. **Given** a browser tab, a bookmark or a phone home screen
   **When** MyHeatPlan is shown there
   **Then** its icon is the symbol of the logo and is recognisable at 16 pixels.
3. **Given** a light, a dark or a single-colour background
   **When** the logo is used on it
   **Then** there is a version of the logo for it.
4. **Given** a screen reader
   **When** it reaches the logo
   **Then** it reads the name MyHeatPlan.

**Notes:** Symbol and versions of the logo see [brand.md](../brand.md) and
Q-037. The current `favicon.svg` is a purple placeholder without a relation to
MyHeatPlan. The logo must not resemble a coat of arms or the logo of a city.

### US-703: Use one visual style in the whole app

- **Epic:** E7 Style and branding
- **Priority:** Should
- **Effort:** M
- **Depends on:** US-701
- **Data source:** none

As a user I want all parts of the app to look alike so that I find my way
around easily and the app seems trustworthy.

**Acceptance criteria**

1. **Given** the search, the result, the map panel and the messages
   **When** they are shown
   **Then** they use the same defined colours, typeface, spacing and shapes.
2. **Given** a colour, font size or spacing of the style
   **When** the developer changes it
   **Then** it is changed in one place and applies to the whole app.
3. **Given** texts and controls
   **When** they are shown
   **Then** contrast and the visible keyboard focus meet WCAG 2.1 level AA.
4. **Given** the heat supply areas on the map
   **When** the brand colours are shown next to them
   **Then** no control can be mistaken for a category of the legend.

**Notes:** NFR-008. Colours and typeface see [brand.md](../brand.md) and Q-038.
The prototype has a light appearance only; dark mode is not part of this story.
Today the colours are repeated in several style sheets. Fonts are hosted by
MyHeatPlan, not loaded from another provider. A CSS framework or component
library would need an ADR first.

### US-704: Understand at first sight what MyHeatPlan does

- **Epic:** E7 Style and branding
- **Priority:** Should
- **Effort:** S
- **Depends on:** US-701, US-702, US-501
- **Data source:** none

As a first-time visitor I want to see at once what MyHeatPlan offers me so that
I know why I should enter my address.

**Acceptance criteria**

1. **Given** no selected address
   **When** the page is opened
   **Then** I see the logo, the claim and one sentence that says what I get
   after entering my address and that Berlin and Hamburg are covered.
2. **Given** a phone
   **When** the page is opened
   **Then** the address search is visible without scrolling.
3. **Given** a selected address
   **When** the result is shown
   **Then** the introduction gives way to the result and the logo stays visible.

**Notes:** The disclaimer on the start page belongs to US-501. The sizes of the
cards also determine the visible part of the map.

### US-705: Read texts with one voice

- **Epic:** E7 Style and branding
- **Priority:** Could
- **Effort:** S
- **Depends on:** US-701
- **Data source:** none

As a homeowner without expert knowledge I want all texts to be plain, calm and
consistent so that I understand them and trust them.

**Acceptance criteria**

1. **Given** the brand basics
   **When** the tone is defined
   **Then** `docs/brand.md` has short writing rules with good and bad examples
   in English and German, and one preferred term per technical term.
2. **Given** the message catalogs
   **When** the rules are applied
   **Then** all existing English and German texts follow them and use neutral
   wording without addressing the user directly.
3. **Given** a text about the heat plan
   **When** its wording is changed
   **Then** its meaning stays true to the source data.
4. **Given** an empty result or an error
   **When** its message is shown
   **Then** it says what happened and what I can do next.

**Notes:** Catalogs see ADR-0014. Terms see the [glossary](../glossary.md).

### US-706: Recognise MyHeatPlan in shared links

- **Epic:** E7 Style and branding
- **Priority:** Could
- **Effort:** S
- **Depends on:** US-701, US-702, US-703
- **Data source:** none

As a user I want a shared link to MyHeatPlan to show what it is so that the
people I send it to know what to expect and trust the link.

**Acceptance criteria**

1. **Given** a link to MyHeatPlan in a messenger or social network
   **When** its preview is shown
   **Then** it has the name, the claim and a preview image in the brand style.
2. **Given** the page in a browser tab or a search result
   **When** its title and description are shown
   **Then** they say what MyHeatPlan does.
3. **Given** a searched address
   **When** the link is shared
   **Then** neither the link nor its preview contains the address.

**Notes:** NFR-001, ADR-0013. If the preview image shows a part of the map, it
also needs the attributions (NFR-006). The language of the preview is fixed,
because the app chooses its language only in the browser (ADR-0014).
