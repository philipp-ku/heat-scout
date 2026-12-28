// US-305, #114 and US-307, #142: the geothermal section below the building data of a Berlin address.
import { expect, type Locator, type Page } from '@playwright/test'
import type { GroundSourceYield } from '../src/api/types.ts'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import {
  berlinGeothermal,
  GEOTHERMAL_ATTRIBUTION,
  geothermalPermissionOf,
  type GeothermalPermissionType,
  GROUND_YIELD_ATTRIBUTION,
  groundSourceYieldOf,
  noGroundSourceYield,
} from '../src/test/buildingCheckFixtures.ts'
import { hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { overlaps } from './support/layout.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const PERMIT_LINK = 'Information from the city about the permit'

// The permitted case is the one with the longest text.
const CASES: readonly { permission: GeothermalPermissionType; statement: string; permitLinks: number }[] = [
  {
    permission: 'NOT_PERMITTED',
    statement: "According to the city's data, geothermal use is not permitted here.",
    permitLinks: 0,
  },
  {
    permission: 'ALL_BOREHOLES_SUPERVISED_AND_MONITORED',
    statement: 'Geothermal use can be permitted here in principle.',
    permitLinks: 1,
  },
]

function geothermalSection(page: Page): Locator {
  return page.getByRole('region', { name: 'Geothermal energy at this address' })
}

async function selectBerlinAddress(
  page: Page,
  permission: GeothermalPermissionType,
  groundSourceYield: GroundSourceYield = noGroundSourceYield,
): Promise<void> {
  await page.route('**/api/v1/building-check/lookup', (route) =>
    route.fulfill({ json: berlinGeothermal(geothermalPermissionOf(permission), groundSourceYield) }),
  )
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
}

for (const { permission, statement, permitLinks } of CASES) {
  test(`given a Berlin address with ${permission}, when the user scrolls the result, then the geothermal section can be read to its source`, async ({ page }) => {
    await selectBerlinAddress(page, permission)
    await expect(geothermalSection(page).getByText(statement)).toBeAttached()
    await expect(geothermalSection(page).getByRole('link', { name: PERMIT_LINK })).toHaveCount(permitLinks)

    await page.locator('.result-panel').hover()
    // The solar section (#141) follows, so the end of the result is no longer the end of this section.
    await expect(async () => {
      await page.mouse.wheel(0, 100)
      await expect(geothermalSection(page).getByText(GEOTHERMAL_ATTRIBUTION)).toBeInViewport({ ratio: 0.99, timeout: 200 })
    }).toPass()

    await expect(geothermalSection(page).getByRole('link', { name: 'Dataset' })).toBeInViewport({ ratio: 0.99 })
  })

  test(`given a Berlin address with ${permission}, when the result is shown, then the cards and the credits do not overlap and no text is cut off at the side`, async ({ page }) => {
    await selectBerlinAddress(page, permission)
    await expect(geothermalSection(page).getByText(statement)).toBeAttached()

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
}

test('given a permitted Berlin address with a yield (US-307 AC1 and AC3), when the user scrolls the result, then the yield follows the permission and can be read to its source without overlaps or sideways scrolling', async ({ page }) => {
  await selectBerlinAddress(page, 'ALL_BOREHOLES_SUPERVISED_AND_MONITORED', groundSourceYieldOf('FROM_30_TO_35'))
  const section = geothermalSection(page)
  const heading = section.getByRole('heading', { level: 3, name: 'Heat from the ground' })
  const yieldSource = section.getByText(GROUND_YIELD_ATTRIBUTION)
  await expect(heading).toBeAttached()
  await expect(section.getByText('Over 30 to 35 watts per metre of borehole')).toBeAttached()

  await page.locator('.result-panel').hover()
  await expect(async () => {
    await page.mouse.wheel(0, 100)
    await expect(yieldSource).toBeInViewport({ ratio: 0.99, timeout: 200 })
  }).toPass({ intervals: [50] })

  const permissionSource = await section.getByText(GEOTHERMAL_ATTRIBUTION).boundingBox()
  const yieldHeading = await heading.boundingBox()
  expect(yieldHeading?.y).toBeGreaterThan((permissionSource?.y ?? Infinity) + (permissionSource?.height ?? 0))
  expect(
    await overlaps({
      result: page.locator('.app-card'),
      map: page.getByRole('region', { name: 'Map view' }),
      credits: page.locator('.maplibregl-ctrl-attrib'),
    }),
  ).toEqual([])
  for (const selector of ['.result-panel', 'html']) {
    const hiddenWidth = await page.locator(selector).evaluate((element) => element.scrollWidth - element.clientWidth)
    expect(hiddenWidth, selector).toBe(0)
  }
})

test('given a Berlin address where geothermal use is not permitted (US-307 AC2), when the API returns a yield, then nothing of it is shown', async ({ page }) => {
  await selectBerlinAddress(page, 'NOT_PERMITTED', groundSourceYieldOf('FROM_30_TO_35'))

  const section = geothermalSection(page)
  await expect(section.getByText("According to the city's data, geothermal use is not permitted here.")).toBeAttached()
  await expect(section.getByRole('heading', { level: 3 })).toHaveCount(0)
  await expect(section.getByText(/heat from the ground|watts per metre/i)).toHaveCount(0)
  await expect(page.getByText(GROUND_YIELD_ATTRIBUTION)).toHaveCount(0)
})

test('given a Hamburg address, when the result is shown, then there is no geothermal section', async ({ page }) => {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()

  await expect(page.getByText('64 % of the buildings')).toBeAttached()
  await expect(geothermalSection(page)).toHaveCount(0)
})
