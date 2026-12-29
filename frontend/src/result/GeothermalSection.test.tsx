import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  berlinBuildingCheckResponse,
  berlinGeothermal,
  geothermalPermissionOf,
  type GeothermalPermissionType,
  groundSourceYieldOf,
  type GroundSourceYieldClass,
  noGeothermalPermission,
} from '../test/buildingCheckFixtures.ts'
import { plainText, shownTextsOf, withoutSentence } from '../test/shownTexts.ts'
import { GeothermalSection } from './GeothermalSection.tsx'

type Language = 'en' | 'de'

interface ValueText {
  /** The emphasised answer, if the value has one. */
  readonly answer?: string
  /** The visible text after the answer. */
  readonly limits: string
}

interface ValueCase {
  readonly texts: Readonly<Record<Language, ValueText>>
  /** Only then there are details with the yield and the link to the permit. */
  readonly canBePermitted: boolean
}

const PERMITTED = { en: 'Can be permitted in principle', de: 'Kann grundsätzlich erlaubt werden' } as const
const AUTHORITY = {
  en: 'The water authority decides every case.',
  de: 'Über jeden Fall entscheidet die Wasserbehörde.',
} as const

// The record names every value of the API, so a new value without a test breaks the type check.
const VALUES: Readonly<Record<GeothermalPermissionType, ValueCase>> = {
  NOT_PERMITTED: {
    texts: {
      en: {
        answer: "Not permitted according to the city's data",
        limits:
          'The address is in a water protection area, so a ground-source heat pump is not an option. ' +
          `Air-source heat pumps are not affected by this. ${AUTHORITY.en}`,
      },
      de: {
        answer: 'Nach den Daten der Stadt nicht zulässig',
        limits:
          'Die Adresse liegt in einem Wasserschutzgebiet. Eine Erdwärmepumpe kommt deshalb nicht infrage. ' +
          `Luftwärmepumpen sind davon nicht betroffen. ${AUTHORITY.de}`,
      },
    },
    canBePermitted: false,
  },
  NO_FURTHER_MEASURES: {
    texts: {
      en: { answer: PERMITTED.en, limits: `The data name no special requirements for this place. ${AUTHORITY.en}` },
      de: { answer: PERMITTED.de, limits: `Die Daten nennen keine besonderen Auflagen für diesen Ort. ${AUTHORITY.de}` },
    },
    canBePermitted: true,
  },
  FIRST_BOREHOLE_SUPERVISED: {
    texts: {
      en: {
        answer: PERMITTED.en,
        limits: `At least the first borehole must be supervised by a geologist. ${AUTHORITY.en}`,
      },
      de: { answer: PERMITTED.de, limits: `Mindestens die erste Bohrung muss von einer Fachperson für Geologie begleitet werden. ${AUTHORITY.de}` },
    },
    canBePermitted: true,
  },
  ALL_BOREHOLES_SUPERVISED_AND_MONITORED: {
    texts: {
      en: {
        answer: PERMITTED.en,
        limits:
          'All boreholes must be supervised by a geologist. ' +
          `Their sealing must be monitored automatically and documented. ${AUTHORITY.en}`,
      },
      de: {
        answer: PERMITTED.de,
        limits:
          'Alle Bohrungen müssen von einer Fachperson für Geologie begleitet werden. ' +
          `Die Abdichtung der Bohrungen muss automatisch überwacht und dokumentiert werden. ${AUTHORITY.de}`,
      },
    },
    canBePermitted: true,
  },
  WATER: {
    texts: {
      en: { limits: 'The data list this place as water. They have no information on geothermal energy.' },
      de: { limits: 'Die Daten führen diesen Ort als Gewässer. Zur Erdwärme enthalten sie keine Angabe.' },
    },
    canBePermitted: false,
  },
}

const CASES = (Object.keys(VALUES) as GeothermalPermissionType[]).map((value) => ({ value, ...VALUES[value] }))
const PERMITTED_CASES = CASES.filter(({ canBePermitted }) => canBePermitted)
const HIDDEN_CASES = CASES.filter(({ canBePermitted }) => !canBePermitted)

