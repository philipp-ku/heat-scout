import { render, screen } from '@testing-library/react'
import userEvent, { type UserEvent } from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { searchAddress, type SearchOutcome } from '../api/searchAddress.ts'
import type { FoundAddress } from '../api/types.ts'
import {
  candidatesResponse,
  jungfernstieg1,
  matchResponse,
  notFoundResponse,
  outsideCoverageResponse,
  torstrasse1,
  torstrasse11,
} from '../test/addressFixtures.ts'
import { deferred } from '../test/deferred.ts'
import { spyOnConsoleAndStorage } from '../test/privacySpies.ts'
import { advanceTime, passDebounce, SEARCH_DEBOUNCE_MS } from '../test/timers.ts'
import { AddressSearch } from './AddressSearch.tsx'

vi.mock('../api/searchAddress.ts', () => ({ searchAddress: vi.fn() }))

const searchAddressMock = vi.mocked(searchAddress)

const NOT_FOUND_TEXT = 'Address not found. MyHeatPlan covers only Berlin and Hamburg so far.'
const OUTSIDE_COVERAGE_TEXT =
  'This address is outside Berlin and Hamburg. MyHeatPlan covers only these two cities so far.'
const INVALID_INPUT_TEXT = 'Please enter a street and house number.'
const UNAVAILABLE_TEXT = 'The search is not working at the moment. Please try again later.'

let user: UserEvent
let onSelect: ReturnType<typeof vi.fn<(address: FoundAddress) => void>>

function renderSearch() {
  const view = render(<AddressSearch onSelect={onSelect} />)
  return { ...view, input: combobox(), liveRegion: () => liveRegion(view.container) }
}

function combobox(): HTMLInputElement {
  return screen.getByRole<HTMLInputElement>('combobox', { name: 'Address' })
}

function liveRegion(container: HTMLElement): HTMLElement {
  const region = container.querySelector<HTMLElement>('[aria-live="polite"]')
  if (region === null) {
    throw new Error('No aria-live="polite" region rendered')
  }
  return region
}

function optionTexts(): string[] {
  return screen.queryAllByRole('option').map((option) => option.textContent ?? '')
}

async function typeAndWaitForAnswer(input: HTMLElement, text: string): Promise<void> {
  await user.type(input, text)
  await passDebounce()
}

function expectListClosed(input: HTMLElement): void {
  expect(input).toHaveAttribute('aria-expanded', 'false')
  expect(screen.queryAllByRole('option')).toHaveLength(0)
}

