import { render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { type LookupOutcome, lookUpHeatSupplyArea } from '../api/lookUpHeatSupplyArea.ts'
import type { HeatSupplyAreaLookupResponse } from '../api/types.ts'
import { deferred } from '../test/deferred.ts'
import {
  berlinBoundaryResponse,
  berlinInsideResponse,
  berlinNearestBoundaryResponse,
  berlinNearestResponse,
  berlinPlannedResponse,
  hamburgInsideResponse,
  noInformationResponse,
  unterDenLinden1Location,
} from '../test/lookupFixtures.ts'
import { spyOnConsoleAndStorage } from '../test/privacySpies.ts'
import { ResultPanel } from './ResultPanel.tsx'

vi.mock('../api/lookUpHeatSupplyArea.ts', () => ({ lookUpHeatSupplyArea: vi.fn() }))

const lookUpMock = vi.mocked(lookUpHeatSupplyArea)

const PANEL_NAME = 'Heat supply at this address'
const LABEL_CONTAINS = 'Area of your address'
const LABEL_NEAREST = 'Nearest area'
const LABEL_NEARBY = 'Adjacent area'
const BOUNDARY_HINT = 'Your address is on an area boundary. The adjacent areas are therefore shown as well.'
const NEAREST_HINT = 'Your address is not in any area of the heat plan. The nearest area is shown.'
const NO_INFORMATION_TEXT = 'The heat plan has no information for this location.'
const LOADING_TEXT = 'Loading…'
const FAILED_TEXT = 'The result is currently unavailable. Please try again later.'
const HAMBURG_NOTE = 'The heat plan makes no statement for 2025, 2030, 2035, and 2045.'

function answerWith(response: HeatSupplyAreaLookupResponse): void {
  lookUpMock.mockResolvedValue({ kind: 'answer', response })
}

function renderPanel() {
  return render(<ResultPanel location={unterDenLinden1Location} />)
}

/** Renders the panel and waits until the areas of the answer are shown. */
async function renderAreas(response: HeatSupplyAreaLookupResponse): Promise<HTMLElement[]> {
  answerWith(response)
  renderPanel()
  return screen.findAllByRole('article')
}

function panel(): HTMLElement {
  return screen.getByRole('region', { name: PANEL_NAME })
}

function timelineRows(area: HTMLElement): HTMLElement[] {
  return within(within(area).getByRole('list')).getAllByRole('listitem')
}

function precedes(first: Node, second: Node): boolean {
  return (first.compareDocumentPosition(second) & Node.DOCUMENT_POSITION_FOLLOWING) !== 0
}

describe('ResultPanel', () => {
  beforeEach(() => {
    lookUpMock.mockReset()
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('given a location, when the panel renders, then it looks up exactly that location', async () => {
    answerWith(berlinInsideResponse)

    renderPanel()

    await screen.findAllByRole('article')
    expect(lookUpMock).toHaveBeenCalledWith(unterDenLinden1Location, expect.any(AbortSignal))
  })

  describe('AC1: category in plain language', () => {
    it('given an INSIDE answer for Berlin, when the panel is shown, then the area is labelled "Area of your address" with the headline "Target 2045: Heat network exists"', async () => {
      const [area] = await renderAreas(berlinInsideResponse)

      expect(area).toHaveAccessibleName(LABEL_CONTAINS)
      expect(within(area).getByText('Target 2045: Heat network exists')).toBeInTheDocument()
    })

    it('given an INSIDE answer for Hamburg, when the panel is shown, then the headline names the 2040 target', async () => {
      const [area] = await renderAreas(hamburgInsideResponse)

      expect(within(area).getByText('Target 2040: Heat network exists')).toBeInTheDocument()
    })
  })

  describe('AC2: boundary and nearest area', () => {
    it('given INSIDE with boundary and one NEARBY area, when the panel is shown, then both areas appear in API order with their labels below the boundary hint', async () => {
      const areas = await renderAreas(berlinBoundaryResponse)

      expect(areas).toHaveLength(2)
      expect(areas[0]).toHaveAccessibleName(LABEL_CONTAINS)
      expect(areas[1]).toHaveAccessibleName(LABEL_NEARBY)
      expect(within(areas[0]).getByText('Target 2045: Heat network exists')).toBeInTheDocument()
      expect(
        within(areas[1]).getByText('Target 2045: Decentralised supply (each building has its own heating)'),
      ).toBeInTheDocument()
      const hint = within(panel()).getByText(BOUNDARY_HINT)
      expect(precedes(hint, areas[0])).toBe(true)
      expect(screen.queryByText(NEAREST_HINT)).not.toBeInTheDocument()
    })

    it('given INSIDE without boundary (nearby areas of the same category, US-202 AC4), when the panel is shown, then one area and no hint appear', async () => {
      const areas = await renderAreas(berlinInsideResponse)

      expect(areas).toHaveLength(1)
      expect(screen.queryByText(BOUNDARY_HINT)).not.toBeInTheDocument()
      expect(screen.queryByText(NEAREST_HINT)).not.toBeInTheDocument()
    })

    it('given a NEAREST answer, when the panel is shown, then the area is labelled "Nearest area" below the nearest hint', async () => {
      const areas = await renderAreas(berlinNearestResponse)

      expect(areas).toHaveLength(1)
      expect(areas[0]).toHaveAccessibleName(LABEL_NEAREST)
      expect(precedes(within(panel()).getByText(NEAREST_HINT), areas[0])).toBe(true)
      expect(screen.queryByText(BOUNDARY_HINT)).not.toBeInTheDocument()
    })

    it('given a NEAREST answer with boundary and a NEARBY area, when the panel is shown, then both areas and both hints appear', async () => {
      const areas = await renderAreas(berlinNearestBoundaryResponse)

      expect(areas).toHaveLength(2)
      expect(areas[0]).toHaveAccessibleName(LABEL_NEAREST)
      expect(areas[1]).toHaveAccessibleName(LABEL_NEARBY)
      expect(within(panel()).getByText(NEAREST_HINT)).toBeInTheDocument()
      expect(within(panel()).getByText(BOUNDARY_HINT)).toBeInTheDocument()
    })
  })

  describe('AC3: no information', () => {
    it('given a NO_INFORMATION answer, when the panel is shown, then it says that the heat plan has no information for this location and shows no area', async () => {
      answerWith(noInformationResponse)

      renderPanel()

      expect(await screen.findByText(NO_INFORMATION_TEXT)).toBeInTheDocument()
      expect(panel()).toContainElement(screen.getByText(NO_INFORMATION_TEXT))
      expect(screen.queryAllByRole('article')).toHaveLength(0)
    })
  })

  describe('AC4: Berlin timeline', () => {
    it('given a Berlin result, when the timeline is shown, then it is an ordered list of 2025, 2030, 2035, 2040 and 2045 in this order', async () => {
      const [area] = await renderAreas(berlinInsideResponse)

      const list = within(area).getByRole('list')
      expect(list.tagName).toBe('OL')
      const rows = timelineRows(area)
      expect(rows).toHaveLength(5)
      for (const [index, year] of ['2025', '2030', '2035', '2040', '2045'].entries()) {
        expect(rows[index]).toHaveTextContent(new RegExp(`^${year}`))
        expect(rows[index]).toHaveTextContent('Heat network exists')
      }
    })

    it('given a Berlin year with NO_INFORMATION, when the timeline is shown, then that year reads "No information"', async () => {
      const [area] = await renderAreas(berlinPlannedResponse)

      const [row2025] = timelineRows(area)
      expect(row2025).toHaveTextContent(/^2025/)
      expect(row2025).toHaveTextContent('No information')
    })

    it('given a review area and a planned network, when the timeline is shown, then the qualifier and the expected period are shown in their years', async () => {
      const [area] = await renderAreas(berlinPlannedResponse)

      const rows = timelineRows(area)
      expect(rows[1]).toHaveTextContent('Heat network possible')
      expect(rows[1]).toHaveTextContent('Review area with high suitability for a heat network')
      expect(rows[2]).toHaveTextContent(/^2035/)
      expect(rows[2]).toHaveTextContent('Heat network planned')
      expect(rows[2]).toHaveTextContent('Connection expected between 2030 and 2035')
    })

    it('given a 2045 statement with a network kind, when the timeline is shown, then the 2045 row shows the network kind', async () => {
      const [area] = await renderAreas(berlinPlannedResponse)

      const rows = timelineRows(area)
      expect(rows[4]).toHaveTextContent(/^2045/)
      expect(rows[4]).toHaveTextContent('Construction of a new heat network')
      expect(rows[3]).not.toHaveTextContent('Construction of a new heat network')
    })

    it('given a statement with several parts, when the timeline is shown, then the parts are separated in the text for screen readers', async () => {
      const [area] = await renderAreas(berlinPlannedResponse)

      const rows = timelineRows(area)
      expect(rows[2]).toHaveTextContent(
        /^2035 Heat network planned, Connection expected between 2030 and 2035$/,
      )
    })
  })

  describe('AC5: Hamburg timeline', () => {
    it('given a Hamburg result, when the timeline is shown, then it has one row "2040 (target)" with its text and the note naming the uncovered years', async () => {
      const [area] = await renderAreas(hamburgInsideResponse)

      const rows = timelineRows(area)
      expect(rows).toHaveLength(1)
      expect(rows[0]).toHaveTextContent(/^2040 \(target\)/)
      expect(rows[0]).toHaveTextContent('Heat network exists')
      expect(within(area).getByText(HAMBURG_NOTE)).toBeInTheDocument()
    })

    it('given a Berlin result, when the timeline is shown, then there is no note about uncovered years', async () => {
      await renderAreas(berlinInsideResponse)

      expect(screen.queryByText(/makes no statement/)).not.toBeInTheDocument()
    })
  })

  describe('states', () => {
    it('given a pending lookup, when the panel is shown, then it says "Loading…" until the answer arrives', async () => {
      const answer = deferred<LookupOutcome>()
      lookUpMock.mockReturnValue(answer.promise)
      renderPanel()

      expect(within(panel()).getByText(LOADING_TEXT)).toBeInTheDocument()

      answer.resolve({ kind: 'answer', response: berlinInsideResponse })
      await screen.findAllByRole('article')
      expect(screen.queryByText(LOADING_TEXT)).not.toBeInTheDocument()
    })

    it('given the lookup fails, when the panel is shown, then it says that the result is currently unavailable and shows no area', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      expect(await screen.findByText(FAILED_TEXT)).toBeInTheDocument()
      expect(screen.queryAllByRole('article')).toHaveLength(0)
    })
  })

  describe('accessibility', () => {
    it('given an answer, when the panel is shown, then it is a region labelled by its heading that holds the areas', async () => {
      const areas = await renderAreas(berlinInsideResponse)

      const region = panel()
      expect(within(region).getByRole('heading', { name: PANEL_NAME })).toBeInTheDocument()
      expect(region).toContainElement(areas[0])
    })
  })

  describe('privacy', () => {
    it('given answers and a failure, when the panel is shown, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      await renderAreas(berlinBoundaryResponse)
      lookUpMock.mockResolvedValue({ kind: 'failed' })
      render(<ResultPanel location={unterDenLinden1Location} />)
      await screen.findByText(FAILED_TEXT)

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
    })
  })
})
