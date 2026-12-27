import type { TFunction } from 'i18next'
import { DATA_SOURCES } from '../sources.ts'
import type { City } from './heatPlans.ts'

const OPEN_STREET_MAP = DATA_SOURCES['DS-MAP-01']

/** The credit of the base map as HTML. */
export const OPEN_STREET_MAP_CREDIT = OPEN_STREET_MAP.requiredCredit.replace('OpenStreetMap', (name) =>
  link(OPEN_STREET_MAP.license.url, name),
)

// Sources of the heat supply areas and addresses whose license requires a credit, in the order of the credits.
const LICENSED_SOURCES = {
  BERLIN: [DATA_SOURCES['DS-BER-01']],
  HAMBURG: [DATA_SOURCES['DS-HH-04'], DATA_SOURCES['DS-HH-05']],
} as const satisfies Readonly<Record<City, readonly unknown[]>>

type LicensedSource = (typeof LICENSED_SOURCES)[City][number]

/** The credits of the base map and of the data of the city as HTML (US-205 AC4, NFR-006). */
export function attributionHtml(t: TFunction, city: City): string[] {
  return [OPEN_STREET_MAP_CREDIT, ...LICENSED_SOURCES[city].map((source) => licensedSourceHtml(source, t))]
}

function licensedSourceHtml({ requiredCredit, license, datasetUrl }: LicensedSource, t: TFunction): string {
  const licenseLink = link(license.url, license.label)
  const dataset = link(datasetUrl, t('map.attribution.dataset'))
  return `${requiredCredit}, ${licenseLink}, ${dataset}, ${t('map.attribution.modified')}`
}

function link(url: string, text: string): string {
  return `<a href="${url}" target="_blank" rel="noopener noreferrer">${text}</a>`
}
