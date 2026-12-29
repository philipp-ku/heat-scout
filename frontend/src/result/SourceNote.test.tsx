import { act, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import type { FactSource } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import {
  BERLIN_ATTRIBUTION,
  buildingSource,
  GEOTHERMAL_ATTRIBUTION,
  geothermalSource,
  HAMBURG_ATTRIBUTION,
  heatPumpSource,
} from '../test/buildingCheckFixtures.ts'
import { datasetUrlOf } from '../sources.ts'
import type { SourceTopic } from './shownSources.ts'
import { SourceNote } from './SourceNote.tsx'

const LICENSE_URL = 'https://www.govdata.de/dl-de/by-2-0'
const DATASET_URL = 'https://metaver.de/trefferanzeige?docuuid=d4a3dd14-92ef-43ed-8f0d-7ffd2a807cae'
const GEOTHERMAL_DATASET_URL =
  'https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/d4edbb04-512a-4079-9b14-bf6388b23fb9'

const withoutAttribution: FactSource = { ...heatPumpSource, attributionText: undefined }
const unknownSource: FactSource = { ...heatPumpSource, sourceId: 'DS-XX-99' }

// The record names every topic, so a new topic without a test breaks the type check.
const TOPICS: Readonly<Record<SourceTopic, { en: string; de: string }>> = {
  heatingToday: { en: 'Heating today', de: 'Heizungen heute' },
  heatPump: { en: 'Heat pump', de: 'Wärmepumpe' },
  geothermal: { en: 'Geothermal energy', de: 'Erdwärme' },
  groundYield: { en: 'Heat from the ground', de: 'Wärme aus dem Boden' },
  solar: { en: 'Solar power', de: 'Solarstrom' },
}
const TOPIC_CASES = (Object.keys(TOPICS) as SourceTopic[]).map((topic) => ({ topic, ...TOPICS[topic] }))

/** Renders the note and returns its complete text. */
function noteText(source: FactSource, topic: SourceTopic = 'heatPump'): string | undefined {
  render(<SourceNote topic={topic} source={source} />)
  return screen.getByRole('paragraph').textContent?.replace(/\s+/g, ' ').trim()
}

describe('SourceNote', () => {
  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  it.each(TOPIC_CASES)('#170: given the topic $topic, when the source is shown, then the note starts with it in both languages', async ({ topic, en, de }) => {
    expect(noteText(heatPumpSource, topic)).toMatch(new RegExp(`^${en}: ${HAMBURG_ATTRIBUTION}`))

    await act(async () => {
      await i18n.changeLanguage('de')
    })

    expect(screen.getByRole('paragraph')).toHaveTextContent(new RegExp(`^${de}: ${HAMBURG_ATTRIBUTION}`))
  })

  it('US-301 AC2: given a source with attribution, when it is shown, then attribution, license, dataset, change note and data date are one text', () => {
    expect(noteText(heatPumpSource)).toBe(
      `Heat pump: ${HAMBURG_ATTRIBUTION}, dl-de/by-2-0, Dataset, data modified. Data retrieved on 24 December 2026.`,
    )
  })

  it('NFR-006: given the Berlin source, when it is shown, then credit, short license name and dataset are named and linked', () => {
    expect(noteText(buildingSource)).toBe(
      `Heat pump: ${BERLIN_ATTRIBUTION}, CC BY 4.0, Dataset, data modified. Data retrieved on 25 December 2026.`,
    )
    expect(screen.getByRole('link', { name: 'CC BY 4.0' })).toHaveAttribute('href', buildingSource.licenseUrl)
    expect(screen.getByRole('link', { name: 'Dataset' })).toHaveAttribute('href', datasetUrlOf('DS-BER-01'))
  })

  it('#114 AC4: given the source of the geothermal permission, when it is shown, then credit, short license name, dataset and data date are named and linked', () => {
    expect(noteText(geothermalSource, 'geothermal')).toBe(
      `Geothermal energy: ${GEOTHERMAL_ATTRIBUTION}, dl-de/zero-2-0, Dataset, data modified. Data retrieved on 25 December 2026.`,
    )
    expect(screen.getByRole('link', { name: 'dl-de/zero-2-0' })).toHaveAttribute('href', geothermalSource.licenseUrl)
    expect(screen.getByRole('link', { name: 'Dataset' })).toHaveAttribute('href', GEOTHERMAL_DATASET_URL)
  })

  it('given a revision date, when the source is shown, then the data date is "as of"', () => {
    expect(noteText({ ...heatPumpSource, dataDateKind: 'REVISION_DATE' })).toBe(
      `Heat pump: ${HAMBURG_ATTRIBUTION}, dl-de/by-2-0, Dataset, data modified. Data as of 24 December 2026.`,
    )
  })

  it.each([
    { kind: 'IMPORT_DATE', date: 'Daten abgerufen am 24.12.2026.' },
    { kind: 'REVISION_DATE', date: 'Datenstand: 24.12.2026.' },
  ] as const)('given German and the date kind $kind, when the source is shown, then the whole text is German', async ({ kind, date }) => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })

    expect(noteText({ ...heatPumpSource, dataDateKind: kind })).toBe(
      `Wärmepumpe: ${HAMBURG_ATTRIBUTION}, dl-de/by-2-0, Datensatz, Daten bearbeitet. ${date}`,
    )
  })

  it('given a source, when it is shown, then license and dataset are links that open in a new tab without access to the app', () => {
    render(<SourceNote topic="heatPump" source={heatPumpSource} />)

    expect(screen.getByRole('link', { name: 'dl-de/by-2-0' })).toHaveAttribute('href', LICENSE_URL)
    expect(screen.getByRole('link', { name: 'Dataset' })).toHaveAttribute('href', DATASET_URL)
    const links = screen.getAllByRole('link')
    expect(links).toHaveLength(2)
    for (const link of links) {
      expect(link).toHaveAttribute('target', '_blank')
      expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    }
  })

  it('given a source without attribution, when it is shown, then the attribution and its comma are left out', () => {
    expect(noteText(withoutAttribution)).toBe(
      'Heat pump: dl-de/by-2-0, Dataset, data modified. Data retrieved on 24 December 2026.',
    )
  })

  it('given an unknown source, when it is shown, then the dataset link and its comma are left out', () => {
    expect(noteText(unknownSource)).toBe(
      `Heat pump: ${HAMBURG_ATTRIBUTION}, dl-de/by-2-0, data modified. Data retrieved on 24 December 2026.`,
    )
    expect(screen.queryByRole('link', { name: 'Dataset' })).not.toBeInTheDocument()
  })

  it('given another license, when the source is shown, then the link has the name and the address of the API response', () => {
    const licenseName = 'Creative Commons Zero 1.0 Universal'
    const licenseUrl = 'https://creativecommons.org/publicdomain/zero/1.0/'

    render(<SourceNote topic="heatPump" source={{ ...heatPumpSource, licenseName, licenseUrl }} />)

    expect(screen.getByRole('link', { name: licenseName })).toHaveAttribute('href', licenseUrl)
    expect(screen.queryByText('dl-de/by-2-0')).not.toBeInTheDocument()
  })
})
