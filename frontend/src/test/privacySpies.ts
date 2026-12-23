// Spies that record whether code writes to the console or to web storage, to check that the
// typed address text is never logged or stored (US-201 AC4, NFR-001/002).
import { type MockInstance, vi } from 'vitest'

export interface PrivacySpies {
  readonly all: readonly MockInstance[]
}

export function spyOnConsoleAndStorage(): PrivacySpies {
  const all: MockInstance[] = [
    vi.spyOn(console, 'log'),
    vi.spyOn(console, 'info'),
    vi.spyOn(console, 'warn'),
    vi.spyOn(console, 'error'),
    vi.spyOn(console, 'debug'),
    vi.spyOn(console, 'trace'),
    vi.spyOn(Storage.prototype, 'setItem'),
  ]
  return { all }
}
