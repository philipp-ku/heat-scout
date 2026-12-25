import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { FactSource } from '../api/types.ts'
import { HAMBURG_ATTRIBUTION, heatPumpSource } from '../test/buildingCheckFixtures.ts'
import { SourceNotes } from './SourceNotes.tsx'

const NOTE = `Source: ${HAMBURG_ATTRIBUTION}, dl-de/by-2-0, Dataset, data modified. Data retrieved on 24 December 2026.`

const olderSource: FactSource = { ...heatPumpSource, dataDate: '2026-11-02' }
const OLDER_NOTE = NOTE.replace('24 December 2026', '2 November 2026')

const otherSource: FactSource = { ...heatPumpSource, sourceId: 'DS-XX-99', attributionText: 'Another office' }
const OTHER_NOTE = 'Source: Another office, dl-de/by-2-0, data modified. Data retrieved on 24 December 2026.'

/** Renders the notes and returns the text of each. */
function noteTexts(sources: readonly FactSource[]): (string | undefined)[] {
  render(<SourceNotes sources={sources} />)
  return screen.queryAllByRole('paragraph').map((note) => note.textContent?.replace(/\s+/g, ' ').trim())
}

describe('SourceNotes', () => {
  it.each<{ name: string; sources: readonly FactSource[]; notes: readonly string[] }>([
    { name: 'no source', sources: [], notes: [] },
    { name: 'one source', sources: [heatPumpSource], notes: [NOTE] },
    { name: 'two equal sources', sources: [heatPumpSource, { ...heatPumpSource }], notes: [NOTE] },
    { name: 'two data dates', sources: [heatPumpSource, olderSource], notes: [NOTE, OLDER_NOTE] },
    { name: 'two source IDs', sources: [heatPumpSource, otherSource], notes: [NOTE, OTHER_NOTE] },
  ])('given $name, when the notes are shown, then each distinct source has one note', ({ sources, notes }) => {
    expect(noteTexts(sources)).toEqual(notes)
  })
})
