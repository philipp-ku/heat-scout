// US-301, #105: the heat pump section below the heat supply result of a Hamburg address. That the
// credits of the map stay visible is tested in attributions.spec.ts.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import { HAMBURG_ATTRIBUTION } from '../src/test/buildingCheckFixtures.ts'
import { hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

function heatPumpSection(page: Page): Locator {
  return page.getByRole('region', { name: 'Heat pumps in the area of your address' })
}

async function selectHamburgAddress(page: Page): Promise<void> {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()
  await expect(heatPumpSection(page).getByText('64 % of the buildings')).toBeAttached()
}

/** The names of the parts of the page that lie on each other. */
async function overlaps(parts: Readonly<Record<string, Locator>>): Promise<string[]> {
  const boxes = await Promise.all(
    Object.entries(parts).map(async ([name, part]) => {
      const box = await part.boundingBox()
      if (box === null) {
        throw new Error(`${name} is not visible`)
      }
      return { name, ...box }
    }),
  )
  return boxes.flatMap((a, index) =>
    boxes
      .slice(index + 1)
      .filter((b) => a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height)
      .map((b) => `${a.name} and ${b.name}`),
  )
}

test('given a Hamburg address, when the user scrolls the result, then the heat pump section can be read to its source', async ({ page }) => {
  await selectHamburgAddress(page)
  const heatSupply = page.getByRole('heading', { name: 'Heat supply at this address' })
  await expect(heatSupply).toBeInViewport()

  await page.locator('.result-panel').hover()
  await page.mouse.wheel(0, 5000)

  const source = heatPumpSection(page).getByText(HAMBURG_ATTRIBUTION)
  await expect(source).toBeInViewport({ ratio: 0.99 })
  await expect(heatPumpSection(page).getByRole('link', { name: 'Dataset' })).toBeInViewport({ ratio: 0.99 })
})

test('given a Hamburg address, when the result is shown, then the cards and the credits do not overlap and no text is cut off at the side', async ({ page }) => {
  await selectHamburgAddress(page)

  expect(
    await overlaps({
      result: page.locator('.app-card'),
      map: page.getByRole('region', { name: 'Map view' }),
      credits: page.locator('.maplibregl-ctrl-attrib'),
    }),
  ).toEqual([])
  const hiddenWidth = await page
    .locator('.result-panel')
    .evaluate((panel) => panel.scrollWidth - panel.clientWidth)
  expect(hiddenWidth).toBe(0)
})

test('given a Berlin address, when the result is shown, then there is no heat pump section', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()

  await expect(page.getByRole('region', { name: 'Heat supply at this address' }).getByRole('article')).toBeAttached()
  await expect(heatPumpSection(page)).toHaveCount(0)
})
