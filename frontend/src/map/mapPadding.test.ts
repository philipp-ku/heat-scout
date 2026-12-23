import { describe, expect, it } from 'vitest'
import { freeMapPadding, type Viewport } from './mapPadding.ts'

const ADDRESS_CARD_RIGHT_EDGE_PX = 432 // 1rem margin and 26rem width, see App.css
const ADDRESS_CARD_HEIGHT_SHARE = 0.45
const MARKER_HEIGHT_PX = 41
// Credits, gap and the panel with a closed legend, measured in the browser.
const CLOSED_PANEL_AND_CREDITS_PX = 190

function freePart({ width, height }: Viewport) {
  const { top = 0, right = 0, bottom = 0, left = 0 } = freeMapPadding({ width, height })
  return { width: width - left - right, height: height - top - bottom }
}

describe('freeMapPadding', () => {
  it.each([
    { width: 801, height: 600 },
    { width: 1280, height: 800 },
    { width: 1920, height: 1080 },
  ])('given a wide viewport of $width x $height, when the padding is read, then the free part is right of the address card', (viewport) => {
    expect(freeMapPadding(viewport).left).toBeGreaterThanOrEqual(ADDRESS_CARD_RIGHT_EDGE_PX)
  })

  it.each([
    { width: 375, height: 700 },
    { width: 414, height: 896 },
    { width: 800, height: 1000 },
  ])('given a stacked viewport of $width x $height, when the padding is read, then the free part is between the cards', (viewport) => {
    const padding = freeMapPadding(viewport)

    expect(padding.top).toBeGreaterThanOrEqual(viewport.height * ADDRESS_CARD_HEIGHT_SHARE)
    expect(padding.bottom).toBeGreaterThan(0)
    expect(padding.left).toBeLessThan(ADDRESS_CARD_RIGHT_EDGE_PX)
  })

  it.each([
    { width: 801, height: 360 },
    { width: 844, height: 390 },
    { width: 932, height: 430 },
  ])('given a wide but low viewport of $width x $height, when the padding is read, then a marker is above the closed panel', (viewport) => {
    const { top = 0 } = freeMapPadding(viewport)

    const markerTip = top + freePart(viewport).height / 2
    expect(markerTip - MARKER_HEIGHT_PX).toBeGreaterThanOrEqual(0)
    expect(markerTip).toBeLessThanOrEqual(viewport.height - CLOSED_PANEL_AND_CREDITS_PX)
  })

  it('given a wide viewport of 480 px height, when the padding is read, then it leaves room for the closed legend only', () => {
    const viewport = { width: 1280, height: 480 }

    expect(freeMapPadding(viewport).bottom).toBeGreaterThanOrEqual(CLOSED_PANEL_AND_CREDITS_PX)
    expect(freePart(viewport).height).toBeGreaterThan(MARKER_HEIGHT_PX)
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
    const { top, right, bottom, left } = freeMapPadding(viewport)

    expect(Math.min(top!, right!, bottom!, left!)).toBeGreaterThanOrEqual(0)
    expect(Math.max(top!, right!, bottom!, left!)).toBeGreaterThan(0)
    expect(freePart(viewport).width).toBeGreaterThan(0)
    expect(freePart(viewport).height).toBeGreaterThan(0)
  })
})
