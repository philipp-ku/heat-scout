// US-305, #114 and US-307, #142: the geothermal section below the heat pump section of a Berlin address.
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
import { expectTidyLayout, openDetails, scrollTo, sectionOf, sourcesOf } from './support/result.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const PERMIT_LINK = 'Information from the city about the permit'

// The permitted case is the one with the longest text.
const CASES: readonly { permission: GeothermalPermissionType; statement: string; permitLinks: number }[] = [
  {
    permission: 'NOT_PERMITTED',
    statement: "Not permitted according to the city's data",
    permitLinks: 0,
  },
  {
    permission: 'ALL_BOREHOLES_SUPERVISED_AND_MONITORED',
    statement: 'Can be permitted in principle',
    permitLinks: 1,
  },
]

function geothermalSection(page: Page): Locator {
  return sectionOf(page, 'Geothermal energy')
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
  test(`given a Berlin address with ${permission}, when the user scrolls the result, then statement, authority and source can be read without opening anything`, async ({ page }) => {
    await selectBerlinAddress(page, permission)

    for (const text of [statement, 'The water authority decides every case.']) {
      await scrollTo(page, geothermalSection(page).getByText(text))
    }
    const source = sourcesOf(page).locator('.source-note', { hasText: GEOTHERMAL_ATTRIBUTION })
    await scrollTo(page, source)
    await expect(source.getByRole('link', { name: 'Dataset' })).toBeInViewport({ ratio: 0.9 })
  })

  test(`given a Berlin address with ${permission}, when all details are open, then the link about the permit is there only if use can be permitted, the cards and the credits do not overlap and no text is cut off at the side`, async ({ page }) => {
    await selectBerlinAddress(page, permission)
    await expect(geothermalSection(page).getByText(statement)).toBeAttached()
    await expect(geothermalSection(page).locator('details')).toHaveCount(permitLinks)
    if (permitLinks > 0) {
      await openDetails(geothermalSection(page))
    }

    await expect(geothermalSection(page).getByRole('link', { name: PERMIT_LINK })).toHaveCount(permitLinks)
    await expectTidyLayout(page)
  })
}

test('given a permitted Berlin address with a yield (US-307 AC1 and AC3), when the details are opened, then the yield can be read with its limits, and its source is listed on its own without overlaps or sideways scrolling', async ({ page }) => {
  await selectBerlinAddress(page, 'ALL_BOREHOLES_SUPERVISED_AND_MONITORED', groundSourceYieldOf('FROM_30_TO_35'))
  const section = geothermalSection(page)

  await openDetails(section)

  for (const text of [
    section.getByRole('heading', { level: 3, name: 'Heat from the ground' }),
    section.getByText('Over 30 to 35 watts per metre of borehole'),
    section.getByText('The value does not apply to larger buildings.'),
    section.getByText('The value does not replace planning by a specialist company.'),
    sourcesOf(page).getByText(GROUND_YIELD_ATTRIBUTION),
  ]) {
    await text.scrollIntoViewIfNeeded()
    await expect(text).toBeInViewport({ ratio: 0.99 })
  }
  await expectTidyLayout(page)
})

test('given a Berlin address where geothermal use is not permitted (US-307 AC2), when the API returns a yield, then nothing of it is shown', async ({ page }) => {
  await selectBerlinAddress(page, 'NOT_PERMITTED', groundSourceYieldOf('FROM_30_TO_35'))

  const section = geothermalSection(page)
  await expect(section.getByText("Not permitted according to the city's data")).toBeAttached()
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
