import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { i18n } from '../i18n/i18n.ts'
import { shownSources } from '../test/shownSources.ts'
import { SourcesPage } from './SourcesPage.tsx'

// US-502 AC2, #162. sourceGroups.test.tsx compares the entries with docs/data-sources.md.

const CC_BY = ['CC BY 4.0', 'https://creativecommons.org/licenses/by/4.0/legalcode.de'] as const
const DL_DE_BY = ['dl-de/by-2-0', 'https://www.govdata.de/dl-de/by-2-0'] as const
const DL_DE_ZERO = ['dl-de/zero-2-0', 'https://www.govdata.de/dl-de/zero-2-0'] as const
const ODBL = ['ODbL', 'https://www.openstreetmap.org/copyright'] as const

const GEOPORTAL = 'https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/'
const META_VER = 'https://metaver.de/trefferanzeige?docuuid='

const BERLIN_ENVIRONMENT = 'Senatsverwaltung für Mobilität, Verkehr, Klimaschutz und Umwelt Berlin'
const HAMBURG_ENVIRONMENT = 'Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft'

interface ExpectedSource {
  readonly content: string
  readonly owner: string
  /** Only if the license requires a text that differs from the owner. */
  readonly credit?: string
  readonly license: readonly [label: string, url: string]
  readonly dataset?: string
}

interface ExpectedPage {
  readonly language: 'en' | 'de'
  readonly backLink: string
  readonly heading: string
  readonly intro: string
  readonly credit: string
  readonly license: string
  readonly dataset: string
  readonly groups: Readonly<Record<string, readonly ExpectedSource[]>>
}

/** The entries of the cities, whose owners have the same names in both languages. */
function cityGroups(contents: {
  readonly berlin: readonly [string, string, string, string, string]
  readonly hamburg: readonly [string, string, string, string, string]
}): Readonly<Record<'Berlin' | 'Hamburg', readonly ExpectedSource[]>> {
  const { berlin, hamburg } = contents
  return {
    Berlin: [
      {
        content: berlin[0],
        owner: BERLIN_ENVIRONMENT,
        credit:
          'Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz, restliche Daten: Geoportal / Wärmeplanung',
        license: CC_BY,
        dataset: `${GEOPORTAL}84450c5b-5e02-4b26-8478-5afbf34ecf89`,
      },
      {
        content: berlin[1],
        owner: 'Amt für Statistik Berlin-Brandenburg',
        license: DL_DE_ZERO,
        dataset: `${GEOPORTAL}3754c6e2-7abe-4b2c-bd80-1772fa5d5a61`,
      },
      {
        content: berlin[2],
        owner: BERLIN_ENVIRONMENT,
        license: DL_DE_ZERO,
        dataset: `${GEOPORTAL}d4edbb04-512a-4079-9b14-bf6388b23fb9`,
      },
      {
        content: berlin[3],
        owner: 'Senatsverwaltung für Wirtschaft, Energie und Betriebe Berlin',
        license: DL_DE_ZERO,
        dataset: `${GEOPORTAL}d721672d-e309-4fcf-8159-92e405637d1a`,
      },
      {
        content: berlin[4],
        owner: BERLIN_ENVIRONMENT,
        license: DL_DE_ZERO,
        dataset: `${GEOPORTAL}0f6b8dd9-8cf9-3d5c-8af5-a1d4911ad519`,
      },
    ],
    Hamburg: [
      {
        content: hamburg[0],
        owner: HAMBURG_ENVIRONMENT,
        license: DL_DE_BY,
        dataset: `${META_VER}a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0`,
      },
      {
        content: hamburg[1],
        owner: 'Statistikamt Nord, Landesbetrieb Geoinformation und Vermessung (LGV) Hamburg',
        credit: 'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung',
        license: DL_DE_BY,
        dataset: `${META_VER}965FE8FF-6A47-403D-B252-C545DCC2A7E0`,
      },
      {
        content: hamburg[2],
        owner: 'Freie und Hansestadt Hamburg',
        license: DL_DE_ZERO,
        dataset: `${META_VER}d88d258f-60d4-4b6d-ae02-22448cb2cdba`,
      },
      {
        content: hamburg[3],
        owner: HAMBURG_ENVIRONMENT,
        license: DL_DE_BY,
        dataset: `${META_VER}d4a3dd14-92ef-43ed-8f0d-7ffd2a807cae`,
      },
      {
        content: hamburg[4],
        owner: 'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)',
        license: DL_DE_BY,
        dataset: `${META_VER}57A1D605-A216-4E42-8F2D-BBCF8BF3ADA9`,
      },
    ],
  }
}

function baseMap(content: string, owner: string): readonly ExpectedSource[] {
  return [{ content, owner, credit: '© OpenStreetMap', license: ODBL }]
}

