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

### Writing rules

These rules apply to all texts of the user interface in every language (US-705).

| Rule | Good | Not like this |
|---|---|---|
| Address nobody directly and do not say "we". | EN: "MyHeatPlan shows …"; DE: „MyHeatPlan zeigt …“ | EN: "We show you …"; DE: „Wir zeigen Ihnen …“ |
| Give the answer first, then the limitation. | EN: "Possible, but usually more complex"; DE: „Möglich, aber meist aufwendiger“ | EN: "After a review of the data, it could …"; DE: „Nach Prüfung der Daten könnte …“ |
| Write short sentences with one thought each. | EN: "A new heat network is planned."; DE: „Ein neues Wärmenetz ist geplant.“ | EN: "The construction of a new heat network is planned."; DE: „Der Neubau eines Wärmenetzes ist geplant.“ |
| Use a technical term only if it is needed, and explain it. | EN: "temperature of the heating water (flow temperature)"; DE: „Temperatur des Heizwassers (Vorlauftemperatur)“ | EN: "flow temperature"; DE: „Vorlauftemperatur“ |
| Stay calm: no advertising, no pressure, no exclamation mark. | EN: "A heat pump is possible."; DE: „Eine Wärmepumpe ist möglich.“ | EN: "Switch to a heat pump now!"; DE: „Jetzt zur Wärmepumpe wechseln!“ |
| Say only what the data support. | EN: "According to the heat plan …"; DE: „Laut Wärmeplan …“ | EN: "District heating is coming here."; DE: „Hier kommt Fernwärme.“ |
| Error messages say what happened and what helps now. | EN: "… could not be loaded. Please try again later."; DE: „… konnten nicht geladen werden. Bitte später noch einmal versuchen.“ | EN: "Error 503"; DE: „Fehler 503“ |

### Preferred terms

The user interface uses one term for one thing:

| English | German | Replaced terms |
|---|---|---|
| heat network (general term); district heating only if it is meant | Wärmenetz (Oberbegriff); Fernwärme nur, wenn sie gemeint ist | – |
| area | Gebiet | EN: heat supply area; DE: Wärmegebiet |
| block | Baublock | DE: Block |
| separate heating per building | eigene Heizung je Gebäude | EN: decentralised supply; DE: dezentrale Versorgung, „heizt selbst“ |
| no information | keine Angabe | DE: keine Informationen, keine Angaben |
| permit | Erlaubnis | EN: permission; DE: Genehmigung |
| construction period | Baujahr | EN: building age; DE: Baualter |
| roof side | Dachseite | – |
| yearly yield; in the answer "kWh of electricity per year" | Jahresertrag; in der Antwort „kWh Strom im Jahr“ | – |
| very good, good, less good (rating of a roof side, always as a word) | sehr günstig, günstig, weniger günstig | – |
| specialist company | Fachbetrieb | EN: specialist |
| could not be loaded | konnte nicht geladen werden | EN: unavailable; DE: nicht erreichbar, nicht verfügbar |

### Automatic checks

Tests check part of these rules in the English and the German catalog. The other
rules are checked in the review.

- `frontend/src/i18n/writingRules.test.ts`: no "we", no exclamation mark, most of
  the replaced terms, and a "Please" or „Bitte“ in every error message whose key
  ends in `failed`, `Failed` or `unavailable`.
- `frontend/src/i18n/neutralWording.test.ts`: no direct address of the user.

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
- The sections are split into two tabs (#196): "Photovoltaics" (German:
  „Photovoltaik“) has the section on solar power, "Heat" (German: „Wärme“) has
  all others. The tabs have a name but no symbol, and a line in brand blue marks
  the selected one.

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
