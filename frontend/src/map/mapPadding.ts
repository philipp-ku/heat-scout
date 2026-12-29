import type { PaddingOptions } from 'maplibre-gl'
import { hasShortIntroduction, isLowViewport, isStackedLayout, rem } from './layout.ts'

export interface Viewport {
  readonly width: number
  readonly height: number
}

// Space that the cards of App.css and the credits cover, including the gaps around them.
// The bottom has room for the open legend only in wide and high viewports.
const WIDE = { left: rem(28), bottom: rem(27.5), bottomIfLow: rem(16) }
const STACKED = { top: rem(1), bottom: rem(17.5) }
// The address card in the stacked layout: with a result up to this share of the height, otherwise
// with search field, introduction and disclaimer. The lower the viewport, the less is shown of the
// introduction.
const RESULT_CARD_HEIGHT_SHARE = 0.45
const START_CARD_HEIGHT = rem(16.5)
const SHORT_START_CARD_HEIGHT = rem(12)
const START_CARD_HEIGHT_WITHOUT_INTRODUCTION = rem(8)
// The panel in the wide layout with the gap next to it, and the credits below the cards.
const WIDE_PANEL_WIDTH = rem(23)
const WIDE_CREDITS_HEIGHT = rem(4)

// The marker stands on the location, so it needs its height above the centre of the free part.
const MARKER_HEIGHT_PX = 41
const MARKER_WIDTH_PX = 27
const MIN_FREE_HEIGHT_PX = 16

/** The current size of the page, which the map fills. */
export function currentViewport(): Viewport {
  return { width: window.innerWidth, height: window.innerHeight }
}

/** The space at the edges of the map to leave out, so that a marker is in the free part of it. */
export function freeMapPadding({ width, height }: Viewport, hasResult: boolean): Required<PaddingOptions> {
  if (isStackedLayout(width)) {
    const addressCardHeight = hasResult ? height * RESULT_CARD_HEIGHT_SHARE : startCardHeight(height)
    const top = STACKED.top + addressCardHeight + MARKER_HEIGHT_PX
    return { ...keepFreeHeight(height, top, STACKED.bottom), left: 0, right: 0 }
  }
  const bottom = isLowViewport(height) ? WIDE.bottomIfLow : WIDE.bottom
  return { ...keepFreeHeight(height, MARKER_HEIGHT_PX, bottom), left: WIDE.left, right: 0 }
}

/** Whether a marker at the point of the page is covered by a card or the credits while a result is shown. */
export function isMarkerCovered(
  { x, y }: { readonly x: number; readonly y: number },
  viewport: Viewport,
): boolean {
  const { width, height } = viewport
  const { top, bottom, left } = freeMapPadding(viewport, true)
  const isBesidePanel = !isStackedLayout(width) && x < width - WIDE_PANEL_WIDTH - MARKER_WIDTH_PX / 2
  const coveredBottom = isBesidePanel ? WIDE_CREDITS_HEIGHT : bottom
  return x < left || x > width || y < top || y > height - coveredBottom
}

function startCardHeight(viewportHeight: number): number {
  if (isLowViewport(viewportHeight)) {
    return START_CARD_HEIGHT_WITHOUT_INTRODUCTION
  }
  return hasShortIntroduction(viewportHeight) ? SHORT_START_CARD_HEIGHT : START_CARD_HEIGHT
}

/** Shrinks both paddings in proportion if they would not leave enough of a low viewport. */
function keepFreeHeight(height: number, top: number, bottom: number) {
  const scale = Math.min(1, (height - MIN_FREE_HEIGHT_PX) / (top + bottom))
  return { top: top * scale, bottom: bottom * scale }
}