const TEXTS = {
  en: {
    title: 'Geothermal energy',
    noInformation: 'The data have no information on this. The water authority can answer questions.',
    noYield: 'The data have no information on this.',
    nearestHint: 'The data have no information for this address itself. The information is for the nearest area.',
    notAPermit: 'This information is not a permit.',
    link: 'Information from the city about the permit',
    yieldTitle: 'Heat from the ground',
    yieldLimits: 'calculated for a detached house. The value does not apply to larger buildings.',
    meaning:
      'The higher the value, the fewer metres of borehole are needed. ' +
      'For most addresses in Berlin it is between 30 and 40.',
    basis:
      'Basis: two boreholes of 100 metres each, for heating and hot water, borehole data from 2018. ' +
      'The permitted drilling depth may be lower. The value does not replace planning by a specialist company.',
    loading: 'Loading…',
    failed: 'The information on geothermal energy could not be loaded. Please try again later.',
  },
  de: {
    title: 'Erdwärme',
    noInformation: 'Dazu enthalten die Daten keine Angabe. Auskunft gibt die Wasserbehörde.',
    noYield: 'Dazu enthalten die Daten keine Angabe.',
    nearestHint: 'Für diese Adresse selbst enthalten die Daten keine Angabe. Die Angabe gilt für das nächstgelegene Gebiet.',
    notAPermit: 'Die Angabe ist keine Erlaubnis.',
    link: 'Informationen der Stadt zur Erlaubnis',
    yieldTitle: 'Wärme aus dem Boden',
    yieldLimits: 'berechnet für ein Einfamilienhaus. Für größere Gebäude gilt der Wert nicht.',
    meaning:
      'Je höher der Wert, desto weniger Bohrmeter sind nötig. ' +
      'An den meisten Adressen in Berlin liegt er zwischen 30 und 40.',
    basis:
      'Grundlage: zwei Bohrungen von je 100 Metern, für Heizung und Warmwasser, Bohrdaten von 2018. ' +
      'Die zulässige Bohrtiefe kann geringer sein. Der Wert ersetzt keine Planung durch einen Fachbetrieb.',
    loading: 'Wird geladen …',
    failed: 'Die Angaben zur Erdwärme konnten nicht geladen werden. Bitte später noch einmal versuchen.',
  },
} as const

// The record names every class of the API, so a new class without a test breaks the type check.
const YIELD_VALUES: Readonly<Record<GroundSourceYieldClass, Readonly<Record<Language, string>>>> = {
  UP_TO_25: { en: 'Up to 25 watts per metre of borehole', de: 'Bis 25 Watt pro Meter Bohrung' },
  FROM_25_TO_30: { en: 'Over 25 to 30 watts per metre of borehole', de: 'Über 25 bis 30 Watt pro Meter Bohrung' },
  FROM_30_TO_35: { en: 'Over 30 to 35 watts per metre of borehole', de: 'Über 30 bis 35 Watt pro Meter Bohrung' },
  FROM_35_TO_40: { en: 'Over 35 to 40 watts per metre of borehole', de: 'Über 35 bis 40 Watt pro Meter Bohrung' },
  FROM_40_TO_45: { en: 'Over 40 to 45 watts per metre of borehole', de: 'Über 40 bis 45 Watt pro Meter Bohrung' },
  ABOVE_45: { en: 'Over 45 watts per metre of borehole', de: 'Über 45 Watt pro Meter Bohrung' },
}

const YIELD_CASES = (Object.keys(YIELD_VALUES) as GroundSourceYieldClass[]).map((yieldClass) => ({ yieldClass }))

const SERVICE_PORTAL_URL = 'https://service.berlin.de/dienstleistung/351504/'

// Every phrase about permission that may appear. What is left must not mention a permission at all.
const ALLOWED_PHRASES: Readonly<Record<Language, readonly string[]>> = {
  en: ['Not permitted according to', 'Can be permitted in principle', 'The permitted drilling depth', TEXTS.en.notAPermit, TEXTS.en.link],
  de: ['Stadt nicht zulässig', 'Kann grundsätzlich erlaubt werden', 'Die zulässige Bohrtiefe', TEXTS.de.notAPermit, TEXTS.de.link],
}
const PERMISSION_WORDS = /permi|allow|approv|authori[sz]|erlaub|genehmig|zulässig|bewillig/i

function section(language: Language = 'en'): HTMLElement {
  return screen.getByRole('region', { name: TEXTS[language].title })
}

function shown(language: Language = 'en') {
  return shownTextsOf(section(language))
}

