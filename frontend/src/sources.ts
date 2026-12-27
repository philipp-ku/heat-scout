// Links of the data sources that are credited, as documented in docs/data-sources.md.

export const DL_DE_BY_2_0 = { label: 'dl-de/by-2-0', url: 'https://www.govdata.de/dl-de/by-2-0' } as const

export const DL_DE_ZERO_2_0 = { label: 'dl-de/zero-2-0', url: 'https://www.govdata.de/dl-de/zero-2-0' } as const

export const CC_BY_4_0 = {
  label: 'CC BY 4.0',
  url: 'https://creativecommons.org/licenses/by/4.0/legalcode.de',
} as const

/** Page of the Berlin service portal about the permit for geothermal use. */
export const GEOTHERMAL_PERMIT_URL = 'https://service.berlin.de/dienstleistung/351504/'

/** Pages that describe the datasets, by source ID. */
const DATASET_PAGES = {
  'DS-BER-01': berlinGeoportalPage('84450c5b-5e02-4b26-8478-5afbf34ecf89'),
  'DS-BER-03': berlinGeoportalPage('d4edbb04-512a-4079-9b14-bf6388b23fb9'),
  'DS-BER-04': berlinGeoportalPage('d721672d-e309-4fcf-8159-92e405637d1a'),
  'DS-BER-05': berlinGeoportalPage('0f6b8dd9-8cf9-3d5c-8af5-a1d4911ad519'),
  'DS-HH-01': metaVerPage('d88d258f-60d4-4b6d-ae02-22448cb2cdba'),
  'DS-HH-03': metaVerPage('d4a3dd14-92ef-43ed-8f0d-7ffd2a807cae'),
  'DS-HH-04': metaVerPage('a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0'),
  'DS-HH-05': metaVerPage('965FE8FF-6A47-403D-B252-C545DCC2A7E0'),
  'DS-HH-06': metaVerPage('57A1D605-A216-4E42-8F2D-BBCF8BF3ADA9'),
} as const

export type LinkedSourceId = keyof typeof DATASET_PAGES

/** The page that describes the dataset of a source; undefined for a source without a known page. */
export function datasetUrlOf(sourceId: LinkedSourceId): string
export function datasetUrlOf(sourceId: string): string | undefined
export function datasetUrlOf(sourceId: string): string | undefined {
  return (DATASET_PAGES as Readonly<Record<string, string | undefined>>)[sourceId]
}

/** The page of a metadata record in the Berlin geoportal. */
function berlinGeoportalPage(recordId: string): string {
  return `https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/${recordId}`
}

/** The page of a metadata record in MetaVer, the catalog that Hamburg uses. */
function metaVerPage(recordId: string): string {
  return `https://metaver.de/trefferanzeige?docuuid=${recordId}`
}
