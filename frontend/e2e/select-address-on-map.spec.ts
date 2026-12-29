// US-206, #124: a click or tap on the map selects the nearest address.
import { expect, type Locator, type Page } from '@playwright/test'
import type { GeoJsonPoint } from '../src/api/types.ts'
import { torstrasse11 } from '../src/test/addressFixtures.ts'
import { coveredCorners } from './support/map.ts'
import { test } from './support/test.ts'

interface Point {
  readonly x: number
  readonly y: number
}

interface Points {
  /** The place that the map shows in the middle of its free part before an address is selected. */
  readonly start: Point
  /** Two places that no card covers, not even the one with a result. */
  readonly free: Point
  readonly otherFree: Point
  /** A free place that the result card covers as soon as it is shown. */
  readonly underResultCard: Point
}

const POINTS: Readonly<Record<string, Points>> = {
  desktop: {
    start: { x: 864, y: 200 },
    free: { x: 700, y: 250 },
    otherFree: { x: 800, y: 300 },
    underResultCard: { x: 200, y: 400 },
  },
  phone: {
    start: { x: 187, y: 286 },
    free: { x: 150, y: 400 },
    otherFree: { x: 220, y: 390 },
    underResultCard: { x: 187, y: 300 },
  },
}

/** The middle of the Berlin heat plan, where the map starts at zoom level 9. */
const START_LONGITUDE = 13.4205
const DEGREES_PER_PIXEL_AT_LEVEL_9 = 360 / (512 * 2 ** 9)

/** Longer than the app waits for the second click of a double click. */
const AFTER_DOUBLE_CLICK_MS = 700

// The map jumps to its target, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

function points(): Points {
  return POINTS[test.info().project.name]
}

function marker(page: Page): Locator {
  return page.getByLabel('Selected address')
}

function searchField(page: Page): Locator {
  return page.getByRole('combobox', { name: 'Address' })
}

/** The places whose nearest address was requested. */
function recordRequestedPlaces(page: Page): GeoJsonPoint[] {
  const places: GeoJsonPoint[] = []
  page.on('request', (request) => {
    if (request.url().endsWith('/api/v1/addresses/nearest')) {
      places.push((request.postDataJSON() as { location: GeoJsonPoint }).location)
    }
  })
  return places
}

/** The pointer over the map: a hand with a finger only where a click selects an address. */
function cursor(page: Page): Promise<string> {
  return page.locator('.maplibregl-canvas').evaluate((canvas) => getComputedStyle(canvas).cursor)
}

async function openMap(page: Page): Promise<void> {
  // The map reacts to clicks as soon as its style has loaded, which adds the heat supply areas.
  const areas = page.waitForResponse('**/tilejson.json')
  await page.goto('/')
  await areas
}

/** Opens the map at street level with an address selected in the search. */
async function openAtStreetLevel(page: Page): Promise<void> {
  await openMap(page)
  await searchField(page).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  await expect(marker(page)).toBeVisible()
  await expect.poll(() => cursor(page)).toBe('pointer')
}

/** Undefined for the moment in which a new marker replaces the previous one. */
async function middleOfMarker(page: Page): Promise<Point | undefined> {
  const box = await marker(page).boundingBox()
  return box ? { x: box.x + box.width / 2, y: box.y + box.height / 2 } : undefined
}

async function expectMarkerAt(page: Page, { x, y }: Point): Promise<void> {
  await expect
    .poll(async () => {
      const middle = await middleOfMarker(page)
      // The pin stands above its location, by less than its height of 41 px.
      return middle && Math.abs(middle.x - x) < 3 && middle.y < y && middle.y > y - 41
    }, { message: `marker at ${x}, ${y}` })
    .toBe(true)
}

/** One zoom level doubles the distance between the marker and the place that the map zooms to. */
async function expectZoomedIn(page: Page, from: Point, around: Point): Promise<void> {
  await expect
    .poll(async () => around.x - ((await middleOfMarker(page))?.x ?? around.x), { message: 'distance to the marker' })
    .toBeGreaterThan(1.9 * (around.x - from.x))
}

test('given the map at street level, when the user clicks two places, then each click selects the address there and the map stays', async ({ page }) => {
  const { free, otherFree } = points()
  const places = recordRequestedPlaces(page)
  await openAtStreetLevel(page)

  await page.mouse.click(free.x, free.y)
  await expectMarkerAt(page, free)
  await page.mouse.click(otherFree.x, otherFree.y)
  await expectMarkerAt(page, otherFree)

  expect(places).toHaveLength(2)
  await expect(marker(page)).toHaveCount(1)
  await expect(searchField(page)).toHaveValue(torstrasse11.formatted)
  await expect(page.getByRole('region', { name: 'Heat supply at this address' }).getByRole('article')).toBeAttached()
})

