import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse, HeatPumpHint } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  type AgeClass,
  berlinBuildingCheckResponse,
  berlinBuildings,
  type BuildingCategory,
  buildingAgeOf,
  buildingTypeOf,
  type HeatPumpHintLevel,
  type HeatPumpHintReason,
  noBuildingAge,
  noBuildingType,
  noGeothermalPermission,
  olderApartmentsHint,
  unknownTypeHint,
} from '../test/buildingCheckFixtures.ts'
import { plainText, shownTextsOf, withoutSentence } from '../test/shownTexts.ts'
import { BuildingSection } from './BuildingSection.tsx'
import type { HeatNetworkOption } from './heatNetworkOption.ts'

type Language = 'en' | 'de'
type Texts = Readonly<Record<Language, string>>

const LANGUAGES = ['en', 'de'] as const

// The records name every value of the API, so a new value without a test breaks the type check.
const TYPE_TEXTS: Readonly<Record<BuildingCategory, Texts>> = {
  DETACHED_HOUSE: { en: 'mostly single-family houses', de: 'überwiegend Einfamilienhäuser' },
  TERRACED_HOUSE: { en: 'mostly terraced houses', de: 'überwiegend Reihenhäuser' },
  APARTMENT_BUILDING: { en: 'mostly apartment buildings', de: 'überwiegend Mehrfamilienhäuser' },
  LARGE_APARTMENT_BUILDING: { en: 'mostly large apartment buildings', de: 'überwiegend große Mehrfamilienhäuser' },
  NON_RESIDENTIAL_BUILDING: {
    en: 'mostly non-residential buildings',
    de: 'überwiegend Gebäude, die nicht zum Wohnen dienen',
  },
  UNKNOWN: { en: 'building type unknown according to the data', de: 'Gebäudetyp laut Daten unbekannt' },
}
const NO_TYPE: Texts = { en: 'no information on the building type', de: 'keine Angabe zum Gebäudetyp' }

const AGE_TEXTS: Readonly<Record<AgeClass, Texts>> = {
  BEFORE_1919: { en: 'residential buildings mostly before 1919', de: 'Wohngebäude überwiegend vor 1919' },
  FROM_1919_TO_1948: { en: 'residential buildings mostly 1919 to 1948', de: 'Wohngebäude überwiegend 1919 bis 1948' },
  FROM_1949_TO_1978: { en: 'residential buildings mostly 1949 to 1978', de: 'Wohngebäude überwiegend 1949 bis 1978' },
  FROM_1979_TO_1990: { en: 'residential buildings mostly 1979 to 1990', de: 'Wohngebäude überwiegend 1979 bis 1990' },
  FROM_1991_TO_2000: { en: 'residential buildings mostly 1991 to 2000', de: 'Wohngebäude überwiegend 1991 bis 2000' },
  FROM_2001_TO_2010: { en: 'residential buildings mostly 2001 to 2010', de: 'Wohngebäude überwiegend 2001 bis 2010' },
  FROM_2011_TO_2019: { en: 'residential buildings mostly 2011 to 2019', de: 'Wohngebäude überwiegend 2011 bis 2019' },
  SINCE_2020: { en: 'residential buildings mostly 2020 or later', de: 'Wohngebäude überwiegend 2020 oder später' },
  MIXED: {
    en: 'residential buildings of various years, no period predominates',
    de: 'Wohngebäude aus verschiedenen Jahren, kein Zeitraum überwiegt',
  },
  NO_RESIDENTIAL_BUILDINGS: {
    en: 'no residential buildings listed in the data',
    de: 'laut Daten keine Wohngebäude',
  },
}
const NO_AGE: Texts = { en: 'no information on the construction period', de: 'keine Angabe zum Baujahr' }

const LEVEL_TEXTS: Readonly<Record<HeatPumpHintLevel, Texts>> = {
  GOOD_CONDITIONS: { en: 'Good conditions', de: 'Gute Voraussetzungen' },
  POSSIBLE: { en: 'Possible, needs a closer look', de: 'Möglich, genauere Prüfung nötig' },
  MORE_COMPLEX: { en: 'Possible, but usually more complex', de: 'Möglich, aber meist aufwendiger' },
}
const NO_LEVEL: Texts = { en: 'No assessment possible', de: 'Keine Einschätzung möglich' }

