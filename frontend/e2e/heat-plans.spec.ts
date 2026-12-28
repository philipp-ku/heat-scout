// US-205, #96, #140: the heat plan decides which areas and years are shown and where the map is.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1 } from '../src/test/addressFixtures.ts'
import { hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { coveredCorners, middleOf, shareOfAreaColour, stripesAround, waitForDrawnMap } from './support/map.ts'
import { test } from './support/test.ts'

// Colours of the areas in 2040, see support/heatSupplyTiles.ts.
const BERLIN_COLOUR = [0xef, 0x6c, 0x1a] as const
const HAMBURG_COLOUR = [0xa5, 0x0f, 0x3c] as const

const MOST_OF_THE_MAP = 0.6
// Hatched areas have about 30 stripes, the base map around the middle of Hamburg up to 12.
const HATCHED_STRIPES = 20
const ZOOM_HINT = 'Zoom in to see the heat supply areas.'

// The map jumps to its target, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

function planSelector(page: Page): Locator {
  return page.getByRole('combobox', { name: 'Heat plan' })
}

async function expectAreas(page: Page, colour: typeof BERLIN_COLOUR | typeof HAMBURG_COLOUR): Promise<void> {
  await expect.poll(() => shareOfAreaColour(page, middleOf(page), colour)).toBeGreaterThan(MOST_OF_THE_MAP)
  await expect(page.getByText(ZOOM_HINT)).toBeHidden()
}

async function expectOnlyYear2040(page: Page): Promise<void> {
  await expect(page.getByRole('radio')).toHaveCount(1)
  await expect(page.getByRole('radio', { name: '2040' })).toBeChecked()
}

test('given the page, when it is opened, then Berlin and 2040 are selected and its areas are shown without a zoom hint', async ({ page }) => {
  await page.goto('/')

  await expectAreas(page, BERLIN_COLOUR)
  await expect(planSelector(page)).toHaveValue('BERLIN')
  await expect(planSelector(page)).toBeVisible()
  await expect(page.getByRole('radio')).toHaveCount(5)
  await expect(page.getByRole('radio', { name: '2040' })).toBeChecked()
})

test('given the start page, when the user selects the Hamburg plan, then the map shows its areas and only 2040 is offered', async ({ page }) => {
  await page.goto('/')
  await expectAreas(page, BERLIN_COLOUR)

  await planSelector(page).selectOption('Hamburg')

  await expectAreas(page, HAMBURG_COLOUR)
  await expectOnlyYear2040(page)
  await expect(page.getByText(/only has a statement|hatched/)).toHaveCount(0)
})

test('given the start page, when the user types the name of the other plan in the list, then it is selected without a mouse', async ({ page }) => {
  await page.goto('/')

  await planSelector(page).focus()
  await page.keyboard.press('h')

  await expect(planSelector(page)).toHaveValue('HAMBURG')
  await expectAreas(page, HAMBURG_COLOUR)
})

test('given the Berlin plan, when the user moves the map to Hamburg, then no areas are drawn there', async ({ page }) => {
  const hamburgTiles: string[] = []
  page.on('response', (response) => {
    const [, zoom, x] = /\/(\d+)\/(\d+)\/\d+\.mvt$/.exec(new URL(response.url()).pathname) ?? []
    const longitude = (Number(x) / 2 ** Number(zoom)) * 360 - 180
    if (longitude > 9 && longitude < 10.5) {
      hamburgTiles.push(response.url())
    }
  })
  await page.goto('/')
  await expectAreas(page, BERLIN_COLOUR)

  // Berlin to Hamburg at zoom level 9; each key press moves the map by 100 px.
  // One focus for all keys, because locator.press takes about 0.35 s per key with software rendering.
  await page.locator('.maplibregl-canvas').focus()
  for (let press = 0; press < 24; press++) {
    await page.keyboard.press('ArrowLeft')
  }
  for (let press = 0; press < 12; press++) {
    await page.keyboard.press('ArrowUp')
  }

  await expect.poll(() => hamburgTiles.length).toBeGreaterThan(0)
  await page.waitForLoadState('networkidle')
  await waitForDrawnMap(page)
  await expect.poll(() => shareOfAreaColour(page, middleOf(page), HAMBURG_COLOUR)).toBe(0)
  expect(await shareOfAreaColour(page, middleOf(page), BERLIN_COLOUR)).toBe(0)
  expect(await stripesAround(page, middleOf(page))).toBeLessThan(HATCHED_STRIPES)
  await expect(page.getByText(ZOOM_HINT)).toBeHidden()
  await expect(planSelector(page)).toHaveValue('BERLIN')
})

test('given the Berlin plan and 2025, when the user selects a Hamburg address, then its plan is selected and its marker is in the free part of the map', async ({ page }) => {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.goto('/')
  await page.getByRole('radio', { name: '2025' }).check()

  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()

  await expect(planSelector(page)).toHaveValue('HAMBURG')
  await expectOnlyYear2040(page)
  const marker = page.getByLabel('Selected address')
  await expect(marker).toBeVisible()
  await expect(page.getByRole('region', { name: 'Heat supply at this address' }).getByRole('article')).toBeAttached()
  await expect.poll(() => shareOfAreaColour(page, marker, HAMBURG_COLOUR)).toBeGreaterThan(MOST_OF_THE_MAP)
  await expect.poll(() => coveredCorners(marker)).toEqual([])
})

test('#140 AC1, AC2: given a Hamburg address, when the user selects the Berlin plan, then search field, marker and result are cleared and the map shows the areas of Berlin', async ({ page }) => {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.goto('/')
  const searchField = page.getByRole('combobox', { name: 'Address' })
  await searchField.fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()
  const marker = page.getByLabel('Selected address')
  const results = page.getByRole('region', { name: /Heat supply at this address|Heat pumps in this area/ })
  await expect(marker).toBeVisible()
  await expect(results).toHaveCount(2)

  await planSelector(page).selectOption('Berlin')

  await expect(searchField).toHaveValue('')
  await expect(marker).toHaveCount(0)
  await expect(results).toHaveCount(0)
  await expectAreas(page, BERLIN_COLOUR)
  await expect(page.getByRole('radio', { name: '2040' })).toBeChecked()
})
