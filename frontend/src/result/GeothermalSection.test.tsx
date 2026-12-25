import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  berlinBuildingCheckResponse,
  berlinGeothermal,
  GEOTHERMAL_ATTRIBUTION,
  geothermalPermissionOf,
  type GeothermalPermissionType,
  geothermalSource,
  noGeothermalPermission,
} from '../test/buildingCheckFixtures.ts'
import { GeothermalSection } from './GeothermalSection.tsx'

type Language = 'en' | 'de'

interface ValueText {
  /** The emphasised statement at the start of the text, if the value has one. */
  readonly statement?: string
  readonly details: string
}

interface ValueCase {
  readonly texts: Readonly<Record<Language, ValueText>>
  readonly note: boolean
  readonly link: boolean
}

const PERMITTED = {
  en: 'Geothermal use can be permitted here in principle.',
  de: 'Erdwärme kann hier grundsätzlich erlaubt werden.',
} as const

// The record names every value of the API, so a new value without a test breaks the type check.
const VALUES: Readonly<Record<GeothermalPermissionType, ValueCase>> = {
  NOT_PERMITTED: {
    texts: {
      en: {
        statement: "According to the city's data, geothermal use is not permitted here.",
        details:
          'The address is in a water protection area, so a ground-source heat pump is not an option. ' +
          'Air-source heat pumps are not affected by this.',
      },
      de: {
        statement: 'Nach den Daten der Stadt ist Erdwärme hier nicht zulässig.',
        details:
          'Die Adresse liegt in einem Wasserschutzgebiet. Eine Erdwärmepumpe kommt deshalb nicht infrage. ' +
          'Luftwärmepumpen sind davon nicht betroffen.',
      },
    },
    note: true,
    link: false,
  },
  NO_FURTHER_MEASURES: {
    texts: {
      en: { statement: PERMITTED.en, details: 'The data name no special requirements for this place.' },
      de: { statement: PERMITTED.de, details: 'Die Daten nennen keine besonderen Auflagen für diesen Ort.' },
    },
    note: true,
    link: true,
  },
  FIRST_BOREHOLE_SUPERVISED: {
    texts: {
      en: { statement: PERMITTED.en, details: 'At least the first borehole must be supervised by a geologist.' },
      de: { statement: PERMITTED.de, details: 'Mindestens die erste Bohrung muss geologisch begleitet werden.' },
    },
    note: true,
    link: true,
  },
  ALL_BOREHOLES_SUPERVISED_AND_MONITORED: {
    texts: {
      en: {
        statement: PERMITTED.en,
        details:
          'All boreholes must be supervised by a geologist. ' +
          'Their sealing must be monitored automatically and documented.',
      },
      de: {
        statement: PERMITTED.de,
        details:
          'Alle Bohrungen müssen geologisch begleitet werden. ' +
          'Ihre Abdichtung muss automatisch überwacht und dokumentiert werden.',
      },
    },
    note: true,
    link: true,
  },
  WATER: {
    texts: {
      en: { details: 'The data list this place as water. No information about geothermal use is available.' },
      de: { details: 'Die Daten führen diesen Ort als Gewässer. Zur Erdwärme liegen keine Informationen vor.' },
    },
    note: false,
    link: false,
  },
}

const CASES = (Object.keys(VALUES) as GeothermalPermissionType[]).map((value) => ({ value, ...VALUES[value] }))

const TEXTS = {
  en: {
    title: 'Geothermal energy at your address',
    noInformation: 'No information is available.',
    nearestHint: 'Your address is not in any area of these data. The nearest area is shown.',
    note: 'This information is for orientation and is not a permit. The water authority decides every case.',
    link: 'Information from the city about the permit',
    source: `Source: ${GEOTHERMAL_ATTRIBUTION}, dl-de/zero-2-0, Dataset, data modified. Data retrieved on 25 December 2026.`,
    loading: 'Loading…',
    failed: 'The information on geothermal use is currently unavailable. Please try again later.',
  },
  de: {
    title: 'Erdwärme an Ihrer Adresse',
    noInformation: 'Dazu liegen keine Informationen vor.',
    nearestHint: 'Ihre Adresse liegt in keinem Gebiet dieser Daten. Angezeigt wird das nächstgelegene Gebiet.',
    note: 'Die Angabe dient der Orientierung und ist keine Erlaubnis. Über jeden Fall entscheidet die Wasserbehörde.',
    link: 'Informationen der Stadt zur Erlaubnis',
    source: `Quelle: ${GEOTHERMAL_ATTRIBUTION}, dl-de/zero-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 25.12.2026.`,
    loading: 'Wird geladen …',
    failed: 'Die Angaben zur Erdwärme sind derzeit nicht verfügbar. Bitte versuchen Sie es später erneut.',
  },
} as const

const SERVICE_PORTAL_URL = 'https://service.berlin.de/dienstleistung/351504/'

// Every phrase about permission that may appear. What is left must not mention a permission at all.
const ALLOWED_PHRASES: Readonly<Record<Language, readonly string[]>> = {
  en: ['is not permitted here', 'can be permitted here in principle', 'is not a permit', TEXTS.en.link],
  de: [
    'ist Erdwärme hier nicht zulässig',
    'kann hier grundsätzlich erlaubt werden',
    'ist keine Erlaubnis',
    TEXTS.de.link,
  ],
}
const PERMISSION_WORDS = /permi|allow|approv|authori[sz]|erlaub|genehmig|zulässig|bewillig/i

