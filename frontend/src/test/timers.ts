// Helpers for tests that use fake timers (vi.useFakeTimers) for the search debounce.
import { act } from '@testing-library/react'
import { vi } from 'vitest'

/** Debounce delay of the address search in milliseconds (plan for #73). */
export const SEARCH_DEBOUNCE_MS = 300

/**
 * Advances the fake clock inside act() and lets pending promises (mocked API answers,
 * response bodies) settle, so the resulting React state is rendered.
 */
export async function advanceTime(ms: number): Promise<void> {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(ms)
  })
  await act(async () => {
    await vi.advanceTimersByTimeAsync(0)
  })
}

/** Advances the fake clock past the search debounce and settles the answer. */
export function passDebounce(): Promise<void> {
  return advanceTime(SEARCH_DEBOUNCE_MS)
}

/** Lets pending promises settle without moving the fake clock forward. */
export function flushPromises(): Promise<void> {
  return advanceTime(0)
}
