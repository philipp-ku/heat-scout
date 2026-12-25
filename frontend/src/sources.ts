// Links of the data sources that need an attribution, as documented in docs/data-sources.md.

export const DL_DE_BY_2_0 = { label: 'dl-de/by-2-0', url: 'https://www.govdata.de/dl-de/by-2-0' } as const

// STUB (#130): only so that the tests compile; the implementation sets label and address.
export const CC_BY_4_0 = { label: '', url: '' }

/** Ids of the metadata records in MetaVer by source ID. */
const DATASET_RECORDS = {
  'DS-HH-03': 'd4a3dd14-92ef-43ed-8f0d-7ffd2a807cae',
  'DS-HH-04': 'a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0',
  'DS-HH-05': '965FE8FF-6A47-403D-B252-C545DCC2A7E0',
} as const

export type LinkedSourceId = keyof typeof DATASET_RECORDS

/** The page that describes the dataset of a source; undefined for a source without a known page. */
export function datasetUrlOf(sourceId: LinkedSourceId): string
export function datasetUrlOf(sourceId: string): string | undefined
export function datasetUrlOf(sourceId: string): string | undefined {
  const recordId = (DATASET_RECORDS as Readonly<Record<string, string | undefined>>)[sourceId]
  return recordId && `https://metaver.de/trefferanzeige?docuuid=${recordId}`
}
