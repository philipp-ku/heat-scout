import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, beforeEach, vi } from 'vitest'
import { initI18n } from '../i18n/i18n.ts'
import { stubMatchMedia } from './mediaQueries.ts'

// Testing Library recognises fake timers only through a global `jest` object. Without it, its
// async wrapper (used by user-event) waits on a faked setTimeout(0) and hangs under
// vi.useFakeTimers(). This shim lets it advance Vitest's fake clock instead.
Object.assign(globalThis, {
  jest: { advanceTimersByTime: (ms: number) => vi.advanceTimersByTime(ms) },
})

// Tests run in English, independent of what jsdom reports as navigator.languages (ADR-0014).
await initI18n('en')

beforeEach(() => {
  stubMatchMedia({ width: 1280, height: 800 })
})

afterEach(() => {
  cleanup()
})
