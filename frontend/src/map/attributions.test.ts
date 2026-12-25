import { describe, expect, it } from 'vitest'
import dataSources from '../../../docs/data-sources.md?raw'
import { i18n } from '../i18n/i18n.ts'
import { attributionHtml } from './attributions.ts'
import type { City } from './heatPlans.ts'

const DL_DE_BY = { label: 'dl-de/by-2-0', url: 'https://www.govdata.de/dl-de/by-2-0' }
const CC_BY = { label: 'CC BY 4.0', url: 'https://creativecommons.org/licenses/by/4.0/legalcode.de' }

const OPEN_STREET_MAP = '© OpenStreetMap'

// The position is the one after OpenStreetMap in the credits of the city.
const LICENSED_SOURCES = [
  {
    source: 'DS-BER-01',
    city: 'BERLIN',
    position: 1,
    license: CC_BY,
    page: 'https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/84450c5b-5e02-4b26-8478-5afbf34ecf89',
  },
  {
    source: 'DS-HH-04',
    city: 'HAMBURG',
    position: 1,
    license: DL_DE_BY,
    page: 'https://metaver.de/trefferanzeige?docuuid=a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0',
  },
  {
    source: 'DS-HH-05',
    city: 'HAMBURG',
    position: 2,
    license: DL_DE_BY,
    page: 'https://metaver.de/trefferanzeige?docuuid=965FE8FF-6A47-403D-B252-C545DCC2A7E0',
  },
] as const

/** The section of one source in docs/data-sources.md. */
function documentation(source: string): string {
  return dataSources.split(/^## /m).find((section) => section.startsWith(`${source}:`)) ?? ''
}

/** The attribution text that docs/data-sources.md requires for a source. */
function requiredText(source: string): string {
  const text = /\| Attribution text \| \*\*Required:\*\* "([^"]+)"/.exec(documentation(source))?.[1]
  if (text === undefined) {
    throw new Error(`docs/data-sources.md has no required attribution text for ${source}`)
  }
  return text
}

function credits(language: 'de' | 'en', cities: readonly City[]): HTMLElement[] {
  return attributionHtml(i18n.getFixedT(language), cities).map((html) => {
    const element = document.createElement('div')
    element.innerHTML = html
    return element
  })
}

function linkTargets(credit: HTMLElement | undefined): Record<string, string | null> {
  const links = [...(credit?.querySelectorAll('a') ?? [])]
  return Object.fromEntries(links.map((link) => [link.textContent, link.getAttribute('href')]))
}

/** The start of each credit, which names the provider. */
function providers(cities: readonly City[]): (string | undefined)[] {
  return credits('en', cities).map((credit) => credit.textContent?.split(', ').slice(0, 2).join(', '))
}

describe('attributionHtml', () => {
  const BERLIN_CREDITS = [
    'Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz, restliche Daten: Geoportal / Wärmeplanung',
  ]
  const HAMBURG_CREDITS = [
    'Freie und Hansestadt Hamburg, Behörde für Umwelt',
    'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung',
  ]

  it.each<{ name: string; cities: readonly City[]; expected: readonly string[] }>([
    { name: 'no city', cities: [], expected: [] },
    { name: 'Berlin', cities: ['BERLIN'], expected: BERLIN_CREDITS },
    { name: 'Hamburg', cities: ['HAMBURG'], expected: HAMBURG_CREDITS },
    { name: 'both cities', cities: ['BERLIN', 'HAMBURG'], expected: [...BERLIN_CREDITS, ...HAMBURG_CREDITS] },
    { name: 'both cities in another order', cities: ['HAMBURG', 'BERLIN'], expected: [...BERLIN_CREDITS, ...HAMBURG_CREDITS] },
    { name: 'the same city twice', cities: ['HAMBURG', 'HAMBURG'], expected: HAMBURG_CREDITS },
  ])('given $name, when the credits are built, then OpenStreetMap comes first and only the shown cities follow', ({ cities, expected }) => {
    expect(providers(cities)).toEqual([OPEN_STREET_MAP, ...expected])
  })

  it('given OpenStreetMap, when its credit is built, then it reads "© OpenStreetMap" and links the copyright page', () => {
    const [openStreetMap] = credits('en', ['BERLIN'])

    expect(openStreetMap?.textContent).toBe(OPEN_STREET_MAP)
    expect(linkTargets(openStreetMap)).toEqual({ OpenStreetMap: 'https://www.openstreetmap.org/copyright' })
  })

  describe.each(LICENSED_SOURCES)('given $source ($license.label)', ({ source, city, position, license, page }) => {
    it.each([
      { language: 'en', dataset: 'Dataset', modified: 'data modified' },
      { language: 'de', dataset: 'Datensatz', modified: 'Daten bearbeitet' },
    ] as const)(
      'when its credit is built in "$language", then it has provider, license, dataset and change note',
      ({ language, dataset, modified }) => {
        const credit = credits(language, [city])[position]

        expect(credit?.textContent).toBe(`${requiredText(source)}, ${license.label}, ${dataset}, ${modified}`)
        expect(linkTargets(credit)).toEqual({ [license.label]: license.url, [dataset]: page })
      },
    )

    it('when its links are compared with docs/data-sources.md, then license and dataset are the documented ones', () => {
      expect(documentation(source)).toContain(`<${license.url}>`)
      expect(documentation(source)).toContain(`<${page}>`)
    })
  })

  it('given the credits, when a link is followed, then it opens in a new tab without access to the app', () => {
    const links = credits('en', ['BERLIN', 'HAMBURG']).flatMap((credit) => [...credit.querySelectorAll('a')])

    expect(links).toHaveLength(7)
    for (const link of links) {
      expect(link).toHaveAttribute('target', '_blank')
      expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    }
  })
})
