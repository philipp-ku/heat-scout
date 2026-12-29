// US-302, #106: type and age of the buildings in the heat pump section of a Berlin address.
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
import { hiddenTexts } from './support/layout.ts'
import { expectTidyLayout, openDetails, scrollTo, sectionOf, sourcesOf } from './support/result.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

function heatPumpSection(page: Page): Locator {
  return sectionOf(page, 'Heat pump')
}

// The heat supply fixture has an existing heat network at the address.
const HINT_CASES: readonly {
  name: string
  response: BuildingCheckLookupResponse
  /** Shown at once. */
  texts: readonly string[]
  /** Shown after opening the row; empty if there is none. */
  details: readonly string[]
}[] = [
  {
    name: 'a level and a heat network',
    response: berlinBuildingCheckResponse,
    texts: [
      'Possible, but usually more complex',
      'In this block: mostly large apartment buildings, residential buildings mostly 1949 to 1978',
    ],
    details: [
      'For apartment buildings built before 1979 or in various years, a heat pump is possible, but usually needs ' +
        'more planning. Have the individual case checked.',
      'A connection to the existing heat network may also be an alternative.',
      'MyHeatPlan derives this assessment from building type and construction period with its own rules. ' +
        'Single buildings in the block may differ.',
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
      'No assessment possible',
      'The building type is not known. No assessment is possible without it. ' +
        'This does not mean that a heat pump is unsuitable.',
    ],
    details: [],
  },
]

async function openBerlinAddress(page: Page): Promise<void> {
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
}

async function selectBerlinAddress(page: Page): Promise<void> {
  await openBerlinAddress(page)
  await expect(heatPumpSection(page).getByText('mostly large apartment buildings')).toBeAttached()
}

test('given a Berlin address, when the user scrolls the result, then the source of the buildings can be read without opening anything', async ({ page }) => {
  await selectBerlinAddress(page)
  await expect(page.getByRole('heading', { name: 'Heat supply' })).toBeInViewport()

  const source = sourcesOf(page).locator('.source-note', { hasText: BERLIN_ATTRIBUTION })
  await scrollTo(page, source)

  await expect(source.getByRole('link', { name: 'Dataset' })).toBeInViewport({ ratio: 0.9 })
})

for (const { name, response, texts, details } of HINT_CASES) {
  test(`#109: given a Berlin address with ${name}, when the user scrolls the result, then the hint and its opened details can be read completely`, async ({ page }) => {
    await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: response }))
    await openBerlinAddress(page)

    await expect(heatPumpSection(page).locator('details')).toHaveCount(details.length > 0 ? 1 : 0)
    if (details.length > 0) {
      await openDetails(heatPumpSection(page))
    }
    for (const text of [...texts, ...details]) {
      const shown = heatPumpSection(page).getByText(text, { exact: true })
      await shown.scrollIntoViewIfNeeded()
      expect(await hiddenTexts(shown)).toEqual([])
    }
    await expectTidyLayout(page)
  })

  test(`#109: given a Berlin address with ${name}, when the result is shown, then the cards and the credits do not overlap and no text is cut off at the side`, async ({ page }) => {
    await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: response }))
    await openBerlinAddress(page)
    await expect(heatPumpSection(page).getByText(texts[0], { exact: true })).toBeAttached()

    await expectTidyLayout(page)
  })
}

test('given a Hamburg address, when the result is shown, then its heat pump section says nothing about a block', async ({ page }) => {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()

  await expect(page.getByText('64 % of the buildings')).toBeAttached()
  await expect(heatPumpSection(page).getByText(/block|residential/i)).toHaveCount(0)
})
