import { act, render, screen, within } from '@testing-library/react'
import userEvent, { type UserEvent } from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from 'vitest'
import type { BuildingCheckLookupRequest, FoundAddress } from './api/types.ts'
import App from './App.tsx'
import { i18n } from './i18n/i18n.ts'
import { HEAT_SUPPLY_SOURCE_ID } from './map/heatSupplyLayers.ts'
import { freeMapPadding } from './map/mapPadding.ts'
import { type MapTarget, targetCamera } from './map/mapTarget.ts'
import {
  candidatesResponse,
  foundNearby,
  jungfernstieg1,
  matchResponse,
  noneNearbyResponse,
  notFoundResponse,
  torstrasse1,
  torstrasse11,
} from './test/addressFixtures.ts'
import {
  BERLIN_ATTRIBUTION,
  berlinBuildingCheckResponse,
  bothPotentialsResponse,
  buildingSource,
  HAMBURG_ATTRIBUTION,
} from './test/buildingCheckFixtures.ts'
import { deferred } from './test/deferred.ts'
import { type FakeMap, fakeMaps, type FakePoint, resetFakeMaps } from './test/fakeMaplibre.ts'
import { type AreaProperties, areaFills, berlinTileArea, hamburgTileArea, HATCHED, solid } from './test/heatSupplyMap.ts'
import { berlinInsideResponse, hamburgInsideResponse } from './test/lookupFixtures.ts'
import { spyOnConsoleAndStorage } from './test/privacySpies.ts'
import { plainText, shownTextsOf } from './test/shownTexts.ts'
import { advanceTime, flushPromises, passDebounce } from './test/timers.ts'

const LOOKUP_URL = '/api/v1/heat-supply-areas/lookup'
const BUILDING_CHECK_URL = '/api/v1/building-check/lookup'
const HEAT_SUPPLY = 'Heat supply'
// The section of both cities; its content depends on the city.
const HEAT_PUMP = 'Heat pump'
const HAMBURG_HEAT_PUMP_VALUE = /64 % of the buildings/
const BERLIN_BUILDINGS = /mostly large apartment buildings, residential buildings mostly 1949 to 1978/
const BERLIN_LEAD = 'There is already a heat network in this area (district heating).'

vi.mock('maplibre-gl', () => import('./test/fakeMaplibre.ts'))

/** The answer of the building check, which depends on the city of the address. */
function buildingCheckAnswer(request: unknown) {
  const { city } = request as BuildingCheckLookupRequest
  return city === 'HAMBURG' ? bothPotentialsResponse : berlinBuildingCheckResponse
}

/** Neither the search field nor the map nor the results show an address. */
function expectNoAddress(): void {
  expect(screen.getByRole('combobox', { name: 'Address' })).toHaveValue('')
  expect(fakeMaps[0].markers).toEqual([])
  expect(screen.queryByRole('region', { name: HEAT_SUPPLY })).not.toBeInTheDocument()
  expect(screen.queryByRole('region', { name: HEAT_PUMP })).not.toBeInTheDocument()
}

describe('App', () => {
  beforeEach(() => {
    resetFakeMaps()
  })

  it('given the app, when it renders, then it shows a map container that fills the viewport', () => {
    render(<App />)

    const container = screen.getByTestId('map')
    expect(container).toBeInTheDocument()
    expect(container).toHaveStyle({
      position: 'fixed',
      top: '0px',
      right: '0px',
      bottom: '0px',
      left: '0px',
    })
  })

  it('given the app, when it renders, then the map container hosts a MapLibre map', () => {
    render(<App />)

    expect(fakeMaps).toHaveLength(1)
    expect(fakeMaps[0].options.container).toBe(screen.getByTestId('map'))
  })

  it('US-702 AC1, AC5: given the app, when it renders, then the address card shows the logo with the name exactly once', () => {
    const { container } = render(<App />)

    expect(container.querySelectorAll('.brand')).toHaveLength(1)
    expect(container.querySelector('.app-card')).toContainElement(screen.getByText('MyHeatPlan'))
  })
})

// The search is tested through the app at the network boundary: global fetch is replaced, no real
// network is used. Details of the search are covered in search/AddressSearch.test.tsx.
describe('App with the address search', () => {
  let user: UserEvent
  let fetchMock: Mock<typeof fetch>

  // Answers the search with the given body; a lookup after a selection (#74) gets a Berlin result.
  function answerWith(body: unknown): void {
    fetchMock.mockImplementation(async (url) => {
      const answer = String(url) === LOOKUP_URL ? berlinInsideResponse : body
      return new Response(JSON.stringify(answer), { status: 200, headers: { 'Content-Type': 'application/json' } })
    })
  }

  beforeEach(() => {
    resetFakeMaps()
    vi.useFakeTimers()
    user = userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })
    fetchMock = vi.fn<typeof fetch>()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(async () => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  it('given the start page, when the app renders, then it shows the address search next to the map container', () => {
    render(<App />)

    const search = screen.getByRole('combobox', { name: 'Address' })
    const map = screen.getByTestId('map')
    expect(map).toBeInTheDocument()
    expect(map).not.toContainElement(search)
  })

  it('given suggestions, when the user selects an address, then the app keeps it as the selected address', async () => {
    answerWith(candidatesResponse)
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Address' })

    await user.type(input, 'Torstr 1')
    await passDebounce()
    await user.click(screen.getByRole('option', { name: torstrasse11.formatted }))

    expect(input).toHaveValue(torstrasse11.formatted)
    expect(input).toHaveAttribute('aria-expanded', 'false')
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/addresses/search', expect.objectContaining({ method: 'POST' }))
  })

  it('given German as language, when an address is not found, then the label and the not-found text are German', async () => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })
    answerWith(notFoundResponse)
    const { container } = render(<App />)
    const input = screen.getByRole('combobox', { name: 'Adresse' })

    await user.type(input, 'Xyzweg 99')
    await passDebounce()

    expect(container.querySelector('[aria-live="polite"]')).toHaveTextContent(
      'Adresse nicht gefunden. MyHeatPlan deckt bisher nur Berlin und Hamburg ab.',
    )
  })
})

