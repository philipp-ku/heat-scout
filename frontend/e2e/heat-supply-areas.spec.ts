// US-205 AC1 to AC3, #77: areas in the style of their category, base year and address marker.
import { expect, type Locator, type Page, type Route } from '@playwright/test'
import { torstrasse11 } from '../src/test/addressFixtures.ts'
import { berlinBoundaryResponse } from '../src/test/lookupFixtures.ts'
import { coveredCorners, shareOfAreaColour, stripesAround } from './support/map.ts'
import { test } from './support/test.ts'

// Colours of the categories, decision 1 of the plan for #77.
const EXISTING = [0xa5, 0x0f, 0x3c] as const
const PLANNED = [0xef, 0x6c, 0x1a] as const

const TILE_DESCRIPTION_URL = '**/api/v1/heat-supply-tiles/tilejson.json'
/** Long enough for the map to become idle and to send a further request. */
const OBSERVATION_PERIOD_MS = 2_000

const MOST_OF_THE_MAP = 0.6
const HATCHED_STRIPES = 4

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

async function selectBerlinAddress(page: Page): Promise<Locator> {
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  return visibleMarker(page)
}

async function visibleMarker(page: Page): Promise<Locator> {
  const marker = page.getByLabel('Selected address')
  await expect(marker).toBeVisible()
  return marker
}

test('given a Berlin address, when the year changes, then the area gets the colour of its category without errors or requests to others', async ({
  page,
  context,
  baseURL,
}) => {
  const remote: string[] = []
  const errors: string[] = []
  context.on('request', (request) => {
    const url = new URL(request.url())
    if (!['data:', 'blob:'].includes(url.protocol) && url.origin !== baseURL) {
      remote.push(url.href)
    }
  })
  page.on('console', (message) => {
    if (message.type() === 'error') {
      errors.push(message.text())
    }
  })
  page.on('pageerror', (error) => errors.push(error.message))
  await page.goto('/')

  const marker = await selectBerlinAddress(page)

  await expect(page.getByRole('radio', { name: '2040' })).toBeChecked()
  await expect.poll(() => shareOfAreaColour(page, marker, PLANNED)).toBeGreaterThan(MOST_OF_THE_MAP)

  await page.getByRole('radio', { name: '2045' }).check()

  await expect.poll(() => shareOfAreaColour(page, marker, EXISTING)).toBeGreaterThan(MOST_OF_THE_MAP)
  await expect(page.getByRole('alert')).toBeHidden()
  expect(remote).toEqual([])
  expect(errors).toEqual([])
})

test('given a Berlin address without information for 2025, when 2025 is selected, then the area is hatched', async ({ page }) => {
  await page.goto('/')
  const marker = await selectBerlinAddress(page)
  await expect.poll(() => shareOfAreaColour(page, marker, PLANNED)).toBeGreaterThan(MOST_OF_THE_MAP)
  expect(await stripesAround(page, marker)).toBeLessThan(HATCHED_STRIPES)

  await page.getByRole('radio', { name: '2025' }).check()

  await expect.poll(() => stripesAround(page, marker)).toBeGreaterThanOrEqual(HATCHED_STRIPES)
})

test('given a long result, when the address is marked, then the marker is in the free part of the map', async ({ page }) => {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: berlinBoundaryResponse }))
  await page.goto('/')

  const marker = await selectBerlinAddress(page)
  await expect(page.getByText('Adjacent area', { exact: true })).toBeAttached()

  await expect(page.getByRole('region', { name: 'Map view' })).toBeVisible()
  await expect.poll(() => coveredCorners(marker)).toEqual([])
})

test('given a phone in landscape, when the address is marked, then the legend is closed and the marker is in the free part', async ({
  page,
}) => {
  await page.setViewportSize({ width: 844, height: 390 })
  await page.goto('/')

  const marker = await selectBerlinAddress(page)

  await expect(page.getByRole('region', { name: 'Map view' })).toBeVisible()
  await expect(page.locator('details', { hasText: 'Legend' })).not.toHaveAttribute('open')
  await expect.poll(() => coveredCorners(marker)).toEqual([])
})

for (const { failing, url } of [
  { failing: 'the description of the tiles', url: '**/api/v1/heat-supply-tiles/tilejson.json' },
  { failing: 'the tiles', url: '**/api/v1/heat-supply-tiles/**/*.mvt' },
]) {
  test(`given ${failing} could not be loaded, when the user moves the map after the API recovered, then the areas replace the message`, async ({
    page,
  }) => {
    let isDown = true
    await page.route(url, (route) => (isDown ? route.fulfill({ status: 503 }) : route.fallback()))
    await page.goto('/')
    const marker = await selectBerlinAddress(page)
    await expect(page.getByRole('alert')).toHaveText('The areas of the heat plan could not be loaded. Please move the map or try again later.')

    isDown = false
    await page.locator('.maplibregl-canvas').press('ArrowUp')

    await expect(page.getByRole('alert')).toBeHidden()
    await expect.poll(() => shareOfAreaColour(page, marker, PLANNED)).toBeGreaterThan(MOST_OF_THE_MAP)
  })
}

