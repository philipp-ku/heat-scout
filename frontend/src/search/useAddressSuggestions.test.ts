import { renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { searchAddress, type SearchOutcome } from '../api/searchAddress.ts'
import { candidatesResponse, matchResponse, notFoundResponse } from '../test/addressFixtures.ts'
import { deferred } from '../test/deferred.ts'
import { advanceTime, flushPromises, passDebounce, SEARCH_DEBOUNCE_MS } from '../test/timers.ts'
import { useAddressSuggestions } from './useAddressSuggestions.ts'

vi.mock('../api/searchAddress.ts', () => ({ searchAddress: vi.fn() }))

const searchAddressMock = vi.mocked(searchAddress)

function renderSuggestions(initialQuery: string) {
  return renderHook(({ query }: { query: string }) => useAddressSuggestions(query), {
    initialProps: { query: initialQuery },
  })
}

function signalOfCall(index: number): AbortSignal {
  return searchAddressMock.mock.calls[index][1]
}

describe('useAddressSuggestions', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    searchAddressMock.mockReset()
    searchAddressMock.mockResolvedValue({ kind: 'answer', response: candidatesResponse })
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  describe('minimum length', () => {
    it.each(['', 'T', 'To', '  ab  '])(
      'given the query "%s" with fewer than 3 characters after trimming, when time passes, then it stays idle and sends no request',
      async (query) => {
        const { result } = renderSuggestions(query)

        await passDebounce()

        expect(result.current.status).toBe('idle')
        expect(result.current.response).toBeUndefined()
        expect(searchAddressMock).not.toHaveBeenCalled()
      },
    )
  })

  describe('debounce', () => {
    it('given a query of 3 or more characters, when less than 300 ms have passed, then no request is sent', async () => {
      renderSuggestions('Torstr.')

      await advanceTime(SEARCH_DEBOUNCE_MS - 1)

      expect(searchAddressMock).not.toHaveBeenCalled()
    })

    it('given a query of 3 or more characters, when 300 ms have passed, then exactly one request with that query is sent', async () => {
      renderSuggestions('Torstr.')

      await passDebounce()

      expect(searchAddressMock).toHaveBeenCalledTimes(1)
      expect(searchAddressMock).toHaveBeenCalledWith('Torstr.', expect.any(AbortSignal))
    })

    it('given typing within 300 ms, when the query changes, then the timer restarts and only the last query is sent', async () => {
      const { rerender } = renderSuggestions('Torst')
      await advanceTime(200)
      rerender({ query: 'Torstr' })
      await advanceTime(200)
      rerender({ query: 'Torstr.' })
      await advanceTime(SEARCH_DEBOUNCE_MS - 1)

      expect(searchAddressMock).not.toHaveBeenCalled()

      await advanceTime(1)

      expect(searchAddressMock).toHaveBeenCalledTimes(1)
      expect(searchAddressMock).toHaveBeenCalledWith('Torstr.', expect.any(AbortSignal))
    })
  })

  describe('status', () => {
    it('given a sent request, when the answer is pending, then the status is loading', async () => {
      searchAddressMock.mockReturnValue(deferred<SearchOutcome>().promise)
      const { result } = renderSuggestions('Torstr 1')

      await passDebounce()

      expect(result.current.status).toBe('loading')
    })

    it('given a pending request, when an answer arrives, then the status is answer with the response', async () => {
      const answer = deferred<SearchOutcome>()
      searchAddressMock.mockReturnValue(answer.promise)
      const { result } = renderSuggestions('Torstr 1')
      await passDebounce()

      answer.resolve({ kind: 'answer', response: candidatesResponse })
      await flushPromises()

      expect(result.current.status).toBe('answer')
      expect(result.current.response).toEqual(candidatesResponse)
    })

    it('given the server rejects the query, when the outcome arrives, then the status is invalid', async () => {
      searchAddressMock.mockResolvedValue({ kind: 'invalid' })
      const { result } = renderSuggestions('...')

      await passDebounce()

      expect(result.current.status).toBe('invalid')
      expect(result.current.response).toBeUndefined()
    })

    it('given the search fails, when the outcome arrives, then the status is failed', async () => {
      searchAddressMock.mockResolvedValue({ kind: 'failed' })
      const { result } = renderSuggestions('Torstr 1')

      await passDebounce()

      expect(result.current.status).toBe('failed')
      expect(result.current.response).toBeUndefined()
    })
  })

  describe('abort and order', () => {
    it('given a pending request, when a new query is sent, then the previous request is aborted', async () => {
      searchAddressMock.mockReturnValue(deferred<SearchOutcome>().promise)
      const { rerender } = renderSuggestions('Torstr')
      await passDebounce()
      expect(signalOfCall(0).aborted).toBe(false)

      rerender({ query: 'Torstr 1' })
      await passDebounce()

      expect(searchAddressMock).toHaveBeenCalledTimes(2)
      expect(signalOfCall(0).aborted).toBe(true)
      expect(signalOfCall(1).aborted).toBe(false)
    })

    it('given two requests, when the answer to the old query arrives after the new one, then the newer answer is kept', async () => {
      const oldAnswer = deferred<SearchOutcome>()
      const newAnswer = deferred<SearchOutcome>()
      searchAddressMock.mockReturnValueOnce(oldAnswer.promise).mockReturnValueOnce(newAnswer.promise)
      const { result, rerender } = renderSuggestions('Jungfernst')
      await passDebounce()
      rerender({ query: 'Jungfernstieg 1' })
      await passDebounce()

      newAnswer.resolve({ kind: 'answer', response: matchResponse })
      await flushPromises()
      oldAnswer.resolve({ kind: 'answer', response: notFoundResponse })
      await flushPromises()

      expect(result.current.status).toBe('answer')
      expect(result.current.response).toEqual(matchResponse)
    })

    it('given an aborted request, when it rejects with an AbortError, then the status is not failed', async () => {
      const oldAnswer = deferred<SearchOutcome>()
      const newAnswer = deferred<SearchOutcome>()
      searchAddressMock.mockReturnValueOnce(oldAnswer.promise).mockReturnValueOnce(newAnswer.promise)
      const { result, rerender } = renderSuggestions('Jungfernst')
      await passDebounce()
      rerender({ query: 'Jungfernstieg 1' })
      await passDebounce()

      oldAnswer.reject(new DOMException('The operation was aborted.', 'AbortError'))
      await flushPromises()
      newAnswer.resolve({ kind: 'answer', response: matchResponse })
      await flushPromises()

      expect(result.current.status).toBe('answer')
      expect(result.current.response).toEqual(matchResponse)
    })
  })

  describe('clearing', () => {
    it('given an answer, when the query is cleared, then the status returns to idle and the old answer is dropped', async () => {
      const { result, rerender } = renderSuggestions('Torstr 1')
      await passDebounce()
      expect(result.current.status).toBe('answer')

      rerender({ query: '' })

      expect(result.current.status).toBe('idle')
      expect(result.current.response).toBeUndefined()
    })

    it('given an answer, when the query is shortened below 3 characters, then no request is sent and the old answer is dropped', async () => {
      const { result, rerender } = renderSuggestions('Torstr 1')
      await passDebounce()

      rerender({ query: 'To' })
      await passDebounce()

      expect(searchAddressMock).toHaveBeenCalledTimes(1)
      expect(result.current.status).toBe('idle')
      expect(result.current.response).toBeUndefined()
    })
  })
})
