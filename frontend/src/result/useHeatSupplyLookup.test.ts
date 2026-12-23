import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { type LookupOutcome, lookUpHeatSupplyArea } from '../api/lookUpHeatSupplyArea.ts'
import type { GeoJsonPoint } from '../api/types.ts'
import { deferred } from '../test/deferred.ts'
import {
  berlinInsideResponse,
  hamburgInsideResponse,
  rathausmarkt1Location,
  unterDenLinden1Location,
} from '../test/lookupFixtures.ts'
import { useHeatSupplyLookup } from './useHeatSupplyLookup.ts'

vi.mock('../api/lookUpHeatSupplyArea.ts', () => ({ lookUpHeatSupplyArea: vi.fn() }))

const lookUpMock = vi.mocked(lookUpHeatSupplyArea)

function renderLookup(initialLocation: GeoJsonPoint | undefined) {
  return renderHook(({ location }: { location: GeoJsonPoint | undefined }) => useHeatSupplyLookup(location), {
    initialProps: { location: initialLocation },
  })
}

function signalOfCall(index: number): AbortSignal {
  return lookUpMock.mock.calls[index][1]
}

/** A lookup that never answers on its own and rejects with an AbortError when its signal aborts. */
function pendingUntilAborted(_location: GeoJsonPoint, signal: AbortSignal): Promise<LookupOutcome> {
  return new Promise((_resolve, reject) => {
    signal.addEventListener('abort', () => reject(new DOMException('The operation was aborted.', 'AbortError')))
  })
}

async function settle(): Promise<void> {
  await act(async () => {
    await Promise.resolve()
  })
}

describe('useHeatSupplyLookup', () => {
  beforeEach(() => {
    lookUpMock.mockReset()
    lookUpMock.mockResolvedValue({ kind: 'answer', response: berlinInsideResponse })
  })

  it('given no location, when rendered, then it is idle without a response and sends no request', async () => {
    const { result } = renderLookup(undefined)

    await settle()

    expect(result.current).toEqual({ status: 'idle' })
    expect(lookUpMock).not.toHaveBeenCalled()
  })

  it('given a location, when the answer is pending, then it is loading and has looked up exactly that location', () => {
    lookUpMock.mockReturnValue(deferred<LookupOutcome>().promise)

    const { result } = renderLookup(unterDenLinden1Location)

    expect(result.current.status).toBe('loading')
    expect(result.current.response).toBeUndefined()
    expect(lookUpMock).toHaveBeenCalledTimes(1)
    expect(lookUpMock).toHaveBeenCalledWith(unterDenLinden1Location, expect.any(AbortSignal))
  })

  it('given a location, when the answer arrives, then it returns the answer with the response', async () => {
    const { result } = renderLookup(unterDenLinden1Location)

    await waitFor(() => expect(result.current.status).toBe('answer'))

    expect(result.current.response).toEqual(berlinInsideResponse)
  })

  it.each<{ name: string; outcome: () => Promise<LookupOutcome> }>([
    { name: 'failed', outcome: () => Promise.resolve({ kind: 'failed' }) },
    { name: 'invalid', outcome: () => Promise.resolve({ kind: 'invalid' }) },
    { name: 'an unexpected rejection', outcome: () => Promise.reject(new Error('unexpected')) },
  ])('given a location, when the lookup ends with $name, then it is failed without a response', async ({ outcome }) => {
    lookUpMock.mockImplementation(outcome)

    const { result } = renderLookup(unterDenLinden1Location)

    await waitFor(() => expect(result.current.status).toBe('failed'))
    expect(result.current.response).toBeUndefined()
  })

  it('given a pending lookup, when the location changes, then the old request is aborted and the new location is looked up', async () => {
    lookUpMock.mockImplementationOnce(pendingUntilAborted)
    lookUpMock.mockResolvedValueOnce({ kind: 'answer', response: hamburgInsideResponse })
    const { result, rerender } = renderLookup(unterDenLinden1Location)

    rerender({ location: rathausmarkt1Location })

    expect(signalOfCall(0).aborted).toBe(true)
    expect(lookUpMock).toHaveBeenLastCalledWith(rathausmarkt1Location, expect.any(AbortSignal))
    await waitFor(() => expect(result.current.status).toBe('answer'))
    expect(result.current.response).toEqual(hamburgInsideResponse)
  })

  it('given the location changed, when the answer for the old location arrives late, then it is ignored', async () => {
    const first = deferred<LookupOutcome>()
    const second = deferred<LookupOutcome>()
    lookUpMock.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    const { result, rerender } = renderLookup(unterDenLinden1Location)
    rerender({ location: rathausmarkt1Location })

    second.resolve({ kind: 'answer', response: hamburgInsideResponse })
    await waitFor(() => expect(result.current.status).toBe('answer'))
    first.resolve({ kind: 'answer', response: berlinInsideResponse })
    await settle()

    expect(result.current.response).toEqual(hamburgInsideResponse)
  })

  it('given the location changed, when the old request is aborted, then the abort is not reported as failure', async () => {
    const second = deferred<LookupOutcome>()
    lookUpMock.mockImplementationOnce(pendingUntilAborted).mockReturnValueOnce(second.promise)
    const { result, rerender } = renderLookup(unterDenLinden1Location)

    rerender({ location: rathausmarkt1Location })
    await settle()

    expect(result.current.status).toBe('loading')

    second.resolve({ kind: 'answer', response: hamburgInsideResponse })
    await waitFor(() => expect(result.current.status).toBe('answer'))
  })

  it('given a pending lookup, when the hook unmounts, then the request is aborted', () => {
    lookUpMock.mockImplementation(pendingUntilAborted)
    const { unmount } = renderLookup(unterDenLinden1Location)

    unmount()

    expect(signalOfCall(0).aborted).toBe(true)
  })

  it('given an answer, when the location is removed, then it is idle again without a response', async () => {
    const { result, rerender } = renderLookup(unterDenLinden1Location)
    await waitFor(() => expect(result.current.status).toBe('answer'))

    rerender({ location: undefined })

    expect(result.current).toEqual({ status: 'idle' })
    expect(lookUpMock).toHaveBeenCalledTimes(1)
  })
})