function visibleText({ texts }: ValueCase, language: Language): string {
  const { answer, limits } = texts[language]
  return [answer, limits].filter(Boolean).join(' ')
}

/** The details if there is no yield: its heading, that there is no information, the limit and the link. */
function noYieldDetails(language: Language): string {
  const { yieldTitle, noYield, notAPermit, link } = TEXTS[language]
  return `${yieldTitle} ${noYield} ${notAPermit} ${link}`
}

function yieldDetails(yieldClass: GroundSourceYieldClass, language: Language): string {
  const { yieldTitle, yieldLimits, meaning, basis, notAPermit, link } = TEXTS[language]
  return `${yieldTitle} ${YIELD_VALUES[yieldClass][language]}, ${yieldLimits} ${meaning} ${basis} ${notAPermit} ${link}`
}

function renderAnswer(response: BuildingCheckLookupResponse) {
  return render(<GeothermalSection lookup={{ status: 'answer', response }} />)
}

// The criteria numbers are those of US-305 (#114), and with #142 those of US-307.
describe('GeothermalSection', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe.each(['en', 'de'] as const)('given the language %s (AC9)', (language) => {
    const { nearestHint } = TEXTS[language]

    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })
    })

    it.each(CASES)('AC1, AC2 and #142 AC4: given $value without a yield, when the section is shown, then permission, requirements and authority are visible, and there are details only if use can be permitted', ({ value, ...expected }) => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf(value)))

      expect(shown(language)).toEqual({
        visible: visibleText(expected, language),
        details: expected.canBePermitted ? noYieldDetails(language) : undefined,
      })
      expect(section(language)).not.toHaveTextContent(value)
    })

    it.each(CASES)('given $value, when the section is shown, then exactly its answer is emphasised', ({ value, texts }) => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf(value)))

      const { answer } = texts[language]
      const emphasised = [...section(language).querySelectorAll('.answer__value')].map(plainText)
      expect(emphasised).toEqual(answer === undefined ? [] : [answer])
    })

    it.each(CASES)('AC3: given $value, when the section is shown, then neither the visible text nor the details say that a permit exists', ({ value, texts }) => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf(value), groundSourceYieldOf('FROM_30_TO_35')))

      const { visible, details = '' } = shown(language)
      expect(visible).toContain(texts[language].limits)
      const rest = ALLOWED_PHRASES[language].reduce((left, phrase) => left.replace(phrase, ''), `${visible} ${details}`)
      expect(rest).not.toMatch(PERMISSION_WORDS)
    })

    it.each(CASES)('given $value of the nearest area and a yield of the own area, when the section is shown, then only the visible part has the hint', ({ value, ...expected }) => {
      renderAnswer(
        berlinGeothermal(geothermalPermissionOf(value, { relation: 'NEAREST' }), groundSourceYieldOf('FROM_30_TO_35')),
      )

      const { visible, details } = shown(language)
      expect(withoutSentence(visible, nearestHint)).toBe(visibleText(expected, language))
      expect(details).toBe(expected.canBePermitted ? yieldDetails('FROM_30_TO_35', language) : undefined)
    })

    it.each(YIELD_CASES)('#142 AC1 and AC3: given the yield $yieldClass and a permission, when the section is shown, then the details have the value with its limit, its meaning and its basis', ({ yieldClass }) => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf('NO_FURTHER_MEASURES'), groundSourceYieldOf(yieldClass)))

      expect(shown(language)).toEqual({
        visible: visibleText(VALUES.NO_FURTHER_MEASURES, language),
        details: yieldDetails(yieldClass, language),
      })
      expect([...section(language).querySelectorAll('strong')].map(plainText)).toContain(
        YIELD_VALUES[yieldClass][language],
      )
      expect(section(language)).not.toHaveTextContent(yieldClass)
    })

    it('#142: given a yield of the nearest area and a permission of the own area, when the section is shown, then only the details have the hint', () => {
      renderAnswer(
        berlinGeothermal(
          geothermalPermissionOf('NO_FURTHER_MEASURES'),
          groundSourceYieldOf('FROM_30_TO_35', { relation: 'NEAREST' }),
        ),
      )

      const { visible, details = '' } = shown(language)
      expect(visible).toBe(visibleText(VALUES.NO_FURTHER_MEASURES, language))
      expect(withoutSentence(details, nearestHint)).toBe(yieldDetails('FROM_30_TO_35', language))
    })

    it('AC6 and #142 AC2: given a yield but no information about the permission, when the section is shown, then it only says that there is no information', () => {
      renderAnswer(berlinGeothermal(noGeothermalPermission, groundSourceYieldOf('FROM_30_TO_35')))

      expect(shown(language)).toEqual({ visible: TEXTS[language].noInformation, details: undefined })
    })

    it.each(['loading', 'failed'] as const)('given a lookup that is %s, when the section is shown, then it only says so', (status) => {
      render(<GeothermalSection lookup={{ status }} />)

      expect(shown(language)).toEqual({ visible: TEXTS[language][status], details: undefined })
    })
  })

  it.each(PERMITTED_CASES)('#142 AC1: given $value and a yield, when the section is shown, then the yield is a part of the details with a heading below the one of the section', ({ value, ...expected }) => {
    renderAnswer(berlinGeothermal(geothermalPermissionOf(value), groundSourceYieldOf('FROM_35_TO_40')))

    expect(shown()).toEqual({ visible: visibleText(expected, 'en'), details: yieldDetails('FROM_35_TO_40', 'en') })
    const headings = [...section().querySelectorAll('h1, h2, h3, h4')]
    expect(headings.map((heading) => [heading.tagName, plainText(heading)])).toEqual([
      ['H2', TEXTS.en.title],
      ['H3', TEXTS.en.yieldTitle],
    ])
  })

  it.each(HIDDEN_CASES)('#142 AC2: given $value and a yield, when the section is shown, then nothing of the yield appears', ({ value, ...expected }) => {
    renderAnswer(berlinGeothermal(geothermalPermissionOf(value), groundSourceYieldOf('FROM_30_TO_35')))

    expect(shown()).toEqual({ visible: visibleText(expected, 'en'), details: undefined })
  })

  it('#142 AC4: given a permission and an answer without the yield, when the section is shown, then the details say that there is no information', () => {
    renderAnswer({ city: 'BERLIN', geothermalPermission: geothermalPermissionOf('NO_FURTHER_MEASURES') })

    expect(shown().details).toBe(noYieldDetails('en'))
  })

  it('AC6: given an answer without the field, when the section is shown, then it says that the data have no information', () => {
    renderAnswer({ city: 'BERLIN' })

    expect(shown()).toEqual({ visible: TEXTS.en.noInformation, details: undefined })
  })

  it.each(CASES)('AC3: given $value, when the section is shown, then the link to the service portal is there only if use can be permitted: $canBePermitted', ({ value, canBePermitted, texts }) => {
    renderAnswer(berlinGeothermal(geothermalPermissionOf(value)))

    expect(shown().visible).toContain(texts.en.limits)
    const links = within(section()).queryAllByRole('link', { hidden: true })
    expect(links.map((link) => [plainText(link), link.getAttribute('href')])).toEqual(
      canBePermitted ? [[TEXTS.en.link, SERVICE_PORTAL_URL]] : [],
    )
    for (const link of links) {
      expect(link).toHaveAttribute('target', '_blank')
      expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    }
  })

  it('given NOT_PERMITTED, when the section is shown, then it is a normal result and not an alert', () => {
    renderAnswer(berlinGeothermal(geothermalPermissionOf('NOT_PERMITTED')))

    expect(shown().visible).toContain(VALUES.NOT_PERMITTED.texts.en.answer)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('given a pending lookup, when the answer arrives, then it is shown in the same live region', () => {
    const { rerender } = render(<GeothermalSection lookup={{ status: 'loading' }} />)
    const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
    expect(live).toHaveTextContent(TEXTS.en.loading)

    rerender(<GeothermalSection lookup={{ status: 'answer', response: berlinBuildingCheckResponse }} />)

    expect(live).toHaveTextContent(PERMITTED.en)
    expect(live).not.toHaveTextContent(TEXTS.en.loading)
  })

  it('#170: given the section, when it is shown, then its heading has the icon of geothermal energy and stands outside of the row that opens', () => {
    renderAnswer(berlinBuildingCheckResponse)

    const heading = within(section()).getByRole('heading', { level: 2, name: TEXTS.en.title })
    expect(heading.querySelector('.section-icon')).toHaveAttribute('data-icon', 'geothermal')
    expect(heading.closest('details')).toBeNull()
  })
})
