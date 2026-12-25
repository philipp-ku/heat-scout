import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { lookUpBuildingCheck } from '../api/lookUpBuildingCheck.ts'
import type { PostOutcome } from '../api/postJson.ts'
import type { BuildingCheckLookupResponse, FactSource } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import { torstrasse1 } from '../test/addressFixtures.ts'
import {
  type AgeClass,
  BERLIN_ATTRIBUTION,
  berlinBuildingCheckResponse,
  berlinBuildings,
  type BuildingCategory,
  buildingAgeOf,
  buildingSource,
  buildingTypeOf,
  noBuildingAge,
  noBuildingType,
} from '../test/buildingCheckFixtures.ts'
import { deferred } from '../test/deferred.ts'
import { BuildingSection } from './BuildingSection.tsx'

vi.mock('../api/lookUpBuildingCheck.ts', () => ({ lookUpBuildingCheck: vi.fn() }))

const lookUpMock = vi.mocked(lookUpBuildingCheck)

interface Texts {
  readonly en: string
  readonly de: string
}

// The records name every value of the API, so a new value without a test breaks the type check.
const TYPE_TEXTS: Readonly<Record<BuildingCategory, Texts>> = {
  DETACHED_HOUSE: { en: 'Mostly single-family houses', de: 'Überwiegend Einfamilienhäuser' },
  TERRACED_HOUSE: { en: 'Mostly terraced houses', de: 'Überwiegend Reihenhäuser' },
  APARTMENT_BUILDING: { en: 'Mostly apartment buildings', de: 'Überwiegend Mehrfamilienhäuser' },
  LARGE_APARTMENT_BUILDING: { en: 'Mostly large apartment buildings', de: 'Überwiegend große Mehrfamilienhäuser' },
  NON_RESIDENTIAL_BUILDING: {
    en: 'Mostly non-residential buildings',
    de: 'Überwiegend Gebäude, die nicht zum Wohnen dienen',
  },
  UNKNOWN: {
    en: 'The data state the building type as unknown.',
    de: 'In den Daten ist der Gebäudetyp als unbekannt angegeben.',
  },
}

const AGE_TEXTS: Readonly<Record<AgeClass, Texts>> = {
  BEFORE_1919: { en: 'Mostly before 1919', de: 'Überwiegend vor 1919' },
  FROM_1919_TO_1948: { en: 'Mostly 1919 to 1948', de: 'Überwiegend 1919 bis 1948' },
  FROM_1949_TO_1978: { en: 'Mostly 1949 to 1978', de: 'Überwiegend 1949 bis 1978' },
  FROM_1979_TO_1990: { en: 'Mostly 1979 to 1990', de: 'Überwiegend 1979 bis 1990' },
  FROM_1991_TO_2000: { en: 'Mostly 1991 to 2000', de: 'Überwiegend 1991 bis 2000' },
  FROM_2001_TO_2010: { en: 'Mostly 2001 to 2010', de: 'Überwiegend 2001 bis 2010' },
  FROM_2011_TO_2019: { en: 'Mostly 2011 to 2019', de: 'Überwiegend 2011 bis 2019' },
  SINCE_2020: { en: 'Mostly 2020 or later', de: 'Überwiegend 2020 oder später' },
  MIXED: {
    en: 'Various construction years, no period predominates',
    de: 'Verschiedene Baujahre, kein Zeitraum überwiegt',
  },
  NO_RESIDENTIAL_BUILDINGS: {
    en: 'The data list no residential buildings here.',
    de: 'Die Daten nennen hier keine Wohngebäude.',
  },
}

const TYPE_CASES = (Object.keys(TYPE_TEXTS) as BuildingCategory[]).map((value) => ({ value, ...TYPE_TEXTS[value] }))
const AGE_CASES = (Object.keys(AGE_TEXTS) as AgeClass[]).map((value) => ({ value, ...AGE_TEXTS[value] }))

