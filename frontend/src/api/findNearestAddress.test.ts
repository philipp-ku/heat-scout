import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from 'vitest'
import { foundNearby, noneNearbyResponse, torstrasse1 } from '../test/addressFixtures.ts'
import { spyOnConsoleAndStorage } from '../test/privacySpies.ts'
import { findNearestAddress } from './findNearestAddress.ts'
import type { GeoJsonPoint } from './types.ts'

const PLACE: GeoJsonPoint = { type: 'Point', coordinates: [13.41052, 52.52917] }

function jsonResponse(body: unknown, status = 200, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } })
}

function problemResponse(status: number): Response {
  return jsonResponse({ type: 'about:blank', title: 'Problem', status }, status, 'application/problem+json')
}

describe('findNearestAddress', () => {
  let fetchMock: Mock<typeof fetch>

  beforeEach(() => {
    fetchMock = vi.fn<typeof fetch>()
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('given a place, when its address is requested, then the place is POSTed only as JSON body', async () => {
    fetchMock.mockResolvedValue(jsonResponse(foundNearby(torstrasse1)))
    const { signal } = new AbortController()

    await findNearestAddress(PLACE, signal)

    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/v1/addresses/nearest')
    expect(init?.method).toBe('POST')
    expect(JSON.parse(String(init?.body))).toEqual({ location: PLACE })
    expect(new Headers(init?.headers).get('Content-Type')).toBe('application/json')
    expect(init?.signal).toBe(signal)
  })

  it.each([foundNearby(torstrasse1), noneNearbyResponse])(
    'given status 200 with result $result, when the address is requested, then it returns an answer with the parsed body',
    async (response) => {
      fetchMock.mockResolvedValue(jsonResponse(response))

      const outcome = await findNearestAddress(PLACE, new AbortController().signal)

      expect(outcome).toEqual({ kind: 'answer', response })
    },
  )

  it.each([
    { status: 400, kind: 'invalid' },
    { status: 404, kind: 'failed' },
    { status: 500, kind: 'failed' },
    { status: 503, kind: 'failed' },
  ])('given status $status, when the address is requested, then it returns $kind', async ({ status, kind }) => {
    fetchMock.mockResolvedValue(problemResponse(status))

    expect(await findNearestAddress(PLACE, new AbortController().signal)).toEqual({ kind })
  })

  it('given a network error, when the address is requested, then it returns failed', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))

    expect(await findNearestAddress(PLACE, new AbortController().signal)).toEqual({ kind: 'failed' })
  })

  it('given the request is aborted, when the address is requested, then it rejects with an AbortError', async () => {
    fetchMock.mockRejectedValue(new DOMException('The operation was aborted.', 'AbortError'))
    const controller = new AbortController()
    controller.abort()

    await expect(findNearestAddress(PLACE, controller.signal)).rejects.toMatchObject({ name: 'AbortError' })
  })

  it('given answers and failures, when addresses are requested, then nothing is written to the console or to web storage', async () => {
    const spies = spyOnConsoleAndStorage()
    fetchMock
      .mockResolvedValueOnce(jsonResponse(foundNearby(torstrasse1)))
      .mockResolvedValueOnce(problemResponse(400))
      .mockResolvedValueOnce(problemResponse(500))
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))

    for (let call = 0; call < 4; call++) {
      await findNearestAddress(PLACE, new AbortController().signal)
    }

    expect(fetchMock).toHaveBeenCalledTimes(4)
    for (const spy of spies.all) {
      expect(spy).not.toHaveBeenCalled()
    }
  })
})
