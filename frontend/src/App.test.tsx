import { act, render, screen, within } from '@testing-library/react'
import userEvent, { type UserEvent } from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from 'vitest'
import App from './App.tsx'
import { i18n } from './i18n/i18n.ts'
import {
  candidatesResponse,
  jungfernstieg1,
  matchResponse,
  notFoundResponse,
  torstrasse11,
} from './test/addressFixtures.ts'
import { fakeMaps, resetFakeMaps } from './test/fakeMaplibre.ts'
import { berlinInsideResponse, hamburgInsideResponse } from './test/lookupFixtures.ts'
import { flushPromises, passDebounce } from './test/timers.ts'

const LOOKUP_URL = '/api/v1/heat-supply-areas/lookup'

vi.mock('maplibre-gl', () => import('./test/fakeMaplibre.ts'))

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
      'Adresse nicht gefunden. HeatScout deckt bisher nur Berlin und Hamburg ab.',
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
    const { location } = body as { location: typeof jungfernstieg1.location }
    const inHamburg = JSON.stringify(location) === JSON.stringify(jungfernstieg1.location)
    return json(inHamburg ? hamburgInsideResponse : berlinInsideResponse)
  }

  function lookupCalls() {
    return fetchMock.mock.calls.filter(([url]) => url === LOOKUP_URL)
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

    expect(screen.queryByRole('region', { name: 'Heat supply at this address' })).not.toBeInTheDocument()
    expect(lookupCalls()).toHaveLength(0)
  })

  it('given suggestions, when the user selects an address, then the result panel shows the lookup result for its location', async () => {
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Address' })

    await selectTorstrasse11(input)

    const panel = screen.getByRole('region', { name: 'Heat supply at this address' })
    expect(within(panel).getByText('Target 2045: Heat network exists')).toBeInTheDocument()
    expect(lookupCalls()).toHaveLength(1)
    const [, init] = lookupCalls()[0]
    expect(JSON.parse(String(init?.body))).toEqual({ location: torstrasse11.location })
  })

  it('given a shown result, when the user edits the search text, then the result panel disappears', async () => {
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Address' })
    await selectTorstrasse11(input)
    expect(screen.getByRole('region', { name: 'Heat supply at this address' })).toBeInTheDocument()

    await user.type(input, '{Backspace}')

    expect(screen.queryByRole('region', { name: 'Heat supply at this address' })).not.toBeInTheDocument()
  })

  it('given German as language, when a Berlin and then a Hamburg address are selected, then the headline, the target row and the uncovered note are German', async () => {
    await act(async () => {
      await i18n.changeLanguage('de')
    })
    render(<App />)
    const input = screen.getByRole('combobox', { name: 'Adresse' })

    await selectTorstrasse11(input)

    const berlinPanel = screen.getByRole('region', { name: 'Wärmeversorgung an dieser Adresse' })
    expect(within(berlinPanel).getByText('Ziel 2045: Wärmenetz vorhanden')).toBeInTheDocument()
    expect(within(berlinPanel).getByRole('article')).toHaveAccessibleName('Gebiet Ihrer Adresse')

    await user.clear(input)
    await user.type(input, 'Jungfernstieg 1')
    await passDebounce()
    await user.keyboard('{Enter}')
    await flushPromises()

    const hamburgPanel = screen.getByRole('region', { name: 'Wärmeversorgung an dieser Adresse' })
    expect(within(hamburgPanel).getByText('Ziel 2040: Wärmenetz vorhanden')).toBeInTheDocument()
    expect(within(hamburgPanel).getByRole('listitem')).toHaveTextContent(/^2040 \(Ziel\)/)
    expect(
      within(hamburgPanel).getByText('Für 2025, 2030, 2035 und 2045 macht der Wärmeplan keine Aussage.'),
    ).toBeInTheDocument()
  })
})
