import { act, render, screen } from '@testing-library/react'
import userEvent, { type UserEvent } from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from 'vitest'
import App from './App.tsx'
import { i18n } from './i18n/i18n.ts'
import { candidatesResponse, notFoundResponse, torstrasse11 } from './test/addressFixtures.ts'
import { fakeMaps, resetFakeMaps } from './test/fakeMaplibre.ts'
import { passDebounce } from './test/timers.ts'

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

  function answerWith(body: unknown): void {
    fetchMock.mockImplementation(async () =>
      new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } }),
    )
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
