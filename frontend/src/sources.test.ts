import { describe, expect, it } from 'vitest'
import dataSources from '../../docs/data-sources.md?raw'
import { CC_BY_4_0, datasetUrlOf, DL_DE_BY_2_0 } from './sources.ts'

const SOURCES = [
  { source: 'DS-HH-03', record: 'd4a3dd14-92ef-43ed-8f0d-7ffd2a807cae' },
  { source: 'DS-HH-04', record: 'a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0' },
  { source: 'DS-HH-05', record: '965FE8FF-6A47-403D-B252-C545DCC2A7E0' },
  { source: 'DS-HH-06', record: '57A1D605-A216-4E42-8F2D-BBCF8BF3ADA9' },
] as const

const BERLIN_HEAT_PLAN_PAGE =
  'https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/84450c5b-5e02-4b26-8478-5afbf34ecf89'

const BERLIN_ADDRESS_RECORD = '3754c6e2-7abe-4b2c-bd80-1772fa5d5a61'

const GEOTHERMAL_RECORD = 'd4edbb04-512a-4079-9b14-bf6388b23fb9'

const SOLAR_RECORD = 'd721672d-e309-4fcf-8159-92e405637d1a'

const HEATING_MIX_RECORD = 'd88d258f-60d4-4b6d-ae02-22448cb2cdba'

const GROUND_YIELD_RECORD = '0f6b8dd9-8cf9-3d5c-8af5-a1d4911ad519'

/** The section of one source in docs/data-sources.md. */
function documentation(source: string): string {
  return dataSources.split(/^## /m).find((section) => section.startsWith(`${source}:`)) ?? ''
}

/** One row of the table of a source in docs/data-sources.md. */
function documentedRow(source: string, field: string): string | undefined {
  return documentation(source).split('\n').find((line) => line.startsWith(`| ${field} |`))
}

describe('datasetUrlOf', () => {
  it.each(SOURCES)('given $source, when its dataset is requested, then it is the MetaVer record $record', ({ source, record }) => {
    expect(datasetUrlOf(source)).toBe(`https://metaver.de/trefferanzeige?docuuid=${record}`)
  })

  it.each(SOURCES)('given $source, when its dataset is compared with docs/data-sources.md, then it is the documented record', ({ source, record }) => {
    const metadata = documentedRow(source, 'Metadata')

    expect(metadata).toContain(`\`${record}\``)
    expect(metadata).toContain(`<${datasetUrlOf(source)}>`)
  })

  it('given DS-BER-01, when its dataset is requested, then it is its page in the Berlin geoportal', () => {
    expect(datasetUrlOf('DS-BER-01')).toBe(BERLIN_HEAT_PLAN_PAGE)
  })

  it('given DS-BER-01, when its dataset is compared with docs/data-sources.md, then it is the documented page', () => {
    expect(documentedRow('DS-BER-01', 'Metadata')).toContain(`<${BERLIN_HEAT_PLAN_PAGE}>`)
  })

  it('#162 AC2: given DS-BER-02, when its dataset is requested, then it is its page in the Berlin geoportal', () => {
    expect(datasetUrlOf('DS-BER-02')).toBe(
      `https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/${BERLIN_ADDRESS_RECORD}`,
    )
  })

  it('#162 AC2: given DS-BER-02, when its dataset is compared with docs/data-sources.md, then it is the documented record', () => {
    expect(documentedRow('DS-BER-02', 'Metadata')).toContain(`id=${BERLIN_ADDRESS_RECORD}>`)
    expect(datasetUrlOf('DS-BER-02')?.split('/').at(-1)).toBe(BERLIN_ADDRESS_RECORD)
  })

  it('#114 AC4: given DS-BER-03, when its dataset is requested, then it is its page in the Berlin geoportal', () => {
    expect(datasetUrlOf('DS-BER-03')).toBe(
      `https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/${GEOTHERMAL_RECORD}`,
    )
  })

  it('given DS-BER-03, when its dataset is compared with docs/data-sources.md, then it is the documented record', () => {
    expect(documentedRow('DS-BER-03', 'Metadata')).toContain(`id=${GEOTHERMAL_RECORD}>`)
    expect(datasetUrlOf('DS-BER-03')?.split('/').at(-1)).toBe(GEOTHERMAL_RECORD)
  })

  it('#141 AC5: given DS-BER-04, when its dataset is requested, then it is its page in the Berlin geoportal', () => {
    expect(datasetUrlOf('DS-BER-04')).toBe(
      `https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/${SOLAR_RECORD}`,
    )
  })

  it('given DS-BER-04, when its dataset is compared with docs/data-sources.md, then it is the documented record', () => {
    expect(documentedRow('DS-BER-04', 'Metadata')).toContain(`id=${SOLAR_RECORD}>`)
    expect(datasetUrlOf('DS-BER-04')?.split('/').at(-1)).toBe(SOLAR_RECORD)
  })

  it('US-307 AC3: given DS-BER-05, when its dataset is requested, then it is its page in the Berlin geoportal', () => {
    expect(datasetUrlOf('DS-BER-05')).toBe(
      `https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/${GROUND_YIELD_RECORD}`,
    )
  })

  it('given DS-BER-05, when its dataset is compared with docs/data-sources.md, then it is the documented page', () => {
    expect(documentedRow('DS-BER-05', 'Metadata')).toContain(`<${datasetUrlOf('DS-BER-05')}>`)
  })

  // Not part of SOURCES, because its license is dl-de/zero-2-0.
  it('#111: given DS-HH-01, when its dataset is requested, then it is its MetaVer record', () => {
    expect(datasetUrlOf('DS-HH-01')).toBe(`https://metaver.de/trefferanzeige?docuuid=${HEATING_MIX_RECORD}`)
  })

  it('#111: given DS-HH-01, when its dataset is compared with docs/data-sources.md, then it is the documented page', () => {
    expect(documentedRow('DS-HH-01', 'Metadata')).toContain(`<${datasetUrlOf('DS-HH-01')}>`)
  })

  it('given an unknown source, when its dataset is requested, then there is none', () => {
    expect(datasetUrlOf('DS-XX-99')).toBeUndefined()
  })
})

describe('DL_DE_BY_2_0', () => {
  it('given the license dl-de/by-2-0, when it is shown, then it has its short label and its official address', () => {
    expect(DL_DE_BY_2_0).toEqual({ label: 'dl-de/by-2-0', url: 'https://www.govdata.de/dl-de/by-2-0' })
  })

  it.each(SOURCES)('given $source, when its license is compared with docs/data-sources.md, then it is the documented one', ({ source }) => {
    expect(documentation(source)).toContain(`(${DL_DE_BY_2_0.label}), <${DL_DE_BY_2_0.url}>`)
  })
})

describe('CC_BY_4_0', () => {
  it('given the license CC BY 4.0, when it is shown, then it has its short label and the address that the provider names', () => {
    expect(CC_BY_4_0).toEqual({
      label: 'CC BY 4.0',
      url: 'https://creativecommons.org/licenses/by/4.0/legalcode.de',
    })
  })

  it('#130 AC1: given DS-BER-01 in docs/data-sources.md, when its license is read, then it is CC BY 4.0 with its link and the date of the check', () => {
    const license = documentedRow('DS-BER-01', 'License')

    expect(license).toContain('(cc-by/4.0), <https://creativecommons.org/licenses/by/4.0/legalcode.de>')
    expect(license).toMatch(/\(checked \d{4}-\d{2}-\d{2}\)/)
  })
})