const PAGES: readonly ExpectedPage[] = [
  {
    language: 'en',
    backLink: 'Back to the map',
    heading: 'Data sources',
    intro: 'MyHeatPlan shows data of the cities of Berlin and Hamburg. We have modified the data for display.',
    credit: 'Credit',
    license: 'License',
    dataset: 'Dataset',
    groups: {
      ...cityGroups({
        berlin: [
          'Heat plan, building type and building age',
          'Addresses',
          'Permission for geothermal energy',
          'Solar power from the roof',
          'Heat from the ground',
        ],
        hamburg: ['Heat plan', 'Addresses', 'Types of heating', 'Heat pump potential', 'Solar power from the roof'],
      }),
      Map: baseMap('Background map', 'OpenStreetMap contributors, prepared by Protomaps'),
    },
  },
  {
    language: 'de',
    backLink: 'Zurück zur Karte',
    heading: 'Datenquellen',
    intro: 'MyHeatPlan zeigt Daten der Städte Berlin und Hamburg. Wir haben die Daten für die Anzeige bearbeitet.',
    credit: 'Quellenvermerk',
    license: 'Lizenz',
    dataset: 'Datensatz',
    groups: {
      ...cityGroups({
        berlin: [
          'Wärmeplan, Gebäudetyp und Baualter',
          'Adressen',
          'Genehmigung von Erdwärme',
          'Solarstrom vom Dach',
          'Wärme aus dem Boden',
        ],
        hamburg: ['Wärmeplan', 'Adressen', 'Heizungsarten', 'Potenzial für Wärmepumpen', 'Solarstrom vom Dach'],
      }),
      Karte: baseMap('Hintergrundkarte', 'OpenStreetMap-Mitwirkende, aufbereitet von Protomaps'),
    },
  },
]

describe.each(PAGES)('SourcesPage in the language $language', (expected) => {
  beforeEach(async () => {
    document.title = ''
    await act(async () => {
      await i18n.changeLanguage(expected.language)
    })
    render(<SourcesPage />)
  })

  afterEach(async () => {
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  it('AC6: when the page is shown, then title, heading and introduction are in this language', () => {
    const main = screen.getByRole('main')

    expect(main).toHaveClass('sources-page')
    expect(document.title).toBe(`${expected.heading} – MyHeatPlan`)
    expect(within(main).getByRole('heading', { level: 1 })).toHaveTextContent(expected.heading)
    expect(within(main).getByText(expected.intro)).toBeInTheDocument()
  })

  it('US-702 AC1, AC5: when the page is shown, then the logo with the name is there exactly once, above the heading', () => {
    const name = screen.getByText('MyHeatPlan')

    expect(document.querySelectorAll('.brand')).toHaveLength(1)
    expect(name.closest('.brand')).not.toBeNull()
    expect(name.compareDocumentPosition(screen.getByRole('heading', { level: 1 }))).toBe(Node.DOCUMENT_POSITION_FOLLOWING)
  })

  it('AC2, AC6: when the page is shown, then the groups are Berlin, Hamburg and the map', () => {
    const names = screen.getAllByRole('region').map((group) => within(group).getByRole('heading', { level: 2 }).textContent)

    expect(names).toEqual(Object.keys(expected.groups))
  })

  it.each(Object.entries(expected.groups))(
    'AC2, AC6: when the group %s is shown, then every entry has content, owner, required credit, license and dataset',
    (group, sources) => {
      expect(shownSources(group)).toEqual(
        sources.map(({ content, owner, credit, license, dataset }) => ({
          content,
          paragraphs: [
            owner,
            ...(credit === undefined ? [] : [`${expected.credit}: ${credit}`]),
            `${expected.license}: ${license[0]}${dataset === undefined ? '' : ` · ${expected.dataset}`}`,
          ],
          links: [license, ...(dataset === undefined ? [] : [[expected.dataset, dataset]])],
        })),
      )
    },
  )

  it('when the headings are read in order, then the levels are page, group and entry', () => {
    const headings = screen.getAllByRole('heading').map(({ tagName, textContent }) => [tagName, textContent])

    expect(headings).toEqual([
      ['H1', expected.heading],
      ...Object.entries(expected.groups).flatMap(([group, sources]) => [
        ['H2', group],
        ...sources.map(({ content }) => ['H3', content]),
      ]),
    ])
  })

  it('when a link of an entry is followed, then it opens in a new tab without access to the page', () => {
    const links = screen.getAllByRole('listitem').flatMap((item) => within(item).getAllByRole('link'))

    // Eleven licenses and ten datasets.
    expect(links).toHaveLength(21)
    for (const link of links) {
      expect(link).toHaveAttribute('target', '_blank')
      expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    }
  })

  it('when the link back is followed, then the map opens in the same tab', () => {
    const link = screen.getByRole('link', { name: expected.backLink })

    expect(link).toHaveAttribute('href', '/')
    expect(link).not.toHaveAttribute('target')
  })
})
