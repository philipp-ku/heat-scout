# Brand

The basics that name, logo, style and texts of the product follow (US-701).
Decided by the developer on 2026-12-28; answers Q-035 to Q-038.

## Target users

Owners of single-family and multi-family houses in Berlin and Hamburg. Other
groups come later, see the [vision](vision.md).

## Name

The product is called **MyHeatPlan**, written as one word with three capital
letters. It replaces the working title HeatScout. Technical names are written
`myheatplan`.

The name was checked on 2026-12-28:

| Check | Result |
|---|---|
| Domain | `myheatplan.de` is registered for the project. |
| DPMAregister, search for `myheatplan` and `?heatplan?` | No entries. |
| DPMAregister, search for `myheat?` | Three trademarks: MYHEAT (IR 1617712) and MYHEAT+ (IR 1617438) are registered for clothing only (class 25). The goods and services of MYHEATE (EM 018885158) were not checked. |

Limits of the check:

- The spelling with spaces ("my heat plan") was not searched.
- Similar names that are used without a registration were not searched
  systematically.
- No lawyer has checked the name yet. This is recommended before the public
  launch.

## Claim

- **English:** District heating or heat pump? The heat plan at a glance.
- **German:** Fernwärme oder Wärmepumpe? Der Wärmeplan auf einen Blick.

## Promise

- **English:** After an address is entered, MyHeatPlan shows in plain words
  whether district heating or another heat network is planned there, from when,
  and what is known about heat pumps. Neutral, free and for orientation, not as
  advice.
- **German:** Nach Eingabe einer Adresse zeigt MyHeatPlan verständlich, ob dort
  Fernwärme oder ein anderes Wärmenetz geplant ist, ab wann, und welche Hinweise
  es zu Wärmepumpen gibt. Neutral, kostenlos und zur Orientierung, nicht als
  Beratung.

## Character

MyHeatPlan is a **calm guide**: neutral, clear and friendly. It does not look
like the service of a city or another authority, and not like a seller of
heating systems.

## Texts

- Texts do not address the user directly, e.g. "this address" instead of "your
  address" and "diese Adresse" instead of "Ihre Adresse" (#169).
- English imperatives without a pronoun are allowed, e.g. "Please try again
  later."

US-705 adds detailed writing rules.

## Logo

The symbol is an M whose two peaks are the gables of two houses. A smaller
orange H stands between its legs: M for "My", H for "Heat". The M is blue.

The logo comes in these versions:

| Version | Use | File |
|---|---|---|
| Blue M, orange H | Light backgrounds | [`logo-light.svg`](brand/logo-light.svg) |
| White M, orange H | Dark backgrounds | [`logo-dark.svg`](brand/logo-dark.svg) |
| Single colour | Backgrounds or prints with one colour | [`logo-single-colour.svg`](brand/logo-single-colour.svg) |

The icons for the browser tab and the home screen are in `frontend/public/`. The
home screen icons show the white M and the orange H on a brand blue background.

## Section symbols

Each section of the address result has its own symbol in front of its heading
(#170):

| Section | Symbol |
|---|---|
| Heat supply | House on a pipe |
| Heating today | Radiator |
| Heat pump | Outdoor unit |
| Geothermal energy | Probe in the ground |
| Solar power | Sun above a solar panel |

- They are line drawings in brand blue with a line width of 1.75 on a grid of
  24 × 24, drawn for MyHeatPlan in `frontend/src/result/SectionIcon.tsx`.
- Screen readers skip them, because the heading names the topic. A symbol never
  stands without its heading.

## Colours

| Colour | Value | Use | Contrast |
|---|---|---|---|
| Brand blue | `#174a8c` | Controls, links, keyboard focus, section symbols and logo | 8.77:1 on white |
| Logo orange | `#ff9b63` | Only in the logo, never for texts or controls | 2.07:1 on white, 4.23:1 on brand blue |

- WCAG 2.1 level AA requires 4.5:1 for normal text and 3:1 for controls and
  large text. The brand blue meets both on white, the orange meets neither.
- The logo is exempt from the WCAG contrast requirement. Orange is never used
  for text on blue either.
- The colours of the map categories (#77) stay as they are. No control uses one
  of them.
- The prototype has a light appearance only.
- The app takes its colours, font sizes and spacing from
  `frontend/src/styles/tokens.css`.

## Typeface

All texts use **Source Sans 3**, licensed under the SIL Open Font License 1.1.
The app serves the font itself, with its licence text in
`frontend/public/licenses/source-sans-3.txt`, and does not load it from another
provider. The typeface looks smaller than others at the same size, so the font
sizes are slightly larger than usual (#176).
