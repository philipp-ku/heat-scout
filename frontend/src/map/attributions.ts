import type { TFunction } from 'i18next'
import { datasetUrlOf, DL_DE_BY_2_0, type LinkedSourceId } from '../sources.ts'
import type { City } from './heatPlans.ts'

interface LicensedSource {
  /** Official name of the data provider, never translated. */
  provider: string
  sourceId: LinkedSourceId
}

// Sources under dl-de/by-2-0 with the attribution texts of docs/data-sources.md.
const HAMBURG_SOURCES: readonly LicensedSource[] = [
  // Heat supply areas
  {
    provider: 'Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft',
    sourceId: 'DS-HH-04',
  },
  // Addresses
  {
    provider: 'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung',
    sourceId: 'DS-HH-05',
  },
]

/** The credits of all shown data sources as HTML, OpenStreetMap first (US-205 AC4, NFR-006). */
// STUB (#130): the parameter exists only so that the tests compile; the implementation uses it.
export function attributionHtml(t: TFunction, _cities: readonly City[]): string[] {
  const openStreetMap = `© ${link('https://www.openstreetmap.org/copyright', 'OpenStreetMap')}`
  return [openStreetMap, ...HAMBURG_SOURCES.map((source) => licensedSourceHtml(source, t))]
}

function licensedSourceHtml({ provider, sourceId }: LicensedSource, t: TFunction): string {
  const license = link(DL_DE_BY_2_0.url, DL_DE_BY_2_0.label)
  const dataset = link(datasetUrlOf(sourceId), t('map.attribution.dataset'))
  return `${provider}, ${license}, ${dataset}, ${t('map.attribution.modified')}`
}

function link(url: string, text: string): string {
  return `<a href="${url}" target="_blank" rel="noopener noreferrer">${text}</a>`
}
