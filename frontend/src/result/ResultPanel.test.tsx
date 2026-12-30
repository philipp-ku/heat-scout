import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { lookUpBuildingCheck } from '../api/lookUpBuildingCheck.ts'
import { type LookupOutcome, lookUpHeatSupplyArea } from '../api/lookUpHeatSupplyArea.ts'
import type { PostOutcome } from '../api/postJson.ts'
import type { BuildingCheckLookupResponse, FoundAddress, HeatSupplyAreaLookupResponse } from '../api/types.ts'
import { i18n } from '../i18n/i18n.ts'
import { jungfernstieg1, jungfernstieg7, torstrasse1, torstrasse11 } from '../test/addressFixtures.ts'
import {
  BERLIN_ATTRIBUTION,
  berlinBuildingCheckResponse,
  berlinBuildings,
  berlinGeothermal,
  berlinSolar,
  bothPotentialsResponse,
  buildingAgeOf,
  buildingTypeOf,
  GEOTHERMAL_ATTRIBUTION,
  geothermalPermissionOf,
  GROUND_YIELD_ATTRIBUTION,
  groundSourceYieldOf,
  HAMBURG_ATTRIBUTION,
  HAMBURG_SOLAR_ATTRIBUTION,
  hamburgPotentials,
  hamburgSolar,
  hamburgSolarWithNote,
  HEATING_MIX_ATTRIBUTION,
  heatingMixOf,
  mixedHeatingResponse,
  noBuildingAge,
  noBuildingType,
  noGeothermalPermission,
  noSolarPotential,
  noSuitableRoof,
  potentialOf,
  SOLAR_ATTRIBUTION,
  solarPotentialOf,
} from '../test/buildingCheckFixtures.ts'
import { deferred } from '../test/deferred.ts'
import {
  berlinAreaWithUncoveredYear,
  berlinBoundaryResponse,
  berlinDecentralisedNearbyArea,
  berlinInsideResponse,
  berlinNearestBoundaryResponse,
  berlinNearestResponse,
  berlinPlannedResponse,
  hamburgInsideResponse,
  noInformationResponse,
} from '../test/lookupFixtures.ts'
import { spyOnConsoleAndStorage } from '../test/privacySpies.ts'
import { openTab, panelOfTab } from '../test/resultTabs.ts'
import { plainText, shownTextsOf } from '../test/shownTexts.ts'
import { ResultPanel } from './ResultPanel.tsx'
import { RESULT_TOPICS, type ResultTopic } from './resultTopics.ts'

vi.mock('../api/lookUpHeatSupplyArea.ts', () => ({ lookUpHeatSupplyArea: vi.fn() }))
vi.mock('../api/lookUpBuildingCheck.ts', () => ({ lookUpBuildingCheck: vi.fn() }))

const lookUpMock = vi.mocked(lookUpHeatSupplyArea)
const buildingCheckMock = vi.mocked(lookUpBuildingCheck)

const PANEL_NAME = 'Heat supply'
// The section of both cities; its content depends on the city.
const HEAT_PUMP_NAME = 'Heat pump'
const HEATING_MIX_NAME = 'Heating today'
const GEOTHERMAL_NAME = 'Geothermal energy'
const SOLAR_NAME = 'Solar power from the roof'
const SOURCES_NAME = 'Sources'
const HEAT = 'Heat'
const PHOTOVOLTAICS = 'Photovoltaics'
// The sections of each tab (#196).
const BERLIN_SECTIONS: SectionTitles = {
  heat: [PANEL_NAME, HEAT_PUMP_NAME, GEOTHERMAL_NAME],
  photovoltaics: [SOLAR_NAME],
}
const HAMBURG_SECTIONS: SectionTitles = {
  heat: [PANEL_NAME, HEATING_MIX_NAME, HEAT_PUMP_NAME],
  photovoltaics: [SOLAR_NAME],
}
const HAMBURG_HEAT_PUMP_VALUE = /64 % of the buildings/
const BERLIN_BUILDINGS = /mostly large apartment buildings, residential buildings mostly 1949 to 1978/
const HEAT_PUMP_FAILED = 'The information on heat pumps could not be loaded. Please try again later.'
const LABEL_CONTAINS = 'Area of this address'
const LABEL_NEAREST = 'Nearest area'
const LABEL_NEARBY = 'Adjacent area'
const BOUNDARY_HINT = 'This address is on an area boundary. The adjacent areas are therefore shown as well.'
const NEAREST_HINT = 'This address is not in any area of the heat plan. The nearest area is shown.'
const NO_INFORMATION_TEXT = 'The heat plan has no information for this place. The map shows the areas nearby.'
const LOADING_TEXT = 'Loading…'
const FAILED_TEXT = 'The information on the heat supply could not be loaded. Please try again later.'
const BERLIN_EXISTING = 'There is already a heat network in this area (district heating).'
const HAMBURG_EXISTING =
  'There is already a heat network in this area (district heating, local heating or low-temperature local heating).'
const DECENTRALISED = 'No heat network is intended here. Each building has its own heating.'
const VALIDITY_NOTE = 'According to the heat plan this applies from 2025 to 2045.'
const CONNECTION_NOTE = 'The heat plan does not say whether the building is connected.'
const HAMBURG_NOTE =
  'The Hamburg heat plan only describes the target year 2040. It makes no statement for other years.'

type SectionTitles = Readonly<Record<ResultTopic, readonly (string | null)[]>>

function answerWith(response: HeatSupplyAreaLookupResponse): void {
  lookUpMock.mockResolvedValue({ kind: 'answer', response })
}

/** The panel with the state that the app keeps for it. */
function PanelWithTabs({ address }: { readonly address: FoundAddress }) {
  const [topic, setTopic] = useState<ResultTopic>('heat')
  return <ResultPanel address={address} topic={topic} onTopicChange={setTopic} />
}

