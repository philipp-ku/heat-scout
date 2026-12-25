import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from 'vitest'
import { jungfernstieg1, torstrasse1 } from '../test/addressFixtures.ts'
import {
  berlinBuildingCheckResponse,
  bothPotentialsResponse,
  noPotentialsResponse,
} from '../test/buildingCheckFixtures.ts'
import { spyOnConsoleAndStorage } from '../test/privacySpies.ts'
import { lookUpBuildingCheck } from './lookUpBuildingCheck.ts'
import type { BuildingCheckLookupRequest } from './types.ts'

const LOOKUP_URL = '/api/v1/building-check/lookup'

const hamburgRequest: BuildingCheckLookupRequest = { location: jungfernstieg1.location, city: 'HAMBURG' }

function jsonResponse(body: unknown, status = 200, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } })
}

function problemResponse(status: number): Response {
  return jsonResponse({ type: 'about:blank', title: 'Problem', status }, status, 'application/problem+json')
}

describe('lookUpBuildingCheck', () => {
  let fetchMock: Mock<typeof fetch>

  function lookUp(request = hamburgRequest) {
    return lookUpBuildingCheck(request, new AbortController().signal)
  }

  beforeEach(() => {
    fetchMock = vi.fn<typeof fetch>()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  describe('request', () => {
    it('given a location and a city, when looking up, then it POSTs to exactly /api/v1/building-check/lookup, so the URL holds neither of them', async () => {
      fetchMock.mockResolvedValue(jsonResponse(bothPotentialsResponse))

      await lookUp()

      expect(fetchMock).toHaveBeenCalledTimes(1)
      const [url, init] = fetchMock.mock.calls[0]
      expect(url).toBe(LOOKUP_URL)
      expect(init?.method).toBe('POST')
    })

    it('given a complete address, when looking up, then the JSON body holds exactly its location and city', async () => {
      fetchMock.mockResolvedValue(jsonResponse(bothPotentialsResponse))

      await lookUp(jungfernstieg1)

      expect(JSON.parse(String(fetchMock.mock.calls[0][1]?.body))).toEqual({
        location: { type: 'Point', coordinates: [9.9937, 53.5527] },
        city: 'HAMBURG',
      })
    })

    it('given a signal, when looking up, then it is passed to the request', async () => {
      fetchMock.mockResolvedValue(jsonResponse(bothPotentialsResponse))
      const { signal } = new AbortController()

      await lookUpBuildingCheck(hamburgRequest, signal)

      expect(fetchMock.mock.calls[0][1]?.signal).toBe(signal)
    })
  })

  describe('outcome', () => {
    it.each<{ name: string; request: BuildingCheckLookupRequest; response: unknown }>([
      { name: 'values', request: hamburgRequest, response: bothPotentialsResponse },
      { name: 'no information', request: hamburgRequest, response: noPotentialsResponse },
      {
        name: 'the facts of Berlin',
        request: { location: torstrasse1.location, city: 'BERLIN' },
        response: berlinBuildingCheckResponse,
      },
    ])('given status 200 with $name, when looking up, then it returns an answer with the parsed body', async ({ request, response }) => {
      fetchMock.mockResolvedValue(jsonResponse(response))

      expect(await lookUp(request)).toEqual({ kind: 'answer', response })
    })

    it('given status 400, when looking up, then it returns invalid', async () => {
      fetchMock.mockResolvedValue(problemResponse(400))

      expect(await lookUp()).toEqual({ kind: 'invalid' })
    })

    it('given status 500, when looking up, then it returns failed', async () => {
      fetchMock.mockResolvedValue(problemResponse(500))

      expect(await lookUp()).toEqual({ kind: 'failed' })
    })

    it('given the request is aborted, when looking up, then it rejects with an AbortError', async () => {
      fetchMock.mockRejectedValue(new DOMException('The operation was aborted.', 'AbortError'))

      await expect(lookUp()).rejects.toMatchObject({ name: 'AbortError' })
    })
  })

  describe('privacy', () => {
    it('given an answer and a failure, when looking up, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      fetchMock.mockResolvedValueOnce(jsonResponse(bothPotentialsResponse)).mockResolvedValueOnce(problemResponse(500))

      await lookUp()
      await lookUp()

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
    })
  })
})