interface ReasonCase {
  /** The level that the API sends with the reason (R-013). */
  readonly level?: HeatPumpHintLevel
  readonly texts: Texts
}

const REASONS: Readonly<Record<HeatPumpHintReason, ReasonCase>> = {
  HOUSES_FROM_1979: {
    level: 'GOOD_CONDITIONS',
    texts: {
      en: 'For single-family and terraced houses built from 1979 on, a heat pump is usually a realistic option.',
      de: 'Bei Einfamilien- und Reihenhäusern ab 1979 ist eine Wärmepumpe meist eine realistische Möglichkeit.',
    },
  },
  HOUSES_OLDER_OR_MIXED_AGE: {
    level: 'GOOD_CONDITIONS',
    texts: {
      en:
        'For single-family and terraced houses built before 1979 or in various years, a heat pump is usually a ' +
        'realistic option. Have the radiators and the temperature of the heating water (flow temperature) checked first.',
      de:
        'Bei Einfamilien- und Reihenhäusern, die vor 1979 oder in verschiedenen Jahren gebaut wurden, ' +
        'ist eine Wärmepumpe meist eine realistische Möglichkeit. ' +
        'Zuerst sollten die Heizkörper und die Temperatur des Heizwassers (Vorlauftemperatur) geprüft werden.',
    },
  },
  APARTMENTS_FROM_1979: {
    level: 'POSSIBLE',
    texts: {
      en: 'For apartment buildings built from 1979 on, a heat pump is possible, but the building needs a closer look.',
      de: 'Bei Mehrfamilienhäusern ab 1979 ist eine Wärmepumpe möglich, das Gebäude muss aber genauer geprüft werden.',
    },
  },
  APARTMENTS_OLDER_OR_MIXED_AGE: {
    level: 'MORE_COMPLEX',
    texts: {
      en:
        'For apartment buildings built before 1979 or in various years, a heat pump is possible, but usually needs ' +
        'more planning. Have the individual case checked.',
      de:
        'Bei Mehrfamilienhäusern, die vor 1979 oder in verschiedenen Jahren gebaut wurden, ' +
        'ist eine Wärmepumpe möglich, braucht aber meist mehr Planung. Der Einzelfall sollte geprüft werden.',
    },
  },
  NON_RESIDENTIAL_BUILDINGS: {
    texts: {
      en: 'Most buildings here are non-residential. These data do not support an assessment for them.',
      de:
        'Hier stehen überwiegend Gebäude, die nicht zum Wohnen dienen. ' +
        'Für sie lässt sich aus diesen Daten keine Einschätzung ableiten.',
    },
  },
  BUILDING_TYPE_UNKNOWN: {
    texts: {
      en: 'The building type is not known. No assessment is possible without it.',
      de: 'Der Gebäudetyp ist nicht bekannt. Ohne ihn ist keine Einschätzung möglich.',
    },
  },
  BUILDING_AGE_UNKNOWN: {
    texts: {
      en: 'The construction period of the residential buildings is not known. No assessment is possible without it.',
      de: 'Das Baujahr der Wohngebäude ist nicht bekannt. Ohne diese Angabe ist keine Einschätzung möglich.',
    },
  },
}

const NETWORK: Readonly<Record<HeatNetworkOption, Texts>> = {
  existing: {
    en: 'A connection to the existing heat network may also be an alternative.',
    de: 'Auch ein Anschluss an das vorhandene Wärmenetz kann eine Alternative sein.',
  },
  planned: {
    en: 'A connection to the planned heat network may also be an alternative.',
    de: 'Auch ein Anschluss an das geplante Wärmenetz kann eine Alternative sein.',
  },
}

