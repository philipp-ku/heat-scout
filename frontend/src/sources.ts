// Owners, licenses, credits and links of the data sources, as documented in docs/data-sources.md.

export const DL_DE_BY_2_0 = { label: 'dl-de/by-2-0', url: 'https://www.govdata.de/dl-de/by-2-0' } as const

export const DL_DE_ZERO_2_0 = { label: 'dl-de/zero-2-0', url: 'https://www.govdata.de/dl-de/zero-2-0' } as const

export const CC_BY_4_0 = {
  label: 'CC BY 4.0',
  url: 'https://creativecommons.org/licenses/by/4.0/legalcode.de',
} as const

/** Page of the Berlin service portal about the permit for geothermal use. */
export const GEOTHERMAL_PERMIT_URL = 'https://service.berlin.de/dienstleistung/351504/'

export interface DataSource {
  /** Not set for the base map, whose owner is a translated text. */
  readonly owner?: string
  readonly license: { readonly label: string; readonly url: string }
  /** Attribution text that the license requires, never translated. */
  readonly requiredCredit?: string
  /** The page that describes the dataset. */
  readonly datasetUrl?: string
}

const BERLIN_ENVIRONMENT = 'Senatsverwaltung für Mobilität, Verkehr, Klimaschutz und Umwelt Berlin'
const HAMBURG_ENVIRONMENT = 'Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft'
const HAMBURG_SURVEYING = 'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)'

/** The used data sources by source ID. */
export const DATA_SOURCES = {
  'DS-BER-01': {
    owner: BERLIN_ENVIRONMENT,
    license: CC_BY_4_0,
    requiredCredit:
      'Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz, restliche Daten: Geoportal / Wärmeplanung',
    datasetUrl: berlinGeoportalPage('84450c5b-5e02-4b26-8478-5afbf34ecf89'),
  },
  'DS-BER-02': {
    owner: 'Amt für Statistik Berlin-Brandenburg',
    license: DL_DE_ZERO_2_0,
    datasetUrl: berlinGeoportalPage('3754c6e2-7abe-4b2c-bd80-1772fa5d5a61'),
  },
  'DS-BER-03': {
    owner: BERLIN_ENVIRONMENT,
    license: DL_DE_ZERO_2_0,
    datasetUrl: berlinGeoportalPage('d4edbb04-512a-4079-9b14-bf6388b23fb9'),
  },
  'DS-BER-04': {
    owner: 'Senatsverwaltung für Wirtschaft, Energie und Betriebe Berlin',
    license: DL_DE_ZERO_2_0,
    datasetUrl: berlinGeoportalPage('d721672d-e309-4fcf-8159-92e405637d1a'),
  },
  'DS-BER-05': {
    owner: BERLIN_ENVIRONMENT,
    license: DL_DE_ZERO_2_0,
    datasetUrl: berlinGeoportalPage('0f6b8dd9-8cf9-3d5c-8af5-a1d4911ad519'),
  },
  'DS-HH-01': {
    owner: 'Freie und Hansestadt Hamburg',
    license: DL_DE_ZERO_2_0,
    datasetUrl: metaVerPage('d88d258f-60d4-4b6d-ae02-22448cb2cdba'),
  },
  'DS-HH-03': {
    owner: HAMBURG_ENVIRONMENT,
    license: DL_DE_BY_2_0,
    requiredCredit: HAMBURG_ENVIRONMENT,
    datasetUrl: metaVerPage('d4a3dd14-92ef-43ed-8f0d-7ffd2a807cae'),
  },
  'DS-HH-04': {
    owner: HAMBURG_ENVIRONMENT,
    license: DL_DE_BY_2_0,
    requiredCredit: HAMBURG_ENVIRONMENT,
    datasetUrl: metaVerPage('a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0'),
  },
  'DS-HH-05': {
    owner: 'Statistikamt Nord, Landesbetrieb Geoinformation und Vermessung (LGV) Hamburg',
    license: DL_DE_BY_2_0,
    requiredCredit: 'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung',
    datasetUrl: metaVerPage('965FE8FF-6A47-403D-B252-C545DCC2A7E0'),
  },
  'DS-HH-06': {
    owner: HAMBURG_SURVEYING,
    license: DL_DE_BY_2_0,
    requiredCredit: HAMBURG_SURVEYING,
    datasetUrl: metaVerPage('57A1D605-A216-4E42-8F2D-BBCF8BF3ADA9'),
  },
  'DS-MAP-01': {
    // The credit has to link this page, which names the license.
    license: { label: 'ODbL', url: 'https://www.openstreetmap.org/copyright' },
    requiredCredit: '© OpenStreetMap',
  },
} as const satisfies Readonly<Record<string, DataSource>>

export type SourceId = keyof typeof DATA_SOURCES

/** The page that describes the dataset of a source; undefined for a source without a known page. */
export function datasetUrlOf(sourceId: string): string | undefined {
  return (DATA_SOURCES as Readonly<Record<string, DataSource | undefined>>)[sourceId]?.datasetUrl
}

/** The page of a metadata record in the Berlin geoportal. */
function berlinGeoportalPage(recordId: string): string {
  return `https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/${recordId}`
}

/** The page of a metadata record in MetaVer, the catalog that Hamburg uses. */
function metaVerPage(recordId: string): string {
  return `https://metaver.de/trefferanzeige?docuuid=${recordId}`
}
