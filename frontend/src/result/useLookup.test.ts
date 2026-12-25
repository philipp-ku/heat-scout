import { act, renderHook, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { PostOutcome } from '../api/postJson.ts'
import { deferred } from '../test/deferred.ts'
import { useLookup } from './useLookup.ts'

interface Input {
  readonly id: string
}

type Outcome = PostOutcome<string>

const first: Input = { id: 'first' }
const second: Input = { id: 'second' }

const lookUp = vi.fn<(input: Input, signal: AbortSignal) => Promise<Outcome>>()

function answer(response: string): Outcome {
  return { kind: 'answer', response }
}

function renderLookup(initialInput: Input | undefined) {
  return renderHook(({ input }: { input: Input | undefined }) => useLookup(input, lookUp), {
    initialProps: { input: initialInput },
  })
}

function signalOfCall(index: number): AbortSignal {
  return lookUp.mock.calls[index][1]
}

async function settle(): Promise<void> {
  await act(async () => {
    await Promise.resolve()
  })
}

describe('useLookup', () => {
  beforeEach(() => {
    lookUp.mockReset()
    lookUp.mockImplementation(async ({ id }) => answer(`answer to ${id}`))
  })

  it('given no input, when rendered, then it is idle and looks nothing up', async () => {
    const { result } = renderLookup(undefined)

    await settle()

    expect(result.current).toEqual({ status: 'idle' })
    expect(lookUp).not.toHaveBeenCalled()
  })

  it('given an input, when the answer is pending, then it is loading, and then it returns the answer', async () => {
    const pending = deferred<Outcome>()
    lookUp.mockReturnValue(pending.promise)

    const { result } = renderLookup(first)

    expect(result.current).toEqual({ status: 'loading' })
    expect(lookUp).toHaveBeenCalledExactlyOnceWith(first, expect.any(AbortSignal))

    pending.resolve(answer('done'))
    await waitFor(() => expect(result.current).toEqual({ status: 'answer', response: 'done' }))
  })

  it.each<{ name: string; outcome: () => Promise<Outcome> }>([
    { name: 'failed', outcome: () => Promise.resolve({ kind: 'failed' }) },
    { name: 'invalid', outcome: () => Promise.resolve({ kind: 'invalid' }) },
    { name: 'an unexpected rejection', outcome: () => Promise.reject(new Error('unexpected')) },
  ])('given an input, when the lookup ends with $name, then it is failed', async ({ outcome }) => {
    lookUp.mockImplementation(outcome)

    const { result } = renderLookup(first)

    await waitFor(() => expect(result.current).toEqual({ status: 'failed' }))
  })

  it('given a pending lookup, when the input changes, then the old request is aborted and its late answer is ignored', async () => {
    const [old, current] = [deferred<Outcome>(), deferred<Outcome>()]
    lookUp.mockReturnValueOnce(old.promise).mockReturnValueOnce(current.promise)
    const { result, rerender } = renderLookup(first)

    rerender({ input: second })

    expect(signalOfCall(0).aborted).toBe(true)
    expect(signalOfCall(1).aborted).toBe(false)
    current.resolve(answer('current'))
    await waitFor(() => expect(result.current.response).toBe('current'))
    old.resolve(answer('old'))
    await settle()
    expect(result.current).toEqual({ status: 'answer', response: 'current' })
  })

  it('given a pending lookup, when the abort rejects the old request, then it is still loading the new input', async () => {
    const old = deferred<Outcome>()
    lookUp.mockReturnValueOnce(old.promise).mockReturnValueOnce(deferred<Outcome>().promise)
    const { result, rerender } = renderLookup(first)
    rerender({ input: second })

    old.reject(new DOMException('The operation was aborted.', 'AbortError'))
    await settle()

    expect(result.current).toEqual({ status: 'loading' })
  })

  it('given an answer, when the input changes, then the old answer disappears at once', async () => {
    const { result, rerender } = renderLookup(first)
    await waitFor(() => expect(result.current.status).toBe('answer'))
    lookUp.mockReturnValue(deferred<Outcome>().promise)

    rerender({ input: second })

    expect(result.current).toEqual({ status: 'loading' })
  })

  it('given an answer, when rendered again, then only a new input object is looked up again', async () => {
    const { result, rerender } = renderLookup(first)
    await waitFor(() => expect(result.current.status).toBe('answer'))

    rerender({ input: first })
    expect(lookUp).toHaveBeenCalledTimes(1)

    rerender({ input: { ...first } })
    expect(lookUp).toHaveBeenCalledTimes(2)
    await waitFor(() => expect(result.current.status).toBe('answer'))
  })

  it('given an answer, when the input is removed, then it is idle without a response', async () => {
    const { result, rerender } = renderLookup(first)
    await waitFor(() => expect(result.current.status).toBe('answer'))

    rerender({ input: undefined })

    expect(result.current).toEqual({ status: 'idle' })
  })

  it('given a pending lookup, when the hook unmounts, then the request is aborted', () => {
    lookUp.mockReturnValue(deferred<Outcome>().promise)
    const { unmount } = renderLookup(first)

    unmount()

    expect(signalOfCall(0).aborted).toBe(true)
  })
})