describe('AddressSearch', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    user = userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })
    onSelect = vi.fn<(address: FoundAddress) => void>()
    searchAddressMock.mockReset()
    searchAddressMock.mockResolvedValue({ kind: 'answer', response: candidatesResponse })
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
  })

  describe('AC1: suggestions while typing', () => {
    it('given the start page, when the user types "Torstr 1", then no request is sent before the 300 ms debounce', async () => {
      const { input } = renderSearch()

      await user.type(input, 'Torstr 1')
      await advanceTime(SEARCH_DEBOUNCE_MS - 1)

      expect(searchAddressMock).not.toHaveBeenCalled()
      expect(optionTexts()).toEqual([])
    })

    it('given the start page, when the user types "Torstr 1", then both candidates are suggested in API order with their formatted text', async () => {
      const { input } = renderSearch()

      await typeAndWaitForAnswer(input, 'Torstr 1')

      expect(searchAddressMock).toHaveBeenCalledWith('Torstr 1', expect.any(AbortSignal))
      expect(screen.getByRole('listbox')).toBeInTheDocument()
      expect(optionTexts()).toEqual([torstrasse1.formatted, torstrasse11.formatted])
      expect(input).toHaveAttribute('aria-expanded', 'true')
    })

    it('given suggestions, when the user presses ArrowDown, then the first option is highlighted', async () => {
      const { input } = renderSearch()
      await typeAndWaitForAnswer(input, 'Torstr 1')

      await user.keyboard('{ArrowDown}')

      const [first, second] = screen.getAllByRole('option')
      expect(first).toHaveAttribute('aria-selected', 'true')
      expect(second).toHaveAttribute('aria-selected', 'false')
      expect(first.id).not.toBe('')
      expect(input).toHaveAttribute('aria-activedescendant', first.id)
    })

    it('given suggestions, when the user moves with ArrowDown and ArrowUp, then the highlight moves and wraps around', async () => {
      const { input } = renderSearch()
      await typeAndWaitForAnswer(input, 'Torstr 1')
      const [first, second] = screen.getAllByRole('option')

      await user.keyboard('{ArrowDown}{ArrowDown}')
      expect(input).toHaveAttribute('aria-activedescendant', second.id)
      expect(second).toHaveAttribute('aria-selected', 'true')

      await user.keyboard('{ArrowDown}')
      expect(input).toHaveAttribute('aria-activedescendant', first.id)

      await user.keyboard('{ArrowUp}')
      expect(input).toHaveAttribute('aria-activedescendant', second.id)
      expect(first).toHaveAttribute('aria-selected', 'false')
    })

    it('given a highlighted option, when the user presses Enter, then that address is selected, shown in the input and the list closes', async () => {
      const { input } = renderSearch()
      await typeAndWaitForAnswer(input, 'Torstr 1')

      await user.keyboard('{ArrowDown}{ArrowDown}{Enter}')

      expect(onSelect).toHaveBeenCalledTimes(1)
      expect(onSelect).toHaveBeenCalledWith(torstrasse11)
      expect(input).toHaveValue(torstrasse11.formatted)
      expectListClosed(input)
    })

    it('given suggestions, when the user clicks an option, then that address is selected, shown in the input and the list closes', async () => {
      const { input } = renderSearch()
      await typeAndWaitForAnswer(input, 'Torstr 1')

      await user.click(screen.getByRole('option', { name: torstrasse1.formatted }))

      expect(onSelect).toHaveBeenCalledTimes(1)
      expect(onSelect).toHaveBeenCalledWith(torstrasse1)
      expect(input).toHaveValue(torstrasse1.formatted)
      expectListClosed(input)
    })

    it('given open suggestions, when the user presses Escape, then the list closes, the text stays and nothing is selected', async () => {
      const { input } = renderSearch()
      await typeAndWaitForAnswer(input, 'Torstr 1')

      await user.keyboard('{Escape}')

      expectListClosed(input)
      expect(input).toHaveValue('Torstr 1')
      expect(onSelect).not.toHaveBeenCalled()
    })
  })

  describe('AC2: single match', () => {
    it('given a MATCH answer, when the user submits with Enter without a highlight, then the single address is selected', async () => {
      searchAddressMock.mockResolvedValue({ kind: 'answer', response: matchResponse })
      const { input } = renderSearch()
      await typeAndWaitForAnswer(input, 'Jungfernstieg 1')

      await user.keyboard('{Enter}')

      expect(onSelect).toHaveBeenCalledTimes(1)
      expect(onSelect).toHaveBeenCalledWith(jungfernstieg1)
      expect(input).toHaveValue(jungfernstieg1.formatted)
      expectListClosed(input)
    })

    it('given a CANDIDATES answer and a closed list, when the user presses Enter without a highlight, then the list opens and nothing is selected', async () => {
      const { input } = renderSearch()
      await typeAndWaitForAnswer(input, 'Torstr 1')
      await user.keyboard('{Escape}')

      await user.keyboard('{Enter}')

      expect(onSelect).not.toHaveBeenCalled()
      expect(input).toHaveAttribute('aria-expanded', 'true')
      expect(optionTexts()).toEqual([torstrasse1.formatted, torstrasse11.formatted])
    })
  })

  describe('AC3: not found', () => {
    it('given a NOT_FOUND answer, when it arrives, then the user sees that the address was not found and only Berlin and Hamburg are covered', async () => {
      searchAddressMock.mockResolvedValue({ kind: 'answer', response: notFoundResponse })
      const { input, liveRegion } = renderSearch()

      await typeAndWaitForAnswer(input, 'Xyzweg 99')
      await user.keyboard('{Enter}')

      expect(liveRegion()).toHaveTextContent(NOT_FOUND_TEXT)
      expect(optionTexts()).toEqual([])
      expect(onSelect).not.toHaveBeenCalled()
    })
  })

  describe('AC4: outside coverage', () => {
    it('given an OUTSIDE_COVERAGE answer, when it arrives, then the user sees that only Berlin and Hamburg are covered and nothing is selected', async () => {
      searchAddressMock.mockResolvedValue({ kind: 'answer', response: outsideCoverageResponse })
      const { input, liveRegion } = renderSearch()

      await typeAndWaitForAnswer(input, 'Marienplatz 1 80331 München')
      await user.keyboard('{Enter}')

      expect(liveRegion()).toHaveTextContent(OUTSIDE_COVERAGE_TEXT)
      expect(optionTexts()).toEqual([])
      expect(onSelect).not.toHaveBeenCalled()
    })
  })

  describe('invalid input and failures', () => {
    it('given the server rejects the query (400), when the outcome arrives, then the input hint is shown in the live region', async () => {
      searchAddressMock.mockResolvedValue({ kind: 'invalid' })
      const { input, liveRegion } = renderSearch()

      await typeAndWaitForAnswer(input, '.,;')

      expect(liveRegion()).toHaveTextContent(INVALID_INPUT_TEXT)
      expect(optionTexts()).toEqual([])
    })

    it('given the search fails, when the outcome arrives, then the unavailable text is shown in the live region', async () => {
      searchAddressMock.mockResolvedValue({ kind: 'failed' })
      const { input, liveRegion } = renderSearch()

      await typeAndWaitForAnswer(input, 'Torstr 1')

      expect(liveRegion()).toHaveTextContent(UNAVAILABLE_TEXT)
      expect(optionTexts()).toEqual([])
    })
  })

  describe('editing', () => {
    it('given a selected address, when the user types a new query, then a new search starts and the previous selection is not reported again', async () => {
      const { input } = renderSearch()
      await typeAndWaitForAnswer(input, 'Torstr 1')
      await user.click(screen.getByRole('option', { name: torstrasse1.formatted }))
      searchAddressMock.mockResolvedValue({ kind: 'answer', response: matchResponse })

      await user.clear(input)
      await typeAndWaitForAnswer(input, 'Jungfernstieg 1')

      expect(searchAddressMock).toHaveBeenLastCalledWith('Jungfernstieg 1', expect.any(AbortSignal))
      expect(optionTexts()).toEqual([jungfernstieg1.formatted])
      expect(onSelect).toHaveBeenCalledTimes(1)
      expect(onSelect).toHaveBeenCalledWith(torstrasse1)
    })

    it('given suggestions, when the text is edited below 3 characters, then the options disappear', async () => {
      const { input } = renderSearch()
      await typeAndWaitForAnswer(input, 'Torstr 1')

      await user.clear(input)
      await user.type(input, 'To')
      await passDebounce()

      expect(optionTexts()).toEqual([])
      expect(input).toHaveAttribute('aria-expanded', 'false')
    })

    it('given a message, when the text is edited below 3 characters, then the message disappears', async () => {
      searchAddressMock.mockResolvedValue({ kind: 'answer', response: notFoundResponse })
      const { input, liveRegion } = renderSearch()
      await typeAndWaitForAnswer(input, 'Xyzweg 99')
      expect(liveRegion()).toHaveTextContent(NOT_FOUND_TEXT)

      await user.clear(input)
      await user.type(input, 'Xy')
      await passDebounce()

      expect(liveRegion()).toHaveTextContent('')
    })
  })

  describe('onEdit', () => {
    let onEdit: ReturnType<typeof vi.fn<() => void>>

    function renderSearchWithOnEdit(): HTMLInputElement {
      onEdit = vi.fn<() => void>()
      render(<AddressSearch onSelect={onSelect} onEdit={onEdit} />)
      return combobox()
    }

    it('given a selected address, when the user edits the search text, then onEdit is called exactly once', async () => {
      const input = renderSearchWithOnEdit()
      await typeAndWaitForAnswer(input, 'Torstr 1')
      await user.click(screen.getByRole('option', { name: torstrasse1.formatted }))
      expect(onEdit).not.toHaveBeenCalled()

      await user.type(input, '{Backspace}{Backspace}{Backspace}')

      expect(onEdit).toHaveBeenCalledTimes(1)
    })

    it('given no address was selected yet, when the user types, then onEdit is not called', async () => {
      const input = renderSearchWithOnEdit()

      await typeAndWaitForAnswer(input, 'Torstr 1')
      await user.type(input, '{Backspace}')

      expect(onEdit).not.toHaveBeenCalled()
    })
  })

  describe('an address selected on the map', () => {
    let onEdit: ReturnType<typeof vi.fn<() => void>>

    function renderWithAddress() {
      onEdit = vi.fn<() => void>()
      const search = (address?: FoundAddress) => <AddressSearch onSelect={onSelect} onEdit={onEdit} address={address} />
      const { rerender, container } = render(search())
      return {
        input: combobox(),
        liveRegion: () => liveRegion(container),
        setAddress: (address?: FoundAddress) => rerender(search(address)),
      }
    }

    it('given an empty field, when an address is selected on the map, then the field shows it without a search', async () => {
      const { input, setAddress } = renderWithAddress()

      setAddress(torstrasse1)
      await passDebounce()

      expect(input).toHaveValue(torstrasse1.formatted)
      expectListClosed(input)
      expect(searchAddressMock).not.toHaveBeenCalled()
      expect(onSelect).not.toHaveBeenCalled()
      expect(onEdit).not.toHaveBeenCalled()
    })

    it('given an address from the map, when another one is selected there, then the field shows the new one', () => {
      const { input, setAddress } = renderWithAddress()
      setAddress(torstrasse1)

      setAddress(jungfernstieg1)

      expect(input).toHaveValue(jungfernstieg1.formatted)
    })

    it('given a user who is typing, when an address is selected on the map before the search starts, then no search starts', async () => {
      const { input, setAddress } = renderWithAddress()
      await user.type(input, 'Torstr 1')

      setAddress(jungfernstieg1)
      await passDebounce()

      expect(input).toHaveValue(jungfernstieg1.formatted)
      expect(searchAddressMock).not.toHaveBeenCalled()
    })

    it('given a running search, when an address is selected on the map, then the late answer neither opens the list nor shows a message', async () => {
      const answer = deferred<SearchOutcome>()
      searchAddressMock.mockReturnValue(answer.promise)
      const { input, liveRegion, setAddress } = renderWithAddress()
      await typeAndWaitForAnswer(input, 'Torstr 1')

      setAddress(jungfernstieg1)
      expect(searchAddressMock.mock.calls[0][1].aborted).toBe(true)
      answer.resolve({ kind: 'answer', response: candidatesResponse })
      await passDebounce()

      expect(input).toHaveValue(jungfernstieg1.formatted)
      expectListClosed(input)
      expect(liveRegion()).toHaveTextContent('')
    })

    it('given open suggestions, when an address is selected on the map, then the list closes and Enter selects nothing', async () => {
      const { input, setAddress } = renderWithAddress()
      await typeAndWaitForAnswer(input, 'Torstr 1')
      await user.keyboard('{ArrowDown}')
      expect(optionTexts()).toHaveLength(2)

      setAddress(jungfernstieg1)

      expectListClosed(input)
      await user.keyboard('{Enter}')
      expect(onSelect).not.toHaveBeenCalled()
      expect(input).toHaveValue(jungfernstieg1.formatted)
    })

    it('given a message, when an address is selected on the map, then the message disappears', async () => {
      searchAddressMock.mockResolvedValue({ kind: 'answer', response: notFoundResponse })
      const { input, liveRegion, setAddress } = renderWithAddress()
      await typeAndWaitForAnswer(input, 'Xyzweg 99')
      expect(liveRegion()).toHaveTextContent(NOT_FOUND_TEXT)

      setAddress(jungfernstieg1)

      expect(liveRegion()).toHaveTextContent('')
    })

    it('given an address from the map, when the user edits the text, then onEdit is called once, the typed text stays and a search starts', async () => {
      const { input, setAddress } = renderWithAddress()
      setAddress(torstrasse1)

      await user.type(input, '{Backspace}')
      expect(onEdit).toHaveBeenCalledTimes(1)
      setAddress(undefined)
      await user.type(input, '{Backspace}')
      await passDebounce()

      const typed = torstrasse1.formatted.slice(0, -2)
      expect(onEdit).toHaveBeenCalledTimes(1)
      expect(input).toHaveValue(typed)
      expect(searchAddressMock).toHaveBeenCalledTimes(1)
      expect(searchAddressMock).toHaveBeenCalledWith(typed, expect.any(AbortSignal))
    })

    it('given an edited address from the map, when the same address is selected there again, then the field shows it again', async () => {
      const { input, setAddress } = renderWithAddress()
      setAddress(torstrasse1)
      await user.type(input, '{Backspace}')
      setAddress(undefined)

      setAddress({ ...torstrasse1 })

      expect(input).toHaveValue(torstrasse1.formatted)
    })

    it('given an address selected in the list, when it is passed back, then it stays selected and an edit is reported once', async () => {
      const { input, setAddress } = renderWithAddress()
      await typeAndWaitForAnswer(input, 'Torstr 1')
      await user.click(screen.getByRole('option', { name: torstrasse1.formatted }))

      setAddress(torstrasse1)
      expect(input).toHaveValue(torstrasse1.formatted)
      expect(onSelect).toHaveBeenCalledTimes(1)
      await user.type(input, '{Backspace}{Backspace}')

      expect(onEdit).toHaveBeenCalledTimes(1)
    })

    it('#140 AC1: given an address from the map, when it is removed from outside, then the field is empty without a search or a report', async () => {
      const { input, setAddress } = renderWithAddress()
      setAddress(torstrasse1)

      setAddress(undefined)
      await passDebounce()

      expect(input).toHaveValue('')
      expectListClosed(input)
      expect(searchAddressMock).not.toHaveBeenCalled()
      expect(onSelect).not.toHaveBeenCalled()
      expect(onEdit).not.toHaveBeenCalled()
    })

    it('#140 AC1: given an address selected in the list, when it is removed from outside, then the field is empty without another search or report', async () => {
      const { input, setAddress } = renderWithAddress()
      await typeAndWaitForAnswer(input, 'Torstr 1')
      await user.click(screen.getByRole('option', { name: torstrasse1.formatted }))
      setAddress(torstrasse1)

      setAddress(undefined)
      await passDebounce()

      expect(input).toHaveValue('')
      expectListClosed(input)
      expect(searchAddressMock).toHaveBeenCalledTimes(1)
      expect(onSelect).toHaveBeenCalledTimes(1)
      expect(onEdit).not.toHaveBeenCalled()
    })

    it('#140: given an address removed from outside, when the user types, then a normal search starts and onEdit is not called', async () => {
      const { input, setAddress } = renderWithAddress()
      setAddress(jungfernstieg1)
      setAddress(undefined)

      await typeAndWaitForAnswer(input, 'Torstr 1')

      expect(onEdit).not.toHaveBeenCalled()
      expect(input).toHaveValue('Torstr 1')
      expect(searchAddressMock).toHaveBeenCalledTimes(1)
      expect(searchAddressMock).toHaveBeenCalledWith('Torstr 1', expect.any(AbortSignal))
      expect(optionTexts()).toEqual([torstrasse1.formatted, torstrasse11.formatted])
    })
  })

  describe('accessibility', () => {
    it('given the start page, when it renders, then a search form holds a combobox labelled "Address" with a closed list', () => {
      const { input } = renderSearch()

      expect(screen.getByRole('search')).toContainElement(input)
      expect(input).toHaveAttribute('aria-autocomplete', 'list')
      expect(input).toHaveAttribute('aria-expanded', 'false')
      expect(screen.getByLabelText('Address')).toBe(input)
    })

    it('given suggestions, when the list is open, then the combobox controls the listbox that holds the options', async () => {
      const { input } = renderSearch()

      await typeAndWaitForAnswer(input, 'Torstr 1')

      const listbox = screen.getByRole('listbox')
      expect(listbox.id).not.toBe('')
      expect(input).toHaveAttribute('aria-controls', listbox.id)
      expect(input).toHaveAttribute('aria-expanded', 'true')
      expect(listbox).toContainElement(screen.getAllByRole('option')[0])
    })
  })

  describe('privacy', () => {
    it('given a full search with selection, when the user interacts, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      const { input } = renderSearch()

      await typeAndWaitForAnswer(input, 'Torstr 1')
      await user.keyboard('{ArrowDown}{Enter}')

      expect(onSelect).toHaveBeenCalledWith(torstrasse1)
      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
    })
  })
})
