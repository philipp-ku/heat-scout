// US-301, #105: the heat pump section below the heat supply result of a Hamburg address. That the
// credits of the map stay visible is tested in attributions.spec.ts.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import { HAMBURG_ATTRIBUTION } from '../src/test/buildingCheckFixtures.ts'
import { hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { expectTidyLayout, openDetails, scrollTo, sectionOf, sourcesOf } from './support/result.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

function heatPumpSection(page: Page): Locator {
  return sectionOf(page, 'Heat pump')
}

async function selectHamburgAddress(page: Page): Promise<void> {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()
  await expect(heatPumpSection(page).getByText('64 % of the buildings')).toBeAttached()
}

test('given a Hamburg address, when the user scrolls the result, then both shares, their limit and their source can be read without opening anything', async ({ page }) => {
  await selectHamburgAddress(page)
  await expect(page.getByRole('heading', { name: 'Heat supply' })).toBeInViewport()

  for (const text of [
    'Air-source: 100 % of the buildings',
    'Ground-source: 64 % of the buildings',
    'could theoretically be heated with it',
  ]) {
    await scrollTo(page, heatPumpSection(page).getByText(text))
  }
  const source = sourcesOf(page).locator('.source-note', { hasText: `Heat pump: ${HAMBURG_ATTRIBUTION}` })
  await scrollTo(page, source)
  await expect(source.getByRole('link', { name: 'Dataset' })).toBeInViewport({ ratio: 0.9 })
})

test('given a Hamburg address, when the details are opened, then the cards and the credits do not overlap and no text is cut off at the side', async ({ page }) => {
  await selectHamburgAddress(page)

  await openDetails(heatPumpSection(page))

  await expect(heatPumpSection(page).getByText('A specialist company can assess whether it suits the building.')).toBeVisible()
  await expectTidyLayout(page)
})

test('given a Berlin address, when the result is shown, then the heat pump section has no shares of Hamburg', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()

  await expect(page.getByRole('region', { name: 'Heat supply' }).getByRole('article')).toBeAttached()
  await expect(heatPumpSection(page).getByText('mostly large apartment buildings')).toBeAttached()
  await expect(heatPumpSection(page).getByText(/air-source|ground-source/i)).toHaveCount(0)
})
