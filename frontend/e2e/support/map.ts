// Helpers to observe the map from outside: the app does not expose its MapLibre instance.
import { expect, type Locator, type Page } from '@playwright/test'

// An empty map or one without tiles has one or two colours in its middle; land, water, roads and
// smoothed labels have many more.
const COLOURS_OF_A_DRAWN_MAP = 20
const WHITE = 0xffffffff

// Hides everything that lies on the map, so that a screenshot shows the drawn map only.
const MAP_ONLY =
  '#root *:not(:has(.maplibregl-canvas), .maplibregl-canvas) { visibility: hidden !important }'

type Rgb = readonly [red: number, green: number, blue: number]

/** A place on the map: its marker or a point of the page. */
type Place = Locator | { readonly x: number; readonly y: number }

/** The middle of the page, which always shows the map, even if a card lies on it. */
export function middleOf(page: Page): { x: number; y: number } {
  const { width, height } = viewportOf(page)
  return { x: width / 2, y: height / 2 }
}

function viewportOf(page: Page): { width: number; height: number } {
  const viewport = page.viewportSize()
  if (viewport === null) {
    throw new Error('the page has no fixed viewport')
  }
  return viewport
}

/** Waits until the middle of the page shows a drawn map, not only the background colour. */
export async function waitForDrawnMap(page: Page): Promise<void> {
  await expect
    .poll(() => coloursInTheMiddle(page), { message: 'number of colours in the middle of the map' })
    .toBeGreaterThan(COLOURS_OF_A_DRAWN_MAP)
}

/** Counts the colours in the middle of the page, away from the search card and the credits. */
async function coloursInTheMiddle(page: Page): Promise<number> {
  const { width, height } = viewportOf(page)
  const clip = { x: width * 0.1, y: height * 0.35, width: width * 0.8, height: height * 0.25 }
  const pixels = await pixelsOf(page, await page.screenshot({ clip, style: MAP_ONLY }))
  return new Set(pixels).size
}

/**
 * The share of the map around a place, from 0 to 1, that is covered by an area of a colour. The
 * areas have 75 % opacity, so the base map below shifts each channel by up to a quarter.
 */
export async function shareOfAreaColour(page: Page, place: Place, colour: Rgb): Promise<number> {
  const { pixels } = await mapAround(page, place)
  const covered = pixels.filter((pixel) =>
    channels(pixel).every((value, index) => {
      const lowest = colour[index] * 0.75
      return value >= lowest - 2 && value <= lowest + 255 * 0.25 + 2
    }),
  )
  return covered.length / pixels.length
}

/**
 * How often the brightness changes between light and dark along a typical row of the map around
 * a place: many times on hatched areas, hardly ever on areas of one colour.
 */
export async function stripesAround(page: Page, place: Place): Promise<number> {
  const { pixels, width } = await mapAround(page, place)
  const brightness = pixels.map((pixel) => channels(pixel).reduce((sum, value) => sum + value, 0) / 3)
  const rows = Array.from({ length: pixels.length / width }, (_, row) =>
    changesOfBrightness(brightness.slice(row * width, (row + 1) * width)),
  )
  return rows.toSorted((a, b) => a - b)[Math.floor(rows.length / 2)]
}

function changesOfBrightness(row: number[]): number {
  const darkest = Math.min(...row)
  const lightest = Math.max(...row)
  // A user would not notice a smaller difference.
  if (lightest - darkest < 10) {
    return 0
  }
  const isLight = row.map((value) => value > (darkest + lightest) / 2)
  return isLight.filter((light, index) => index > 0 && light !== isLight[index - 1]).length
}

/** The pixels of the map around a place without anything that lies on the map. */
async function mapAround(page: Page, place: Place): Promise<{ pixels: number[]; width: number }> {
  const { x, y } = 'boundingBox' in place ? await middleOfMarker(place) : place
  const clip = { x: Math.round(x) - 60, y: Math.round(y) - 15, width: 120, height: 30 }
  return { pixels: await pixelsOf(page, await page.screenshot({ clip, style: MAP_ONLY })), width: clip.width }
}

async function middleOfMarker(marker: Locator): Promise<{ x: number; y: number }> {
  const box = await marker.boundingBox()
  if (box === null) {
    throw new Error('the marker is not visible')
  }
  return { x: box.x + box.width / 2, y: box.y + box.height / 2 }
}

function channels(pixel: number): Rgb {
  return [pixel & 0xff, (pixel >> 8) & 0xff, (pixel >> 16) & 0xff]
}

/** The corners of the marker that are outside the viewport or covered by a card or the credits. */
export function coveredCorners(marker: Locator): Promise<{ x: number; y: number }[]> {
  return marker.evaluate((element) => {
    const { left, right, top, bottom } = element.getBoundingClientRect()
    const covers = [...document.querySelectorAll('.app-card, .map-panel, .maplibregl-ctrl-attrib')].map((cover) =>
      cover.getBoundingClientRect(),
    )
    const corners = [left, right].flatMap((x) => [top, bottom].map((y) => ({ x, y })))
    return corners.filter(
      ({ x, y }) =>
        x < 0 || y < 0 || x > innerWidth || y > innerHeight ||
        covers.some((cover) => x >= cover.left && x <= cover.right && y >= cover.top && y <= cover.bottom),
    )
  })
}

/** Whether the first row of the page is blank, i.e. white from left to right. */
export async function isTopEdgeBlank(page: Page): Promise<boolean> {
  // Only a screenshot of the whole page shows what the browser leaves out, one with a clip does not.
  const pixels = await pixelsOf(page, await page.screenshot(), 1)
  return pixels.every((pixel) => pixel === WHITE)
}

/** The colours of the first rows of a screenshot, by default of all rows. */
function pixelsOf(page: Page, screenshot: Buffer, rows?: number): Promise<number[]> {
  return page.evaluate(
    async ([base64, maxRows]) => {
      const bytes = Uint8Array.from(atob(base64), (character) => character.charCodeAt(0))
      const bitmap = await createImageBitmap(new Blob([bytes], { type: 'image/png' }))
      const context = new OffscreenCanvas(bitmap.width, bitmap.height).getContext('2d')!
      context.drawImage(bitmap, 0, 0)
      const { data } = context.getImageData(0, 0, bitmap.width, maxRows ?? bitmap.height)
      return [...new Uint32Array(data.buffer)]
    },
    [screenshot.toString('base64'), rows] as const,
  )
}