function section(language: Language = 'en'): HTMLElement {
  return screen.getByRole('region', { name: TEXTS[language].title })
}

/** The complete text below the heading in reading order, independent of the elements that hold it. */
function shownText(language: Language = 'en'): string {
  const copy = section(language).cloneNode(true) as HTMLElement
  copy.querySelector('h2')?.remove()
  for (const block of copy.querySelectorAll('h3, p, div, li')) {
    block.append(' ')
  }
  return (copy.textContent ?? '').replace(/\s+/g, ' ').trim()
}

function serviceLink(language: Language = 'en'): HTMLElement | null {
  return within(section(language)).queryByRole('link', { name: TEXTS[language].link })
}

/** The text that the section shows for a value, from the value to its source. */
function expectedText({ texts, note, link }: ValueCase, language: Language, hint?: string): string {
  const { statement, details } = texts[language]
  const common = TEXTS[language]
  return [statement, details, hint, note && common.note, link && common.link, common.source].filter(Boolean).join(' ')
}

function renderAnswer(response: BuildingCheckLookupResponse) {
  return render(<GeothermalSection lookup={{ status: 'answer', response }} />)
}

describe('GeothermalSection', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  // The criteria numbers are those of #114. AC9: the texts are checked in both languages.
  describe.each(['en', 'de'] as const)('given the language %s', (language) => {
    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage(language)
      })
    })

    it.each(CASES)('AC1, AC2 and AC4: given $value, when the section is shown, then it has the text of the value, followed by note, link and source where they apply', ({ value, ...expected }) => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf(value)))

      expect(shownText(language)).toBe(expectedText(expected, language))
      expect(section(language)).not.toHaveTextContent(value)
    })

    it.each(CASES)('given $value, when the section is shown, then exactly its statement is emphasised', ({ value, texts }) => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf(value)))

      const { statement } = texts[language]
      const emphasised = [...section(language).querySelectorAll('strong')].map((element) => element.textContent?.trim())
      expect(emphasised).toEqual(statement === undefined ? [] : [statement])
    })

    it.each(CASES)('AC3: given $value, when the section is shown, then it never says that a permit exists', ({ value, texts }) => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf(value)))

      const text = shownText(language)
      expect(text).toContain(texts[language].details)
      const rest = ALLOWED_PHRASES[language].reduce((left, phrase) => left.replace(phrase, ''), text)
      expect(rest).not.toMatch(PERMISSION_WORDS)
    })

    it.each(CASES)('given $value of the nearest area, when the section is shown, then the hint follows the value', ({ value, ...expected }) => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf(value, { relation: 'NEAREST' })))

      expect(shownText(language)).toBe(expectedText(expected, language, TEXTS[language].nearestHint))
    })

    it('AC6: given no value, when the section is shown, then it only says that no information is available', () => {
      renderAnswer(berlinGeothermal(noGeothermalPermission))

      expect(shownText(language)).toBe(TEXTS[language].noInformation)
      expect(within(section(language)).queryByRole('link')).not.toBeInTheDocument()
    })

    it('given a pending lookup, when the section is shown, then it only says that it is loading', () => {
      render(<GeothermalSection lookup={{ status: 'loading' }} />)

      expect(shownText(language)).toBe(TEXTS[language].loading)
    })

    it('given a failed lookup, when the section is shown, then it only says that the information is unavailable', () => {
      render(<GeothermalSection lookup={{ status: 'failed' }} />)

      expect(shownText(language)).toBe(TEXTS[language].failed)
    })
  })

  it('AC6: given an answer without the field, when the section is shown, then it says that no information is available', () => {
    renderAnswer({ city: 'BERLIN' })

    expect(shownText()).toBe(TEXTS.en.noInformation)
  })

  it.each(CASES)('AC3: given $value, when the section is shown, then the link to the service portal is there only if use can be permitted: $link', ({ value, link }) => {
    renderAnswer(berlinGeothermal(geothermalPermissionOf(value)))

    expect(section()).toHaveTextContent(GEOTHERMAL_ATTRIBUTION)
    if (link) {
      expect(serviceLink()).toHaveAttribute('href', SERVICE_PORTAL_URL)
      expect(serviceLink()).toHaveAttribute('target', '_blank')
      expect(serviceLink()).toHaveAttribute('rel', 'noopener noreferrer')
    } else {
      expect(serviceLink()).not.toBeInTheDocument()
      expect(section().querySelector(`a[href="${SERVICE_PORTAL_URL}"]`)).toBeNull()
    }
  })

  it('AC4: given a value with another data date, when the section is shown, then the source has this date', () => {
    const source = { ...geothermalSource, dataDate: '2026-11-02' }
    renderAnswer(berlinGeothermal(geothermalPermissionOf('NO_FURTHER_MEASURES', { source })))

    expect(shownText()).toContain('Data retrieved on 2 November 2026.')
  })

  it('given NOT_PERMITTED, when the section is shown, then it is a normal result and not an alert', () => {
    renderAnswer(berlinGeothermal(geothermalPermissionOf('NOT_PERMITTED')))

    expect(shownText()).toContain(VALUES.NOT_PERMITTED.texts.en.details)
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

  it('given the section, when it is shown, then its heading names it', () => {
    renderAnswer(berlinBuildingCheckResponse)

    expect(within(section()).getByRole('heading', { level: 2, name: TEXTS.en.title })).toBeInTheDocument()
  })
})
