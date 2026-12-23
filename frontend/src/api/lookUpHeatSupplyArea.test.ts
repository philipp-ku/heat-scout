import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from 'vitest'
import {
  berlinInsideResponse,
  berlinNearestResponse,
  noInformationResponse,
  unterDenLinden1Location,
} from '../test/lookupFixtures.ts'
import { spyOnConsoleAndStorage } from '../test/privacySpies.ts'
import { lookUpHeatSupplyArea } from './lookUpHeatSupplyArea.ts'

const LOOKUP_URL = '/api/v1/heat-supply-areas/lookup'

function jsonResponse(body: unknown, status = 200, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } })
}

function problemResponse(status: number): Response {
  return jsonResponse({ type: 'about:blank', title: 'Problem', status }, status, 'application/problem+json')
}

describe('lookUpHeatSupplyArea', () => {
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
    it('given a location, when looking up, then it POSTs to exactly /api/v1/heat-supply-areas/lookup without a query string', async () => {
      fetchMock.mockResolvedValue(jsonResponse(berlinInsideResponse))

      await lookUpHeatSupplyArea(unterDenLinden1Location, new AbortController().signal)

      expect(fetchMock).toHaveBeenCalledTimes(1)
      const [url, init] = fetchMock.mock.calls[0]
      expect(url).toBe(LOOKUP_URL)
      expect(init?.method).toBe('POST')
    })

    it('given a location, when looking up, then exactly {"location": {"type": "Point", "coordinates": [lon, lat]}} is the JSON body and the URL holds no coordinate', async () => {
      fetchMock.mockResolvedValue(jsonResponse(berlinInsideResponse))

      await lookUpHeatSupplyArea(unterDenLinden1Location, new AbortController().signal)

      const [url, init] = fetchMock.mock.calls[0]
      expect(JSON.parse(String(init?.body))).toEqual({
        location: { type: 'Point', coordinates: [13.3969, 52.5172] },
      })
      expect(String(url)).not.toContain('13.3969')
      expect(String(url)).not.toContain('52.5172')
    })

    it('given a location, when looking up, then Content-Type and Accept are application/json and the signal is passed', async () => {
      fetchMock.mockResolvedValue(jsonResponse(berlinInsideResponse))
      const signal = new AbortController().signal

      await lookUpHeatSupplyArea(unterDenLinden1Location, signal)

      const init = fetchMock.mock.calls[0][1]
      const headers = new Headers(init?.headers)
      expect(headers.get('Content-Type')).toBe('application/json')
      expect(headers.get('Accept')).toBe('application/json')
      expect(init?.signal).toBe(signal)
    })
  })

  describe('outcome', () => {
    it.each([
      { result: 'INSIDE', response: berlinInsideResponse },
      { result: 'NEAREST', response: berlinNearestResponse },
      { result: 'NO_INFORMATION', response: noInformationResponse },
    ])('given status 200 with result $result, when looking up, then it returns an answer with the parsed body', async ({ response }) => {
      fetchMock.mockResolvedValue(jsonResponse(response))

      const outcome = await lookUpHeatSupplyArea(unterDenLinden1Location, new AbortController().signal)

      expect(outcome).toEqual({ kind: 'answer', response })
    })

    it('given status 400, when looking up, then it returns invalid', async () => {
      fetchMock.mockResolvedValue(problemResponse(400))

      const outcome = await lookUpHeatSupplyArea(unterDenLinden1Location, new AbortController().signal)

      expect(outcome).toEqual({ kind: 'invalid' })
    })

    it.each([500, 503])('given status %i, when looking up, then it returns failed', async (status) => {
      fetchMock.mockResolvedValue(problemResponse(status))

      const outcome = await lookUpHeatSupplyArea(unterDenLinden1Location, new AbortController().signal)

      expect(outcome).toEqual({ kind: 'failed' })
    })

    it('given a network error, when looking up, then it returns failed', async () => {
      fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))

      const outcome = await lookUpHeatSupplyArea(unterDenLinden1Location, new AbortController().signal)

      expect(outcome).toEqual({ kind: 'failed' })
    })

    it('given the request is aborted, when looking up, then it rejects with an AbortError', async () => {
      fetchMock.mockRejectedValue(new DOMException('The operation was aborted.', 'AbortError'))
      const controller = new AbortController()
      controller.abort()

      await expect(lookUpHeatSupplyArea(unterDenLinden1Location, controller.signal)).rejects.toMatchObject({
        name: 'AbortError',
      })
    })
  })

  describe('privacy', () => {
    it('given an answer and a failure, when looking up, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      fetchMock.mockResolvedValueOnce(jsonResponse(berlinInsideResponse)).mockResolvedValueOnce(problemResponse(500))

      await lookUpHeatSupplyArea(unterDenLinden1Location, new AbortController().signal)
      await lookUpHeatSupplyArea(unterDenLinden1Location, new AbortController().signal)

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
    })
  })
})
