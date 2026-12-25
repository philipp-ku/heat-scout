import type { TFunction } from 'i18next'
import { CC_BY_4_0, datasetUrlOf, DL_DE_BY_2_0, type LinkedSourceId } from '../sources.ts'
import type { City } from './heatPlans.ts'

interface LicensedSource {
  /** The city whose data come from the source. */
  readonly city: City
  /** Attribution text of docs/data-sources.md, never translated. */
  readonly provider: string
  readonly license: { readonly label: string; readonly url: string }
  readonly sourceId: LinkedSourceId
}

/** The credit of the base map as HTML. */
export const OPEN_STREET_MAP_CREDIT = `© ${link('https://www.openstreetmap.org/copyright', 'OpenStreetMap')}`

// Sources whose license requires a credit, in the order of the credits.
const LICENSED_SOURCES: readonly LicensedSource[] = [
  // Heat supply areas
  {
    city: 'BERLIN',
    provider:
      'Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz, restliche Daten: Geoportal / Wärmeplanung',
    license: CC_BY_4_0,
    sourceId: 'DS-BER-01',
  },
  // Heat supply areas
  {
    city: 'HAMBURG',
    provider: 'Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft',
    license: DL_DE_BY_2_0,
    sourceId: 'DS-HH-04',
  },
  // Addresses
  {
    city: 'HAMBURG',
    provider: 'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung',
    license: DL_DE_BY_2_0,
    sourceId: 'DS-HH-05',
  },
]

/** The credits of the base map and of the data of the shown cities as HTML (US-205 AC4, NFR-006). */
export function attributionHtml(t: TFunction, cities: readonly City[]): string[] {
  const shownSources = LICENSED_SOURCES.filter(({ city }) => cities.includes(city))
  return [OPEN_STREET_MAP_CREDIT, ...shownSources.map((source) => licensedSourceHtml(source, t))]
}

function licensedSourceHtml({ provider, license, sourceId }: LicensedSource, t: TFunction): string {
  const licenseLink = link(license.url, license.label)
  const dataset = link(datasetUrlOf(sourceId), t('map.attribution.dataset'))
  return `${provider}, ${licenseLink}, ${dataset}, ${t('map.attribution.modified')}`
}

function link(url: string, text: string): string {
  return `<a href="${url}" target="_blank" rel="noopener noreferrer">${text}</a>`
}
