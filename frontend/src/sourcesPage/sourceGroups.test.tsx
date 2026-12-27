import { render } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import dataSources from '../../../docs/data-sources.md?raw'
import { shownSources } from '../test/shownSources.ts'
import { SOURCE_GROUPS } from './sourceGroups.ts'
import { SourcesPage } from './SourcesPage.tsx'

// US-502 AC2, #162: the sources page agrees with docs/data-sources.md.

const GROUP_HEADINGS = { BERLIN: 'Berlin', HAMBURG: 'Hamburg', MAP: 'Map' } as const

const BASE_MAP = 'DS-MAP-01'

/** Every listed source with its position on the page. */
const LISTED = SOURCE_GROUPS.flatMap(({ id, sources }) =>
  sources.map(({ sourceId }, position) => ({ sourceId, heading: GROUP_HEADINGS[id], position })),
)

const LISTED_IDS = LISTED.map(({ sourceId }) => sourceId)

/** The sections of a document like docs/data-sources.md by source ID. */
function sectionsOf(document: string): Map<string, string> {
  const sections = document.split(/^## /m).map((section) => [/^(DS-[A-Z]+-\d+):/.exec(section)?.[1], section] as const)
  return new Map(sections.filter((entry): entry is readonly [string, string] => entry[0] !== undefined))
}

/** The value of one row of the table of a source; empty if there is no such row. */
function rowOf(section: string | undefined, field: string): string {
  const start = `| ${field} | `
  const row = section?.split('\n').find((line) => line.startsWith(start))
  return row?.slice(start.length).replace(/ \|$/, '') ?? ''
}

function documented(sourceId: string, field: string): string {
  return rowOf(sectionsOf(dataSources).get(sourceId), field)
}

/** Compares the listed sources with those that the document does not record as unused. */
function differences(document: string): { missingOnPage: string[]; superfluousOnPage: string[] } {
  const used = [...sectionsOf(document)]
    .filter(([, section]) => !rowOf(section, 'Layers used').startsWith('None'))
    .map(([sourceId]) => sourceId)
  return {
    missingOnPage: used.filter((sourceId) => !LISTED_IDS.includes(sourceId)),
    superfluousOnPage: LISTED_IDS.filter((sourceId) => !used.includes(sourceId)),
  }
}

/** The attribution text that the license requires; undefined if it requires none. */
function requiredCredit(sourceId: string): string | undefined {
  return /^\*\*Required:\*\* "([^"]+)"/.exec(documented(sourceId, 'Attribution text'))?.[1]
}

/** The ID of the metadata record; undefined for the base map, which has none. */
function documentedRecord(sourceId: string): string | undefined {
  return /[?&](?:docuuid|id)=([\w-]+)>/.exec(documented(sourceId, 'Metadata'))?.[1]
}

describe('SOURCE_GROUPS', () => {
  it('AC2, AC5: given docs/data-sources.md, when it is compared with the page, then every source is listed or recorded as unused', () => {
    expect(differences(dataSources)).toEqual({ missingOnPage: [], superfluousOnPage: [] })
  })

  it('AC5: given a new source in the document, when it is not on the page, then the check names it unless it is recorded as unused', () => {
    const used = '\n## DS-XX-98: New source\n\n| Layers used | `layer` |\n'
    const unused = '\n## DS-XX-99: New source\n\n| Layers used | None yet. |\n'

    expect(differences(dataSources + used + unused).missingOnPage).toEqual(['DS-XX-98'])
  })

  it('AC5: given a listed source, when the document does not contain it, then the check names it', () => {
    const withoutBaseMap = dataSources.replace(`## ${BASE_MAP}:`, '## Removed:')

    expect(differences(withoutBaseMap).superfluousOnPage).toEqual([BASE_MAP])
  })

  it('AC2: given the list, when its sources are counted, then none is listed twice', () => {
    expect(LISTED_IDS).toEqual([...new Set(LISTED_IDS)])
  })
})

describe.each(LISTED)('AC2: given $sourceId on the page', ({ sourceId, heading, position }) => {
  beforeEach(() => {
    render(<SourcesPage />)
  })

  function shown() {
    return shownSources(heading)[position]
  }

  it('when its owner is compared with docs/data-sources.md, then it is the documented one', () => {
    const [owner] = shown().paragraphs

    if (sourceId === BASE_MAP) {
      expect(owner).toBe('OpenStreetMap contributors, prepared by Protomaps')
      expect(documented(sourceId, 'Owner')).toMatch(/^OpenStreetMap contributors \(.*\); Protomaps \(/)
      return
    }
    // The document adds explanations in brackets and, after a semicolon, other bodies.
    const [documentedOwner] = documented(sourceId, 'Owner').replace(' and ', ', ').split('; ')
    expect([documentedOwner, documentedOwner.replace(/ \([^)]*\)$/, '')]).toContain(owner)
  })

  it('when its license is compared with docs/data-sources.md, then it links the documented one', () => {
    const [, licenseUrl] = shown().links[0]

    // The license of the base map is linked through the page that its credit has to link.
    const field = sourceId === BASE_MAP ? 'Attribution text' : 'License'
    expect(documented(sourceId, field)).toContain(`<${licenseUrl}>`)
  })

  it('when its credit is compared with docs/data-sources.md, then a required text is shown exactly once and no other credit', () => {
    const [owner, ...credits] = shown().paragraphs.slice(0, -1)
    const required = requiredCredit(sourceId)

    expect(credits).toEqual(required === undefined || required === owner ? [] : [`Credit: ${required}`])
  })

  it('when its dataset link is compared with docs/data-sources.md, then it leads to the documented record', () => {
    const datasetUrl = shown().links[1]?.[1]

    expect(datasetUrl?.split(/[/=]/).at(-1)).toBe(documentedRecord(sourceId))
  })
})
