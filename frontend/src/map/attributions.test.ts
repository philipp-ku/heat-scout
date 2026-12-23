import { describe, expect, it } from 'vitest'
import dataSources from '../../../docs/data-sources.md?raw'
import { i18n } from '../i18n/i18n.ts'
import { attributionHtml } from './attributions.ts'

const LICENSE_URL = 'https://www.govdata.de/dl-de/by-2-0'

// Order of the credits on the map: OpenStreetMap, then the two Hamburg sources.
const HAMBURG_CREDITS = [
  { source: 'DS-HH-04', position: 1, record: 'a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0' },
  { source: 'DS-HH-05', position: 2, record: '965FE8FF-6A47-403D-B252-C545DCC2A7E0' },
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

function credits(language: 'de' | 'en'): HTMLElement[] {
  return attributionHtml(i18n.getFixedT(language)).map((html) => {
    const element = document.createElement('div')
    element.innerHTML = html
    return element
  })
}

function linkTargets(credit: HTMLElement | undefined): Record<string, string | null> {
  const links = [...(credit?.querySelectorAll('a') ?? [])]
  return Object.fromEntries(links.map((link) => [link.textContent, link.getAttribute('href')]))
}

describe('attributionHtml', () => {
  it('given the shown sources, when the credits are built, then there is one for OpenStreetMap and one per Hamburg source', () => {
    expect(credits('en')).toHaveLength(3)
  })

  it('given OpenStreetMap, when its credit is built, then it reads "© OpenStreetMap" and links the copyright page', () => {
    const [openStreetMap] = credits('en')

    expect(openStreetMap?.textContent).toBe('© OpenStreetMap')
    expect(linkTargets(openStreetMap)).toEqual({ OpenStreetMap: 'https://www.openstreetmap.org/copyright' })
  })

  describe.each(HAMBURG_CREDITS)('given $source (dl-de/by-2-0)', ({ source, position, record }) => {
    it.each([
      { language: 'en', dataset: 'Dataset', modified: 'data modified' },
      { language: 'de', dataset: 'Datensatz', modified: 'Daten bearbeitet' },
    ] as const)(
      'when its credit is built in "$language", then it has provider, license, dataset and change note',
      ({ language, dataset, modified }) => {
        const credit = credits(language)[position]

        expect(credit?.textContent ?? '').toContain(requiredText(source))
        expect(credit?.textContent ?? '').toContain(modified)
        expect(linkTargets(credit)).toEqual({
          'dl-de/by-2-0': LICENSE_URL,
          [dataset]: `https://metaver.de/trefferanzeige?docuuid=${record}`,
        })
      },
    )

    it('when its links are compared with docs/data-sources.md, then license and record are the documented ones', () => {
      expect(documentation(source)).toContain(LICENSE_URL)
      expect(documentation(source)).toContain(record)
    })
  })

  it('given the credits, when a link is followed, then it opens in a new tab without access to the app', () => {
    const links = credits('en').flatMap((credit) => [...credit.querySelectorAll('a')])

    expect(links).toHaveLength(5)
    for (const link of links) {
      expect(link).toHaveAttribute('target', '_blank')
      expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    }
  })
})
