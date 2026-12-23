import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from 'vitest'
import { spyOnConsoleAndStorage } from '../test/privacySpies.ts'
import { postJson } from './postJson.ts'

const URL = '/api/v1/example'
const BODY = { query: 'Torstr 1' }
const ANSWER = { result: 'MATCH', addresses: [] }

function jsonResponse(body: unknown, status = 200, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } })
}

function problemResponse(status: number): Response {
  return jsonResponse({ type: 'about:blank', title: 'Problem', status }, status, 'application/problem+json')
}

describe('postJson', () => {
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
    it('given a URL and a body, when posting, then it POSTs to exactly that URL without a query string', async () => {
      fetchMock.mockResolvedValue(jsonResponse(ANSWER))

      await postJson(URL, BODY, new AbortController().signal)

      expect(fetchMock).toHaveBeenCalledTimes(1)
      const [url, init] = fetchMock.mock.calls[0]
      expect(url).toBe(URL)
      expect(init?.method).toBe('POST')
    })

    it('given a body, when posting, then the body is sent only as JSON in the request body', async () => {
      fetchMock.mockResolvedValue(jsonResponse(ANSWER))

      await postJson(URL, BODY, new AbortController().signal)

      const [url, init] = fetchMock.mock.calls[0]
      expect(JSON.parse(String(init?.body))).toEqual(BODY)
      expect(String(url)).not.toContain('Torstr')
    })

    it('given a body, when posting, then Content-Type and Accept are application/json', async () => {
      fetchMock.mockResolvedValue(jsonResponse(ANSWER))

      await postJson(URL, BODY, new AbortController().signal)

      const headers = new Headers(fetchMock.mock.calls[0][1]?.headers)
      expect(headers.get('Content-Type')).toBe('application/json')
      expect(headers.get('Accept')).toBe('application/json')
    })

    it('given an abort signal, when posting, then the signal is passed to fetch', async () => {
      fetchMock.mockResolvedValue(jsonResponse(ANSWER))
      const signal = new AbortController().signal

      await postJson(URL, BODY, signal)

      expect(fetchMock.mock.calls[0][1]?.signal).toBe(signal)
    })
  })

  describe('outcome', () => {
    it('given status 200, when posting, then it returns an answer with the parsed body', async () => {
      fetchMock.mockResolvedValue(jsonResponse(ANSWER))

      const outcome = await postJson<typeof ANSWER>(URL, BODY, new AbortController().signal)

      expect(outcome).toEqual({ kind: 'answer', response: ANSWER })
    })

    it('given status 400, when posting, then it returns invalid', async () => {
      fetchMock.mockResolvedValue(problemResponse(400))

      const outcome = await postJson(URL, BODY, new AbortController().signal)

      expect(outcome).toEqual({ kind: 'invalid' })
    })

    it.each([404, 500, 503])('given status %i, when posting, then it returns failed', async (status) => {
      fetchMock.mockResolvedValue(problemResponse(status))

      const outcome = await postJson(URL, BODY, new AbortController().signal)

      expect(outcome).toEqual({ kind: 'failed' })
    })

    it('given a network error, when posting, then it returns failed', async () => {
      fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))

      const outcome = await postJson(URL, BODY, new AbortController().signal)

      expect(outcome).toEqual({ kind: 'failed' })
    })

    it('given the request is aborted, when posting, then it rejects with an AbortError', async () => {
      fetchMock.mockRejectedValue(new DOMException('The operation was aborted.', 'AbortError'))
      const controller = new AbortController()
      controller.abort()

      await expect(postJson(URL, BODY, controller.signal)).rejects.toMatchObject({ name: 'AbortError' })
    })
  })

  describe('privacy', () => {
    it('given answers and failures, when posting, then nothing is written to the console or to web storage', async () => {
      const spies = spyOnConsoleAndStorage()
      fetchMock
        .mockResolvedValueOnce(jsonResponse(ANSWER))
        .mockResolvedValueOnce(problemResponse(400))
        .mockResolvedValueOnce(problemResponse(500))
        .mockRejectedValueOnce(new TypeError('Failed to fetch'))

      for (let call = 0; call < 4; call++) {
        await postJson(URL, BODY, new AbortController().signal)
      }

      for (const spy of spies.all) {
        expect(spy).not.toHaveBeenCalled()
      }
      expect(window.localStorage).toHaveLength(0)
      expect(window.sessionStorage).toHaveLength(0)
    })
  })
})