// The result panel is tested through the app at the network boundary: global fetch answers the
// address search by the typed text and the lookup by the posted location. Details of the panel are
// covered in result/ResultPanel.test.tsx.
describe('App with the result panel', () => {
  const SEARCH_URL = '/api/v1/addresses/search'

  let user: UserEvent
  let fetchMock: Mock<typeof fetch>

  function json(body: unknown): Response {
    return new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } })
  }

  function answerByRequest(url: string, body: unknown): Response {
    if (url === SEARCH_URL) {
      const { query } = body as { query: string }
      return json(query.includes('Jungfernstieg') ? matchResponse : candidatesResponse)
    }
    if (url === BUILDING_CHECK_URL) {
      return json(buildingCheckAnswer(body))
    }
    const { location } = body as { location: typeof jungfernstieg1.location }
    const inHamburg = JSON.stringify(location) === JSON.stringify(jungfernstieg1.location)
    return json(inHamburg ? hamburgInsideResponse : berlinInsideResponse)
  }

  function lookupCalls() {
    return fetchMock.mock.calls.filter(([url]) => url === LOOKUP_URL)
  }

  function buildingCheckRequests(): unknown[] {
    return fetchMock.mock.calls
      .filter(([url]) => url === BUILDING_CHECK_URL)
      .map(([, init]) => JSON.parse(String(init?.body)))
  }

  async function selectJungfernstieg1(input: HTMLElement): Promise<void> {
    await user.type(input, 'Jungfernstieg 1')
    await passDebounce()
    await user.keyboard('{Enter}')
    await flushPromises()
  }

  async function selectTorstrasse11(input: HTMLElement): Promise<void> {
    await user.type(input, 'Torstr 1')
    await passDebounce()
    await user.click(screen.getByRole('option', { name: torstrasse11.formatted }))
    await flushPromises()
  }

  beforeEach(() => {
    resetFakeMaps()
    vi.useFakeTimers()
    user = userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })
    fetchMock = vi.fn<typeof fetch>(async (url, init) => answerByRequest(String(url), JSON.parse(String(init?.body))))
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(async () => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  it('given the start page, when no address is selected, then no result panel is shown and no lookup is sent', () => {
    render(<App />)

    expect(screen.queryByRole('region', { name: HEAT_SUPPLY })).not.toBeInTheDocument()
    expect(lookupCalls()).toHaveLength(0)
  })

  it('given suggestions, when the user selects an address, then the result panel shows the lookup result for its location', async () => {
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Address' })

    await selectTorstrasse11(input)

    const panel = screen.getByRole('region', { name: HEAT_SUPPLY })
    expect(within(panel).getByText(BERLIN_LEAD)).toBeInTheDocument()
    expect(lookupCalls()).toHaveLength(1)
    const [, init] = lookupCalls()[0]
    expect(JSON.parse(String(init?.body))).toEqual({ location: torstrasse11.location })
  })

  it('given a shown result, when the user edits the search text, then the result panel disappears', async () => {
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Address' })
    await selectTorstrasse11(input)
    expect(screen.getByRole('region', { name: HEAT_SUPPLY })).toBeInTheDocument()

    await user.type(input, '{Backspace}')

    expect(screen.queryByRole('region', { name: HEAT_SUPPLY })).not.toBeInTheDocument()
  })

  it('#196 AC5: given the selected tab "Photovoltaics", when the user searches another address, then the tab is still selected and shows the values of the new address', async () => {
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Address' })
    await selectTorstrasse11(input)
    await user.click(screen.getByRole('tab', { name: 'Photovoltaics' }))
    expect(screen.getByText('Up to 12 kWp possible')).toBeVisible()

    await user.clear(input)
    await selectJungfernstieg1(input)

    expect(screen.getByRole('tab', { selected: true })).toHaveAccessibleName('Photovoltaics')
    const solar = screen.getByRole('region', { name: 'Solar power from the roof' })
    expect(within(solar).getByText(/The data have no information for this address/)).toBeVisible()
    expect(screen.queryByText('Up to 12 kWp possible')).not.toBeInTheDocument()
  })

  describe('and the introduction (US-704)', () => {
    const CLAIM = 'District heating or heat pump? The heat plan at a glance.'

    it('AC1: given the start page, when no address is selected, then the introduction with the only main heading is between search field and disclaimer', () => {
      const { container } = render(<App />)

      const heading = screen.getByRole('heading', { level: 1 })
      expect(heading).toHaveAccessibleName(CLAIM)
      const card = container.querySelector('.app-card')!
      const order = [...card.querySelectorAll('.brand, [role="combobox"], .introduction, .disclaimer')]
      expect(order).toEqual([
        container.querySelector('.brand'),
        screen.getByRole('combobox', { name: 'Address' }),
        heading.closest('.introduction'),
        container.querySelector('.disclaimer'),
      ])
    })

    it.each([
      { action: 'edits the address', removeAddress: () => user.type(screen.getByRole('combobox', { name: 'Address' }), '{Backspace}') },
      { action: 'selects the other heat plan', removeAddress: () => user.selectOptions(screen.getByRole('combobox', { name: 'Heat plan' }), 'Hamburg') },
    ])('AC3: given a selected address, when the user $action, then the introduction, hidden until then, is back and the claim replaces the result heading as the only main heading (#187 AC1, AC3)', async ({ removeAddress }) => {
      const { container } = render(<App />)
      await selectTorstrasse11(screen.getByRole('combobox', { name: 'Address' }))
      expect(container.querySelector('.introduction')).toBeNull()
      expect(screen.getByRole('heading', { level: 1 })).toHaveAccessibleName(`Result for ${torstrasse11.formatted}`)
      expect(screen.getByText('MyHeatPlan')).toBeInTheDocument()

      await removeAddress()

      expect(screen.getByRole('heading', { level: 1 })).toHaveAccessibleName(CLAIM)
      expect(screen.getByText('MyHeatPlan')).toBeInTheDocument()
    })
  })

  describe('and the map', () => {
    function loadMap(): void {
      act(() => fakeMaps[0].finishLoading())
    }

    const PLANNED = solid('#ef6c1a', 0.75)

    function planSelector(): HTMLElement {
      return screen.getByRole('combobox', { name: 'Heat plan' })
    }

    function shownYears(): (string | undefined)[] {
      return screen.getAllByRole<HTMLInputElement>('radio').map((radio) => radio.labels?.[0]?.textContent?.trim())
    }

    function cameraAt(target: MapTarget, hasResult: boolean) {
      return targetCamera(target, { width: window.innerWidth, height: window.innerHeight }, hasResult)
    }

    async function selectJungfernstieg1(): Promise<void> {
      const input = screen.getByRole('combobox', { name: 'Address' })
      await user.clear(input)
      await user.type(input, 'Jungfernstieg 1')
      await passDebounce()
      await user.click(screen.getByRole('option', { name: jungfernstieg1.formatted }))
      await flushPromises()
    }

    /** What fills an area on the map; the Berlin area has another category in every year. */
    function shownFills(area: AreaProperties = berlinTileArea) {
      const { layers } = fakeMaps[0]
      return areaFills(
        layers.filter((layer) => 'source' in layer && layer.source === HEAT_SUPPLY_SOURCE_ID),
        area,
      )
    }

    it('given the start page, when it is shown, then Berlin and 2040 are selected and the map shows the areas of Berlin', () => {
      render(<App />)
      loadMap()

      expect(planSelector()).toHaveDisplayValue('Berlin')
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
      expect(shownFills()).toEqual([PLANNED])
      expect(shownFills(hamburgTileArea)).toEqual([])
      expect(fakeMaps[0].camera).toEqual(cameraAt({ kind: 'plan', city: 'BERLIN' }, false))
      expect(fakeMaps[0].cameraMoves).toEqual([])
    })

    it('given Berlin and 2030, when the user selects the Hamburg plan, then only 2040 is offered and the map moves to the areas of Hamburg', async () => {
      render(<App />)
      loadMap()
      await user.click(screen.getByRole('radio', { name: '2030' }))

      await user.selectOptions(planSelector(), 'Hamburg')

      expect(planSelector()).toHaveDisplayValue('Hamburg')
      expect(shownYears()).toEqual(['2040'])
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
      expect(shownFills(hamburgTileArea)).toEqual([PLANNED])
      expect(shownFills()).toEqual([])
      expect(fakeMaps[0].camera).toEqual(cameraAt({ kind: 'plan', city: 'HAMBURG' }, false))
      expect(fakeMaps[0].cameraMoves).toHaveLength(1)
      expect(fakeMaps).toHaveLength(1)
    })

    it('given Hamburg and 2040, when the user selects the Berlin plan, then 2040 stays selected among the five years', async () => {
      render(<App />)
      loadMap()
      await user.selectOptions(planSelector(), 'Hamburg')

      await user.selectOptions(planSelector(), 'Berlin')

      expect(shownYears()).toEqual(['2025', '2030', '2035', '2040', '2045'])
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
      expect(fakeMaps[0].camera).toEqual(cameraAt({ kind: 'plan', city: 'BERLIN' }, false))
    })

    it('given Berlin and 2025, when the user selects a Hamburg address, then Hamburg and 2040 are selected and the map moves only to the address', async () => {
      render(<App />)
      loadMap()
      await user.click(screen.getByRole('radio', { name: '2025' }))

      await selectJungfernstieg1()

      expect(planSelector()).toHaveDisplayValue('Hamburg')
      expect(shownYears()).toEqual(['2040'])
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
      expect(shownFills(hamburgTileArea)).toEqual([PLANNED])
      expect(fakeMaps[0].markers.map((marker) => marker.coordinates)).toEqual([jungfernstieg1.location.coordinates])
      expect(fakeMaps[0].cameraMoves).toHaveLength(1)
      expect(fakeMaps[0].camera).toEqual(cameraAt({ kind: 'address', location: jungfernstieg1.location }, true))
    })

    it('#140 AC1, AC2: given a Berlin address and 2030, when the user selects the Hamburg plan, then address, marker and result disappear and the map moves to Hamburg with 2040', async () => {
      render(<App />)
      loadMap()
      await user.click(screen.getByRole('radio', { name: '2030' }))
      await selectTorstrasse11(screen.getByRole('combobox', { name: 'Address' }))
      expect(screen.getByText(BERLIN_LEAD)).toBeInTheDocument()
      expect(screen.getByRole('region', { name: HEAT_PUMP })).toBeInTheDocument()
      expect(fakeMaps[0].markers).toHaveLength(1)

      await user.selectOptions(planSelector(), 'Hamburg')

      expectNoAddress()
      expect(planSelector()).toHaveDisplayValue('Hamburg')
      expect(shownYears()).toEqual(['2040'])
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
      expect(fakeMaps[0].camera).toEqual(cameraAt({ kind: 'plan', city: 'HAMBURG' }, false))
      expect(fakeMaps[0].cameraMoves).toHaveLength(2)
      expect(lookupCalls()).toHaveLength(1)
    })

    it('#140 AC1, AC2: given a Hamburg address with its heat pump section, when the user selects the Berlin plan, then everything about the address disappears and 2040 stays', async () => {
      render(<App />)
      loadMap()
      await selectJungfernstieg1()
      expect(screen.getByRole('region', { name: HEAT_PUMP })).toBeInTheDocument()

      await user.selectOptions(planSelector(), 'Berlin')

      expectNoAddress()
      expect(planSelector()).toHaveDisplayValue('Berlin')
      expect(shownYears()).toEqual(['2025', '2030', '2035', '2040', '2045'])
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
      expect(fakeMaps[0].camera).toEqual(cameraAt({ kind: 'plan', city: 'BERLIN' }, false))
      expect(fakeMaps[0].cameraMoves).toHaveLength(2)
    })

    it('#140 AC5: given a running lookup, when the user selects the other plan, then the request is aborted and its late answer shows no result', async () => {
      const late = deferred<Response>()
      fetchMock.mockImplementation(async (url, init) =>
        url === LOOKUP_URL ? late.promise : answerByRequest(String(url), JSON.parse(String(init?.body))),
      )
      render(<App />)
      loadMap()
      await selectTorstrasse11(screen.getByRole('combobox', { name: 'Address' }))
      expect(lookupCalls()).toHaveLength(1)

      await user.selectOptions(planSelector(), 'Hamburg')

      expect(lookupCalls()[0][1]?.signal?.aborted).toBe(true)
      late.resolve(json(berlinInsideResponse))
      await flushPromises()
      expectNoAddress()
      expect(screen.queryByText(BERLIN_LEAD)).not.toBeInTheDocument()
      expect(lookupCalls()).toHaveLength(1)
    })

    it('#140: given an address removed by a plan change, when the user selects the same address again, then it is shown with its plan, marker and result', async () => {
      render(<App />)
      loadMap()
      const input = screen.getByRole('combobox', { name: 'Address' })
      await selectTorstrasse11(input)
      await user.selectOptions(planSelector(), 'Hamburg')
      expectNoAddress()

      await selectTorstrasse11(input)

      expect(input).toHaveValue(torstrasse11.formatted)
      expect(planSelector()).toHaveDisplayValue('Berlin')
      expect(fakeMaps[0].markers.map((marker) => marker.coordinates)).toEqual([torstrasse11.location.coordinates])
      expect(fakeMaps[0].camera).toEqual(cameraAt({ kind: 'address', location: torstrasse11.location }, true))
      expect(screen.getByText(BERLIN_LEAD)).toBeInTheDocument()
      expect(lookupCalls()).toHaveLength(2)
    })

    it('#140: given typed text without a selected address, when the user selects the other plan, then the text stays', async () => {
      render(<App />)
      loadMap()
      const input = screen.getByRole('combobox', { name: 'Address' })
      await user.type(input, 'Jungfernstieg')

      await user.selectOptions(planSelector(), 'Hamburg')

      expect(input).toHaveValue('Jungfernstieg')
    })

    it('#140: given a selected address with edited text, when the user selects the other plan, then the edited text stays', async () => {
      render(<App />)
      loadMap()
      const input = screen.getByRole('combobox', { name: 'Address' })
      await selectTorstrasse11(input)
      await user.type(input, '{Backspace}')

      await user.selectOptions(planSelector(), 'Hamburg')

      expect(input).toHaveValue(torstrasse11.formatted.slice(0, -1))
    })

    it('given a Hamburg address, when the user edits the search text, then heat plan, year and view stay', async () => {
      render(<App />)
      loadMap()
      await selectJungfernstieg1()
      const { camera } = fakeMaps[0]

      await user.type(screen.getByRole('combobox', { name: 'Address' }), '{Backspace}')

      expect(fakeMaps[0].markers).toEqual([])
      expect(planSelector()).toHaveDisplayValue('Hamburg')
      expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
      expect(fakeMaps[0].camera).toEqual(camera)
      expect(fakeMaps[0].cameraMoves).toHaveLength(1)
    })

    it('given the start page, when the user selects 2025, then the same map shows the categories of 2025', async () => {
      render(<App />)
      loadMap()

      await user.click(screen.getByRole('radio', { name: '2025' }))

      expect(screen.getByRole('radio', { name: '2025' })).toBeChecked()
      expect(shownFills()).toEqual([HATCHED])
      expect(fakeMaps).toHaveLength(1)
    })

    it('given suggestions, when the user selects an address, then the map marks its location until the text is edited', async () => {
      render(<App />)
      loadMap()
      const input = screen.getByRole('combobox', { name: 'Address' })

      await selectTorstrasse11(input)

      expect(fakeMaps[0].markers.map((marker) => marker.coordinates)).toEqual([torstrasse11.location.coordinates])
      expect(fakeMaps[0].cameraMoves).toHaveLength(1)

      await user.type(input, '{Backspace}')

      expect(fakeMaps[0].markers).toEqual([])
      expect(fakeMaps[0].cameraMoves).toHaveLength(1)
    })

    it('#140 AC3: given a selected year, when an address is selected and the year changes again, then address, marker and result stay', async () => {
      render(<App />)
      loadMap()
      await user.click(screen.getByRole('radio', { name: '2030' }))

      const input = screen.getByRole('combobox', { name: 'Address' })
      await selectTorstrasse11(input)

      expect(planSelector()).toHaveDisplayValue('Berlin')
      expect(screen.getByRole('radio', { name: '2030' })).toBeChecked()
      expect(screen.getByText(BERLIN_LEAD)).toBeInTheDocument()

      await user.click(screen.getByRole('radio', { name: '2035' }))

      expect(screen.getByRole('radio', { name: '2035' })).toBeChecked()
      expect(input).toHaveValue(torstrasse11.formatted)
      expect(fakeMaps[0].markers.map((marker) => marker.coordinates)).toEqual([torstrasse11.location.coordinates])
      expect(screen.getByText(BERLIN_LEAD)).toBeInTheDocument()
      expect(lookupCalls()).toHaveLength(1)
    })
  })

  it('given German as language, when a Berlin and then a Hamburg address are selected, then the complete summary of each is German', async () => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Adresse' })

    await selectTorstrasse11(input)

    const berlinPanel = screen.getByRole('region', { name: 'Wärmeversorgung' })
    expect(
      within(berlinPanel).getByText('In diesem Gebiet gibt es bereits ein Wärmenetz (Fernwärme).'),
    ).toBeInTheDocument()
    expect(
      within(berlinPanel).getByText(
        'Laut Wärmeplan gilt das von 2025 bis 2045. Ob das Gebäude angeschlossen ist, sagt der Wärmeplan nicht.',
      ),
    ).toBeInTheDocument()
    expect(within(berlinPanel).getByRole('article')).toHaveAccessibleName('Gebiet dieser Adresse')

    await user.clear(input)
    await user.type(input, 'Jungfernstieg 1')
    await passDebounce()
    await user.keyboard('{Enter}')
    await flushPromises()

    const hamburgPanel = screen.getByRole('region', { name: 'Wärmeversorgung' })
    expect(
      within(hamburgPanel).getByText(
        'In diesem Gebiet gibt es bereits ein Wärmenetz (Fernwärme, Nahwärme oder kalte Nahwärme).',
      ),
    ).toBeInTheDocument()
    expect(
      within(hamburgPanel).getByText(
        'Ob das Gebäude angeschlossen ist, sagt der Wärmeplan nicht. ' +
          'Der Hamburger Wärmeplan beschreibt nur das Zieljahr 2040. Für andere Jahre macht er keine Aussage.',
      ),
    ).toBeInTheDocument()
  })

  it('#105 AC7: given German as language, when a Hamburg address is selected, then the complete heat pump section is German', async () => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })
    render(<App />)
    await user.type(screen.getByRole('combobox', { name: 'Adresse' }), 'Jungfernstieg 1')
    await passDebounce()
    await user.keyboard('{Enter}')
    await flushPromises()

    expect(shownTextsOf(screen.getByRole('region', { name: 'Wärmepumpe' }))).toEqual({
      visible:
        'Luft: 100 % der Gebäude Erdwärme: 64 % der Gebäude ' +
        'So viele Gebäude im Gebiet könnten theoretisch damit beheizt werden.',
      details:
        '100 % bei Luftwärmepumpen gelten in den meisten Gebieten Hamburgs. ' +
        'Der Wert gilt nicht für das einzelne Gebäude. Auch bei einem niedrigen Wert kann eine Wärmepumpe möglich sein. ' +
        'Ob sie zum Gebäude passt, klärt ein Fachbetrieb.',
    })
    expect(shownTextsOf(screen.getByRole('region', { name: 'Quellen' })).visible).toBe(
      `Wärmepumpe: ${HAMBURG_ATTRIBUTION}, dl-de/by-2-0, Datensatz, Daten bearbeitet. Daten abgerufen am 24.12.2026.`,
    )
  })

  it('#105 AC5: given a Hamburg address with its heat pump section, when a Berlin address is selected, then the assessment for Berlin replaces it after one request for Berlin', async () => {
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Address' })
    await selectJungfernstieg1(input)
    expect(screen.getByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()

    await user.clear(input)
    await selectTorstrasse11(input)

    expect(screen.getByText(BERLIN_LEAD)).toBeInTheDocument()
    const section = screen.getByRole('region', { name: HEAT_PUMP })
    expect(within(section).getByText(BERLIN_BUILDINGS)).toBeInTheDocument()
    expect(screen.queryByText(HAMBURG_HEAT_PUMP_VALUE)).not.toBeInTheDocument()
    expect(buildingCheckRequests()).toEqual([
      { location: jungfernstieg1.location, city: 'HAMBURG' },
      { location: torstrasse11.location, city: 'BERLIN' },
    ])
  })

  it('#106 AC5: given a Berlin address with its buildings and assessment, when a Hamburg address is selected, then the heat pump shares of Hamburg replace them', async () => {
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Address' })
    await selectTorstrasse11(input)
    expect(
      within(screen.getByRole('region', { name: HEAT_PUMP })).getByText(BERLIN_BUILDINGS),
    ).toBeInTheDocument()

    await user.clear(input)
    await selectJungfernstieg1(input)

    const section = screen.getByRole('region', { name: HEAT_PUMP })
    expect(within(section).getByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
    expect(screen.queryByText(BERLIN_BUILDINGS)).not.toBeInTheDocument()
  })

  it('#106 AC6: given German as language, when a Berlin address is selected, then the complete heat pump section and its source are German', async () => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })
    render(<App />)

    await selectTorstrasse11(screen.getByRole('combobox', { name: 'Adresse' }))

    expect(shownTextsOf(screen.getByRole('region', { name: 'Wärmepumpe' }))).toEqual({
      visible:
        'Möglich, aber meist aufwendiger ' +
        'Im Baublock: überwiegend große Mehrfamilienhäuser, Wohngebäude überwiegend 1949 bis 1978',
      details:
        'Bei Mehrfamilienhäusern, die vor 1979 oder in verschiedenen Jahren gebaut wurden, ist eine Wärmepumpe möglich, ' +
        'braucht aber meist mehr Planung. Der Einzelfall sollte geprüft werden. ' +
        'Auch ein Anschluss an das vorhandene Wärmenetz kann eine Alternative sein. ' +
        'MyHeatPlan leitet die Einschätzung nach eigenen Regeln aus Gebäudetyp und Baujahr ab. ' +
        'Einzelne Gebäude im Baublock können abweichen.',
    })
    const sources = screen.getByRole('region', { name: 'Quellen' })
    const [source] = [...sources.querySelectorAll('.source-note')].map(plainText)
    expect(source).toContain(`Wärmepumpe: ${BERLIN_ATTRIBUTION}, `)
    expect(source).toContain('Daten abgerufen am 25.12.2026.')
    expect(sources.querySelector(`a[href="${buildingSource.licenseUrl}"]`)).toBeInTheDocument()
  })
})

