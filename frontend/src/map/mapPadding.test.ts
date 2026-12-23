import { afterEach, describe, expect, it, vi } from 'vitest'
import { currentMapPadding, freeMapPadding, type Viewport } from './mapPadding.ts'

const ADDRESS_CARD_RIGHT_EDGE_PX = 432 // 1rem margin and 26rem width, see App.css
const ADDRESS_CARD_HEIGHT_SHARE = 0.45
const STACKED_CARD_MARGIN_PX = 8
const MARKER_HEIGHT_PX = 41
// Measured in the browser. The panels include the credits and the gap below them.
const SEARCH_CARD_PX = 102
const CLOSED_PANEL_ON_PHONES_PX = 312
const CLOSED_PANEL_IN_LANDSCAPE_PX = 256
const OPEN_PANEL_PX = 440

const STACKED_VIEWPORTS = [
  { width: 375, height: 700 },
  { width: 414, height: 896 },
  { width: 800, height: 1000 },
]

function freePart({ width, height }: Viewport, hasResult: boolean) {
  const { top = 0, right = 0, bottom = 0, left = 0 } = freeMapPadding({ width, height }, hasResult)
  return { width: width - left - right, height: height - top - bottom }
}

/** Top and bottom of a marker whose tip is in the middle of the free part. */
function markerEdges(viewport: Viewport, hasResult: boolean) {
  const { top = 0 } = freeMapPadding(viewport, hasResult)
  const tip = top + freePart(viewport, hasResult).height / 2
  return { top: tip - MARKER_HEIGHT_PX, bottom: tip }
}

describe('freeMapPadding', () => {
  describe.each([true, false])('with result %s', (hasResult) => {
    it.each([
      { width: 801, height: 600 },
      { width: 1280, height: 800 },
      { width: 1920, height: 1080 },
    ])('given a wide viewport of $width x $height, when the padding is read, then the free part is right of the address card and above the open legend', (viewport) => {
      const { left, bottom } = freeMapPadding(viewport, hasResult)

      expect(left).toBeGreaterThanOrEqual(ADDRESS_CARD_RIGHT_EDGE_PX)
      expect(bottom).toBeGreaterThanOrEqual(OPEN_PANEL_PX)
    })

    it.each([
      { width: 801, height: 360 },
      { width: 844, height: 390 },
      { width: 932, height: 430 },
    ])('given a wide but low viewport of $width x $height, when the padding is read, then a marker is above the closed panel', (viewport) => {
      const marker = markerEdges(viewport, hasResult)

      expect(marker.top).toBeGreaterThanOrEqual(0)
      expect(marker.bottom).toBeLessThanOrEqual(viewport.height - CLOSED_PANEL_IN_LANDSCAPE_PX)
    })

    it('given a wide viewport of 480 px height, when the padding is read, then it leaves room for the closed legend only', () => {
      const viewport = { width: 1280, height: 480 }

      const { bottom } = freeMapPadding(viewport, hasResult)

      expect(bottom).toBeGreaterThanOrEqual(CLOSED_PANEL_IN_LANDSCAPE_PX)
      expect(bottom).toBeLessThan(OPEN_PANEL_PX)
      expect(freePart(viewport, hasResult).height).toBeGreaterThan(MARKER_HEIGHT_PX)
    })

    it.each([
      { width: 320, height: 480 },
      { width: 320, height: 568 },
      { width: 375, height: 700 },
      { width: 640, height: 320 },
      { width: 667, height: 375 },
      { width: 800, height: 360 },
      { width: 801, height: 360 },
      { width: 844, height: 390 },
      { width: 1280, height: 800 },
    ])('given a viewport of $width x $height, when the padding is read, then a part of the map stays free', (viewport) => {
      const { top, right, bottom, left } = freeMapPadding(viewport, hasResult)

      expect(Math.min(top!, right!, bottom!, left!)).toBeGreaterThanOrEqual(0)
      expect(Math.max(top!, right!, bottom!, left!)).toBeGreaterThan(0)
      expect(freePart(viewport, hasResult).width).toBeGreaterThan(0)
      expect(freePart(viewport, hasResult).height).toBeGreaterThan(0)
    })
  })

  it.each(STACKED_VIEWPORTS)('given a stacked viewport of $width x $height and a result, when the padding is read, then a marker is between the cards', (viewport) => {
    const marker = markerEdges(viewport, true)

    const cardEnd = STACKED_CARD_MARGIN_PX + viewport.height * ADDRESS_CARD_HEIGHT_SHARE
    expect(marker.top).toBeGreaterThanOrEqual(cardEnd)
    expect(marker.bottom).toBeLessThanOrEqual(viewport.height - CLOSED_PANEL_ON_PHONES_PX)
    expect(freeMapPadding(viewport, true).left).toBeLessThan(ADDRESS_CARD_RIGHT_EDGE_PX)
  })

  it.each(STACKED_VIEWPORTS)('given a stacked viewport of $width x $height without a result, when the padding is read, then only the search field and the panel are kept free', (viewport) => {
    const { top, bottom, left } = freeMapPadding(viewport, false)

    expect(top).toBeGreaterThanOrEqual(SEARCH_CARD_PX)
    // Room for a marker and a gap at most.
    expect(top).toBeLessThanOrEqual(SEARCH_CARD_PX + MARKER_HEIGHT_PX + 2 * STACKED_CARD_MARGIN_PX)
    expect(bottom).toBeGreaterThanOrEqual(CLOSED_PANEL_ON_PHONES_PX)
    expect(left).toBeLessThan(ADDRESS_CARD_RIGHT_EDGE_PX)
  })
})

describe('currentMapPadding', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it.each([true, false])('given a phone and result %s, when the padding is read, then it is the one for the size of the page', (hasResult) => {
    vi.stubGlobal('innerWidth', 375)
    vi.stubGlobal('innerHeight', 700)

    expect(currentMapPadding(hasResult)).toEqual(freeMapPadding({ width: 375, height: 700 }, hasResult))
  })
})
