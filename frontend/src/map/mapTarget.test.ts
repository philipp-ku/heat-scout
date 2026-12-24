import { describe, expect, it } from 'vitest'
import { jungfernstieg1 } from '../test/addressFixtures.ts'
import type { City } from './heatPlans.ts'
import { HEAT_SUPPLY_MIN_ZOOM } from './heatSupplyLayers.ts'
import { freeMapPadding, type Viewport } from './mapPadding.ts'
import { type TargetCamera, targetCamera } from './mapTarget.ts'

const DESKTOP = { width: 1280, height: 800 }
const LARGE_DESKTOP = { width: 1920, height: 1080 }
const PHONE = { width: 375, height: 700 }
const PHONE_IN_LANDSCAPE = { width: 844, height: 390 }

// Written down again instead of read from HEAT_PLANS, so that wrong bounds do not go unnoticed.
const BERLIN_CORNERS = { southWest: [13.077, 52.33], northEast: [13.764, 52.679] } as const

/** The position in Web Mercator at a zoom level, in pixels from the northwest corner of the world. */
function worldPixels([longitude, latitude]: readonly [number, number], zoom: number) {
  const worldSize = 512 * 2 ** zoom
  const radians = (latitude * Math.PI) / 180
  return {
    x: ((longitude + 180) / 360) * worldSize,
    y: ((1 - Math.asinh(Math.tan(radians)) / Math.PI) / 2) * worldSize,
  }
}

/** Where MapLibre shows a position: the centre of the camera is in the middle of the free part. */
function onScreen(position: readonly [number, number], camera: TargetCamera, viewport: Viewport) {
  const { top = 0, right = 0, bottom = 0, left = 0 } = camera.padding
  const point = worldPixels(position, camera.zoom)
  const center = worldPixels(camera.center, camera.zoom)
  return {
    x: left + (viewport.width - left - right) / 2 + point.x - center.x,
    y: top + (viewport.height - top - bottom) / 2 + point.y - center.y,
  }
}

function planCamera(city: City, viewport: Viewport, hasResult = false): TargetCamera {
  return targetCamera({ kind: 'plan', city }, viewport, hasResult)
}

describe('targetCamera', () => {
  describe('of an address', () => {
    it.each([
      { ...DESKTOP, hasResult: true },
      { ...PHONE, hasResult: true },
      { ...PHONE, hasResult: false },
    ])('given $width x $height and result $hasResult, when the camera is read, then it shows the address at street level', ({ hasResult, ...viewport }) => {
      const camera = targetCamera({ kind: 'address', location: jungfernstieg1.location }, viewport, hasResult)

      expect(camera).toEqual({
        center: jungfernstieg1.location.coordinates,
        zoom: 15,
        padding: freeMapPadding(viewport, hasResult),
      })
    })
  })

  it('given a clicked address, when a new map starts there, then the camera is the one of an address', () => {
    const { location } = jungfernstieg1

    const camera = targetCamera({ kind: 'clickedAddress', location }, DESKTOP, true)

    expect(camera).toEqual(targetCamera({ kind: 'address', location }, DESKTOP, true))
  })

  describe('of a heat plan', () => {
    it('given a large desktop, when Berlin is the target, then the city fills the free part of the map', () => {
      const camera = planCamera('BERLIN', LARGE_DESKTOP)

      const { top = 0, right = 0, bottom = 0, left = 0 } = freeMapPadding(LARGE_DESKTOP, false)
      const southWest = onScreen(BERLIN_CORNERS.southWest, camera, LARGE_DESKTOP)
      const northEast = onScreen(BERLIN_CORNERS.northEast, camera, LARGE_DESKTOP)
      expect(southWest.x).toBeGreaterThanOrEqual(left)
      expect(northEast.x).toBeLessThanOrEqual(LARGE_DESKTOP.width - right)
      // The height is the tighter dimension here, so the city reaches both edges.
      expect(northEast.y).toBeCloseTo(top, 0)
      expect(southWest.y).toBeCloseTo(LARGE_DESKTOP.height - bottom, 0)
      // Measured with MapLibre: 9.54, with a slightly smaller padding at the bottom.
      expect(camera.zoom).toBeGreaterThan(9.45)
      expect(camera.zoom).toBeLessThan(9.6)
    })

    it('given a narrow free part, when Berlin is the target, then the width limits the zoom level', () => {
      const viewport = { width: 1100, height: 1600 }

      const camera = planCamera('BERLIN', viewport)

      expect(camera.zoom).toBeGreaterThan(HEAT_SUPPLY_MIN_ZOOM)
      expect(onScreen(BERLIN_CORNERS.southWest, camera, viewport).x).toBeCloseTo(freeMapPadding(viewport, false).left!, 0)
      expect(onScreen(BERLIN_CORNERS.northEast, camera, viewport).x).toBeCloseTo(viewport.width, 0)
    })

    it.each([DESKTOP, PHONE, PHONE_IN_LANDSCAPE, { width: 320, height: 480 }])(
      'given $width x $height, when a plan does not fit at level 9, then the map still shows areas at level 9',
      (viewport) => {
        expect(planCamera('BERLIN', viewport).zoom).toBe(HEAT_SUPPLY_MIN_ZOOM)
        expect(planCamera('HAMBURG', viewport).zoom).toBe(HEAT_SUPPLY_MIN_ZOOM)
      },
    )

    it.each([DESKTOP, LARGE_DESKTOP, PHONE])(
      'given $width x $height, when Berlin is the target, then its middle is in the middle of the free part',
      (viewport) => {
        const camera = planCamera('BERLIN', viewport)

        // The middle on the map, not of the latitudes: those differ in Web Mercator.
        expect(camera.center[0]).toBeCloseTo(13.4205, 4)
        expect(camera.center[1]).toBeCloseTo(52.50485, 4)
      },
    )

    it('given Hamburg, when it is the target, then the camera is at Hamburg', () => {
      const { center } = planCamera('HAMBURG', DESKTOP)

      expect(center[0]).toBeCloseTo(10.03, 1)
      expect(center[1]).toBeCloseTo(53.565, 1)
    })

    it.each([true, false])('given a phone and result %s, when a plan is the target, then its padding keeps the cards free', (hasResult) => {
      expect(planCamera('BERLIN', PHONE, hasResult).padding).toEqual(freeMapPadding(PHONE, hasResult))
    })
  })
})
