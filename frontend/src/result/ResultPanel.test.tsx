import { render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { lookUpBuildingCheck } from '../api/lookUpBuildingCheck.ts'
import { type LookupOutcome, lookUpHeatSupplyArea } from '../api/lookUpHeatSupplyArea.ts'
import type { HeatSupplyAreaLookupResponse } from '../api/types.ts'
import { jungfernstieg1, torstrasse1 } from '../test/addressFixtures.ts'
import { berlinBuildingCheckResponse, bothPotentialsResponse } from '../test/buildingCheckFixtures.ts'
import { deferred } from '../test/deferred.ts'
import {
  berlinAreaWithUncoveredYear,
  berlinBoundaryResponse,
  berlinInsideResponse,
  berlinNearestBoundaryResponse,
  berlinNearestResponse,
  berlinPlannedResponse,
  hamburgInsideResponse,
  noInformationResponse,
} from '../test/lookupFixtures.ts'
import { spyOnConsoleAndStorage } from '../test/privacySpies.ts'
import { ResultPanel } from './ResultPanel.tsx'

vi.mock('../api/lookUpHeatSupplyArea.ts', () => ({ lookUpHeatSupplyArea: vi.fn() }))
vi.mock('../api/lookUpBuildingCheck.ts', () => ({ lookUpBuildingCheck: vi.fn() }))

const lookUpMock = vi.mocked(lookUpHeatSupplyArea)
const buildingCheckMock = vi.mocked(lookUpBuildingCheck)

const PANEL_NAME = 'Heat supply at this address'
const HEAT_PUMP_NAME = 'Heat pumps in the area of your address'
const BUILDINGS_NAME = 'Buildings in your block'
const LABEL_CONTAINS = 'Area of your address'
const LABEL_NEAREST = 'Nearest area'
const LABEL_NEARBY = 'Adjacent area'
const BOUNDARY_HINT = 'Your address is on an area boundary. The adjacent areas are therefore shown as well.'
const NEAREST_HINT = 'Your address is not in any area of the heat plan. The nearest area is shown.'
const NO_INFORMATION_TEXT = 'The heat plan has no information for this location.'
const LOADING_TEXT = 'Loading…'
const FAILED_TEXT = 'The result is currently unavailable. Please try again later.'
const BERLIN_EXISTING = 'There is already a heat network in this area (district heating).'
const HAMBURG_EXISTING =
  'There is already a heat network in this area (district heating, local heating or low-temperature local heating).'
const DECENTRALISED = 'No heat network is intended here. Each building has its own heating.'
const VALIDITY_NOTE = 'According to the heat plan this applies from 2025 to 2045.'
const CONNECTION_NOTE = 'The heat plan does not say whether your building is connected.'
const HAMBURG_NOTE =
  'The Hamburg heat plan only describes the target year 2040. It makes no statement for other years.'

function answerWith(response: HeatSupplyAreaLookupResponse): void {
  lookUpMock.mockResolvedValue({ kind: 'answer', response })
}

function renderPanel(address = torstrasse1) {
  return render(<ResultPanel address={address} />)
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

/** The earlier states of an area, one list item each. */
function earlierStates(area: HTMLElement): HTMLElement[] {
  return within(within(area).getByRole('list')).getAllByRole('listitem')
}

function precedes(first: Node, second: Node): boolean {
  return (first.compareDocumentPosition(second) & Node.DOCUMENT_POSITION_FOLLOWING) !== 0
}

describe('ResultPanel', () => {
  beforeEach(() => {
    lookUpMock.mockReset()
    buildingCheckMock.mockReset()
    buildingCheckMock.mockResolvedValue({ kind: 'answer', response: bothPotentialsResponse })
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('given an address, when the panel renders, then it looks up exactly its location', async () => {
    answerWith(berlinInsideResponse)

    renderPanel()

    await screen.findAllByRole('article')
    expect(lookUpMock).toHaveBeenCalledWith(torstrasse1.location, expect.any(AbortSignal))
  })

  describe('AC1: category in plain language', () => {
    it('given an INSIDE answer for Berlin, when the panel is shown, then the area is labelled "Area of your address" and says that a heat network already exists', async () => {
      const [area] = await renderAreas(berlinInsideResponse)

      expect(area).toHaveAccessibleName(LABEL_CONTAINS)
      expect(within(area).getByText(BERLIN_EXISTING)).toBeInTheDocument()
    })

    it('given an INSIDE answer for Hamburg, when the panel is shown, then it names the kinds of heat network that can exist in Hamburg', async () => {
      const [area] = await renderAreas(hamburgInsideResponse)

      expect(within(area).getByText(HAMBURG_EXISTING)).toBeInTheDocument()
    })
  })

  describe('AC2: boundary and nearest area', () => {
    it('given INSIDE with boundary and one NEARBY area, when the panel is shown, then both areas appear in API order with their labels and their own summaries below the boundary hint', async () => {
      const areas = await renderAreas(berlinBoundaryResponse)

      expect(areas).toHaveLength(2)
      expect(areas[0]).toHaveAccessibleName(LABEL_CONTAINS)
      expect(areas[1]).toHaveAccessibleName(LABEL_NEARBY)
      expect(within(areas[0]).getByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(within(areas[0]).getByText(`${VALIDITY_NOTE} ${CONNECTION_NOTE}`)).toBeInTheDocument()
      expect(within(areas[1]).getByText(DECENTRALISED)).toBeInTheDocument()
      expect(within(areas[1]).getByText(VALIDITY_NOTE)).toBeInTheDocument()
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

  // The criteria numbers above are those of #74, the ones below those of #97.
  describe('#97: summary of a Berlin area', () => {
    it('given the same statement in all years (AC1), when the panel is shown, then it is explained once, holds until 2045 and no list of years appears', async () => {
      const [area] = await renderAreas(berlinInsideResponse)

      expect(within(area).getAllByText(/heat network/i)).toHaveLength(1)
      expect(within(area).getByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(within(area).getByText(new RegExp(VALIDITY_NOTE))).toBeInTheDocument()
      expect(within(area).queryByRole('list')).not.toBeInTheDocument()
      expect(area).not.toHaveTextContent(/2030|2035|2040/)
    })

    it('given an existing network (AC4), when the panel is shown, then a note says that the connection of the building is not known and 2025 is not its start', async () => {
      const [area] = await renderAreas(berlinInsideResponse)

      expect(within(area).getByText(`${VALIDITY_NOTE} ${CONNECTION_NOTE}`)).toBeInTheDocument()
      expect(area).not.toHaveTextContent('From 2025')
    })

    it('given a planned network with a period (AC3), when the panel is shown, then the lead names the network and its period in one paragraph', async () => {
      const [area] = await renderAreas(berlinPlannedResponse)

      expect(
        within(area).getByText('A new heat network is planned. Connection expected between 2030 and 2035.'),
      ).toBeInTheDocument()
      expect(area).not.toHaveTextContent('From 2035')
    })

    it('given two changes (AC2), when the panel is shown, then the earlier states are an ordered list after the lead, each once', async () => {
      const [area] = await renderAreas(berlinPlannedResponse)

      const list = within(area).getByRole('list')
      expect(list.tagName).toBe('OL')
      const items = earlierStates(area)
      expect(items).toHaveLength(2)
      expect(items[0]).toHaveTextContent(/^As of 2025: No information$/)
      expect(items[1]).toHaveTextContent(/^From 2030: Review area with high suitability for a heat network$/)
      expect(precedes(within(area).getByText(/^A new heat network is planned\./), list)).toBe(true)
    })

    it('given a year without a statement (AC6), when the panel is shown, then that year reads "No information" between lead and notes', async () => {
      const [area] = await renderAreas({ ...berlinInsideResponse, areas: [berlinAreaWithUncoveredYear] })

      const items = earlierStates(area)
      expect(items).toHaveLength(2)
      expect(items[0]).toHaveTextContent(/^As of 2025: Heat network exists$/)
      expect(items[1]).toHaveTextContent(/^From 2035: No information$/)
      expect(precedes(within(area).getByRole('list'), within(area).getByText(CONNECTION_NOTE))).toBe(true)
    })
  })

  describe('#97: summary of a Hamburg area', () => {
    it('given a Hamburg result (AC5), when the panel is shown, then the notes say that the heat plan only describes 2040 and no list appears', async () => {
      const [area] = await renderAreas(hamburgInsideResponse)

      expect(within(area).getByText(HAMBURG_EXISTING)).toBeInTheDocument()
      expect(within(area).getByText(`${CONNECTION_NOTE} ${HAMBURG_NOTE}`)).toBeInTheDocument()
      expect(within(area).queryByRole('list')).not.toBeInTheDocument()
    })

    it('given a Berlin result, when the panel is shown, then there is no note about a target year', async () => {
      await renderAreas(berlinInsideResponse)

      expect(screen.getByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(screen.queryByText(/target year/)).not.toBeInTheDocument()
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

  // The criteria numbers below are those of #105.
  describe('#105: heat pump section', () => {
    const HEAT_PUMP_VALUE = '64 % of the buildings'
    const HEAT_PUMP_FAILED = 'The information on heat pumps is currently unavailable. Please try again later.'

    function heatPumpSection(): HTMLElement {
      return screen.getByRole('region', { name: HEAT_PUMP_NAME })
    }

    it('given a Hamburg address (AC1), when the panel is shown, then the heat pump section follows the heat supply result', async () => {
      answerWith(hamburgInsideResponse)

      renderPanel(jungfernstieg1)

      expect(await within(panel()).findByText(HAMBURG_EXISTING)).toBeInTheDocument()
      expect(await within(heatPumpSection()).findByText(HEAT_PUMP_VALUE)).toBeInTheDocument()
      expect(precedes(panel(), heatPumpSection())).toBe(true)
      expect(panel()).not.toContainElement(heatPumpSection())
    })

    it('given a Berlin address (AC5), when the panel is shown, then there is no heat pump section, and the building check is requested for Berlin', async () => {
      await renderAreas(berlinInsideResponse)

      expect(screen.queryByRole('region', { name: HEAT_PUMP_NAME })).not.toBeInTheDocument()
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
      const [{ location, city }] = buildingCheckMock.mock.calls[0]
      expect({ location, city }).toEqual({ location: torstrasse1.location, city: 'BERLIN' })
    })

    it('given a failed building check (AC6), when the panel is shown, then the heat supply result stays and only the heat pump section shows an error', async () => {
      answerWith(hamburgInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })

      renderPanel(jungfernstieg1)

      expect(await within(heatPumpSection()).findByText(HEAT_PUMP_FAILED)).toBeInTheDocument()
      expect(await within(panel()).findByText(HAMBURG_EXISTING)).toBeInTheDocument()
      expect(screen.queryByText(FAILED_TEXT)).not.toBeInTheDocument()
    })

    it('given a failed heat supply lookup, when the panel is shown, then the heat pump values are still shown', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      renderPanel(jungfernstieg1)

      expect(await within(panel()).findByText(FAILED_TEXT)).toBeInTheDocument()
      expect(await within(heatPumpSection()).findByText(HEAT_PUMP_VALUE)).toBeInTheDocument()
    })

    it('given a heat plan without information, when the panel is shown, then the heat pump values are still shown', async () => {
      answerWith(noInformationResponse)

      renderPanel(jungfernstieg1)

      expect(await within(panel()).findByText(NO_INFORMATION_TEXT)).toBeInTheDocument()
      expect(await within(heatPumpSection()).findByText(HEAT_PUMP_VALUE)).toBeInTheDocument()
    })

    it('given a pending building check, when the heat supply answer arrives, then it is shown while the heat pump section is loading', async () => {
      buildingCheckMock.mockReturnValue(deferred<Awaited<ReturnType<typeof lookUpBuildingCheck>>>().promise)
      answerWith(hamburgInsideResponse)

      renderPanel(jungfernstieg1)

      expect(await within(panel()).findByText(HAMBURG_EXISTING)).toBeInTheDocument()
      expect(within(heatPumpSection()).getByText(LOADING_TEXT)).toBeInTheDocument()
    })

    it('given a Hamburg address with an answer and then a failure, when the panel is shown, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      answerWith(hamburgInsideResponse)
      const { unmount } = renderPanel(jungfernstieg1)
      await screen.findByText(HEAT_PUMP_VALUE)
      unmount()
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })
      renderPanel(jungfernstieg1)
      await screen.findByText(HEAT_PUMP_FAILED)

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
    })
  })

  // The criteria numbers below are those of #106.
  describe('#106: building section', () => {
    const BUILDING_TYPE = 'Mostly large apartment buildings'
    const BUILDING_AGE = 'Mostly 1949 to 1978'
    const BUILDINGS_FAILED = 'The information on the buildings is currently unavailable. Please try again later.'

    function buildingSection(): HTMLElement {
      return screen.getByRole('region', { name: BUILDINGS_NAME })
    }

    beforeEach(() => {
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })
    })

    it('given a Berlin address (AC1), when the panel is shown, then the building section follows the heat supply result', async () => {
      answerWith(berlinInsideResponse)

      renderPanel()

      expect(await within(panel()).findByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(await within(buildingSection()).findByText(BUILDING_TYPE)).toBeInTheDocument()
      expect(within(buildingSection()).getByText(BUILDING_AGE)).toBeInTheDocument()
      expect(precedes(panel(), buildingSection())).toBe(true)
      expect(panel()).not.toContainElement(buildingSection())
    })

    it('given a Hamburg address (AC5), when the panel is shown, then there is no building section', async () => {
      answerWith(hamburgInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: bothPotentialsResponse })

      renderPanel(jungfernstieg1)

      expect(await screen.findByText('64 % of the buildings')).toBeInTheDocument()
      expect(screen.queryByRole('region', { name: BUILDINGS_NAME })).not.toBeInTheDocument()
      expect(screen.getAllByRole('region')).toHaveLength(2)
    })

    it('given a failed building check, when the panel is shown, then the heat supply result stays and only the building section shows an error', async () => {
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      expect(await screen.findByText(BUILDINGS_FAILED)).toBeInTheDocument()
      expect(buildingSection()).toContainElement(screen.getByText(BUILDINGS_FAILED))
      expect(await within(panel()).findByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(screen.queryByText(FAILED_TEXT)).not.toBeInTheDocument()
    })

    it('given a failed heat supply lookup, when the panel is shown, then the building values are still shown', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      expect(await within(panel()).findByText(FAILED_TEXT)).toBeInTheDocument()
      expect(await within(buildingSection()).findByText(BUILDING_TYPE)).toBeInTheDocument()
      expect(screen.queryByText(BUILDINGS_FAILED)).not.toBeInTheDocument()
    })

    it('given a Berlin address with an answer and then a failure, when the panel is shown, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      answerWith(berlinInsideResponse)
      const { unmount } = renderPanel()
      await screen.findByText(BUILDING_TYPE)
      unmount()
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })
      renderPanel()
      await screen.findByText(BUILDINGS_FAILED)

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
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
      renderPanel()
      await screen.findByText(FAILED_TEXT)

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
    })
  })
})
