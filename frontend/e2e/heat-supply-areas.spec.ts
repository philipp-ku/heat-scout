// US-205 AC1 to AC3, #77: areas in the style of their category, base year and address marker.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import { berlinBoundaryResponse } from '../src/test/lookupFixtures.ts'
import { shareOfAreaColour, stripesAroundMarker } from './support/map.ts'
import { test } from './support/test.ts'

// Colours of the categories, decision 1 of the plan for #77.
const EXISTING = [0xa5, 0x0f, 0x3c] as const
const PLANNED = [0xef, 0x6c, 0x1a] as const

const MOST_OF_THE_MAP = 0.6
const HATCHED_STRIPES = 4

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

async function selectBerlinAddress(page: Page): Promise<Locator> {
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  return visibleMarker(page)
}

async function selectHamburgAddress(page: Page): Promise<Locator> {
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()
  return visibleMarker(page)
}

async function visibleMarker(page: Page): Promise<Locator> {
  const marker = page.getByLabel('Selected address')
  await expect(marker).toBeVisible()
  return marker
}

/** The corners of the marker that are outside the viewport or covered by a card or the credits. */
function coveredCorners(marker: Locator): Promise<{ x: number; y: number }[]> {
  return marker.evaluate((element) => {
    const { left, right, top, bottom } = element.getBoundingClientRect()
    const covers = [...document.querySelectorAll('.app-card, section, .maplibregl-ctrl-attrib')].map((cover) =>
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

test('given a Hamburg address, when 2025 is selected, then the area is hatched and a note explains it', async ({ page }) => {
  await page.goto('/')
  const marker = await selectHamburgAddress(page)
  await expect.poll(() => shareOfAreaColour(page, marker, EXISTING)).toBeGreaterThan(MOST_OF_THE_MAP)
  expect(await stripesAroundMarker(page, marker)).toBeLessThan(HATCHED_STRIPES)

  await page.getByRole('radio', { name: '2025' }).check()

  await expect(page.getByText('The Hamburg heat plan only has a statement for 2040.')).toBeVisible()
  await expect.poll(() => stripesAroundMarker(page, marker)).toBeGreaterThanOrEqual(HATCHED_STRIPES)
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
    await expect(page.getByRole('alert')).toHaveText('The heat supply areas could not be loaded.')

    isDown = false
    await page.locator('.maplibregl-canvas').press('ArrowUp')

    await expect(page.getByRole('alert')).toBeHidden()
    await expect.poll(() => shareOfAreaColour(page, marker, PLANNED)).toBeGreaterThan(MOST_OF_THE_MAP)
  })
}