test('given the start view, when the user clicks a place, then the map zooms in there and the second click selects an address', async ({ page }) => {
  const { start } = points()
  const places = recordRequestedPlaces(page)
  await openMap(page)
  expect(await cursor(page)).toBe('grab')

  await page.mouse.click(start.x - 100, start.y)

  await expect.poll(() => cursor(page)).toBe('pointer')
  expect(places).toEqual([])
  await expect(marker(page)).toHaveCount(0)

  await page.mouse.click(start.x, start.y)

  await expect(marker(page)).toBeVisible()
  await expect(searchField(page)).toHaveValue(torstrasse11.formatted)
  expect(places).toHaveLength(1)
  // The clicked place is now in the middle of the free part of the map.
  const clickedLongitude = START_LONGITUDE - 100 * DEGREES_PER_PIXEL_AT_LEVEL_9
  expect(Math.abs(places[0].coordinates[0] - clickedLongitude)).toBeLessThan(2 * DEGREES_PER_PIXEL_AT_LEVEL_9)
})

test('given a selected address, when the user double-clicks the map, then it only zooms in', async ({ page }) => {
  const { free, otherFree } = points()
  const places = recordRequestedPlaces(page)
  await openAtStreetLevel(page)
  await page.mouse.click(free.x, free.y)
  await expectMarkerAt(page, free)

  await page.mouse.dblclick(otherFree.x, otherFree.y)

  await expectZoomedIn(page, free, otherFree)
  await page.waitForTimeout(AFTER_DOUBLE_CLICK_MS)
  expect(places).toHaveLength(1)
})

test('given the map at street level, when the user drags it, then the pointer is a closed hand and no address is selected', async ({ page }) => {
  const { free, otherFree } = points()
  const places = recordRequestedPlaces(page)
  await openAtStreetLevel(page)

  await page.mouse.move(free.x, free.y)
  await page.mouse.down()
  await page.mouse.move(otherFree.x, otherFree.y, { steps: 5 })
  expect(await cursor(page)).toBe('grabbing')
  await page.mouse.up()

  await page.waitForTimeout(AFTER_DOUBLE_CLICK_MS)
  expect(places).toEqual([])
})

test('given a selected address, when the user clicks its marker, then nothing happens', async ({ page }) => {
  const { free } = points()
  const places = recordRequestedPlaces(page)
  await openAtStreetLevel(page)
  await page.mouse.click(free.x, free.y)
  await expectMarkerAt(page, free)

  await marker(page).click()

  await page.waitForTimeout(AFTER_DOUBLE_CLICK_MS)
  expect(places).toHaveLength(1)
  await expectMarkerAt(page, free)
})

test('given a place that the result card would cover, when the user clicks it, then the map moves the marker to the free part', async ({ page }) => {
  const { start, underResultCard } = points()
  await openMap(page)
  // Without a selected address, so that the place is still free.
  await page.mouse.click(start.x, start.y)
  await expect.poll(() => cursor(page)).toBe('pointer')

  await page.mouse.click(underResultCard.x, underResultCard.y)

  await expect(page.getByRole('region', { name: 'Heat supply at this address' }).getByRole('article')).toBeAttached()
  await expect(marker(page)).toBeVisible()
  await expect.poll(() => coveredCorners(marker(page))).toEqual([])
})

test.describe('with a touch screen', () => {
  test.use({ hasTouch: true })

  test('given the map at street level, when the user taps a place, then the address there is selected', async ({ page }) => {
    const { free } = points()
    const places = recordRequestedPlaces(page)
    await openAtStreetLevel(page)

    await page.touchscreen.tap(free.x, free.y)

    await expectMarkerAt(page, free)
    expect(places).toHaveLength(1)
  })

  test('given a selected address, when the user double-taps the map, then it only zooms in', async ({ page }) => {
    const { free, otherFree } = points()
    const places = recordRequestedPlaces(page)
    await openAtStreetLevel(page)
    await page.touchscreen.tap(free.x, free.y)
    await expectMarkerAt(page, free)

    await page.touchscreen.tap(otherFree.x, otherFree.y)
    await page.touchscreen.tap(otherFree.x, otherFree.y)

    await expectZoomedIn(page, free, otherFree)
    await page.waitForTimeout(AFTER_DOUBLE_CLICK_MS)
    expect(places).toHaveLength(1)
  })
})