const TITLE = 'Buildings in your block'
const TYPE = 'Building type'
const AGE = 'Construction period of the residential buildings'
const TYPE_VALUE = TYPE_TEXTS.LARGE_APARTMENT_BUILDING.en
const AGE_VALUE = AGE_TEXTS.FROM_1949_TO_1978.en
const NO_INFORMATION = 'No information is available.'
const NEAREST_HINT = 'Your address is not in any block of these data. The value is that of the nearest block.'
const NOTE =
  'The information describes the whole block, not your building. Your building may be of a different type or age.'
const LOADING = 'Loading…'
const FAILED = 'The information on the buildings is currently unavailable. Please try again later.'

const TITLE_DE = 'Gebäude in Ihrem Baublock'
const TYPE_DE = 'Gebäudetyp'
const AGE_DE = 'Baujahr der Wohngebäude'
const NOTE_DE =
  'Die Angaben beschreiben den ganzen Baublock, nicht Ihr Gebäude. ' +
  'Ihr Gebäude kann einen anderen Typ oder ein anderes Baujahr haben.'

/** Stands for a source note in the shown texts; its content has tests of its own. */
const SOURCE = '(source)'
const SOURCE_CODES = /\b(EFH|RH|MFH|GMH|NWG|Unbekannt)\b/

function section(name = TITLE): HTMLElement {
  return screen.getByRole('region', { name })
}

function textsOf(elements: Iterable<Element>): string[] {
  return [...elements].map((element) => (element.textContent ?? '').replace(/\s+/g, ' ').trim())
}

/** The headings of the facts and all paragraphs in the order in which they are read. */
function shownTexts(name?: string): string[] {
  return textsOf(section(name).querySelectorAll('h3, p')).map((text) =>
    /^(Source|Quelle):/.test(text) ? SOURCE : text,
  )
}

function sourceNotes(): string[] {
  return textsOf(section().querySelectorAll('p')).filter((text) => text.startsWith('Source:'))
}

async function renderAnswer(response: BuildingCheckLookupResponse): Promise<void> {
  lookUpMock.mockResolvedValue({ kind: 'answer', response })
  render(<BuildingSection address={torstrasse1} />)
  await screen.findAllByRole('heading', { level: 3 })
}

