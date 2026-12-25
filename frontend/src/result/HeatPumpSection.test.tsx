import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { lookUpBuildingCheck } from '../api/lookUpBuildingCheck.ts'
import type { PostOutcome } from '../api/postJson.ts'
import type { BuildingCheckLookupResponse, FactSource } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import { jungfernstieg1 } from '../test/addressFixtures.ts'
import {
  bothPotentialsResponse,
  HAMBURG_ATTRIBUTION,
  hamburgPotentials,
  heatPumpSource,
  nearestPotentialsResponse,
  noPotential,
  noPotentialsResponse,
  onlyAirSourceResponse,
  potentialOf,
} from '../test/buildingCheckFixtures.ts'
import { deferred } from '../test/deferred.ts'
import { HeatPumpSection } from './HeatPumpSection.tsx'

vi.mock('../api/lookUpBuildingCheck.ts', () => ({ lookUpBuildingCheck: vi.fn() }))

const lookUpMock = vi.mocked(lookUpBuildingCheck)

const TITLE = 'Heat pumps in the area of your address'
const GROUND_SOURCE = 'Ground-source heat pump'
const AIR_SOURCE = 'Air-source heat pump'
const MOST_AREAS = 'This is the case in most areas of Hamburg.'
const NO_INFORMATION = 'No information is available.'
const NEAREST_HINT = 'Your address is not in any area of these data. The values of the nearest area are shown.'
const NOTE =
  'The values are a theoretical estimate for the whole area, not for your building. ' +
  'A heat pump may be possible even if the value is low. A specialist can tell you whether it suits your building.'
const SOURCE = `Source: ${HAMBURG_ATTRIBUTION}, dl-de/by-2-0, Dataset, data modified. Data retrieved on 24 December 2026.`
const LOADING = 'Loading…'
const FAILED = 'The information on heat pumps is currently unavailable. Please try again later.'

function valueText(percent: number): string {
  return `${percent} % of the buildings in this area could theoretically be heated with it.`
}

function section(name = TITLE): HTMLElement {
  return screen.getByRole('region', { name })
}

/** The headings of the types and all paragraphs in the order in which they are read. */
function shownTexts(name?: string): (string | undefined)[] {
  return [...section(name).querySelectorAll('h3, p')].map((element) => element.textContent?.replace(/\s+/g, ' ').trim())
}

async function renderAnswer(response: BuildingCheckLookupResponse): Promise<void> {
  lookUpMock.mockResolvedValue({ kind: 'answer', response })
  render(<HeatPumpSection address={jungfernstieg1} />)
  await screen.findAllByRole('heading', { level: 3 })
}

