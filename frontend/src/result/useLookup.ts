import { useEffect, useState } from 'react'
import type { PostOutcome } from '../api/postJson.ts'

export interface Lookup<Answer> {
  readonly status: 'idle' | 'loading' | 'answer' | 'failed'
  readonly response?: Answer
}

interface SettledLookup<Input, Answer> {
  readonly input: Input
  readonly outcome: PostOutcome<Answer>
}

/**
 * Looks up the answer for the given input; every new input object is a new lookup. A new input or
 * unmounting aborts the pending request, so a late answer never replaces the answer for the current
 * input. `lookUp` must be a stable function, because a new one starts the lookup again.
 */
export function useLookup<Input extends object, Answer>(
  input: Input | undefined,
  lookUp: (input: Input, signal: AbortSignal) => Promise<PostOutcome<Answer>>,
): Lookup<Answer> {
  const [settled, setSettled] = useState<SettledLookup<Input, Answer>>()

  if (input === undefined && settled !== undefined) {
    setSettled(undefined)
  }

  useEffect(() => {
    if (input === undefined) {
      return
    }
    const controller = new AbortController()
    void lookUp(input, controller.signal)
      .catch((): PostOutcome<Answer> => ({ kind: 'failed' }))
      .then((outcome) => {
        if (!controller.signal.aborted) {
          setSettled({ input, outcome })
        }
      })
    return () => controller.abort()
  }, [input, lookUp])

  if (input === undefined) {
    return { status: 'idle' }
  }
  return settled?.input === input ? toLookup(settled.outcome) : { status: 'loading' }
}

function toLookup<Answer>(outcome: PostOutcome<Answer>): Lookup<Answer> {
  return outcome.kind === 'answer' ? { status: 'answer', response: outcome.response } : { status: 'failed' }
}
