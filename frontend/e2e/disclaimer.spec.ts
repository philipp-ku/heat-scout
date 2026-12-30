// US-501, #161: the disclaimer at the end of the address card is always completely visible.
import { expect, type Locator, type Page } from '@playwright/test'
import { notFoundResponse, torstrasse11 } from '../src/test/addressFixtures.ts'
import { berlinSolar, GROUND_YIELD_ATTRIBUTION, SOLAR_ATTRIBUTION, solarPotentialOf } from '../src/test/buildingCheckFixtures.ts'
import { berlinBoundaryResponse } from '../src/test/lookupFixtures.ts'
import { hiddenTexts, overlaps } from './support/layout.ts'
import { coveredCorners } from './support/map.ts'
import { openTab, shownPanel, sourcesOf } from './support/result.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const DISCLAIMER = 'MyHeatPlan is for orientation only and does not replace professional advice.'
// Two lines of text and the space above them.
const MIN_RESULT_HEIGHT_PX = 48
// The last source of each tab.
const TABS = [
  { tab: 'Heat', lastCredit: GROUND_YIELD_ATTRIBUTION },
  { tab: 'Photovoltaics', lastCredit: SOLAR_ATTRIBUTION },
]
const NOT_FOUND = 'Address not found. MyHeatPlan covers only Berlin and Hamburg so far.'

// Every size runs in one project only, because it replaces the viewport of the project.
// On the smallest page, the gap between the cards was lower than the marker already before #161: the
// map panel covers its tip by 4 px. There, only the address card has to keep off the marker.
const VIEWPORTS = [
  { project: 'desktop', width: 1280, height: 800, markerFits: true },
  { project: 'phone', width: 375, height: 700, markerFits: true },
  { project: 'phone', width: 320, height: 568, markerFits: false },
] as const

function searchField(page: Page): Locator {
  return page.getByRole('combobox', { name: 'Address' })
}

/** Shows two adjacent areas and all sections of a Berlin address with their longest texts. */
async function showLongResult(page: Page): Promise<void> {
  const buildingCheck = berlinSolar(solarPotentialOf(1234.5, 8765.4, { monument: true }))
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: berlinBoundaryResponse }))
  await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: buildingCheck }))
  await searchField(page).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  await expect(page.getByText('Adjacent area', { exact: true })).toBeAttached()
  await expect(page.getByText(SOLAR_ATTRIBUTION)).toBeAttached()
}

/** Nothing cuts off or covers the disclaimer, and neither the cards nor the credits lie on each other. */
async function expectDisclaimerInTidyLayout(page: Page): Promise<void> {
  const disclaimer = page.getByText(DISCLAIMER)
  await expect(disclaimer).toBeInViewport({ ratio: 0.99 })
  expect(await hiddenTexts(disclaimer)).toEqual([])
  expect(
    await overlaps({
      address: page.locator('.app-card'),
      map: page.getByRole('region', { name: 'Map view' }),
      credits: page.locator('.maplibregl-ctrl-attrib'),
    }),
  ).toEqual([])
}

for (const { project, width, height, markerFits } of VIEWPORTS) {
  test.describe(`given a page of ${width} x ${height} px`, () => {
    test.use({ viewport: { width, height } })

    test.beforeEach(async ({ page }) => {
      test.skip(test.info().project.name !== project, `runs in the project ${project}`)
      await page.goto('/')
      await expect(page.locator('.maplibregl-ctrl-attrib')).toBeVisible()
    })

    test('when the start page is shown, then the disclaimer is completely visible (AC1, AC4)', async ({ page }) => {
      await expectDisclaimerInTidyLayout(page)
    })

    test('when a long result is shown and scrolled to its end, then the disclaimer stays completely visible and the end of each tab can be read (AC2, AC4)', async ({ page }) => {
      await showLongResult(page)
      for (const { tab, lastCredit } of TABS) {
        await openTab(page, tab)
        await expectDisclaimerInTidyLayout(page)

        await shownPanel(page).hover()
        await page.mouse.wheel(0, 5000)

        const end = sourcesOf(page).getByText(lastCredit)
        await expect(end).toBeInViewport({ ratio: 0.99 })
        expect(await hiddenTexts(end)).toEqual([])
        await expectDisclaimerInTidyLayout(page)
      }
    })

    test('when an address is selected, then the card with the disclaimer does not cover its marker (AC4)', async ({ page }) => {
      await showLongResult(page)
      await expectDisclaimerInTidyLayout(page)

      const marker = page.getByLabel('Selected address')
      await expect(marker).toBeVisible()
      await expect.poll(() => overlaps({ address: page.locator('.app-card'), marker })).toEqual([])
      if (markerFits) {
        await expect.poll(() => coveredCorners(marker)).toEqual([])
      }
    })

    test('when an address is not found, then message and disclaimer are completely visible (AC3, AC4)', async ({ page }) => {
      await page.route('**/api/v1/addresses/search', (route) => route.fulfill({ json: notFoundResponse }))
      await searchField(page).fill('Xyzweg 99')

      const message = page.getByText(NOT_FOUND)
      await expect(message).toBeInViewport({ ratio: 0.99 })
      expect(await hiddenTexts(message)).toEqual([])
      await expectDisclaimerInTidyLayout(page)
    })
  })
}

test.describe('given a phone in landscape of 667 x 375 px', () => {
  test.use({ viewport: { width: 667, height: 375 } })

  test('when a long result is shown, then the disclaimer is completely visible and two lines of the result stay readable in each tab (AC2, AC4, #196 AC8)', async ({ page }) => {
    test.skip(test.info().project.name !== 'phone', 'runs in the project phone')
    await page.goto('/')
    await showLongResult(page)

    for (const { tab } of TABS) {
      await openTab(page, tab)
      await expectDisclaimerInTidyLayout(page)
      const result = await shownPanel(page).boundingBox()
      expect(result?.height).toBeGreaterThanOrEqual(MIN_RESULT_HEIGHT_PX)
    }
  })
})