function renderPanel(address = torstrasse1) {
  return render(<PanelWithTabs address={address} />)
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

function titlesIn(container: HTMLElement): (string | null)[] {
  return [...container.querySelectorAll('h2')].map((heading) => heading.textContent)
}

/** The headings of the sections of both tabs in the order in which they are read. */
function sectionTitles(): SectionTitles {
  return { heat: titlesIn(panelOfTab(HEAT)), photovoltaics: titlesIn(panelOfTab(PHOTOVOLTAICS)) }
}

/** The sections, followed by the sources in the tabs that show values, by default in both. */
function withSources(sections: SectionTitles, topics: readonly ResultTopic[] = RESULT_TOPICS): SectionTitles {
  const titlesOf = (topic: ResultTopic) => [...sections[topic], ...(topics.includes(topic) ? [SOURCES_NAME] : [])]
  return { heat: titlesOf('heat'), photovoltaics: titlesOf('photovoltaics') }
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
    it('given an INSIDE answer for Berlin, when the panel is shown, then the area is labelled "Area of this address" and says that a heat network already exists', async () => {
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

    it('#170: given one area that contains the address, when the panel is shown, then it has no visible label', async () => {
      const [area] = await renderAreas(berlinInsideResponse)

      expect(within(area).queryByRole('heading')).not.toBeInTheDocument()
      expect(panel()).not.toHaveTextContent(LABEL_CONTAINS)
    })

    it.each([
      { name: 'two areas', response: berlinBoundaryResponse, labels: [LABEL_CONTAINS, LABEL_NEARBY] },
      { name: 'the nearest area', response: berlinNearestResponse, labels: [LABEL_NEAREST] },
    ])('#170: given $name, when the panel is shown, then each has its label as a heading', async ({ response, labels }) => {
      await renderAreas(response)

      expect(within(panel()).getAllByRole('heading', { level: 3 }).map(({ textContent }) => textContent)).toEqual(labels)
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
    it('given a NO_INFORMATION answer, when the panel is shown, then it says that the heat plan has no information for this place and shows no area', async () => {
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

    it('given the lookup fails, when the panel is shown, then it says that the information could not be loaded and shows no area', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      expect(await screen.findByText(FAILED_TEXT)).toBeInTheDocument()
      expect(screen.queryAllByRole('article')).toHaveLength(0)
    })
  })

  // The criteria numbers below are those of #105.
  describe('#105: heat pump section', () => {

    function heatPumpSection(): HTMLElement {
      return screen.getByRole('region', { name: HEAT_PUMP_NAME })
    }

    it('given a Hamburg address (AC1), when the panel is shown, then the heat pump section follows the heat supply result', async () => {
      answerWith(hamburgInsideResponse)

      renderPanel(jungfernstieg1)

      expect(await within(panel()).findByText(HAMBURG_EXISTING)).toBeInTheDocument()
      expect(await within(heatPumpSection()).findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
      expect(precedes(panel(), heatPumpSection())).toBe(true)
      expect(panel()).not.toContainElement(heatPumpSection())
    })

    it('given a Berlin address (AC5), when the panel is shown, then the heat pump section has no shares of Hamburg, and the building check is requested for Berlin', async () => {
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })
      await renderAreas(berlinInsideResponse)

      expect(await within(heatPumpSection()).findByText(BERLIN_BUILDINGS)).toBeInTheDocument()
      expect(heatPumpSection()).not.toHaveTextContent(/air-source|ground-source/i)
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
      expect(await within(heatPumpSection()).findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
    })

    it('given a heat plan without information, when the panel is shown, then the heat pump values are still shown', async () => {
      answerWith(noInformationResponse)

      renderPanel(jungfernstieg1)

      expect(await within(panel()).findByText(NO_INFORMATION_TEXT)).toBeInTheDocument()
      expect(await within(heatPumpSection()).findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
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
      await screen.findByText(HAMBURG_HEAT_PUMP_VALUE)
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

    function buildingSection(): HTMLElement {
      return screen.getByRole('region', { name: HEAT_PUMP_NAME })
    }

    beforeEach(() => {
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })
    })

    it('given a Berlin address (AC1), when the panel is shown, then the building section follows the heat supply result', async () => {
      answerWith(berlinInsideResponse)

      renderPanel()

      expect(await within(panel()).findByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(await within(buildingSection()).findByText(BERLIN_BUILDINGS)).toBeInTheDocument()
      expect(precedes(panel(), buildingSection())).toBe(true)
      expect(panel()).not.toContainElement(buildingSection())
    })

    it('given a Hamburg address (AC5), when the panel is shown, then the heat pump section says nothing about the block', async () => {
      answerWith(hamburgInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: bothPotentialsResponse })

      renderPanel(jungfernstieg1)

      expect(await screen.findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
      expect(buildingSection()).not.toHaveTextContent(/block|residential|assessment/i)
      expect(sectionTitles()).toEqual(withSources(HAMBURG_SECTIONS, ['heat']))
    })

    it('given a failed building check, when the panel is shown, then the heat supply result stays and the building section shows an error', async () => {
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      expect(await screen.findByText(HEAT_PUMP_FAILED)).toBeInTheDocument()
      expect(buildingSection()).toContainElement(screen.getByText(HEAT_PUMP_FAILED))
      expect(await within(panel()).findByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(screen.queryByText(FAILED_TEXT)).not.toBeInTheDocument()
    })

    it('given a failed heat supply lookup, when the panel is shown, then the building values are still shown', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      expect(await within(panel()).findByText(FAILED_TEXT)).toBeInTheDocument()
      expect(await within(buildingSection()).findByText(BERLIN_BUILDINGS)).toBeInTheDocument()
      expect(screen.queryByText(HEAT_PUMP_FAILED)).not.toBeInTheDocument()
    })

    it('given a Berlin address with an answer and then a failure, when the panel is shown, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      answerWith(berlinInsideResponse)
      const { unmount } = renderPanel()
      await screen.findByText(BERLIN_BUILDINGS)
      unmount()
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })
      renderPanel()
      await screen.findByText(HEAT_PUMP_FAILED)

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
    })
  })

  // The criteria numbers below are those of #114.
  describe('#114: geothermal section and shared building check', () => {
    const GEOTHERMAL_VALUE = 'At least the first borehole must be supervised by a geologist.'
    const NOT_PERMITTED_VALUE = 'Air-source heat pumps are not affected by this.'
    const GEOTHERMAL_FAILED = 'The information on geothermal energy could not be loaded. Please try again later.'

    type Outcome = PostOutcome<BuildingCheckLookupResponse>

    function sectionNamed(name: string): HTMLElement {
      return screen.getByRole('region', { name })
    }

    beforeEach(() => {
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })
    })

    it('given a Berlin address (AC2), when the panel is shown, then heat supply, heat pump and geothermal energy follow each other and one request fills both sections', async () => {
      renderPanel()

      expect(await within(sectionNamed(GEOTHERMAL_NAME)).findByText(GEOTHERMAL_VALUE, { exact: false })).toBeInTheDocument()
      expect(within(sectionNamed(HEAT_PUMP_NAME)).getByText(BERLIN_BUILDINGS)).toBeInTheDocument()
      expect(sectionTitles()).toEqual(withSources(BERLIN_SECTIONS))
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
      expect(buildingCheckMock).toHaveBeenCalledWith(torstrasse1, expect.any(AbortSignal))
    })

    it('given a Hamburg address (AC7), when the panel is shown, then there is no geothermal section and one request is sent', async () => {
      answerWith(hamburgInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: bothPotentialsResponse })

      renderPanel(jungfernstieg1)

      expect(await screen.findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
      expect(sectionTitles()).toEqual(withSources(HAMBURG_SECTIONS, ['heat']))
      expect(screen.queryByText(/geothermal/i)).not.toBeInTheDocument()
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
      expect(buildingCheckMock).toHaveBeenCalledWith(jungfernstieg1, expect.any(AbortSignal))
    })

    it('given a failed building check for Hamburg (AC7), when the panel is shown, then there is no geothermal section', async () => {
      answerWith(hamburgInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })

      renderPanel(jungfernstieg1)

      await screen.findByText(HEAT_PUMP_FAILED)
      expect(sectionTitles()).toEqual(HAMBURG_SECTIONS)
      expect(screen.queryByText(/geothermal/i)).not.toBeInTheDocument()
    })

    it('given a pending building check, when the heat supply answer arrives, then both Berlin sections are loading until the one answer fills them', async () => {
      const answer = deferred<Outcome>()
      buildingCheckMock.mockReturnValue(answer.promise)

      renderPanel()

      expect(await within(panel()).findByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(within(sectionNamed(HEAT_PUMP_NAME)).getByText(LOADING_TEXT)).toBeInTheDocument()
      expect(within(sectionNamed(GEOTHERMAL_NAME)).getByText(LOADING_TEXT)).toBeInTheDocument()

      answer.resolve({ kind: 'answer', response: berlinBuildingCheckResponse })
      expect(await screen.findByText(GEOTHERMAL_VALUE, { exact: false })).toBeInTheDocument()
      expect(screen.getByText(BERLIN_BUILDINGS)).toBeInTheDocument()
      expect(screen.queryByText(LOADING_TEXT)).not.toBeInTheDocument()
    })

    it('given a failed building check, when the panel is shown, then each Berlin section shows its own error and the heat supply result stays', async () => {
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      expect(await within(sectionNamed(GEOTHERMAL_NAME)).findByText(GEOTHERMAL_FAILED)).toBeInTheDocument()
      expect(within(sectionNamed(HEAT_PUMP_NAME)).getByText(HEAT_PUMP_FAILED)).toBeInTheDocument()
      expect(await within(panel()).findByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(screen.queryByText(FAILED_TEXT)).not.toBeInTheDocument()
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
    })

    it('given a failed heat supply lookup, when the panel is shown, then the geothermal permission is still shown', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      expect(await within(panel()).findByText(FAILED_TEXT)).toBeInTheDocument()
      expect(await within(sectionNamed(GEOTHERMAL_NAME)).findByText(GEOTHERMAL_VALUE, { exact: false })).toBeInTheDocument()
    })

    it('given a pending building check, when another address is chosen, then the old request is aborted and its late answer is ignored in every section', async () => {
      const [old, current] = [deferred<Outcome>(), deferred<Outcome>()]
      buildingCheckMock.mockReturnValueOnce(old.promise).mockReturnValueOnce(current.promise)
      const { rerender } = renderPanel(torstrasse1)

      rerender(<PanelWithTabs address={torstrasse11} />)

      expect(buildingCheckMock).toHaveBeenCalledTimes(2)
      expect(buildingCheckMock.mock.calls[0][1].aborted).toBe(true)
      expect(buildingCheckMock.mock.calls[1][0]).toEqual(torstrasse11)
      expect(buildingCheckMock.mock.calls[1][1].aborted).toBe(false)
      current.resolve({ kind: 'answer', response: berlinGeothermal(geothermalPermissionOf('NOT_PERMITTED')) })
      expect(await screen.findByText(NOT_PERMITTED_VALUE, { exact: false })).toBeInTheDocument()
      await act(async () => {
        old.resolve({ kind: 'answer', response: berlinBuildingCheckResponse })
        await old.promise
      })
      expect(screen.getByText(NOT_PERMITTED_VALUE, { exact: false })).toBeInTheDocument()
      expect(screen.queryByText(GEOTHERMAL_VALUE, { exact: false })).not.toBeInTheDocument()
    })

    it('given an answer for Berlin, when a Hamburg address is chosen (AC7), then the geothermal section disappears', async () => {
      const { rerender } = renderPanel(torstrasse1)
      await screen.findByText(GEOTHERMAL_VALUE, { exact: false })
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: bothPotentialsResponse })

      rerender(<PanelWithTabs address={jungfernstieg1} />)

      expect(await screen.findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
      expect(sectionTitles()).toEqual(withSources(HAMBURG_SECTIONS, ['heat']))
    })

    it('given German (AC9), when the building check fails, then each Berlin section shows its own German error', async () => {
      await act(async () => {
        await i18n.changeLanguage('de')
      })
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })

      try {
        renderPanel()

        expect(
          await within(sectionNamed('Erdwärme')).findByText(
            'Die Angaben zur Erdwärme konnten nicht geladen werden. Bitte später noch einmal versuchen.',
          ),
        ).toBeInTheDocument()
        expect(
          within(sectionNamed('Wärmepumpe')).getByText(
            'Die Angaben zu Wärmepumpen konnten nicht geladen werden. Bitte später noch einmal versuchen.',
          ),
        ).toBeInTheDocument()
      } finally {
        await act(async () => {
          await i18n.changeLanguage('en')
        })
      }
    })
  })

  // The criteria numbers below are those of #109.
  describe('#109: heat pump hint', () => {
    const LEVEL = 'Possible, but usually more complex'
    const REASON =
      'For apartment buildings built before 1979 or in various years, a heat pump is possible, but usually needs ' +
      'more planning. Have the individual case checked.'
    const EXISTING_NETWORK = 'A connection to the existing heat network may also be an alternative.'
    const PLANNED_NETWORK = 'A connection to the planned heat network may also be an alternative.'
    const OWN_RULES =
      'MyHeatPlan derives this assessment from building type and construction period with its own rules. ' +
      'Single buildings in the block may differ.'
    const PLANNED_LEAD = 'A new heat network is planned. Connection expected between 2030 and 2035.'
    const ANY_HINT_TEXT = /assessment|heat network may also be an alternative/i

    const decentralisedResponse: HeatSupplyAreaLookupResponse = {
      result: 'INSIDE',
      boundary: false,
      areas: [{ ...berlinDecentralisedNearbyArea, relation: 'CONTAINS' }],
    }
    const newHousesResponse = berlinBuildings(
      buildingTypeOf('DETACHED_HOUSE'),
      buildingAgeOf('SINCE_2020'),
      noGeothermalPermission,
      { level: 'GOOD_CONDITIONS', reason: 'HOUSES_FROM_1979' },
    )

    /** The details below the level: the reason, the network and the own rules. */
    function hintDetails(): string | undefined {
      return shownTextsOf(screen.getByRole('region', { name: HEAT_PUMP_NAME })).details
    }

    async function findHint(level = LEVEL): Promise<void> {
      expect(await screen.findByText(level)).toBeVisible()
    }

    beforeEach(() => {
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })
    })

    it.each<{ name: string; response: HeatSupplyAreaLookupResponse; lead: string; sentences: string[] }>([
      { name: 'an existing network', response: berlinInsideResponse, lead: BERLIN_EXISTING, sentences: [EXISTING_NETWORK] },
      { name: 'a planned network', response: berlinPlannedResponse, lead: PLANNED_LEAD, sentences: [PLANNED_NETWORK] },
      { name: 'no network', response: decentralisedResponse, lead: DECENTRALISED, sentences: [] },
      { name: 'no information', response: noInformationResponse, lead: NO_INFORMATION_TEXT, sentences: [] },
    ])('given a heat plan with $name (AC7), when the panel is shown, then the level is the same and only the sentence about the network in the details differs', async ({ response, lead, sentences }) => {
      answerWith(response)

      renderPanel()

      expect(await within(panel()).findByText(lead)).toBeInTheDocument()
      await findHint()
      expect(hintDetails()).toBe([REASON, ...sentences, OWN_RULES].join(' '))
    })

    it('given a pending heat supply lookup (AC7), when its answer arrives, then the sentence about the network is added to the hint', async () => {
      const answer = deferred<LookupOutcome>()
      lookUpMock.mockReturnValue(answer.promise)
      renderPanel()
      await findHint()
      expect(within(panel()).getByText(LOADING_TEXT)).toBeInTheDocument()
      expect(hintDetails()).toBe([REASON, OWN_RULES].join(' '))

      answer.resolve({ kind: 'answer', response: berlinInsideResponse })

      expect(await screen.findByText(EXISTING_NETWORK)).toBeInTheDocument()
      expect(hintDetails()).toBe([REASON, EXISTING_NETWORK, OWN_RULES].join(' '))
    })

    it('given a failed heat supply lookup (AC7), when the panel is shown, then the hint is shown without a sentence about the network', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      expect(await within(panel()).findByText(FAILED_TEXT)).toBeInTheDocument()
      await findHint()
      expect(hintDetails()).toBe([REASON, OWN_RULES].join(' '))
    })

    it('given a failed building check, when the panel is shown, then there is no hint and the heat supply result stays', async () => {
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })

      renderPanel()

      await screen.findByText(HEAT_PUMP_FAILED)
      expect(await within(panel()).findByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(screen.queryByText(ANY_HINT_TEXT)).not.toBeInTheDocument()
    })

    it('given two addresses one after the other, when the hint is shown for each, then each address sends one request per lookup', async () => {
      const { rerender } = renderPanel(torstrasse1)
      expect(await screen.findByText(EXISTING_NETWORK)).toBeInTheDocument()
      expect(lookUpMock).toHaveBeenCalledTimes(1)
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)

      rerender(<PanelWithTabs address={torstrasse11} />)

      expect(await screen.findByText(EXISTING_NETWORK)).toBeInTheDocument()
      expect(lookUpMock.mock.calls.map(([location]) => location)).toEqual([torstrasse1.location, torstrasse11.location])
      expect(buildingCheckMock.mock.calls.map(([address]) => address)).toEqual([torstrasse1, torstrasse11])
    })

    it('given a shown hint, when another address is chosen, then the old hint and the old network disappear at once and only new answers are shown', async () => {
      const { rerender } = renderPanel(torstrasse1)
      expect(await screen.findByText(EXISTING_NETWORK)).toBeInTheDocument()
      const heatSupply = deferred<LookupOutcome>()
      const buildings = deferred<PostOutcome<BuildingCheckLookupResponse>>()
      lookUpMock.mockReturnValue(heatSupply.promise)
      buildingCheckMock.mockReturnValue(buildings.promise)

      rerender(<PanelWithTabs address={torstrasse11} />)

      expect(screen.queryByText(ANY_HINT_TEXT)).not.toBeInTheDocument()
      const newReason =
        'For single-family and terraced houses built from 1979 on, a heat pump is usually a realistic option.'
      buildings.resolve({ kind: 'answer', response: newHousesResponse })
      await findHint('Good conditions')
      expect(hintDetails()).toBe([newReason, OWN_RULES].join(' '))
      heatSupply.resolve({ kind: 'answer', response: berlinPlannedResponse })
      expect(await screen.findByText(PLANNED_NETWORK)).toBeInTheDocument()
      expect(hintDetails()).toBe([newReason, PLANNED_NETWORK, OWN_RULES].join(' '))
    })

    it('given a shown hint, when a Hamburg address with a heat network is chosen (AC8), then no hint is shown', async () => {
      const { rerender } = renderPanel(torstrasse1)
      await findHint()
      answerWith(hamburgInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: bothPotentialsResponse })

      rerender(<PanelWithTabs address={jungfernstieg1} />)

      expect(await screen.findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
      expect(await within(panel()).findByText(HAMBURG_EXISTING)).toBeInTheDocument()
      expect(screen.queryByText(ANY_HINT_TEXT)).not.toBeInTheDocument()
    })
  })

  // The criteria numbers below are those of #141.
  describe('#141: solar section', () => {
    const SOLAR_VALUE = 'Up to 12 kWp possible'
    const NO_SUITABLE_ROOF = 'The data show no suitable roof area for this building.'
    const SOLAR_FAILED = 'The information on the solar potential could not be loaded. Please try again later.'

    type Outcome = PostOutcome<BuildingCheckLookupResponse>

    function solarSection(): HTMLElement {
      return screen.getByRole('region', { name: SOLAR_NAME })
    }

    beforeEach(() => {
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })
    })

    it('given a Berlin address (AC1 and AC7), when the panel is shown, then the solar section is the last one before the sources and one request fills all sections', async () => {
      renderPanel()

      expect(await screen.findByText(SOLAR_VALUE)).toBeInTheDocument()
      await openTab(PHOTOVOLTAICS)
      expect(solarSection()).toContainElement(screen.getByText(SOLAR_VALUE))
      expect(screen.getByText(BERLIN_BUILDINGS)).toBeInTheDocument()
      expect(sectionTitles()).toEqual(withSources(BERLIN_SECTIONS))
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
      expect(buildingCheckMock).toHaveBeenCalledWith(torstrasse1, expect.any(AbortSignal))
    })

    it('given a pending building check, when it fails, then the solar section changes from loading to its own error and the heat supply result stays', async () => {
      const answer = deferred<Outcome>()
      buildingCheckMock.mockReturnValue(answer.promise)
      renderPanel()
      expect(await within(panel()).findByText(BERLIN_EXISTING)).toBeInTheDocument()
      await openTab(PHOTOVOLTAICS)
      expect(within(solarSection()).getByText(LOADING_TEXT)).toBeInTheDocument()

      answer.resolve({ kind: 'failed' })

      expect(await within(solarSection()).findByText(SOLAR_FAILED)).toBeInTheDocument()
      await openTab(HEAT)
      expect(within(panel()).getByText(BERLIN_EXISTING)).toBeInTheDocument()
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
    })

    it('given an answer for one address, when another Berlin address is chosen, then its solar potential replaces the old one after one more request', async () => {
      const { rerender } = renderPanel(torstrasse1)
      await screen.findByText(SOLAR_VALUE)
      await openTab(PHOTOVOLTAICS)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinSolar(noSuitableRoof) })

      rerender(<PanelWithTabs address={torstrasse11} />)

      expect(await within(solarSection()).findByText(NO_SUITABLE_ROOF)).toBeInTheDocument()
      expect(screen.queryByText(SOLAR_VALUE)).not.toBeInTheDocument()
      expect(buildingCheckMock).toHaveBeenCalledTimes(2)
    })
  })

  // The criteria numbers below are those of #147.
  describe('#147: solar section of Hamburg', () => {
    const SOLAR_FAILED = 'The information on the solar potential could not be loaded. Please try again later.'
    const NOTE_TEXT = /does not match the possible power/

    function solarSection(): HTMLElement {
      return screen.getByRole('region', { name: SOLAR_NAME })
    }

    beforeEach(() => {
      answerWith(hamburgInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: hamburgSolar(hamburgSolarWithNote) })
    })

    it('given a Hamburg address (AC1), when the panel is shown, then the solar section follows the heat pump section as the last one before the sources and one request fills both', async () => {
      renderPanel(jungfernstieg1)

      expect(await screen.findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
      await openTab(PHOTOVOLTAICS)
      expect(within(solarSection()).getByText('Up to 12.5 kWp possible')).toBeInTheDocument()
      expect(
        within(solarSection()).getByRole('link', {
            name: 'Continue in the solar calculator of the city of Hamburg',
            hidden: true,
          }),
      ).toBeInTheDocument()
      expect(sectionTitles()).toEqual(withSources(HAMBURG_SECTIONS))
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
      expect(buildingCheckMock).toHaveBeenCalledWith(jungfernstieg1, expect.any(AbortSignal))
    })

    it('given a failed building check, when the panel is shown, then the solar section shows its own error', async () => {
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })

      renderPanel(jungfernstieg1)

      expect(await screen.findByText(SOLAR_FAILED)).toBeInTheDocument()
      await openTab(PHOTOVOLTAICS)
      expect(solarSection()).toContainElement(screen.getByText(SOLAR_FAILED))
      await openTab(HEAT)
      expect(await within(panel()).findByText(HAMBURG_EXISTING)).toBeInTheDocument()
    })

    it('given opened details with a note (AC4, #170), when another address with the same note is chosen, then they are closed again after one more request', async () => {
      const user = userEvent.setup()
      const { rerender } = renderPanel(jungfernstieg1)
      await openTab(PHOTOVOLTAICS)
      await user.click(await screen.findByText('Up to 12.5 kWp possible'))
      expect(screen.getByText(NOTE_TEXT)).toBeVisible()

      rerender(<PanelWithTabs address={jungfernstieg7} />)

      expect(await screen.findByText('Up to 12.5 kWp possible')).toBeVisible()
      expect(screen.getByText(NOTE_TEXT)).not.toBeVisible()
      expect(buildingCheckMock).toHaveBeenCalledTimes(2)
    })

    it('given opened details with a note, when a Berlin address is chosen, then nothing of the note is left', async () => {
      const user = userEvent.setup()
      const { rerender } = renderPanel(jungfernstieg1)
      await openTab(PHOTOVOLTAICS)
      await user.click(await screen.findByText('Up to 12.5 kWp possible'))
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })

      rerender(<PanelWithTabs address={torstrasse1} />)

      expect(await within(solarSection()).findByText('Up to 12 kWp possible')).toBeInTheDocument()
      expect(screen.queryByText(NOTE_TEXT)).not.toBeInTheDocument()
    })
  })

  // The criteria numbers below are those of US-307.
  describe('#142: ground-source yield', () => {
    const YIELD_TITLE = 'Heat from the ground'
    const YIELD_VALUE = 'Over 30 to 35 watts per metre of borehole'
    const ANY_YIELD_TEXT = /heat from the ground|watts? per metre|Geothermisches Potenzial/i

    function geothermalSection(): HTMLElement {
      return screen.getByRole('region', { name: GEOTHERMAL_NAME })
    }

    beforeEach(() => {
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })
    })

    it('given a Berlin address with a permission and a yield (AC1), when the panel is shown, then the yield is part of the geothermal section, no section is added and one request is sent', async () => {
      renderPanel()

      expect(await within(geothermalSection()).findByText(YIELD_VALUE)).toBeInTheDocument()
      expect(within(geothermalSection()).getByRole('heading', { level: 3, name: YIELD_TITLE, hidden: true })).toBeInTheDocument()
      expect(sectionTitles()).toEqual(withSources(BERLIN_SECTIONS))
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
      expect(buildingCheckMock).toHaveBeenCalledWith(torstrasse1, expect.any(AbortSignal))
    })

    it('given a shown yield, when an address without permission is chosen (AC2), then the yield disappears although the API returns one', async () => {
      const { rerender } = renderPanel(torstrasse1)
      await screen.findByText(YIELD_VALUE)
      buildingCheckMock.mockResolvedValue({
        kind: 'answer',
        response: berlinGeothermal(geothermalPermissionOf('NOT_PERMITTED'), groundSourceYieldOf('FROM_30_TO_35')),
      })

      rerender(<PanelWithTabs address={torstrasse11} />)

      expect(
        await within(geothermalSection()).findByText('Air-source heat pumps are not affected by this.', { exact: false }),
      ).toBeInTheDocument()
      expect(screen.queryByText(ANY_YIELD_TEXT)).not.toBeInTheDocument()
      expect(buildingCheckMock).toHaveBeenCalledTimes(2)
    })

    it('given a shown yield, when a Hamburg address is chosen, then nothing of the yield is shown', async () => {
      const { rerender } = renderPanel(torstrasse1)
      await screen.findByText(YIELD_VALUE)
      answerWith(hamburgInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: bothPotentialsResponse })

      rerender(<PanelWithTabs address={jungfernstieg1} />)

      expect(await screen.findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
      expect(screen.queryByText(ANY_YIELD_TEXT)).not.toBeInTheDocument()
    })
  })

  // The criteria numbers below are those of #111.
  describe('#111: heating mix section', () => {
    const FOSSIL = '62 % Natural gas, oil or coal'
    const HEATING_MIX_FAILED = 'The information on heating today could not be loaded. Please try again later.'

    function heatingMixSection(): HTMLElement {
      return screen.getByRole('region', { name: HEATING_MIX_NAME })
    }

    beforeEach(() => {
      answerWith(hamburgInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: mixedHeatingResponse })
    })

    it('given a Hamburg address (AC1), when the panel is shown, then the heating mix stands between heat supply and heat pumps and one request fills both sections', async () => {
      renderPanel(jungfernstieg1)

      expect(await screen.findByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
      expect(sectionTitles()).toEqual(withSources(HAMBURG_SECTIONS, ['heat']))
      expect(within(heatingMixSection()).getByText(FOSSIL)).toBeInTheDocument()
      expect(within(heatingMixSection()).queryByText(HAMBURG_HEAT_PUMP_VALUE)).not.toBeInTheDocument()
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
      expect(buildingCheckMock).toHaveBeenCalledWith(jungfernstieg1, expect.any(AbortSignal))
    })

    it('given a Berlin address (AC4), when the panel is shown, then there is no heating mix section', async () => {
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })

      renderPanel(torstrasse1)

      expect(await screen.findByText(BERLIN_BUILDINGS)).toBeInTheDocument()
      expect(screen.queryByRole('region', { name: HEATING_MIX_NAME })).not.toBeInTheDocument()
    })

    it('given a shown heating mix, when a Berlin address is chosen (AC4), then the section disappears', async () => {
      const { rerender } = renderPanel(jungfernstieg1)
      expect(await within(heatingMixSection()).findByText(FOSSIL)).toBeInTheDocument()
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })

      rerender(<PanelWithTabs address={torstrasse1} />)

      expect(await screen.findByText(BERLIN_BUILDINGS)).toBeInTheDocument()
      expect(screen.queryByRole('region', { name: HEATING_MIX_NAME })).not.toBeInTheDocument()
      expect(screen.queryByText(FOSSIL)).not.toBeInTheDocument()
    })

    it('given a failed heat supply lookup, when the panel is shown, then the heating mix is still shown', async () => {
      lookUpMock.mockResolvedValue({ kind: 'failed' })

      renderPanel(jungfernstieg1)

      expect(await within(panel()).findByText(FAILED_TEXT)).toBeInTheDocument()
      expect(await within(heatingMixSection()).findByText(FOSSIL)).toBeInTheDocument()
    })

    it('given a failed building check, when the panel is shown, then each Hamburg section shows its own error and the heat supply result stays', async () => {
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })

      renderPanel(jungfernstieg1)

      expect(await screen.findByText(HEAT_PUMP_FAILED)).toBeInTheDocument()
      expect(within(heatingMixSection()).getByText(HEATING_MIX_FAILED)).toBeInTheDocument()
      expect(await within(panel()).findByText(HAMBURG_EXISTING)).toBeInTheDocument()
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
    })

    it('given a heating mix and then a failure, when the panel is shown, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      const { unmount } = renderPanel(jungfernstieg1)
      await screen.findByText(FOSSIL)
      unmount()
      buildingCheckMock.mockResolvedValue({ kind: 'failed' })
      renderPanel(jungfernstieg1)
      await screen.findByText(HEATING_MIX_FAILED)

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
    })
  })

  describe('#170: structure of the result', () => {
    const CITIES = [
      {
        city: 'Berlin',
        address: torstrasse1,
        heatSupply: berlinInsideResponse,
        response: berlinBuildingCheckResponse,
        sections: BERLIN_SECTIONS,
        icons: ['heatSupply', 'heatPump', 'geothermal', 'solar'],
      },
      {
        city: 'Hamburg',
        address: jungfernstieg1,
        heatSupply: hamburgInsideResponse,
        response: hamburgPotentials(
          potentialOf(64),
          potentialOf(100),
          heatingMixOf({ fossilPercent: 62, unknownPercent: 38 }),
          hamburgSolarWithNote,
        ),
        sections: HAMBURG_SECTIONS,
        icons: ['heatSupply', 'heatingToday', 'heatPump', 'solar'],
      },
    ] as const

    async function renderCity({ address, heatSupply, response }: (typeof CITIES)[number]) {
      answerWith(heatSupply)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response })
      const rendered = renderPanel(address)
      await screen.findByRole('article')
      await screen.findAllByText(/^(Sources|Quellen)$/)
      return rendered
    }

    it.each(CITIES)('given a $city address, when the result is shown, then every section has its icon, the sources are the last part of each tab and no heading is hidden in a row', async (city) => {
      const { container } = await renderCity(city)

      expect(sectionTitles()).toEqual(withSources(city.sections))
      const icons = [...container.querySelectorAll('h2 > .section-icon')]
      expect(icons.map((icon) => icon.getAttribute('data-icon'))).toEqual(city.icons)
      expect(container.querySelectorAll('details h2')).toHaveLength(0)
    })

    it.each(CITIES)('given a $city address, when the result is shown, then the heat supply is open and every other section starts closed', async (city) => {
      const { container } = await renderCity(city)

      expect(panel().querySelector('details')).toBeNull()
      const rows = [...container.querySelectorAll('details')]
      expect(rows).toHaveLength(3)
      expect(rows.filter((row) => row.open)).toEqual([])
    })

    it.each(CITIES)('given a $city address (NFR-006, NFR-011), when the result is shown, then the credits of each tab are visible and only in its sources', async (city) => {
      await renderCity(city)

      for (const tab of [HEAT, PHOTOVOLTAICS]) {
        await openTab(tab)
        const notes = [...panelOfTab(tab).querySelectorAll('.source-note')]
        expect(notes.length).toBeGreaterThan(0)
        const sources = screen.getByRole('region', { name: SOURCES_NAME })
        for (const note of notes) {
          expect(sources).toContainElement(note as HTMLElement)
          expect(note).toBeVisible()
        }
      }
    })

    it.each(CITIES)('given a $city address, when the result is shown, then the sections leave the general note about orientation to the card', async (city) => {
      const { container } = await renderCity(city)
      expect(container).not.toHaveTextContent(/orientation|advice/i)

      await act(async () => {
        await i18n.changeLanguage('de')
      })
      try {
        expect(container).toHaveTextContent('Wärmeversorgung')
        expect(container).not.toHaveTextContent(/Orientierung|Beratung/)
      } finally {
        await act(async () => {
          await i18n.changeLanguage('en')
        })
      }
    })

    it('given opened rows, when another address with the same answer is chosen, then all rows are closed again', async () => {
      const user = userEvent.setup()
      const { container, rerender } = await renderCity(CITIES[0])
      const openRows = () => [...container.querySelectorAll('details')].filter((row) => row.open)
      for (const summary of container.querySelectorAll('summary')) {
        await user.click(summary)
      }
      expect(openRows()).toHaveLength(3)

      rerender(<PanelWithTabs address={torstrasse11} />)

      await screen.findByRole('region', { name: SOURCES_NAME })
      expect(container.querySelectorAll('details')).toHaveLength(3)
      expect(openRows()).toEqual([])
    })

    it.each([
      { state: 'pending', outcome: undefined },
      { state: 'failed', outcome: { kind: 'failed' } as const },
    ])('given a $state building check, when the heat supply is shown, then there are no sources', async ({ outcome }) => {
      buildingCheckMock.mockReturnValue(
        outcome ? Promise.resolve(outcome) : deferred<PostOutcome<BuildingCheckLookupResponse>>().promise,
      )

      await renderAreas(berlinInsideResponse)

      expect(sectionTitles()).toEqual(BERLIN_SECTIONS)
    })
  })

  describe('#187: main heading of the result', () => {
    /** The only main heading; fails if there is none or more than one. */
    function mainHeading(): HTMLElement {
      return screen.getByRole('heading', { level: 1 })
    }

    it.each([
      {
        state: 'loading',
        heatSupply: deferred<LookupOutcome>().promise,
        buildingCheck: deferred<PostOutcome<BuildingCheckLookupResponse>>().promise,
        shownText: LOADING_TEXT,
      },
      {
        state: 'failed',
        heatSupply: Promise.resolve({ kind: 'failed' } as const),
        buildingCheck: Promise.resolve({ kind: 'failed' } as const),
        shownText: FAILED_TEXT,
      },
      {
        state: 'answer',
        heatSupply: Promise.resolve({ kind: 'answer', response: berlinInsideResponse } as const),
        buildingCheck: Promise.resolve({ kind: 'answer', response: berlinBuildingCheckResponse } as const),
        shownText: BERLIN_EXISTING,
      },
    ])('given the state $state (AC1, AC2), when the result is shown, then a visually hidden main heading directly before the tabs and the scrolling area names the address', async ({ heatSupply, buildingCheck, shownText }) => {
      lookUpMock.mockReturnValue(heatSupply)
      buildingCheckMock.mockReturnValue(buildingCheck)

      renderPanel()

      expect(await within(panel()).findByText(shownText)).toBeInTheDocument()
      const heading = mainHeading()
      expect(heading).toHaveTextContent(/^Result for Torstraße 1, 10119 Berlin$/)
      expect(heading).toHaveClass('visually-hidden')
      const tabList = screen.getByRole('tablist')
      expect(heading.nextElementSibling).toBe(tabList)
      const scrollingArea = document.querySelector<HTMLElement>('.result-panel')
      expect(tabList.nextElementSibling).toBe(scrollingArea)
      expect(scrollingArea).toContainElement(screen.getAllByRole('region')[0])
    })

    it('given a shown result (AC1), when another address is chosen, then the main heading names the new address', async () => {
      answerWith(berlinInsideResponse)
      const { rerender } = renderPanel()
      await screen.findByRole('article')
      expect(mainHeading()).toHaveTextContent(/^Result for Torstraße 1, 10119 Berlin$/)

      rerender(<PanelWithTabs address={jungfernstieg1} />)

      expect(mainHeading()).toHaveTextContent(/^Result for Jungfernstieg 1, 20095 Hamburg$/)
      await screen.findByRole('article')
    })

    it('given German (AC1), when the result is shown, then the main heading is German', async () => {
      await act(async () => {
        await i18n.changeLanguage('de')
      })
      answerWith(berlinInsideResponse)

      try {
        renderPanel()
        await screen.findByRole('article')

        expect(mainHeading()).toHaveTextContent(/^Ergebnis für Torstraße 1, 10119 Berlin$/)
      } finally {
        await act(async () => {
          await i18n.changeLanguage('en')
        })
      }
    })
  })

  describe('#196: tabs "Heat" and "Photovoltaics"', () => {
    const SOLAR_BERLIN = 'Up to 12 kWp possible'
    const SOLAR_HAMBURG = 'Up to 12.5 kWp possible'
    const SOLAR_FAILED = 'The information on the solar potential could not be loaded. Please try again later.'

    const CITIES = [
      {
        city: 'Berlin',
        address: torstrasse1,
        heatSupply: berlinInsideResponse,
        response: berlinBuildingCheckResponse,
        sections: BERLIN_SECTIONS,
        credits: {
          heat: [
            `Heat pump: ${BERLIN_ATTRIBUTION}`,
            `Geothermal energy: ${GEOTHERMAL_ATTRIBUTION}`,
            `Heat from the ground: ${GROUND_YIELD_ATTRIBUTION}`,
          ],
          photovoltaics: [`Solar power: ${SOLAR_ATTRIBUTION}`],
        },
      },
      {
        city: 'Hamburg',
        address: jungfernstieg1,
        heatSupply: hamburgInsideResponse,
        response: hamburgPotentials(
          potentialOf(64),
          potentialOf(100),
          heatingMixOf({ fossilPercent: 62, unknownPercent: 38 }),
          hamburgSolarWithNote,
        ),
        sections: HAMBURG_SECTIONS,
        credits: {
          heat: [`Heating today: ${HEATING_MIX_ATTRIBUTION}`, `Heat pump: ${HAMBURG_ATTRIBUTION}`],
          photovoltaics: [`Solar power: ${HAMBURG_SOLAR_ATTRIBUTION}`],
        },
      },
    ] as const

    /** The headings of the sections that a user can reach. */
    function shownTitles(): (string | null)[] {
      return screen.getAllByRole('heading', { level: 2 }).map((heading) => heading.textContent)
    }

    /** The shown sources, each up to its credit. */
    function expectCredits(credits: readonly string[]): void {
      const notes = [...screen.getByRole('region', { name: SOURCES_NAME }).querySelectorAll('.source-note')]
      expect(notes.map(plainText)).toEqual(credits.map((credit) => expect.stringContaining(credit)))
      for (const note of notes) {
        expect(note).toBeVisible()
      }
    }

    function expectSelectedTab(name: string): void {
      expect(screen.getByRole('tab', { selected: true })).toHaveAccessibleName(name)
    }

    it.each(CITIES)('AC1 to AC4: given a $city address, when each tab is selected, then it shows only its own sections and sources, starting with "Heat"', async ({ address, heatSupply, response, sections, credits }) => {
      answerWith(heatSupply)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response })
      renderPanel(address)
      await screen.findByRole('article')
      await screen.findByRole('region', { name: SOURCES_NAME })

      expectSelectedTab(HEAT)
      expect(shownTitles()).toEqual([...sections.heat, SOURCES_NAME])
      expectCredits(credits.heat)

      await openTab(PHOTOVOLTAICS)

      expectSelectedTab(PHOTOVOLTAICS)
      expect(shownTitles()).toEqual([...sections.photovoltaics, SOURCES_NAME])
      expectCredits(credits.photovoltaics)
    })

    it.each([
      {
        name: 'no value about solar power',
        response: berlinSolar(noSolarPotential),
        topics: ['heat'],
      },
      {
        name: 'only a value about solar power',
        response: berlinBuildings(noBuildingType, noBuildingAge, noGeothermalPermission, undefined, noSuitableRoof),
        topics: ['photovoltaics'],
      },
    ] as const)('AC4: given $name, when the result is shown, then the tab without values has no sources', async ({ response, topics }) => {
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response })

      await renderAreas(berlinInsideResponse)

      await waitFor(() => expect(sectionTitles()).toEqual(withSources(BERLIN_SECTIONS, topics)))
    })

    it('given pending lookups, when the tabs are changed and then both lookups fail, then each tab shows its own loading and error states', async () => {
      const heatSupply = deferred<LookupOutcome>()
      const buildingCheck = deferred<PostOutcome<BuildingCheckLookupResponse>>()
      lookUpMock.mockReturnValue(heatSupply.promise)
      buildingCheckMock.mockReturnValue(buildingCheck.promise)
      renderPanel()
      const loadingTexts = (name: string) => within(panelOfTab(name)).queryAllByText(LOADING_TEXT)

      expect(loadingTexts(HEAT)).toHaveLength(3)
      for (const text of loadingTexts(HEAT)) {
        expect(text).toBeVisible()
      }
      await openTab(PHOTOVOLTAICS)
      expect(loadingTexts(PHOTOVOLTAICS)).toHaveLength(1)
      expect(loadingTexts(PHOTOVOLTAICS)[0]).toBeVisible()

      heatSupply.resolve({ kind: 'failed' })
      buildingCheck.resolve({ kind: 'failed' })

      expect(await screen.findByText(SOLAR_FAILED)).toBeVisible()
      expect(screen.getByText(FAILED_TEXT)).not.toBeVisible()
      await openTab(HEAT)
      expect(screen.getByText(FAILED_TEXT)).toBeVisible()
      expect(screen.getByText(HEAT_PUMP_FAILED)).toBeVisible()
      expect(screen.getByText(SOLAR_FAILED)).not.toBeVisible()
    })

    it('given a shown result, when the tabs are changed, then no further request is sent', async () => {
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })
      await renderAreas(berlinInsideResponse)

      await openTab(PHOTOVOLTAICS)
      await openTab(HEAT)
      await openTab(PHOTOVOLTAICS)

      expect(await screen.findByText(SOLAR_BERLIN)).toBeVisible()
      expect(lookUpMock).toHaveBeenCalledTimes(1)
      expect(buildingCheckMock).toHaveBeenCalledTimes(1)
    })

    it.each([
      { place: 'the same city', address: torstrasse11, response: berlinSolar(solarPotentialOf(34, 200)), value: 'Up to 34 kWp possible' },
      { place: 'the other city', address: jungfernstieg1, response: hamburgSolar(hamburgSolarWithNote), value: SOLAR_HAMBURG },
    ])('AC5: given the selected tab "Photovoltaics", when an address in $place replaces the first one, then the tab stays selected and shows the new value', async ({ address, response, value }) => {
      answerWith(berlinInsideResponse)
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response: berlinBuildingCheckResponse })
      const { rerender } = renderPanel(torstrasse1)
      await openTab(PHOTOVOLTAICS)
      expect(await screen.findByText(SOLAR_BERLIN)).toBeVisible()
      buildingCheckMock.mockResolvedValue({ kind: 'answer', response })

      rerender(<PanelWithTabs address={address} />)

      expect(await screen.findByText(value)).toBeVisible()
      expectSelectedTab(PHOTOVOLTAICS)
      expect(screen.queryByText(SOLAR_BERLIN)).not.toBeInTheDocument()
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
