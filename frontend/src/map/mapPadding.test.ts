import { describe, expect, it } from 'vitest'
import { freeMapPadding, isMarkerCovered, type Viewport } from './mapPadding.ts'

const ADDRESS_CARD_RIGHT_EDGE_PX = 432 // 1rem margin and 26rem width, see App.css
const ADDRESS_CARD_HEIGHT_SHARE = 0.45
const STACKED_CARD_MARGIN_PX = 8
const MARKER_HEIGHT_PX = 41
// Measured in the browser. The panels include the credits and the gap below them, the start card
// has search field, introduction (#178) and disclaimer (#161), without its margins.
const START_CARD_PX = 266
// The same without the sentence of the introduction, which low viewports do not show.
const LOW_START_CARD_PX = 198
const CLOSED_PANEL_ON_PHONES_PX = 266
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

  it.each(STACKED_VIEWPORTS)('given a stacked viewport of $width x $height without a result, when the padding is read, then only the start card and the panel are kept free', (viewport) => {
    const { top, bottom, left } = freeMapPadding(viewport, false)

    expect(top).toBeGreaterThanOrEqual(STACKED_CARD_MARGIN_PX + START_CARD_PX + MARKER_HEIGHT_PX)
    // Room for a marker and a gap at most.
    expect(top).toBeLessThanOrEqual(START_CARD_PX + MARKER_HEIGHT_PX + 2 * STACKED_CARD_MARGIN_PX)
    expect(bottom).toBeGreaterThanOrEqual(CLOSED_PANEL_ON_PHONES_PX)
    expect(left).toBeLessThan(ADDRESS_CARD_RIGHT_EDGE_PX)
  })

  // The limit is the one of the media query in the style sheet, 40rem.
  it.each([
    { width: 320, height: 568, cardHeight: LOW_START_CARD_PX },
    { width: 375, height: 640, cardHeight: LOW_START_CARD_PX },
    { width: 375, height: 641, cardHeight: START_CARD_PX },
  ])('#178: given $width x $height without a result, when the padding is read, then it fits a start card of $cardHeight px', ({ cardHeight, ...viewport }) => {
    const { top } = freeMapPadding(viewport, false)

    expect(top).toBeGreaterThanOrEqual(STACKED_CARD_MARGIN_PX + cardHeight)
    expect(top).toBeLessThan(cardHeight + MARKER_HEIGHT_PX + 4 * STACKED_CARD_MARGIN_PX)
  })
})

describe('isMarkerCovered', () => {
  const DESKTOP = { width: 1280, height: 800 }
  const PHONE = { width: 375, height: 700 }
  const PHONE_IN_LANDSCAPE = { width: 844, height: 390 }

  it.each([
    { place: 'next to the address card', viewport: DESKTOP, point: { x: 455, y: 400 } },
    { place: 'between the cards', viewport: DESKTOP, point: { x: 700, y: 250 } },
    { place: 'between the cards above the credits', viewport: DESKTOP, point: { x: 700, y: 725 } },
    { place: 'above the panel', viewport: DESKTOP, point: { x: 1200, y: 340 } },
    { place: 'left of the panel', viewport: DESKTOP, point: { x: 890, y: 700 } },
    { place: 'below the top edge', viewport: DESKTOP, point: { x: 700, y: 50 } },
    { place: 'between the cards', viewport: PHONE, point: { x: 187, y: 400 } },
    { place: 'between the cards at the side', viewport: PHONE, point: { x: 40, y: 380 } },
    { place: 'above the panel', viewport: PHONE_IN_LANDSCAPE, point: { x: 600, y: 100 } },
  ])('given $viewport.width x $viewport.height, when the marker stands $place, then it is not covered', ({ viewport, point }) => {
    expect(isMarkerCovered(point, viewport)).toBe(false)
  })

  it.each([
    { place: 'on the address card', viewport: DESKTOP, point: { x: 200, y: 200 } },
    { place: 'below the address card, which can grow', viewport: DESKTOP, point: { x: 200, y: 700 } },
    { place: 'at the edge of the address card', viewport: DESKTOP, point: { x: 440, y: 400 } },
    { place: 'too close to the top edge', viewport: DESKTOP, point: { x: 700, y: 30 } },
    { place: 'on the credits', viewport: DESKTOP, point: { x: 700, y: 750 } },
    { place: 'beyond the right edge of the page', viewport: DESKTOP, point: { x: 1290, y: 200 } },
    { place: 'on the panel', viewport: DESKTOP, point: { x: 1100, y: 500 } },
    { place: 'with its right half on the panel', viewport: DESKTOP, point: { x: 905, y: 600 } },
    { place: 'on the address card', viewport: PHONE, point: { x: 187, y: 200 } },
    { place: 'with its head on the address card', viewport: PHONE, point: { x: 187, y: 350 } },
    { place: 'on the panel', viewport: PHONE, point: { x: 187, y: 500 } },
    { place: 'on the credits', viewport: PHONE, point: { x: 187, y: 680 } },
    { place: 'outside the page', viewport: PHONE, point: { x: -50, y: 400 } },
    { place: 'on the address card', viewport: PHONE_IN_LANDSCAPE, point: { x: 300, y: 100 } },
    { place: 'on the panel', viewport: PHONE_IN_LANDSCAPE, point: { x: 600, y: 200 } },
    { place: 'on the credits', viewport: PHONE_IN_LANDSCAPE, point: { x: 455, y: 360 } },
  ])('given $viewport.width x $viewport.height, when the marker stands $place, then it is covered', ({ viewport, point }) => {
    expect(isMarkerCovered(point, viewport)).toBe(true)
  })

  // Otherwise the map would move again after every click on the same place.
  it.each([
    DESKTOP,
    PHONE,
    PHONE_IN_LANDSCAPE,
    { width: 1920, height: 1080 },
    { width: 801, height: 600 },
    { width: 801, height: 360 },
    { width: 800, height: 360 },
    { width: 320, height: 480 },
  ])('given $width x $height, when the marker stands where the map would move it, then it is not covered', (viewport) => {
    const { top, left } = freeMapPadding(viewport, true)
    const { width, height } = freePart(viewport, true)

    expect(isMarkerCovered({ x: left + width / 2, y: top + height / 2 }, viewport)).toBe(false)
  })
})