test('given a failed tile answer that arrives after the movement, when the map has moved once, then the areas replace the message', async ({
  page,
}) => {
  const lateTileUrl = `**/api/v1/heat-supply-tiles/**/${tilePathAt(torstrasse11.location.coordinates)}.mvt`
  const lateRoutes: Route[] = []
  let isDown = true
  await page.route('**/api/v1/heat-supply-tiles/**/*.mvt', (route) =>
    isDown ? route.fulfill({ status: 503 }) : route.fallback(),
  )
  // Only the first answer is held back; later requests for the same tile are answered at once.
  await page.route(lateTileUrl, (route) => (lateRoutes.length === 0 ? void lateRoutes.push(route) : route.fallback()))
  await page.goto('/')
  const marker = await selectBerlinAddress(page)
  await expect(page.getByRole('alert')).toHaveText('The areas of the heat plan could not be loaded. Please move the map or try again later.')
  await expect.poll(() => lateRoutes.length).toBe(1)
  const [lateRoute] = lateRoutes
  const positionBefore = await marker.boundingBox()

  isDown = false
  await page.locator('.maplibregl-canvas').press('ArrowUp')
  // With reduced motion the map moves in one step, so the movement has ended when the marker has moved.
  await expect.poll(() => marker.boundingBox()).not.toEqual(positionBefore)
  await lateRoute.fulfill({ status: 503 })
  // The request was still pending: there is no answer if the map has cancelled it in the meantime.
  expect((await lateRoute.request().response())?.status()).toBe(503)

  await expect(page.getByRole('alert')).toBeHidden()
  await expect.poll(() => shareOfAreaColour(page, marker, PLANNED)).toBeGreaterThan(MOST_OF_THE_MAP)
})

test('given a failed description of the tiles that arrives after the movement, when the map has moved once, then the areas replace the message', async ({
  page,
}) => {
  const api = await moveMapWhileDescriptionIsPending(page)

  api.recover()
  await api.failPendingDescription()

  await expect(page.getByRole('alert')).toBeHidden()
  await expect.poll(() => shareOfAreaColour(page, api.marker, PLANNED)).toBeGreaterThan(MOST_OF_THE_MAP)
})

test('given a description of the tiles that fails late and once more, when the map does not move, then it is not requested again until the next movement', async ({
  page,
}) => {
  const api = await moveMapWhileDescriptionIsPending(page)

  await api.failPendingDescription()

  await expect.poll(() => api.requestCount()).toBe(3)
  await page.waitForTimeout(OBSERVATION_PERIOD_MS)
  expect(api.requestCount()).toBe(3)
  await expect(page.getByRole('alert')).toHaveText('The areas of the heat plan could not be loaded. Please move the map or try again later.')

  api.recover()
  await page.locator('.maplibregl-canvas').press('ArrowUp')

  await expect(page.getByRole('alert')).toBeHidden()
  await expect.poll(() => shareOfAreaColour(page, api.marker, PLANNED)).toBeGreaterThan(MOST_OF_THE_MAP)
})

interface PendingDescription {
  readonly marker: Locator
  requestCount(): number
  /** Later requests for the description are answered by the API. */
  recover(): void
  failPendingDescription(): Promise<void>
}

/**
 * The first request for the description of the tiles fails at once. Selecting an address starts the
 * second one, and the map moves once more while its answer is held back. Later requests fail until the
 * API has recovered.
 */
async function moveMapWhileDescriptionIsPending(page: Page): Promise<PendingDescription> {
  const routes: Route[] = []
  let isDown = true
  await page.route(TILE_DESCRIPTION_URL, async (route) => {
    routes.push(route)
    if (routes.length !== 2) {
      await (isDown ? route.fulfill({ status: 503 }) : route.fallback())
    }
  })
  await page.goto('/')
  // Without this, the first request could still be pending when the address is selected.
  await expect(page.getByRole('alert')).toHaveText('The areas of the heat plan could not be loaded. Please move the map or try again later.')
  const marker = await selectBerlinAddress(page)
  await expect.poll(() => routes.length).toBe(2)
  const pendingRoute = routes[1]
  const positionBefore = await marker.boundingBox()

  await page.locator('.maplibregl-canvas').press('ArrowUp')
  // With reduced motion the map moves in one step, so the movement has ended when the marker has moved.
  await expect.poll(() => marker.boundingBox()).not.toEqual(positionBefore)

  return {
    marker,
    requestCount: () => routes.length,
    recover: () => {
      isDown = false
    },
    failPendingDescription: async () => {
      await pendingRoute.fulfill({ status: 503 })
      // The request was still pending: there is no answer if the map has cancelled it in the meantime.
      expect((await pendingRoute.request().response())?.status()).toBe(503)
    },
  }
}

/** The tile of the highest zoom level with heat supply areas that contains a position, as z/x/y. */
function tilePathAt([longitude, latitude]: readonly number[]): string {
  const zoom = 14
  const radians = (latitude * Math.PI) / 180
  const x = Math.floor(((longitude + 180) / 360) * 2 ** zoom)
  const y = Math.floor(((1 - Math.asinh(Math.tan(radians)) / Math.PI) / 2) * 2 ** zoom)
  return `${zoom}/${x}/${y}`
}
