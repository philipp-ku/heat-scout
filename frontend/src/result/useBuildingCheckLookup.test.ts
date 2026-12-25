import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { lookUpBuildingCheck } from '../api/lookUpBuildingCheck.ts'
import type { PostOutcome } from '../api/postJson.ts'
import type { BuildingCheckLookupResponse, FoundAddress } from '../api/types.ts'
import { jungfernstieg1 } from '../test/addressFixtures.ts'
import { bothPotentialsResponse, noPotentialsResponse } from '../test/buildingCheckFixtures.ts'
import { deferred } from '../test/deferred.ts'
import { useBuildingCheckLookup } from './useBuildingCheckLookup.ts'

vi.mock('../api/lookUpBuildingCheck.ts', () => ({ lookUpBuildingCheck: vi.fn() }))

type Outcome = PostOutcome<BuildingCheckLookupResponse>

const lookUpMock = vi.mocked(lookUpBuildingCheck)

const otherAddress: FoundAddress = {
  ...jungfernstieg1,
  formatted: 'Jungfernstieg 7, 20354 Hamburg',
  houseNumber: 7,
  location: { type: 'Point', coordinates: [9.9921, 53.5531] },
}

function renderLookup(initialAddress: FoundAddress | undefined) {
  return renderHook(({ address }: { address: FoundAddress | undefined }) => useBuildingCheckLookup(address), {
    initialProps: { address: initialAddress },
  })
}

describe('useBuildingCheckLookup', () => {
  beforeEach(() => {
    lookUpMock.mockReset()
    lookUpMock.mockResolvedValue({ kind: 'answer', response: bothPotentialsResponse })
  })

  it('given no address, when rendered, then it is idle and sends no request', () => {
    const { result } = renderLookup(undefined)

    expect(result.current).toEqual({ status: 'idle' })
    expect(lookUpMock).not.toHaveBeenCalled()
  })

  it('given an address, when rendered, then it is loading, and then it returns the answer', async () => {
    const { result } = renderLookup(jungfernstieg1)

    expect(result.current).toEqual({ status: 'loading' })
    await waitFor(() => expect(result.current).toEqual({ status: 'answer', response: bothPotentialsResponse }))
    expect(lookUpMock).toHaveBeenCalledTimes(1)
    const [{ location, city }, signal] = lookUpMock.mock.calls[0]
    expect({ location, city }).toEqual({ location: jungfernstieg1.location, city: 'HAMBURG' })
    expect(signal).toBeInstanceOf(AbortSignal)
  })

  it('given an answer, when rendered again with the same address, then no further request is sent', async () => {
    const { result, rerender } = renderLookup(jungfernstieg1)
    await waitFor(() => expect(result.current.status).toBe('answer'))

    rerender({ address: jungfernstieg1 })

    expect(result.current.status).toBe('answer')
    expect(lookUpMock).toHaveBeenCalledTimes(1)
  })

  it('given an address, when the lookup fails, then it is failed', async () => {
    lookUpMock.mockResolvedValue({ kind: 'failed' })

    const { result } = renderLookup(jungfernstieg1)

    await waitFor(() => expect(result.current).toEqual({ status: 'failed' }))
  })

  it('given a pending lookup, when another address is chosen, then the old request is aborted and its late answer is ignored', async () => {
    const [old, current] = [deferred<Outcome>(), deferred<Outcome>()]
    lookUpMock.mockReturnValueOnce(old.promise).mockReturnValueOnce(current.promise)
    const { result, rerender } = renderLookup(jungfernstieg1)

    rerender({ address: otherAddress })

    expect(lookUpMock.mock.calls[0][1].aborted).toBe(true)
    expect(lookUpMock.mock.calls[1][0].location).toEqual(otherAddress.location)
    current.resolve({ kind: 'answer', response: noPotentialsResponse })
    await waitFor(() => expect(result.current.status).toBe('answer'))
    await act(async () => {
      old.resolve({ kind: 'answer', response: bothPotentialsResponse })
      await old.promise
    })
    expect(result.current.response).toEqual(noPotentialsResponse)
  })
})
