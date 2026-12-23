// STUB (#77, test-writer): only what the tests need to compile. Replaced by the implementer.
import type { PaddingOptions } from 'maplibre-gl'

export interface Viewport {
  readonly width: number
  readonly height: number
}

export function freeMapPadding(_viewport: Viewport): PaddingOptions {
  return { top: 0, right: 0, bottom: 0, left: 0 }
}