// Clicks on the map (US-206) are tested through the app at the network boundary. Details of the
// gestures and of requests that are out of date are covered in map/useAddressAtClick.test.tsx.
describe('App with a click on the map', () => {
  const NEAREST_URL = '/api/v1/addresses/nearest'
  const DOUBLE_CLICK_MS = 300
  const PAGE = { width: 1280, height: 800 }
  /** A point of the page that no card covers. */
  const FREE_POINT = { x: 700, y: 250 }
  const POINT_UNDER_ADDRESS_CARD = { x: 200, y: 400 }

  let user: UserEvent
  let fetchMock: Mock<typeof fetch>
  let answerNearest: Mock<() => Promise<Response>>

  function json(body: unknown, status = 200): Response {
    return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
  }

  async function answer(url: string, body: unknown): Promise<Response> {
    if (url === NEAREST_URL) {
      return answerNearest()
    }
    if (url === LOOKUP_URL) {
      const { location } = body as Pick<FoundAddress, 'location'>
      return json(location.coordinates[0] < 11 ? hamburgInsideResponse : berlinInsideResponse)
    }
    if (url === BUILDING_CHECK_URL) {
      return json(buildingCheckAnswer(body))
    }
    const { query } = body as { query: string }
    return json(query.includes('Jungfernstieg') ? matchResponse : candidatesResponse)
  }

  function requestsTo(url: string): unknown[] {
    return fetchMock.mock.calls.filter(([called]) => called === url).map(([, init]) => JSON.parse(String(init?.body)))
  }

  /** The app with the map at street level in the middle of a city. */
  function renderAtStreetLevel({ location } = torstrasse1, zoom = 15): FakeMap {
    render(<App />)
    const [map] = fakeMaps
    act(() => {
      map.finishLoading()
      map.goTo(location.coordinates as [number, number], zoom)
    })
    return map
  }

  /** An address at a point of the page. */
  function addressAt(map: FakeMap, point: FakePoint, address: FoundAddress = torstrasse11): FoundAddress {
    return { ...address, location: { type: 'Point', coordinates: map.unproject(point).toArray() } }
  }

  async function clickMap(map: FakeMap, point: FakePoint = FREE_POINT): Promise<void> {
    act(() => map.click(point))
    await advanceTime(DOUBLE_CLICK_MS)
    await flushPromises()
  }

  async function selectByClick(map: FakeMap, address: FoundAddress): Promise<void> {
    answerNearest.mockResolvedValueOnce(json(foundNearby(address)))
    await clickMap(map)
  }

  function searchField(): HTMLElement {
    return screen.getByRole('combobox', { name: 'Address' })
  }

  function planSelector(): HTMLElement {
    return screen.getByRole('combobox', { name: 'Heat plan' })
  }

  function expectSelected(map: FakeMap, address: FoundAddress, lead = BERLIN_LEAD): void {
    expect(searchField()).toHaveValue(address.formatted)
    expect(map.markers.map((marker) => marker.coordinates)).toEqual([address.location.coordinates])
    expect(within(screen.getByRole('region', { name: HEAT_SUPPLY })).getByText(lead)).toBeInTheDocument()
    expect(requestsTo(LOOKUP_URL).at(-1)).toEqual({ location: address.location })
  }

  beforeEach(() => {
    resetFakeMaps()
    vi.useFakeTimers()
    vi.stubGlobal('innerWidth', PAGE.width)
    vi.stubGlobal('innerHeight', PAGE.height)
    user = userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })
    answerNearest = vi.fn<() => Promise<Response>>()
    fetchMock = vi.fn<typeof fetch>((url, init) => answer(String(url), JSON.parse(String(init?.body))))
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(async () => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
    await act(async () => {
      await i18n.changeLanguage('en')
    })
  })

  it('AC1: given the map at street level, when the user clicks a place, then the nearest address is in the search field, marked and its result is shown', async () => {
    const map = renderAtStreetLevel()
    const address = addressAt(map, { x: 710, y: 245 })
    const place = addressAt(map, FREE_POINT).location

    await selectByClick(map, address)

    expect(requestsTo(NEAREST_URL)).toEqual([{ location: place }])
    expectSelected(map, address)
    expect(searchField()).toHaveAttribute('aria-expanded', 'false')
    expect(requestsTo('/api/v1/addresses/search')).toEqual([])
  })

  it('AC2: given an address selected in the search, when the user clicks another place, then its address replaces the first one', async () => {
    render(<App />)
    const [map] = fakeMaps
    act(() => map.finishLoading())
    await user.type(searchField(), 'Torstr 1')
    await passDebounce()
    await user.click(screen.getByRole('option', { name: torstrasse11.formatted }))
    await flushPromises()
    const address = addressAt(map, FREE_POINT, torstrasse1)

    await selectByClick(map, address)

    expectSelected(map, address)
    expect(requestsTo(LOOKUP_URL)).toHaveLength(2)
  })

  it('AC3: given an address that no card covers, when it is selected by click, then the map does not move', async () => {
    const map = renderAtStreetLevel(torstrasse1, 17)
    const { camera } = map
    const address = addressAt(map, FREE_POINT)

    await selectByClick(map, address)

    expectSelected(map, address)
    expect(map.cameraMoves).toEqual([])
    expect(map.camera).toEqual(camera)
  })

  it('AC3: given an address under the result card, when it is selected by click, then the map moves it to the free part at the same zoom level', async () => {
    const map = renderAtStreetLevel(torstrasse1, 17)
    const address = addressAt(map, POINT_UNDER_ADDRESS_CARD)

    await selectByClick(map, address)

    expectSelected(map, address)
    expect(map.cameraMoves).toHaveLength(1)
    expect(map.camera).toEqual({
      center: address.location.coordinates,
      zoom: 17,
      padding: freeMapPadding(PAGE, true),
    })
  })

  it('AC4: given the start view, when the user clicks a place, then the map zooms in there without a request and the next click selects', async () => {
    render(<App />)
    const [map] = fakeMaps
    act(() => map.finishLoading())
    const place = map.unproject(FREE_POINT).toArray()

    await clickMap(map)

    expect(map.camera).toMatchObject({ center: place, zoom: 15 })
    expect(fetchMock).not.toHaveBeenCalled()
    expect(searchField()).toHaveValue('')
    expect(map.markers).toEqual([])

    const address = addressAt(map, FREE_POINT)
    await selectByClick(map, address)
    expectSelected(map, address)
  })

  it.each([
    {
      problem: 'no address nearby',
      nearest: async () => json(noneNearbyResponse),
      message: 'There is no address near this place. MyHeatPlan covers only Berlin and Hamburg so far.',
    },
    {
      problem: 'an error of the API',
      nearest: async () => json({ title: 'Problem', status: 500 }, 500),
      message: 'The address could not be determined. Please try again later.',
    },
    {
      problem: 'a network error',
      nearest: () => Promise.reject(new TypeError('Failed to fetch')),
      message: 'The address could not be determined. Please try again later.',
    },
  ])('AC5: given a selected address, when a click ends with $problem, then a message says so and the address stays selected', async ({ nearest, message }) => {
    const map = renderAtStreetLevel()
    const address = addressAt(map, FREE_POINT)
    await selectByClick(map, address)
    answerNearest.mockImplementationOnce(nearest)

    await clickMap(map, { x: 850, y: 300 })

    expect(screen.getByRole('status')).toHaveTextContent(message)
    expectSelected(map, address)
    expect(requestsTo(LOOKUP_URL)).toHaveLength(1)
    expect(map.cameraMoves).toEqual([])
  })

  it('AC5: given the message, when the next click finds an address, then the message disappears', async () => {
    const map = renderAtStreetLevel()
    answerNearest.mockResolvedValueOnce(json(noneNearbyResponse))
    await clickMap(map)
    expect(screen.getByRole('status')).toBeInTheDocument()
    const address = addressAt(map, FREE_POINT)

    await selectByClick(map, address)

    expectSelected(map, address)
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('AC6: given a selected address, when the user double-clicks and drags the map, then it stays selected without a request', async () => {
    const map = renderAtStreetLevel()
    const address = addressAt(map, FREE_POINT)
    await selectByClick(map, address)

    act(() => map.doubleClick({ x: 850, y: 300 }))
    await advanceTime(DOUBLE_CLICK_MS)
    act(() => map.drag(FREE_POINT, { x: 850, y: 300 }))
    await advanceTime(DOUBLE_CLICK_MS)

    expect(requestsTo(NEAREST_URL)).toHaveLength(1)
    expectSelected(map, address)
  })

  it('AC7: given Berlin and 2030, when the user clicks an address in Hamburg, then its heat plan and 2040 are selected and the map stays', async () => {
    const map = renderAtStreetLevel(jungfernstieg1)
    await user.click(screen.getByRole('radio', { name: '2030' }))
    const address = addressAt(map, FREE_POINT, jungfernstieg1)

    await selectByClick(map, address)

    expect(planSelector()).toHaveDisplayValue('Hamburg')
    expect(screen.getAllByRole('radio')).toHaveLength(1)
    expect(screen.getByRole('radio', { name: '2040' })).toBeChecked()
    expect(map.markers.map((marker) => marker.coordinates)).toEqual([address.location.coordinates])
    expect(map.cameraMoves).toEqual([])
  })

  it('#105: given a clicked address in Hamburg, when it is selected, then its heat pump section is shown like for a searched one', async () => {
    const map = renderAtStreetLevel(jungfernstieg1)
    const address = addressAt(map, FREE_POINT, jungfernstieg1)

    await selectByClick(map, address)

    const section = screen.getByRole('region', { name: HEAT_PUMP })
    expect(within(section).getByText(HAMBURG_HEAT_PUMP_VALUE)).toBeInTheDocument()
    expect(requestsTo(BUILDING_CHECK_URL)).toEqual([{ location: address.location, city: 'HAMBURG' }])
  })

  it('#106: given a clicked address in Berlin, when it is selected, then its buildings and assessment are shown like for a searched one', async () => {
    const map = renderAtStreetLevel()
    const address = addressAt(map, FREE_POINT)

    await selectByClick(map, address)

    const section = screen.getByRole('region', { name: HEAT_PUMP })
    expect(within(section).getByText(BERLIN_BUILDINGS)).toBeInTheDocument()
    expect(requestsTo(BUILDING_CHECK_URL)).toEqual([{ location: address.location, city: 'BERLIN' }])
  })

  it('given Berlin and 2030, when the user clicks an address in Berlin, then the year stays', async () => {
    const map = renderAtStreetLevel()
    await user.click(screen.getByRole('radio', { name: '2030' }))

    await selectByClick(map, addressAt(map, FREE_POINT))

    expect(searchField()).toHaveValue(torstrasse11.formatted)
    expect(planSelector()).toHaveDisplayValue('Berlin')
    expect(screen.getByRole('radio', { name: '2030' })).toBeChecked()
  })

  it('given two clicks, when the first answer arrives last, then only the address of the second click is selected', async () => {
    const map = renderAtStreetLevel()
    const [first, second] = [deferred<Response>(), deferred<Response>()]
    answerNearest.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    const address = addressAt(map, { x: 850, y: 300 }, torstrasse1)
    await clickMap(map)
    await clickMap(map, { x: 850, y: 300 })

    second.resolve(json(foundNearby(address)))
    await flushPromises()
    first.resolve(json(foundNearby(addressAt(map, FREE_POINT))))
    await flushPromises()

    expectSelected(map, address)
    expect(requestsTo(LOOKUP_URL)).toHaveLength(1)
  })

  it('given a click with a pending request, when the user selects an address in the search, then the late answer does not replace it', async () => {
    const map = renderAtStreetLevel()
    const late = deferred<Response>()
    answerNearest.mockReturnValueOnce(late.promise)
    await user.type(searchField(), 'Jungfernstieg 1')
    await passDebounce()
    await clickMap(map)
    expect(requestsTo(NEAREST_URL)).toHaveLength(1)

    await user.click(screen.getByRole('option', { name: jungfernstieg1.formatted }))
    late.resolve(json(foundNearby(addressAt(map, FREE_POINT))))
    await flushPromises()

    expect(searchField()).toHaveValue(jungfernstieg1.formatted)
    expect(planSelector()).toHaveDisplayValue('Hamburg')
    expect(map.markers.map((marker) => marker.coordinates)).toEqual([jungfernstieg1.location.coordinates])
  })

  it('#140: given a click with a pending request, when the user selects the other plan, then the request is aborted and its late answer selects nothing', async () => {
    const map = renderAtStreetLevel()
    const late = deferred<Response>()
    answerNearest.mockReturnValueOnce(late.promise)
    await clickMap(map)
    expect(requestsTo(NEAREST_URL)).toHaveLength(1)

    await user.selectOptions(planSelector(), 'Hamburg')

    const [, init] = fetchMock.mock.calls.find(([url]) => url === NEAREST_URL) ?? []
    expect(init?.signal?.aborted).toBe(true)
    late.resolve(json(foundNearby(addressAt(map, FREE_POINT))))
    await flushPromises()
    expectNoAddress()
    expect(planSelector()).toHaveDisplayValue('Hamburg')
    expect(requestsTo(LOOKUP_URL)).toEqual([])
  })

  it('#140 AC1: given an address selected by click, when the user selects the other plan, then search field, marker and result are cleared', async () => {
    const map = renderAtStreetLevel()
    const address = addressAt(map, FREE_POINT)
    await selectByClick(map, address)
    expectSelected(map, address)

    await user.selectOptions(planSelector(), 'Hamburg')

    expectNoAddress()
    expect(planSelector()).toHaveDisplayValue('Hamburg')
  })

  it('given a user who is typing, when a click selects an address, then it replaces the text and closes the suggestions', async () => {
    const map = renderAtStreetLevel()
    await user.type(searchField(), 'Jungfernstieg 1')
    await passDebounce()
    const address = addressAt(map, FREE_POINT)

    await selectByClick(map, address)

    expectSelected(map, address)
    expect(screen.queryByRole('option', { name: jungfernstieg1.formatted })).not.toBeInTheDocument()
  })

  it('given an address selected by click, when the user edits its text, then marker and result disappear and the map stays', async () => {
    const map = renderAtStreetLevel()
    await selectByClick(map, addressAt(map, FREE_POINT))
    expect(map.markers).toHaveLength(1)

    await user.type(searchField(), '{Backspace}')

    expect(searchField()).toHaveValue(torstrasse11.formatted.slice(0, -1))
    expect(map.markers).toEqual([])
    expect(screen.queryByRole('region', { name: HEAT_SUPPLY })).not.toBeInTheDocument()
    expect(map.cameraMoves).toEqual([])
  })

  it('given German as language, when a click finds no address, then the message is German', async () => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })
    const map = renderAtStreetLevel()
    answerNearest.mockResolvedValueOnce(json(noneNearbyResponse))

    await clickMap(map)

    expect(screen.getByRole('status')).toHaveTextContent(
      'In der Nähe dieses Ortes gibt es keine Adresse. MyHeatPlan deckt bisher nur Berlin und Hamburg ab.',
    )
  })

  it('NFR-001: given clicks with and without an address, when they are processed, then place and address are neither logged nor stored nor in a URL', async () => {
    const spies = spyOnConsoleAndStorage()
    const { href } = window.location
    const historyLength = window.history.length
    const map = renderAtStreetLevel()

    await selectByClick(map, addressAt(map, FREE_POINT))
    answerNearest.mockResolvedValueOnce(json(noneNearbyResponse))
    await clickMap(map)
    answerNearest.mockResolvedValueOnce(json({ title: 'Problem', status: 500 }, 500))
    await clickMap(map)

    expect(requestsTo(NEAREST_URL)).toHaveLength(3)
    for (const spy of spies.all) {
      expect(spy).not.toHaveBeenCalled()
    }
    expect(window.localStorage).toHaveLength(0)
    expect(window.sessionStorage).toHaveLength(0)
    expect(window.location.href).toBe(href)
    expect(window.history).toHaveLength(historyLength)
  })
})

