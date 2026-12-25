# Requirements

Requirements are organised in epics. Each epic has its own file
(`E1-*.md`, `E2-*.md`, …) with the user stories of that epic.

> **Important:** Stories will be turned into GitHub issues by a script later.
> Do not change the format below. Keep headings, field names and their order
> exactly as shown.

## Epics

| Epic | File | Priority |
|---|---|---|
| E1 Data import | [E1-data-import.md](E1-data-import.md) | Must |
| E2 Address search and map | [E2-address-search-and-map.md](E2-address-search-and-map.md) | Must |
| E3 Building check | [E3-building-check.md](E3-building-check.md) | Should |
| E4 Lead referral | [E4-lead-referral.md](E4-lead-referral.md) | Could (prototype) |
| E5 Legal and trust | [E5-legal-and-trust.md](E5-legal-and-trust.md) | Must |
| E6 Heating decision helper | [E6-heating-decision-helper.md](E6-heating-decision-helper.md) | Won't (prototype), later stage |
| E7 Style and branding | [E7-style-and-branding.md](E7-style-and-branding.md) | Should |

## Epic file format

Each epic file starts with three sections, followed by the stories:

```markdown
# E<n> <Epic name>

## Goal
## Scope
## Out of scope
## Stories
```

## Story format

- ID `US-xxx`: the first digit is the epic number (`US-1xx` belongs to E1).
- Story sentence: "As a … I want … so that …"
- Acceptance criteria: 2 to 4, each as **Given / When / Then**.
- Fields: Epic, Priority (MoSCoW), Effort (S/M/L), Depends on, Data source.
  Use `none` if a field does not apply.
- Optional: `**Notes:**` for open questions (`Q-xxx`) or required ADRs.

### Example story

```markdown
### US-999: Show the data date of the heat supply area

- **Epic:** E2 Address search and map
- **Priority:** Should
- **Effort:** S
- **Depends on:** US-202, US-105
- **Data source:** DS-BER-01, DS-HH-04

As a homeowner I want to see the data date of the shown heat supply area
so that I can judge how current the information is.

**Acceptance criteria**

1. **Given** a search result for an address in Berlin
   **When** the heat supply area is shown
   **Then** the data date of DS-BER-01 is shown next to it.
2. **Given** a source whose data date is unknown
   **When** its data is shown
   **Then** the text "data date unknown" is shown instead of a date.

**Notes:** none
```

## Priority (MoSCoW)

| Priority | Meaning |
|---|---|
| Must | Required for the prototype. Without it the prototype is not usable. |
| Should | Important and planned for the prototype, but the prototype works without it. |
| Could | Nice to have; done only if time allows. |
| Won't | Explicitly not done in this phase; kept for later. |

## Effort

| Effort | Meaning |
|---|---|
| S | Up to 1 day |
| M | Up to 3 days |
| L | More than 3 days: split the story before it is planned |
