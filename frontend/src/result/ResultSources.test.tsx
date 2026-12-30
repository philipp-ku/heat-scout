import { act, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  BERLIN_ATTRIBUTION,
  berlinBuildingCheckResponse,
  GEOTHERMAL_ATTRIBUTION,
  GROUND_YIELD_ATTRIBUTION,
  HAMBURG_ATTRIBUTION,
  HAMBURG_SOLAR_ATTRIBUTION,
  hamburgSolar,
  hamburgSolarWithNote,
  HEATING_MIX_ATTRIBUTION,
  mixedHeatingResponse,
  noPotentialsResponse,
  SOLAR_ATTRIBUTION,
} from '../test/buildingCheckFixtures.ts'
import { plainText } from '../test/shownTexts.ts'
import { ResultSources } from './ResultSources.tsx'
import { RESULT_TOPICS, type ResultTopic } from './resultTopics.ts'
import type { Lookup } from './useLookup.ts'

function renderSources(lookup: Lookup<BuildingCheckLookupResponse>, topic: ResultTopic): HTMLElement {
  return render(<ResultSources lookup={lookup} topic={topic} />).container
}

describe('ResultSources (#170, NFR-006, NFR-011, US-502)', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  it.each([
    {
      language: 'en',
      city: 'Berlin',
      topic: 'heat',
      title: 'Sources',
      response: berlinBuildingCheckResponse,
      notes: [
        `Heat pump: ${BERLIN_ATTRIBUTION}, CC BY 4.0, Dataset, data modified. Data retrieved on 25 December 2026.`,
        `Geothermal energy: ${GEOTHERMAL_ATTRIBUTION}, dl-de/zero-2-0, Dataset, data modified. Data retrieved on 25 December 2026.`,
        `Heat from the ground: ${GROUND_YIELD_ATTRIBUTION}, dl-de/zero-2-0, Dataset, data modified. Data retrieved on 25 December 2026.`,
      ],
    },
    {
      language: 'en',
      city: 'Berlin',
      topic: 'photovoltaics',
      title: 'Sources',
      response: berlinBuildingCheckResponse,
      notes: [
        `Solar power: ${SOLAR_ATTRIBUTION}, dl-de/zero-2-0, Dataset, data modified. Data retrieved on 25 December 2026.`,
      ],
    },
    {
      language: 'de',
      city: 'Hamburg',
      topic: 'heat',
      title: 'Quellen',
      response: mixedHeatingResponse,
      notes: [
        `Heizungen heute: ${HEATING_MIX_ATTRIBUTION}, dl-de/zero-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 26.12.2026.`,
        `Wärmepumpe: ${HAMBURG_ATTRIBUTION}, dl-de/by-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 24.12.2026.`,
      ],
    },
    {
      language: 'de',
      city: 'Hamburg',
      topic: 'photovoltaics',
      title: 'Quellen',
      response: hamburgSolar(hamburgSolarWithNote),
      notes: [
        `Solarstrom: ${HAMBURG_SOLAR_ATTRIBUTION}, dl-de/by-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 26.12.2026.`,
      ],
    },
  ] as const)('given an answer for $city, the topic $topic (#196 AC4) and the language $language, when the sources are shown, then each source of the topic has its topic, credit, license, dataset and date without opening anything', async ({ language, topic, title, response, notes }) => {
    await act(async () => {
      await i18n.changeLanguage(language)
    })

    const container = renderSources({ status: 'answer', response }, topic)

    const section = screen.getByRole('region', { name: title })
    const heading = within(section).getByRole('heading', { level: 2, name: title })
    expect(heading.querySelector('svg')).toBeNull()
    const shown = [...section.querySelectorAll('.source-note')]
    expect(shown.map(plainText)).toEqual(notes)
    for (const note of shown) {
      expect(note).toBeVisible()
    }
    expect(container.querySelector('details')).toBeNull()
  })

  it.each<{ name: string; topic: ResultTopic; lookup: Lookup<BuildingCheckLookupResponse> }>([
    ...RESULT_TOPICS.flatMap((topic) => [
      { name: 'a pending lookup', topic, lookup: { status: 'loading' } as const },
      { name: 'a failed lookup', topic, lookup: { status: 'failed' } as const },
      { name: 'an answer without values', topic, lookup: { status: 'answer', response: noPotentialsResponse } as const },
    ]),
    { name: 'an answer without a solar value', topic: 'photovoltaics', lookup: { status: 'answer', response: mixedHeatingResponse } },
  ])('given $name, when the topic $topic is shown, then there is no part for sources', ({ topic, lookup }) => {
    expect(renderSources(lookup, topic)).toBeEmptyDOMElement()
  })
})
