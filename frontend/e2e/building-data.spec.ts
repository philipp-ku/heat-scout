// US-302, #106: the building section below the heat supply result of a Berlin address.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import { BERLIN_ATTRIBUTION } from '../src/test/buildingCheckFixtures.ts'
import { hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { overlaps } from './support/layout.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

function buildingSection(page: Page): Locator {
  return page.getByRole('region', { name: 'Buildings in your block' })
}

async function selectBerlinAddress(page: Page): Promise<void> {
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  await expect(buildingSection(page).getByText('Mostly large apartment buildings')).toBeAttached()
}

test('given a Berlin address, when the user scrolls the result, then the building section can be read to its source', async ({ page }) => {
  await selectBerlinAddress(page)
  await expect(page.getByRole('heading', { name: 'Heat supply at this address' })).toBeInViewport()

  // The geothermal section (#114) follows, so the end of the result is no longer the end of this section.
  await page.locator('.result-panel').hover()
  await expect(async () => {
    await page.mouse.wheel(0, 100)
    await expect(buildingSection(page).getByText(BERLIN_ATTRIBUTION)).toBeInViewport({ ratio: 0.99, timeout: 200 })
  }).toPass()

  await expect(buildingSection(page).getByRole('link').last()).toBeInViewport({ ratio: 0.99 })
})

test('given a Berlin address, when the result is shown, then the cards and the credits do not overlap and no text is cut off at the side', async ({ page }) => {
  await selectBerlinAddress(page)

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

test('given a Hamburg address, when the result is shown, then there is no building section', async ({ page }) => {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()

  await expect(page.getByText('64 % of the buildings')).toBeAttached()
  await expect(buildingSection(page)).toHaveCount(0)
})