const TEXTS = {
  en: {
    title: 'Heat pump',
    block: 'In this block:',
    notUnsuitable: 'This does not mean that a heat pump is unsuitable.',
    ownRules:
      'MyHeatPlan derives this assessment from building type and construction period with its own rules. ' +
      'Single buildings in the block may differ.',
    nearest: 'The data have no information for this address itself. The information is for the nearest block.',
    nearestType: 'The building type is that of the nearest block.',
    nearestAge: 'The construction period is that of the nearest block.',
    loading: 'Loading…',
    failed: 'The information on heat pumps could not be loaded. Please try again later.',
  },
  de: {
    title: 'Wärmepumpe',
    block: 'Im Baublock:',
    notUnsuitable: 'Das heißt nicht, dass eine Wärmepumpe ungeeignet ist.',
    ownRules:
      'MyHeatPlan leitet die Einschätzung nach eigenen Regeln aus Gebäudetyp und Baujahr ab. ' +
      'Einzelne Gebäude im Baublock können abweichen.',
    nearest: 'Für diese Adresse selbst enthalten die Daten keine Angabe. Die Angaben gelten für den nächstgelegenen Baublock.',
    nearestType: 'Der Gebäudetyp gilt für den nächstgelegenen Baublock.',
    nearestAge: 'Das Baujahr gilt für den nächstgelegenen Baublock.',
    loading: 'Wird geladen …',
    failed: 'Die Angaben zu Wärmepumpen konnten nicht geladen werden. Bitte später noch einmal versuchen.',
  },
} as const

const TYPE_CASES = (Object.keys(TYPE_TEXTS) as BuildingCategory[]).map((value) => ({ value }))
const AGE_CASES = (Object.keys(AGE_TEXTS) as AgeClass[]).map((value) => ({ value }))
const HINT_CASES = (Object.keys(REASONS) as HeatPumpHintReason[]).map((reason) => {
  const { level, texts } = REASONS[reason]
  const hint: HeatPumpHint = level ? { level, reason } : { reason }
  return { reason, hint, texts }
})
const LEVEL_CASES = HINT_CASES.flatMap(({ hint, ...rest }) => (hint.level ? [{ ...rest, hint, level: hint.level }] : []))
const NO_LEVEL_CASES = HINT_CASES.filter(({ hint }) => hint.level === undefined)

const HEAT_NETWORKS = ['existing', 'planned', undefined] as const
/** Codes of the source and of the API, which no user should read. */
const CODES = /\b(EFH|RH|MFH|GMH|NWG|Unbekannt)\b|[A-Z]+_[A-Z0-9]+|\bPOSSIBLE\b/

const LARGE_BUILDINGS = buildingTypeOf('LARGE_APARTMENT_BUILDING')
const POST_WAR = buildingAgeOf('FROM_1949_TO_1978')

function section(language: Language = 'en'): HTMLElement {
  return screen.getByRole('region', { name: TEXTS[language].title })
}

function shown(language: Language = 'en') {
  return shownTextsOf(section(language))
}

function renderAnswer(response: BuildingCheckLookupResponse, heatNetwork?: HeatNetworkOption): void {
  render(<BuildingSection lookup={{ status: 'answer', response }} heatNetwork={heatNetwork} />)
}

/** Renders large apartment buildings of the post-war period with the given hint. */
function renderHint(hint: HeatPumpHint | undefined, heatNetwork?: HeatNetworkOption): void {
  renderAnswer(berlinBuildings(LARGE_BUILDINGS, POST_WAR, noGeothermalPermission, hint), heatNetwork)
}

function blockLine(type: Texts, age: Texts, language: Language): string {
  return `${TEXTS[language].block} ${type[language]}, ${age[language]}`
}

const BLOCK = { type: TYPE_TEXTS.LARGE_APARTMENT_BUILDING, age: AGE_TEXTS.FROM_1949_TO_1978 }

