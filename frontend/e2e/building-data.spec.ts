// US-302, #106: the building section below the heat supply result of a Berlin address.
// US-303, #109: the heat pump hint in this section.
import { expect, type Locator, type Page } from '@playwright/test'
import type { BuildingCheckLookupResponse } from '../src/api/types.ts'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import {
  BERLIN_ATTRIBUTION,
  berlinBuildingCheckResponse,
  berlinBuildings,
  buildingAgeOf,
  buildingTypeOf,
  noGeothermalPermission,
  unknownTypeHint,
} from '../src/test/buildingCheckFixtures.ts'
import { hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { hiddenTexts, overlaps } from './support/layout.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

function buildingSection(page: Page): Locator {
  return page.getByRole('region', { name: 'Buildings in this block' })
}

// The heat supply fixture has an existing heat network at the address.
const HINT_CASES: readonly { name: string; response: BuildingCheckLookupResponse; texts: readonly string[] }[] = [
  {
    name: 'a level and a heat network',
    response: berlinBuildingCheckResponse,
    texts: [
      'Assessment for a heat pump',
      'Possible, but usually more complex',
      'Mostly apartment buildings, built before 1979 or in various years: a heat pump is possible, but usually ' +
        'needs more planning. Have the individual case checked.',
      'A connection to the existing heat network may also be an alternative.',
      'This assessment is for orientation and is not advice. ' +
        'MyHeatPlan derives it from building type and construction period with its own rules.',
    ],
  },
  {
    name: 'no level',
    response: berlinBuildings(
      buildingTypeOf('UNKNOWN'),
      buildingAgeOf('FROM_1949_TO_1978'),
      noGeothermalPermission,
      unknownTypeHint,
    ),
    texts: [
      'Assessment for a heat pump',
      'No assessment possible',
      'The building type is not known. No assessment is possible without it. ' +
        'This does not mean that a heat pump is unsuitable.',
    ],
  },
]

async function openBerlinAddress(page: Page): Promise<void> {
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
}

async function selectBerlinAddress(page: Page): Promise<void> {
  await openBerlinAddress(page)
  await expect(buildingSection(page).getByText('Mostly large apartment buildings')).toBeAttached()
}

/** The cards and the credits do not lie on each other, and no text of the result is cut off at the side. */
async function expectTidyLayout(page: Page): Promise<void> {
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

for (const { name, response, texts } of HINT_CASES) {
  test(`#109: given a Berlin address with ${name}, when the user scrolls the result, then the heat pump hint can be read completely up to the source`, async ({ page }) => {
    await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: response }))
    await openBerlinAddress(page)

    for (const text of texts) {
      const shown = buildingSection(page).getByText(text, { exact: true })
      await shown.scrollIntoViewIfNeeded()
      expect(await hiddenTexts(shown)).toEqual([])
    }
    const source = buildingSection(page).getByText(BERLIN_ATTRIBUTION)
    await source.scrollIntoViewIfNeeded()
    await expect(source).toBeInViewport({ ratio: 0.99 })
  })

  test(`#109: given a Berlin address with ${name}, when the result is shown, then the cards and the credits do not overlap and no text is cut off at the side`, async ({ page }) => {
    await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: response }))
    await openBerlinAddress(page)
    await expect(buildingSection(page).getByText(texts[0], { exact: true })).toBeAttached()

    await expectTidyLayout(page)
  })
}

test('given a Hamburg address, when the result is shown, then there is no building section', async ({ page }) => {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()

  await expect(page.getByText('64 % of the buildings')).toBeAttached()
  await expect(buildingSection(page)).toHaveCount(0)
})
