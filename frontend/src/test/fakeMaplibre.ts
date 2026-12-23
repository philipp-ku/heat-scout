// Test double for 'maplibre-gl': jsdom has no WebGL, so the real map cannot be created in tests.
// Use it with `vi.mock('maplibre-gl', () => import('../test/fakeMaplibre'))` and inspect
// `fakeMaps` to see which maps were created and removed.
import { vi } from 'vitest'

export interface FakeMapOptions {
  container: HTMLElement | string
  [option: string]: unknown
}

export class FakeMap {
  readonly options: FakeMapOptions
  readonly remove = vi.fn()
  readonly on = vi.fn().mockReturnThis()
  readonly off = vi.fn().mockReturnThis()
  readonly once = vi.fn().mockReturnThis()
  readonly addControl = vi.fn().mockReturnThis()
  readonly resize = vi.fn().mockReturnThis()

  constructor(options: FakeMapOptions) {
    this.options = options
    fakeMaps.push(this)
  }
}

export const fakeMaps: FakeMap[] = []

export function resetFakeMaps(): void {
  fakeMaps.length = 0
}

// maplibre-gl 6 has named exports only (no default export), so the fake mirrors that.
export const Map = FakeMap

// Global setup functions of maplibre-gl, called by map/mapLibreSetup.ts.
export const setWorkerUrl = vi.fn()
export const addProtocol = vi.fn()