// US-501, #161. The texts in both languages are covered in Disclaimer.test.tsx.
describe('App with the disclaimer', () => {
  const DISCLAIMER = 'MyHeatPlan is for orientation only and does not replace professional advice.'

  let user: UserEvent

  function json(body: unknown, status = 200): Response {
    return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
  }

  /** Answers the search with the given response, and both lookups for an address with a result or an error. */
  function answerWith(search: () => Response, lookupStatus = 200): void {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>(async (url, init) => {
        const body: unknown = JSON.parse(String(init?.body))
        if (url === BUILDING_CHECK_URL) {
          return json(buildingCheckAnswer(body), lookupStatus)
        }
        if (url === LOOKUP_URL) {
          const { location } = body as Pick<FoundAddress, 'location'>
          return json(location.coordinates[0] < 11 ? hamburgInsideResponse : berlinInsideResponse, lookupStatus)
        }
        return search()
      }),
    )
  }

  async function searchFor(text: string): Promise<void> {
    await user.type(screen.getByRole('combobox', { name: 'Address' }), text)
    await passDebounce()
  }

  async function select({ formatted }: FoundAddress): Promise<void> {
    await searchFor(formatted)
    await user.click(screen.getByRole('option', { name: formatted }))
    await flushPromises()
  }

  /** The disclaimer is shown once, at the end of the address card and not in the part that scrolls. */
  function expectDisclaimerAtEndOfCard(container: HTMLElement): void {
    const disclaimers = screen.getAllByText(DISCLAIMER)
    expect(disclaimers).toHaveLength(1)
    expect(disclaimers[0].closest('.result-panel')).toBeNull()
    expect(container.querySelector('.app-card')?.lastElementChild).toBe(disclaimers[0])
  }

  beforeEach(() => {
    resetFakeMaps()
    vi.useFakeTimers()
    user = userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('AC1: given the start page, when it is shown, then the disclaimer is at the end of the address card', () => {
    const { container } = render(<App />)

    expectDisclaimerAtEndOfCard(container)
  })

  it.each([
    { city: 'Berlin', address: torstrasse11, search: candidatesResponse, section: HEAT_PUMP },
    { city: 'Hamburg', address: jungfernstieg1, search: matchResponse, section: HEAT_PUMP },
  ])('AC2: given a $city address, when its result is shown, then the disclaimer is below the scrolling result', async ({ address, search, section }) => {
    answerWith(() => json(search))
    const { container } = render(<App />)

    await select(address)

    expect(screen.getByRole('region', { name: section })).toBeInTheDocument()
    expectDisclaimerAtEndOfCard(container)
  })

  it.each([
    {
      problem: 'an address that is not found',
      search: () => json(notFoundResponse),
      message: 'Address not found. MyHeatPlan covers only Berlin and Hamburg so far.',
    },
    {
      problem: 'an unavailable search',
      search: () => json({ title: 'Problem', status: 500 }, 500),
      message: 'The search is not working at the moment. Please try again later.',
    },
  ])('AC3: given $problem, when the message is shown, then the disclaimer is still at the end of the card', async ({ search, message }) => {
    answerWith(search)
    const { container } = render(<App />)

    await searchFor('Xyzweg 99')

    expect(screen.getByText(message)).toBeInTheDocument()
    expectDisclaimerAtEndOfCard(container)
  })

  it('AC3: given failed lookups, when the messages are shown, then the disclaimer is still at the end of the card', async () => {
    answerWith(() => json(candidatesResponse), 500)
    const { container } = render(<App />)

    await select(torstrasse11)

    expect(screen.getByText('The information on the heat supply could not be loaded. Please try again later.')).toBeInTheDocument()
    expectDisclaimerAtEndOfCard(container)
  })

  /** The link to the data sources is shown once and not in the part that scrolls. */
  function expectSourcesLink(): void {
    const link = screen.getByRole('link', { name: 'Data sources' })
    expect(link).toBeVisible()
    expect(link).toHaveAttribute('href', '/sources.html')
    expect(link.closest('.app-card')).not.toBeNull()
    expect(link.closest('.result-panel')).toBeNull()
  }

  it('#162 AC1: given the start page, when it is shown, then the link to the data sources is visible', () => {
    render(<App />)

    expectSourcesLink()
  })

  it.each([
    { city: 'Berlin', address: torstrasse11, search: candidatesResponse, section: HEAT_PUMP },
    { city: 'Hamburg', address: jungfernstieg1, search: matchResponse, section: HEAT_PUMP },
  ])('#162 AC1: given a $city address, when its result is shown, then the link to the data sources is visible', async ({ address, search, section }) => {
    answerWith(() => json(search))
    render(<App />)

    await select(address)

    expect(screen.getByRole('region', { name: section })).toBeInTheDocument()
    expectSourcesLink()
  })
})
