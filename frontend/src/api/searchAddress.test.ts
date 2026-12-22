import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from 'vitest'
import {
  candidatesResponse,
  matchResponse,
  notFoundResponse,
  outsideCoverageResponse,
} from '../test/addressFixtures.ts'
import { spyOnConsoleAndStorage } from '../test/privacySpies.ts'
import { searchAddress } from './searchAddress.ts'

const SEARCH_URL = '/api/v1/addresses/search'

function jsonResponse(body: unknown, status = 200, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } })
}

function problemResponse(status: number): Response {
  return jsonResponse({ type: 'about:blank', title: 'Problem', status }, status, 'application/problem+json')
}

describe('searchAddress', () => {
  let fetchMock: Mock<typeof fetch>

  beforeEach(() => {
    fetchMock = vi.fn<typeof fetch>()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  describe('request', () => {
    it('given a query, when searching, then it POSTs to exactly /api/v1/addresses/search without a query string', async () => {
      fetchMock.mockResolvedValue(jsonResponse(candidatesResponse))

      await searchAddress('Torstr 1', new AbortController().signal)

      expect(fetchMock).toHaveBeenCalledTimes(1)
      const [url, init] = fetchMock.mock.calls[0]
      expect(url).toBe(SEARCH_URL)
      expect(init?.method).toBe('POST')
    })

    it('given a query, when searching, then the query is sent only as JSON body {"query": …}', async () => {
      fetchMock.mockResolvedValue(jsonResponse(candidatesResponse))

      await searchAddress('Torstr 1', new AbortController().signal)

      const [url, init] = fetchMock.mock.calls[0]
      expect(JSON.parse(String(init?.body))).toEqual({ query: 'Torstr 1' })
      expect(String(url)).not.toContain('Torstr')
    })

    it('given a query, when searching, then Content-Type and Accept are application/json', async () => {
      fetchMock.mockResolvedValue(jsonResponse(candidatesResponse))

      await searchAddress('Torstr 1', new AbortController().signal)

      const headers = new Headers(fetchMock.mock.calls[0][1]?.headers)
      expect(headers.get('Content-Type')).toBe('application/json')
      expect(headers.get('Accept')).toBe('application/json')
    })

    it('given an abort signal, when searching, then the signal is passed to fetch', async () => {
      fetchMock.mockResolvedValue(jsonResponse(candidatesResponse))
      const signal = new AbortController().signal

      await searchAddress('Torstr 1', signal)

      expect(fetchMock.mock.calls[0][1]?.signal).toBe(signal)
    })
  })

  describe('outcome', () => {
    it.each([
      { result: 'MATCH', response: matchResponse },
      { result: 'CANDIDATES', response: candidatesResponse },
      { result: 'NOT_FOUND', response: notFoundResponse },
      { result: 'OUTSIDE_COVERAGE', response: outsideCoverageResponse },
    ])('given status 200 with result $result, when searching, then it returns an answer with the parsed body', async ({ response }) => {
      fetchMock.mockResolvedValue(jsonResponse(response))

      const outcome = await searchAddress('Torstr 1', new AbortController().signal)

      expect(outcome).toEqual({ kind: 'answer', response })
    })

    it('given status 400 (invalid query), when searching, then it returns invalid', async () => {
      fetchMock.mockResolvedValue(problemResponse(400))

      const outcome = await searchAddress('...', new AbortController().signal)

      expect(outcome).toEqual({ kind: 'invalid' })
    })

    it.each([404, 500, 503])('given status %i, when searching, then it returns failed', async (status) => {
      fetchMock.mockResolvedValue(problemResponse(status))

      const outcome = await searchAddress('Torstr 1', new AbortController().signal)

      expect(outcome).toEqual({ kind: 'failed' })
    })

    it('given a network error, when searching, then it returns failed', async () => {
      fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))

      const outcome = await searchAddress('Torstr 1', new AbortController().signal)

      expect(outcome).toEqual({ kind: 'failed' })
    })

    it('given the request is aborted, when searching, then it rejects with an AbortError', async () => {
      fetchMock.mockRejectedValue(new DOMException('The operation was aborted.', 'AbortError'))
      const controller = new AbortController()
      controller.abort()

      await expect(searchAddress('Torstr 1', controller.signal)).rejects.toMatchObject({ name: 'AbortError' })
    })
  })

  describe('privacy', () => {
    it('given answers and failures, when searching, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      fetchMock
        .mockResolvedValueOnce(jsonResponse(candidatesResponse))
        .mockResolvedValueOnce(problemResponse(400))
        .mockResolvedValueOnce(problemResponse(500))
        .mockRejectedValueOnce(new TypeError('Failed to fetch'))

      for (let call = 0; call < 4; call++) {
        await searchAddress('Torstr 1', new AbortController().signal)
      }

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
    })
  })
})