// The criteria numbers are those of US-302 (#106) and US-303 (#109).
describe('BuildingSection', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe.each(LANGUAGES)('given the language %s (#106 AC6, #109 AC6)', (language) => {
    const texts = TEXTS[language]

    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })
    })

    it.each(TYPE_CASES)('#106 AC1, AC2, AC3: given the building type $value, when the section is shown, then the line about the block names it without a code', ({ value }) => {
      renderAnswer(berlinBuildings(buildingTypeOf(value), POST_WAR, noGeothermalPermission, olderApartmentsHint))

      expect(shown(language).visible).toBe(
        `${LEVEL_TEXTS.MORE_COMPLEX[language]} ${blockLine(TYPE_TEXTS[value], BLOCK.age, language)}`,
      )
      expect(section(language)).not.toHaveTextContent(CODES)
      expect(section(language)).not.toHaveTextContent(value)
    })

    it.each(AGE_CASES)('#106 AC1, AC2, AC3: given the age class $value, when the section is shown, then the line about the block names it for the residential buildings', ({ value }) => {
      renderAnswer(berlinBuildings(LARGE_BUILDINGS, buildingAgeOf(value), noGeothermalPermission, olderApartmentsHint))

      expect(shown(language).visible).toBe(
        `${LEVEL_TEXTS.MORE_COMPLEX[language]} ${blockLine(BLOCK.type, AGE_TEXTS[value], language)}`,
      )
      expect(section(language)).not.toHaveTextContent(value)
    })

    it.each([
      { name: 'only the age', type: noBuildingType, age: POST_WAR, texts: { type: NO_TYPE, age: BLOCK.age } },
      { name: 'only the type', type: LARGE_BUILDINGS, age: noBuildingAge, texts: { type: BLOCK.type, age: NO_AGE } },
      {
        name: 'a type stated as unknown and no age',
        type: buildingTypeOf('UNKNOWN'),
        age: noBuildingAge,
        texts: { type: TYPE_TEXTS.UNKNOWN, age: NO_AGE },
      },
    ])('#106 AC4: given $name, when the section is shown, then the line about the block says what is missing', ({ type, age, texts: expected }) => {
      renderAnswer(berlinBuildings(type, age))

      expect(shown(language)).toEqual({
        visible: `${NO_LEVEL[language]} ${blockLine(expected.type, expected.age, language)}`,
        details: undefined,
      })
    })

    it.each(LEVEL_CASES)('#109 AC1, AC3: given $reason, when the section is shown, then the level is visible and its reason and the own rules of MyHeatPlan are in the details', ({ hint, level, texts: reasonTexts }) => {
      renderHint(hint)

      expect(shown(language)).toEqual({
        visible: `${LEVEL_TEXTS[level][language]} ${blockLine(BLOCK.type, BLOCK.age, language)}`,
        details: `${reasonTexts[language]} ${texts.ownRules}`,
      })
      expect(section(language)).not.toHaveTextContent(CODES)
    })

    it.each(NO_LEVEL_CASES)('#109 AC4: given $reason without a level, when the section is shown, then it says why and that this does not mean unsuitable, without anything to open', ({ hint, texts: reasonTexts }) => {
      renderHint(hint)

      expect(shown(language)).toEqual({
        visible: [
          NO_LEVEL[language],
          blockLine(BLOCK.type, BLOCK.age, language),
          reasonTexts[language],
          texts.notUnsuitable,
        ].join(' '),
        details: undefined,
      })
      expect(section(language)).not.toHaveTextContent(CODES)
    })

    it.each(['existing', 'planned'] as const)('#109 AC7: given a level and a heat network that is %s, when the section is shown, then the details name the network after the reason', (heatNetwork) => {
      renderHint({ level: 'POSSIBLE', reason: 'APARTMENTS_FROM_1979' }, heatNetwork)

      expect(shown(language).details).toBe(
        [REASONS.APARTMENTS_FROM_1979.texts[language], NETWORK[heatNetwork][language], texts.ownRules].join(' '),
      )
    })

    it.each([
      { name: 'both values', type: 'NEAREST', age: 'NEAREST', hint: texts.nearest },
      { name: 'only the type', type: 'NEAREST', age: 'CONTAINS', hint: texts.nearestType },
      { name: 'only the age', type: 'CONTAINS', age: 'NEAREST', hint: texts.nearestAge },
    ] as const)('nearest block: given $name of the nearest block, when the section is shown, then one visible hint says so', ({ type, age, hint }) => {
      renderAnswer(
        berlinBuildings(
          buildingTypeOf('LARGE_APARTMENT_BUILDING', { relation: type }),
          buildingAgeOf('FROM_1949_TO_1978', { relation: age }),
          noGeothermalPermission,
          olderApartmentsHint,
        ),
      )

      expect(withoutSentence(shown(language).visible, hint)).toBe(
        `${LEVEL_TEXTS.MORE_COMPLEX[language]} ${blockLine(BLOCK.type, BLOCK.age, language)}`,
      )
    })

    it('given a failed lookup, when the section is shown, then it only says that the information could not be loaded', () => {
      render(<BuildingSection lookup={{ status: 'failed' }} heatNetwork={undefined} />)

      expect(shown(language)).toEqual({ visible: texts.failed, details: undefined })
    })
  })

  it.each([
    {
      name: 'the type',
      response: berlinBuildings(buildingTypeOf('LARGE_APARTMENT_BUILDING', { relation: 'NEAREST' }), noBuildingAge),
      line: blockLine(BLOCK.type, NO_AGE, 'en'),
    },
    {
      name: 'the age',
      response: berlinBuildings(noBuildingType, buildingAgeOf('FROM_1949_TO_1978', { relation: 'NEAREST' })),
      line: blockLine(NO_TYPE, BLOCK.age, 'en'),
    },
  ])('nearest block: given $name of the nearest block as the only value, when the section is shown, then the hint is the one for all shown values', ({ response, line }) => {
    renderAnswer(response)

    expect(withoutSentence(shown().visible, TEXTS.en.nearest)).toBe(`${NO_LEVEL.en} ${line}`)
  })

  it('#109 AC4: given neither type nor age but a reason, when the section is shown, then there is no line about the block', () => {
    renderAnswer(berlinBuildings(noBuildingType, noBuildingAge, noGeothermalPermission, unknownTypeHint))

    expect(shown()).toEqual({
      visible: `${NO_LEVEL.en} ${REASONS.BUILDING_TYPE_UNKNOWN.texts.en} ${TEXTS.en.notUnsuitable}`,
      details: undefined,
    })
  })

  it.each<{ name: string; response: BuildingCheckLookupResponse }>([
    { name: 'no value', response: berlinBuildings(noBuildingType, noBuildingAge) },
    { name: 'an answer without the facts', response: { city: 'BERLIN' } },
  ])('#106 AC4: given $name and no hint, when the section is shown, then it only says that no assessment is possible', ({ response }) => {
    renderAnswer(response, 'existing')

    expect(shown()).toEqual({ visible: NO_LEVEL.en, details: undefined })
  })

  it.each(LEVEL_CASES)('#109 AC7: given $reason, when the heat network differs, then the visible level stays the same', ({ hint, level }) => {
    for (const heatNetwork of HEAT_NETWORKS) {
      const { unmount } = render(
        <BuildingSection
          lookup={{ status: 'answer', response: berlinBuildings(LARGE_BUILDINGS, POST_WAR, noGeothermalPermission, hint) }}
          heatNetwork={heatNetwork}
        />,
      )
      expect(shown().visible).toBe(`${LEVEL_TEXTS[level].en} ${blockLine(BLOCK.type, BLOCK.age, 'en')}`)
      unmount()
    }
  })

  it.each([...NO_LEVEL_CASES, { reason: 'no hint', hint: undefined }])('#109 AC7: given $reason and a heat network, when the section is shown, then the network is not named', ({ hint }) => {
    renderHint(hint, 'existing')

    expect(shown().visible).toContain(NO_LEVEL.en)
    expect(section()).not.toHaveTextContent(/heat network/i)
  })

  it.each(LEVEL_CASES)('#109 AC5: given $reason, when the section is shown, then the level is emphasised text without a colour of its own', ({ hint, level }) => {
    renderHint(hint)

    const value = section().querySelector('.answer__value')
    expect(value && plainText(value)).toBe(LEVEL_TEXTS[level].en)
    expect(section().querySelectorAll('[style]')).toHaveLength(0)
  })

  it('given a pending lookup, when the answer arrives, then it replaces "Loading…" in the same live region', () => {
    const { rerender } = render(<BuildingSection lookup={{ status: 'loading' }} heatNetwork={undefined} />)
    const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
    expect(live).toHaveTextContent(TEXTS.en.loading)

    rerender(<BuildingSection lookup={{ status: 'answer', response: berlinBuildingCheckResponse }} heatNetwork={undefined} />)

    expect(live).toHaveTextContent(LEVEL_TEXTS.MORE_COMPLEX.en)
    expect(live).not.toHaveTextContent(TEXTS.en.loading)
  })

  it('#170: given the section, when it is shown, then its heading has the icon of the heat pump and stands outside of the row that opens', () => {
    renderAnswer(berlinBuildingCheckResponse)

    const heading = within(section()).getByRole('heading', { level: 2, name: TEXTS.en.title })
    expect(heading.querySelector('.section-icon')).toHaveAttribute('data-icon', 'heatPump')
    expect(heading.closest('details')).toBeNull()
  })
})
