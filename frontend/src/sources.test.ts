import { describe, expect, it } from 'vitest'
import dataSources from '../../docs/data-sources.md?raw'
import { datasetUrlOf, DL_DE_BY_2_0 } from './sources.ts'

const SOURCES = [
  { source: 'DS-HH-03', record: 'd4a3dd14-92ef-43ed-8f0d-7ffd2a807cae' },
  { source: 'DS-HH-04', record: 'a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0' },
  { source: 'DS-HH-05', record: '965FE8FF-6A47-403D-B252-C545DCC2A7E0' },
] as const

/** The section of one source in docs/data-sources.md. */
function documentation(source: string): string {
  return dataSources.split(/^## /m).find((section) => section.startsWith(`${source}:`)) ?? ''
}

describe('datasetUrlOf', () => {
  it.each(SOURCES)('given $source, when its dataset is requested, then it is the MetaVer record $record', ({ source, record }) => {
    expect(datasetUrlOf(source)).toBe(`https://metaver.de/trefferanzeige?docuuid=${record}`)
  })

  it.each(SOURCES)('given $source, when its dataset is compared with docs/data-sources.md, then it is the documented record', ({ source, record }) => {
    const metadata = /^\| Metadata \|.*$/m.exec(documentation(source))?.[0]

    expect(metadata).toContain(`\`${record}\``)
    expect(metadata).toContain(`<${datasetUrlOf(source)}>`)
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