describe('HeatPumpSection', () => {
  beforeEach(() => {
    lookUpMock.mockReset()
  })

  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  describe('AC1 to AC3: values, note and source', () => {
    it('given both values, when the section is shown, then each type has its share of buildings, followed by one note and one source', async () => {
      await renderAnswer(bothPotentialsResponse)

      expect(shownTexts()).toEqual([
        GROUND_SOURCE,
        valueText(64),
        AIR_SOURCE,
        `${valueText(100)} ${MOST_AREAS}`,
        NOTE,
        SOURCE,
      ])
    })

    it('given both values, when the section is shown, then the shares are emphasised', async () => {
      await renderAnswer(bothPotentialsResponse)

      const emphasised = [...section().querySelectorAll('strong')].map((element) =>
        element.textContent?.replace(/\s+/g, ' '),
      )
      expect(emphasised).toEqual(['64 % of the buildings', '100 % of the buildings'])
    })

    it('given 0 %, when the section is shown, then it is a value like any other', async () => {
      await renderAnswer(hamburgPotentials(potentialOf(0), potentialOf(0)))

      expect(shownTexts()).toEqual([GROUND_SOURCE, valueText(0), AIR_SOURCE, valueText(0), NOTE, SOURCE])
    })

    it('given 100 % for ground-source and 99 % for air-source, when the section is shown, then neither is said to be usual in Hamburg', async () => {
      await renderAnswer(hamburgPotentials(potentialOf(100), potentialOf(99)))

      expect(shownTexts()).toEqual([GROUND_SOURCE, valueText(100), AIR_SOURCE, valueText(99), NOTE, SOURCE])
    })

    it.each<{ difference: string; airSource: FactSource; date: string }>([
      { difference: 'data dates', airSource: { ...heatPumpSource, dataDate: '2026-11-02' }, date: '2 November 2026' },
      { difference: 'source IDs', airSource: { ...heatPumpSource, sourceId: 'DS-HH-04' }, date: '24 December 2026' },
    ])('given two values with different $difference, when the section is shown, then each source is shown', async ({ airSource, date }) => {
      await renderAnswer(hamburgPotentials(potentialOf(64), potentialOf(80, { source: airSource })))

      expect(shownTexts().slice(-3)).toEqual([NOTE, SOURCE, SOURCE.replace('24 December 2026', date)])
    })
  })

  describe('AC4: missing values', () => {
    it('given only the air-source value, when the section is shown, then the other type says that no information is available', async () => {
      await renderAnswer(onlyAirSourceResponse)

      expect(shownTexts()).toEqual([
        GROUND_SOURCE,
        NO_INFORMATION,
        AIR_SOURCE,
        `${valueText(100)} ${MOST_AREAS}`,
        NOTE,
        SOURCE,
      ])
    })

    it('given only the ground-source value, when the section is shown, then the other type says that no information is available', async () => {
      await renderAnswer(hamburgPotentials(potentialOf(64), noPotential))

      expect(shownTexts()).toEqual([GROUND_SOURCE, valueText(64), AIR_SOURCE, NO_INFORMATION, NOTE, SOURCE])
    })

    it.each<{ name: string; response: BuildingCheckLookupResponse }>([
      { name: 'no value', response: noPotentialsResponse },
      { name: 'an answer without the facts', response: { city: 'HAMBURG' } },
    ])('given $name, when the section is shown, then both types say so and there is neither note nor source', async ({ response }) => {
      await renderAnswer(response)

      expect(shownTexts()).toEqual([GROUND_SOURCE, NO_INFORMATION, AIR_SOURCE, NO_INFORMATION])
    })
  })

  describe('nearest area', () => {
    it.each<{ name: string; response: BuildingCheckLookupResponse }>([
      { name: 'both values', response: nearestPotentialsResponse },
      { name: 'the only value', response: hamburgPotentials(potentialOf(64, { relation: 'NEAREST' }), noPotential) },
    ])('given $name of the nearest area, when the section is shown, then one hint above the types says so', async ({ response }) => {
      await renderAnswer(response)

      const texts = shownTexts()
      expect(texts.slice(0, 2)).toEqual([NEAREST_HINT, GROUND_SOURCE])
      expect(texts.filter((text) => text === NEAREST_HINT)).toHaveLength(1)
    })
  })

  describe('states', () => {
    it('given a pending lookup, when the section is shown, then it says "Loading…" in a live region until the answer arrives', async () => {
      const answer = deferred<PostOutcome<BuildingCheckLookupResponse>>()
      lookUpMock.mockReturnValue(answer.promise)
      render(<HeatPumpSection address={jungfernstieg1} />)

      const live = section().querySelector<HTMLElement>('[aria-live="polite"]')
      expect(live).toHaveTextContent(LOADING)

      answer.resolve({ kind: 'answer', response: bothPotentialsResponse })
      expect(await within(live!).findByRole('heading', { level: 3, name: GROUND_SOURCE })).toBeInTheDocument()
      expect(screen.queryByText(LOADING)).not.toBeInTheDocument()
    })

    it('AC6: given a failed lookup, when the section is shown, then it only says that the information is unavailable', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      render(<HeatPumpSection address={jungfernstieg1} />)

      await screen.findByText(FAILED)
      expect(shownTexts()).toEqual([FAILED])
    })

    it('given the section, when it is shown, then its heading names it', async () => {
      await renderAnswer(bothPotentialsResponse)

      expect(within(section()).getByRole('heading', { level: 2, name: TITLE })).toBeInTheDocument()
    })
  })

  describe('AC7: German', () => {
    const TITLE_DE = 'Wärmepumpen im Gebiet Ihrer Adresse'

    beforeEach(async () => {
      await act(async () => {
        await i18n.changeLanguage('de')
      })
    })

    it('given a value and a missing one of the nearest area, when the section is shown, then the whole text is German', async () => {
      await renderAnswer(hamburgPotentials(potentialOf(64, { relation: 'NEAREST' }), noPotential))

      expect(shownTexts(TITLE_DE)).toEqual([
        'Ihre Adresse liegt in keinem Gebiet dieser Daten. Angezeigt werden die Werte des nächstgelegenen Gebiets.',
        'Erdwärmepumpe',
        '64 % der Gebäude in diesem Gebiet könnten theoretisch damit beheizt werden.',
        'Luftwärmepumpe',
        'Dazu liegen keine Informationen vor.',
        'Die Werte sind eine theoretische Einschätzung für das ganze Gebiet, nicht für Ihr Gebäude. ' +
          'Auch bei einem niedrigen Wert kann eine Wärmepumpe möglich sein. ' +
          'Ob sie zu Ihrem Gebäude passt, klärt ein Fachbetrieb.',
        `Quelle: ${HAMBURG_ATTRIBUTION}, dl-de/by-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 24.12.2026.`,
      ])
    })

    it('given a failed lookup, when the section is shown, then the error is German', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      render(<HeatPumpSection address={jungfernstieg1} />)

      expect(
        await screen.findByText(
          'Die Angaben zu Wärmepumpen sind derzeit nicht verfügbar. Bitte versuchen Sie es später erneut.',
        ),
      ).toBeInTheDocument()
    })
  })
})
