import type { TFunction } from 'i18next'

interface LicensedSource {
  /** Official name of the data provider, never translated. */
  provider: string
  /** Id of the metadata record in MetaVer. */
  recordId: string
}

// Sources under dl-de/by-2-0 with the attribution texts of docs/data-sources.md.
const HAMBURG_SOURCES: readonly LicensedSource[] = [
  // DS-HH-04, heat supply areas
  {
    provider: 'Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft',
    recordId: 'a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0',
  },
  // DS-HH-05, addresses
  {
    provider: 'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung',
    recordId: '965FE8FF-6A47-403D-B252-C545DCC2A7E0',
  },
]

/** The credits of all shown data sources as HTML, OpenStreetMap first (US-205 AC4, NFR-006). */
export function attributionHtml(t: TFunction): string[] {
  const openStreetMap = `© ${link('https://www.openstreetmap.org/copyright', 'OpenStreetMap')}`
  return [openStreetMap, ...HAMBURG_SOURCES.map((source) => licensedSourceHtml(source, t))]
}

function licensedSourceHtml({ provider, recordId }: LicensedSource, t: TFunction): string {
  const license = link('https://www.govdata.de/dl-de/by-2-0', 'dl-de/by-2-0')
  const dataset = link(
    `https://metaver.de/trefferanzeige?docuuid=${recordId}`,
    t('map.attribution.dataset'),
  )
  return `${provider}, ${license}, ${dataset}, ${t('map.attribution.modified')}`
}

function link(url: string, text: string): string {
  return `<a href="${url}" target="_blank" rel="noopener noreferrer">${text}</a>`
}
