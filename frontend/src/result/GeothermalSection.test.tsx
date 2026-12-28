import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse, GroundSourceYield } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  berlinBuildingCheckResponse,
  berlinGeothermal,
  GEOTHERMAL_ATTRIBUTION,
  geothermalPermissionOf,
  type GeothermalPermissionType,
  geothermalSource,
  GROUND_YIELD_ATTRIBUTION,
  groundSourceYieldOf,
  type GroundSourceYieldClass,
  groundYieldSource,
  noGeothermalPermission,
  noGroundSourceYield,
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
          'Die Abdichtung der Bohrungen muss automatisch überwacht und dokumentiert werden.',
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
    title: 'Geothermal energy at this address',
    noInformation: 'No information is available.',
    nearestHint: 'This address is not in any area of these data. The nearest area is shown.',
    note: 'This information is for orientation and is not a permit. The water authority decides every case.',
    link: 'Information from the city about the permit',
    source: `Source: ${GEOTHERMAL_ATTRIBUTION}, dl-de/zero-2-0, Dataset, data modified. Data retrieved on 25 December 2026.`,
    loading: 'Loading…',
    failed: 'The information on geothermal use is currently unavailable. Please try again later.',
  },
  de: {
    title: 'Erdwärme an dieser Adresse',
    noInformation: 'Dazu liegen keine Informationen vor.',
    nearestHint: 'Diese Adresse liegt in keinem Gebiet dieser Daten. Angezeigt wird das nächstgelegene Gebiet.',
    note: 'Die Angabe dient der Orientierung und ist keine Erlaubnis. Über jeden Fall entscheidet die Wasserbehörde.',
    link: 'Informationen der Stadt zur Erlaubnis',
    source: `Quelle: ${GEOTHERMAL_ATTRIBUTION}, dl-de/zero-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 25.12.2026.`,
    loading: 'Wird geladen …',
    failed: 'Die Angaben zur Erdwärme sind derzeit nicht verfügbar. Bitte später noch einmal versuchen.',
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

const YIELD_TEXTS = {
  en: {
    title: 'Heat from the ground',
    meaning:
      'The higher the value, the fewer metres of borehole are needed for the same heat. ' +
      'For most addresses in Berlin it is between 30 and 40.',
    basis:
      'Calculated by the city for a detached house with two boreholes of 100 metres each, for heating and hot water. ' +
      'The value does not apply to larger buildings. The borehole data are from 2018.',
    orientation:
      'The value is for orientation and does not replace planning by a specialist company. ' +
      'The permitted drilling depth may be lower.',
    noInformation: 'No information is available.',
    source: `Source: ${GROUND_YIELD_ATTRIBUTION}, dl-de/zero-2-0, Dataset, data modified. Data retrieved on 25 December 2026.`,
  },
  de: {
    title: 'Wärme aus dem Boden',
    meaning:
      'Je höher der Wert, desto weniger Bohrmeter sind für dieselbe Wärme nötig. ' +
      'An den meisten Adressen in Berlin liegt er zwischen 30 und 40.',
    basis:
      'Berechnet von der Stadt für ein Einfamilienhaus mit zwei Bohrungen von je 100 Metern, für Heizung und Warmwasser. ' +
      'Für größere Gebäude gilt der Wert nicht. Die Bohrdaten sind von 2018.',
    orientation:
      'Der Wert dient der Orientierung und ersetzt keine Planung durch einen Fachbetrieb. ' +
      'Die zulässige Bohrtiefe kann geringer sein.',
    noInformation: 'Dazu liegen keine Informationen vor.',
    source: `Quelle: ${GROUND_YIELD_ATTRIBUTION}, dl-de/zero-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 25.12.2026.`,
  },
} as const

const DATASET_PAGE = 'https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/'
const PERMISSION_DATASET_URL = `${DATASET_PAGE}d4edbb04-512a-4079-9b14-bf6388b23fb9`
const YIELD_DATASET_URL = `${DATASET_PAGE}0f6b8dd9-8cf9-3d5c-8af5-a1d4911ad519`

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

/** The text that the section shows for a permission, from its value to its source. */
function permissionText({ texts, note, link }: ValueCase, language: Language, hint?: string): string {
  const { statement, details } = texts[language]
  const common = TEXTS[language]
  return [statement, details, hint, note && common.note, link && common.link, common.source].filter(Boolean).join(' ')
}

/** The part about the yield if there is no value: only its heading and that there is no information. */
function noYieldText(language: Language): string {
  return `${YIELD_TEXTS[language].title} ${YIELD_TEXTS[language].noInformation}`
}

/** The part about the yield with a value, from its heading to its source. */
function yieldText(yieldClass: GroundSourceYieldClass, language: Language): string {
  const { title, meaning, basis, orientation, source } = YIELD_TEXTS[language]
  return [title, YIELD_VALUES[yieldClass][language], meaning, basis, orientation, source].join(' ')
}

/** The text of the section for a permission without a yield; the yield part is there only if use can be permitted. */
function expectedText(expected: ValueCase, language: Language, hint?: string): string {
  const permission = permissionText(expected, language, hint)
  return expected.link ? `${permission} ${noYieldText(language)}` : permission
}

/** The addresses of all links to a dataset page, in the order in which they are read. */
function datasetLinks(): (string | null)[] {
  return within(section())
    .queryAllByRole('link', { name: 'Dataset' })
    .map((link) => link.getAttribute('href'))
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

  // The criteria numbers are those of US-307 (#142).
  describe('#142: ground-source yield', () => {
    const PERMITTED_CASES = CASES.filter(({ link }) => link)
    const HIDDEN_CASES = CASES.filter(({ link }) => !link)

    describe.each(['en', 'de'] as const)('given the language %s', (language) => {
      const { nearestHint } = TEXTS[language]

      beforeEach(async () => {
        await act(async () => {
          await i18n.changeLanguage(language)
        })
      })

      it.each(YIELD_CASES)('AC1 and AC3: given the yield $yieldClass and a permission, when the section is shown, then the yield follows the source of the permission with value, meaning, basis, orientation and its own source', ({ yieldClass }) => {
        renderAnswer(berlinGeothermal(geothermalPermissionOf('NO_FURTHER_MEASURES'), groundSourceYieldOf(yieldClass)))

        expect(shownText(language)).toBe(
          `${permissionText(VALUES.NO_FURTHER_MEASURES, language)} ${yieldText(yieldClass, language)}`,
        )
        expect(section(language)).not.toHaveTextContent(yieldClass)
      })

      it.each(YIELD_CASES)('AC1: given the yield $yieldClass and a permission, when the section is shown, then the value is emphasised like the statement about the permission', ({ yieldClass }) => {
        renderAnswer(berlinGeothermal(geothermalPermissionOf('NO_FURTHER_MEASURES'), groundSourceYieldOf(yieldClass)))

        const emphasised = [...section(language).querySelectorAll('strong')].map((element) => element.textContent?.trim())
        expect(emphasised).toEqual([PERMITTED[language], YIELD_VALUES[yieldClass][language]])
      })

      it.each(PERMITTED_CASES)('AC1: given $value and a yield, when the section is shown, then the yield is shown below the permission', ({ value, ...expected }) => {
        renderAnswer(berlinGeothermal(geothermalPermissionOf(value), groundSourceYieldOf('FROM_35_TO_40')))

        expect(shownText(language)).toBe(
          `${permissionText(expected, language)} ${yieldText('FROM_35_TO_40', language)}`,
        )
      })

      it.each(HIDDEN_CASES)('AC2: given $value and a yield, when the section is shown, then nothing of the yield appears', ({ value, ...expected }) => {
        renderAnswer(berlinGeothermal(geothermalPermissionOf(value), groundSourceYieldOf('FROM_30_TO_35')))

        expect(shownText(language)).toBe(permissionText(expected, language))
      })

      it('AC2: given a yield but no information about the permission, when the section is shown, then nothing of the yield appears', () => {
        renderAnswer(berlinGeothermal(noGeothermalPermission, groundSourceYieldOf('FROM_30_TO_35')))

        expect(shownText(language)).toBe(TEXTS[language].noInformation)
      })

      it.each(PERMITTED_CASES)('AC4: given $value and no yield, when the section is shown, then the yield part only says that no information is available', ({ value, ...expected }) => {
        renderAnswer(berlinGeothermal(geothermalPermissionOf(value), noGroundSourceYield))

        expect(shownText(language)).toBe(`${permissionText(expected, language)} ${noYieldText(language)}`)
      })

      it('given a yield of the nearest area and a permission of the own area, when the section is shown, then only the yield part has the hint', () => {
        renderAnswer(
          berlinGeothermal(
            geothermalPermissionOf('NO_FURTHER_MEASURES'),
            groundSourceYieldOf('FROM_30_TO_35', { relation: 'NEAREST' }),
          ),
        )

        const [permissionPart, yieldPart] = shownText(language).split(` ${YIELD_TEXTS[language].title} `)
        expect(permissionPart).toBe(permissionText(VALUES.NO_FURTHER_MEASURES, language))
        expect(yieldPart).toContain(nearestHint)
        // Apart from the hint, the part is the same as for the own area.
        expect(`${YIELD_TEXTS[language].title} ${yieldPart.replace(`${nearestHint} `, '')}`).toBe(
          yieldText('FROM_30_TO_35', language),
        )
      })

      it('given a yield of the own area and a permission of the nearest area, when the section is shown, then only the permission part has the hint', () => {
        renderAnswer(
          berlinGeothermal(
            geothermalPermissionOf('NO_FURTHER_MEASURES', { relation: 'NEAREST' }),
            groundSourceYieldOf('FROM_30_TO_35'),
          ),
        )

        expect(shownText(language)).toBe(
          `${permissionText(VALUES.NO_FURTHER_MEASURES, language, nearestHint)} ${yieldText('FROM_30_TO_35', language)}`,
        )
      })
    })

    it('given a permission and a yield, when the section is shown, then the yield has a heading below the one of the section', () => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf('NO_FURTHER_MEASURES'), groundSourceYieldOf('FROM_30_TO_35')))

      const headings = within(section()).getAllByRole('heading')
      expect(headings.map(({ tagName, textContent }) => [tagName, textContent])).toEqual([
        ['H2', TEXTS.en.title],
        ['H3', YIELD_TEXTS.en.title],
      ])
    })

    it('AC4: given a permission and an answer without the field, when the section is shown, then the yield part says that no information is available', () => {
      renderAnswer({ city: 'BERLIN', geothermalPermission: geothermalPermissionOf('NO_FURTHER_MEASURES') })

      expect(shownText()).toBe(`${permissionText(VALUES.NO_FURTHER_MEASURES, 'en')} ${noYieldText('en')}`)
    })

    it('AC3: given a yield with another data date than the permission, when the section is shown, then each source has its own date', () => {
      const source = { ...groundYieldSource, dataDate: '2026-11-02' }
      renderAnswer(
        berlinGeothermal(
          geothermalPermissionOf('NO_FURTHER_MEASURES'),
          groundSourceYieldOf('FROM_30_TO_35', { source }),
        ),
      )

      const [permissionPart, yieldPart] = shownText().split(YIELD_TEXTS.en.title)
      expect(permissionPart).toContain('Data retrieved on 25 December 2026.')
      expect(yieldPart).toContain('Data retrieved on 2 November 2026.')
    })

    it.each<{ name: string; groundSourceYield: GroundSourceYield; links: string[] }>([
      {
        name: 'a yield',
        groundSourceYield: groundSourceYieldOf('FROM_30_TO_35'),
        links: [PERMISSION_DATASET_URL, YIELD_DATASET_URL],
      },
      { name: 'no yield', groundSourceYield: noGroundSourceYield, links: [PERMISSION_DATASET_URL] },
    ])('AC3 and AC4: given a permission and $name, when the section is shown, then there is one dataset link for each shown value', ({ groundSourceYield, links }) => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf('NO_FURTHER_MEASURES'), groundSourceYield))

      expect(shownText()).toContain(YIELD_TEXTS.en.title)
      expect(datasetLinks()).toEqual(links)
    })

    it('AC2: given NOT_PERMITTED and a yield, when the section is shown, then only the dataset of the permission is linked', () => {
      renderAnswer(berlinGeothermal(geothermalPermissionOf('NOT_PERMITTED'), groundSourceYieldOf('FROM_30_TO_35')))

      expect(datasetLinks()).toEqual([PERMISSION_DATASET_URL])
      expect(within(section()).queryByRole('heading', { level: 3 })).not.toBeInTheDocument()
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