describe('BuildingSection', () => {
  beforeEach(() => {
    lookUpMock.mockReset()
  })

  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe('AC1 and AC3: values in plain language', () => {
    it.each(TYPE_CASES)('given the building type $value, when the section is shown, then it says "$en" without a source code', async ({ value, en }) => {
      await renderAnswer(berlinBuildings(buildingTypeOf(value), buildingAgeOf('FROM_1949_TO_1978')))

      expect(shownTexts()).toEqual([TYPE, en, AGE, AGE_VALUE, NOTE, SOURCE])
      expect(section()).not.toHaveTextContent(SOURCE_CODES)
      expect(section()).not.toHaveTextContent(value)
    })

    it.each(AGE_CASES)('given the age class $value, when the section is shown, then it says "$en"', async ({ value, en }) => {
      await renderAnswer(berlinBuildings(buildingTypeOf('LARGE_APARTMENT_BUILDING'), buildingAgeOf(value)))

      expect(shownTexts()).toEqual([TYPE, TYPE_VALUE, AGE, en, NOTE, SOURCE])
      expect(section()).not.toHaveTextContent(value)
    })

    it('given mostly non-residential buildings with an age class, when the section is shown, then both values are shown as stated and the age names the residential buildings', async () => {
      await renderAnswer(berlinBuildings(buildingTypeOf('NON_RESIDENTIAL_BUILDING'), buildingAgeOf('BEFORE_1919')))

      expect(shownTexts()).toEqual([
        'Building type',
        'Mostly non-residential buildings',
        'Construction period of the residential buildings',
        'Mostly before 1919',
        NOTE,
        SOURCE,
      ])
    })

    it('given an unknown type and no age, when the section is shown, then "unknown" differs from "no information"', async () => {
      await renderAnswer(berlinBuildings(buildingTypeOf('UNKNOWN'), noBuildingAge))

      expect(shownTexts()).toEqual([TYPE, TYPE_TEXTS.UNKNOWN.en, AGE, NO_INFORMATION, NOTE, SOURCE])
    })
  })

  describe('AC2: block, not building', () => {
    it('given both values, when the section is shown, then one note after them says that they describe the block', async () => {
      await renderAnswer(berlinBuildingCheckResponse)

      expect(shownTexts()).toEqual([TYPE, TYPE_VALUE, AGE, AGE_VALUE, NOTE, SOURCE])
    })
  })

  describe('AC4: missing values', () => {
    it('given only the age, when the section is shown, then the type says that no information is available', async () => {
      await renderAnswer(berlinBuildings(noBuildingType, buildingAgeOf('FROM_1949_TO_1978')))

      expect(shownTexts()).toEqual([TYPE, NO_INFORMATION, AGE, AGE_VALUE, NOTE, SOURCE])
    })

    it('given only the type, when the section is shown, then the age says that no information is available', async () => {
      await renderAnswer(berlinBuildings(buildingTypeOf('LARGE_APARTMENT_BUILDING'), noBuildingAge))

      expect(shownTexts()).toEqual([TYPE, TYPE_VALUE, AGE, NO_INFORMATION, NOTE, SOURCE])
    })

    it.each<{ name: string; response: BuildingCheckLookupResponse }>([
      { name: 'no value', response: berlinBuildings(noBuildingType, noBuildingAge) },
      { name: 'an answer without the facts', response: { city: 'BERLIN' } },
    ])('given $name, when the section is shown, then both facts say so and there is neither note nor source', async ({ response }) => {
      await renderAnswer(response)

      expect(shownTexts()).toEqual([TYPE, NO_INFORMATION, AGE, NO_INFORMATION])
    })
  })

  describe('nearest block', () => {
    const nearest = { relation: 'NEAREST' } as const

    it('given only the type of the nearest block, when the section is shown, then the hint follows the type', async () => {
      await renderAnswer(
        berlinBuildings(buildingTypeOf('LARGE_APARTMENT_BUILDING', nearest), buildingAgeOf('FROM_1949_TO_1978')),
      )

      expect(shownTexts()).toEqual([TYPE, TYPE_VALUE, NEAREST_HINT, AGE, AGE_VALUE, NOTE, SOURCE])
    })

    it('given only the age of the nearest block, when the section is shown, then the hint follows the age', async () => {
      await renderAnswer(
        berlinBuildings(buildingTypeOf('LARGE_APARTMENT_BUILDING'), buildingAgeOf('FROM_1949_TO_1978', nearest)),
      )

      expect(shownTexts()).toEqual([TYPE, TYPE_VALUE, AGE, AGE_VALUE, NEAREST_HINT, NOTE, SOURCE])
    })

    it('given both values of the nearest block, when the section is shown, then the hint follows each value', async () => {
      await renderAnswer(
        berlinBuildings(
          buildingTypeOf('LARGE_APARTMENT_BUILDING', nearest),
          buildingAgeOf('FROM_1949_TO_1978', nearest),
        ),
      )

      expect(shownTexts()).toEqual([TYPE, TYPE_VALUE, NEAREST_HINT, AGE, AGE_VALUE, NEAREST_HINT, NOTE, SOURCE])
    })
  })

  describe('source', () => {
    it('given two values of the same source, when the section is shown, then attribution, license and data date are shown once', async () => {
      await renderAnswer(berlinBuildingCheckResponse)

      const notes = sourceNotes()
      expect(notes).toHaveLength(1)
      expect(notes[0]).toContain(BERLIN_ATTRIBUTION)
      expect(notes[0]).toContain('Data retrieved on 25 December 2026.')
      expect(section().querySelectorAll(`a[href="${buildingSource.licenseUrl}"]`)).toHaveLength(1)
    })

    it('given two values with different data dates, when the section is shown, then each source is shown', async () => {
      const olderSource: FactSource = { ...buildingSource, dataDate: '2026-11-02' }
      await renderAnswer(
        berlinBuildings(
          buildingTypeOf('LARGE_APARTMENT_BUILDING'),
          buildingAgeOf('FROM_1949_TO_1978', { source: olderSource }),
        ),
      )

      expect(shownTexts().slice(-3)).toEqual([NOTE, SOURCE, SOURCE])
      const [first, second] = sourceNotes()
      expect(first).toContain('Data retrieved on 25 December 2026.')
      expect(second).toContain('Data retrieved on 2 November 2026.')
    })
  })

  describe('states', () => {
    it('given a pending lookup, when the section is shown, then it says "Loading…" in a live region until the answer arrives', async () => {
      const answer = deferred<PostOutcome<BuildingCheckLookupResponse>>()
      lookUpMock.mockReturnValue(answer.promise)
      render(<BuildingSection address={torstrasse1} />)

      const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
      expect(live).toHaveTextContent(LOADING)

      answer.resolve({ kind: 'answer', response: berlinBuildingCheckResponse })
      expect(await within(live!).findByRole('heading', { level: 3, name: TYPE })).toBeInTheDocument()
      expect(screen.queryByText(LOADING)).not.toBeInTheDocument()
    })

    it('given a failed lookup, when the section is shown, then it only says that the information is unavailable', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      render(<BuildingSection address={torstrasse1} />)

      await screen.findByText(FAILED)
      expect(shownTexts()).toEqual([FAILED])
    })

    it('given the section, when it is shown, then its heading names it', async () => {
      await renderAnswer(berlinBuildingCheckResponse)

      expect(within(section()).getByRole('heading', { level: 2, name: TITLE })).toBeInTheDocument()
    })
  })

  describe('AC6: German', () => {
    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage('de')
      })
    })

    it.each(TYPE_CASES)('given the building type $value, when the section is shown, then it says "$de"', async ({ value, de }) => {
      await renderAnswer(berlinBuildings(buildingTypeOf(value), buildingAgeOf('MIXED')))

      expect(shownTexts(TITLE_DE)).toEqual([TYPE_DE, de, AGE_DE, AGE_TEXTS.MIXED.de, NOTE_DE, SOURCE])
    })

    it.each(AGE_CASES)('given the age class $value, when the section is shown, then it says "$de"', async ({ value, de }) => {
      await renderAnswer(berlinBuildings(buildingTypeOf('TERRACED_HOUSE'), buildingAgeOf(value)))

      expect(shownTexts(TITLE_DE)).toEqual([TYPE_DE, TYPE_TEXTS.TERRACED_HOUSE.de, AGE_DE, de, NOTE_DE, SOURCE])
    })

    it('given a value of the nearest block and a missing one, when the section is shown, then hint and missing value are German', async () => {
      await renderAnswer(berlinBuildings(noBuildingType, buildingAgeOf('SINCE_2020', { relation: 'NEAREST' })))

      expect(shownTexts(TITLE_DE)).toEqual([
        TYPE_DE,
        'Dazu liegen keine Informationen vor.',
        AGE_DE,
        AGE_TEXTS.SINCE_2020.de,
        'Ihre Adresse liegt in keinem Block dieser Daten. Der Wert gilt für den nächstgelegenen Block.',
        NOTE_DE,
        SOURCE,
      ])
    })

    it('given a failed lookup, when the section is shown, then the error is German', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      render(<BuildingSection address={torstrasse1} />)

      expect(
        await screen.findByText(
          'Die Angaben zu den Gebäuden sind derzeit nicht verfügbar. Bitte versuchen Sie es später erneut.',
        ),
      ).toBeInTheDocument()
    })
  })
})
