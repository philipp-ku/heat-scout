import type { PaddingOptions } from 'maplibre-gl'
import { isLowViewport, isStackedLayout, rem } from './layout.ts'

export interface Viewport {
  readonly width: number
  readonly height: number
}

// Space that the cards of App.css and the credits cover, including the gaps around them.
// The bottom has room for the open legend only in wide and high viewports.
const WIDE = { left: rem(28), bottom: rem(27), bottomIfLow: rem(15) }
const STACKED = { top: rem(1), bottom: rem(15) }
const ADDRESS_CARD_HEIGHT_SHARE = 0.45

// The marker stands on the location, so it needs its height above the centre of the free part.
const MARKER_HEIGHT_PX = 41
const MIN_FREE_HEIGHT_PX = 16

// STUB (#96): both functions ignore `_hasResult`; it becomes a required parameter `hasResult`.

/** The padding for the current size of the page. */
export function currentMapPadding(_hasResult?: boolean): PaddingOptions {
  return freeMapPadding({ width: window.innerWidth, height: window.innerHeight })
}

/** The space at the edges of the map to leave out, so that a marker is in the free part of it. */
export function freeMapPadding({ width, height }: Viewport, _hasResult?: boolean): PaddingOptions {
  if (isStackedLayout(width)) {
    const top = STACKED.top + height * ADDRESS_CARD_HEIGHT_SHARE + MARKER_HEIGHT_PX
    return { ...keepFreeHeight(height, top, STACKED.bottom), left: 0, right: 0 }
  }
  const bottom = isLowViewport(height) ? WIDE.bottomIfLow : WIDE.bottom
  return { ...keepFreeHeight(height, MARKER_HEIGHT_PX, bottom), left: WIDE.left, right: 0 }
}

/** Shrinks both paddings in proportion if they would not leave enough of a low viewport. */
function keepFreeHeight(height: number, top: number, bottom: number) {
  const scale = Math.min(1, (height - MIN_FREE_HEIGHT_PX) / (top + bottom))
  return { top: top * scale, bottom: bottom * scale }
}
