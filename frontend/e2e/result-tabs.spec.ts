// #196, US-306: the tabs "Heat" and "Photovoltaics" of the result of an address. What the tabs show
// is tested in address-result.spec.ts, the place of the logo next to them in brand.spec.ts.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import {
  berlinBuildingCheckResponse,
  hamburgPotentials,
  hamburgSolarWithNote,
  heatingMixOf,
  potentialOf,
} from '../src/test/buildingCheckFixtures.ts'
import { berlinInsideResponse, hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { hiddenTexts, readableLines } from './support/layout.ts'
import { expectTidyLayout, openTab, sectionOf, shownPanel, sourcesOf } from './support/result.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const BRAND_BLUE = 'rgb(23, 74, 140)'
const HEAT = 'Heat'
const PHOTOVOLTAICS = 'Photovoltaics'
const DISCLAIMER = 'MyHeatPlan is for orientation only and does not replace professional advice.'
// Two lines of text and the space above them.
const MIN_RESULT_HEIGHT_PX = 48

const ENGLISH = { locale: 'en-US', field: 'Address', map: 'Map view', sources: 'Sources', tabs: [HEAT, PHOTOVOLTAICS] }
const GERMAN = {
  locale: 'de-DE',
  field: 'Adresse',
  map: 'Kartenansicht',
  sources: 'Quellen',
  tabs: ['Wärme', 'Photovoltaik'],
}

const BERLIN = {
  city: 'Berlin',
  query: 'Torstr 1',
  address: torstrasse11,
  heatSupply: berlinInsideResponse,
  buildingCheck: berlinBuildingCheckResponse,
  lead: 'There is already a heat network in this area (district heating).',
  solar: 'Up to 12 kWp possible',
}
const HAMBURG = {
  city: 'Hamburg',
  query: 'Jungfernstieg 1',
  address: jungfernstieg1,
  heatSupply: hamburgInsideResponse,
  buildingCheck: hamburgPotentials(
    potentialOf(64),
    potentialOf(100),
    heatingMixOf({ electricPercent: 40, heatNetworkPercent: 9, unknownPercent: 51 }),
    hamburgSolarWithNote,
  ),
  lead: 'There is already a heat network in this area (district heating, local heating or low-temperature local heating).',
  solar: 'Up to 12.5 kWp possible',
}

function tab(page: Page, name: string): Locator {
  return page.getByRole('tab', { name, exact: true })
}

function solarSection(page: Page): Locator {
  return sectionOf(page, 'Solar power from the roof')
}

async function search(page: Page, { query, address, heatSupply, buildingCheck }: typeof BERLIN, field = ENGLISH.field) {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: heatSupply }))
  await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: buildingCheck }))
  await page.getByRole('combobox', { name: field }).fill(query)
  await page.getByRole('option', { name: address.formatted }).click()
}

/** Selects the address and waits until the result is complete. */
async function selectAddress(page: Page, city: typeof BERLIN, { field, sources } = ENGLISH): Promise<void> {
  await page.goto('/')
  await search(page, city, field)
  await expect(sourcesOf(page, sources)).toBeAttached()
}

/** Only this tab is selected, and only its panel is shown. */
async function expectSelected(page: Page, name: string): Promise<void> {
  await expect(page.getByRole('tab', { selected: true })).toHaveAccessibleName(name)
  await expect(page.locator('.result-panel:visible')).toHaveCount(1)
  await expect(page.getByRole('tabpanel', { name, exact: true })).toBeVisible()
}

for (const city of [BERLIN, HAMBURG]) {
  test(`AC1 to AC3: given a ${city.city} address, when the tabs are clicked, then each shows its own sections, starting with "Heat"`, async ({ page }) => {
    await selectAddress(page, city)

    await expect(page.getByRole('tab')).toHaveText([HEAT, PHOTOVOLTAICS])
    await expectSelected(page, HEAT)
    await expect(sectionOf(page, 'Heat supply').getByText(city.lead)).toBeVisible()
    await expect(solarSection(page)).toHaveCount(0)

    await tab(page, PHOTOVOLTAICS).click()

    await expectSelected(page, PHOTOVOLTAICS)
    await expect(solarSection(page).getByText(city.solar)).toBeVisible()
    await expect(sectionOf(page, 'Heat supply')).toHaveCount(0)

    await tab(page, HEAT).click()

    await expectSelected(page, HEAT)
    await expect(sectionOf(page, 'Heat supply').getByText(city.lead)).toBeVisible()
  })
}

test.describe('given a touch screen', () => {
  test.use({ hasTouch: true })

  test('when a tab is tapped, then it is selected', async ({ page }) => {
    await selectAddress(page, BERLIN)

    await tab(page, PHOTOVOLTAICS).tap()

    await expectSelected(page, PHOTOVOLTAICS)
    await expect(solarSection(page).getByText(BERLIN.solar)).toBeVisible()
  })
})

test('AC6: given the keyboard, when the tabs are reached with the Tab key and changed with arrow keys, Home and End, then the selected tab has a visible focus', async ({ page }) => {
  await selectAddress(page, BERLIN)
  await page.getByRole('combobox', { name: ENGLISH.field }).focus()

  await page.keyboard.press('Tab')
  await expectVisibleFocus(tab(page, HEAT))

  for (const [key, name] of [
    ['ArrowRight', PHOTOVOLTAICS],
    ['ArrowRight', HEAT],
    ['ArrowLeft', PHOTOVOLTAICS],
    ['ArrowLeft', HEAT],
    ['End', PHOTOVOLTAICS],
    ['Home', HEAT],
  ] as const) {
    await page.keyboard.press(key)
    await expectSelected(page, name)
    await expectVisibleFocus(tab(page, name))
  }

  await page.keyboard.press('Tab')
  await expectVisibleFocus(shownPanel(page))

  await page.keyboard.press('Tab')
  await expect(page.getByRole('tab').and(page.locator(':focus'))).toHaveCount(0)
  await expect(shownPanel(page).locator(':focus')).toHaveCount(1)
})

/** The element has the focus and an outline in brand blue. */
async function expectVisibleFocus(element: Locator): Promise<void> {
  await expect(element).toBeFocused()
  await expect(element).not.toHaveCSS('outline-style', 'none')
  await expect(element).not.toHaveCSS('outline-width', '0px')
  await expect(element).toHaveCSS('outline-color', BRAND_BLUE)
}

test('AC5: given the selected tab "Photovoltaics", when another address is searched, then the tab stays selected and shows the value of the new address', async ({ page }) => {
  await selectAddress(page, BERLIN)
  await openTab(page, PHOTOVOLTAICS)
  await expect(solarSection(page).getByText(BERLIN.solar)).toBeVisible()

  await search(page, HAMBURG)

  await expect(page.getByText(HAMBURG.solar)).toBeAttached()
  await expectSelected(page, PHOTOVOLTAICS)
  await expect(solarSection(page).getByText(HAMBURG.solar)).toBeVisible()
  await expect(page.getByText(BERLIN.solar, { exact: true })).toHaveCount(0)
})

// Every size runs in one project only, because it replaces the viewport of the project.
for (const { width, height } of [
  { width: 375, height: 667 },
  { width: 667, height: 375 },
  { width: 320, height: 568 },
]) {
  for (const language of [ENGLISH, GERMAN]) {
    test.describe(`given a page of ${width} x ${height} px in ${language.locale}`, () => {
      test.use({ viewport: { width, height }, locale: language.locale })

      test('when each tab is selected, then both tab names can be read, two lines of the result are visible and nothing overlaps or scrolls sideways', async ({ page }) => {
        test.skip(test.info().project.name !== 'phone', 'runs in the project phone')
        await selectAddress(page, HAMBURG, language)

        for (const name of language.tabs) {
          await openTab(page, name)

          expect(await hiddenTexts(page.getByRole('tablist'))).toEqual([])
          expect((await shownPanel(page).boundingBox())?.height).toBeGreaterThanOrEqual(MIN_RESULT_HEIGHT_PX)
          await expectTidyLayout(page, language.map)
        }
      })
    })
  }
}

test.describe('given a phone in landscape of 667 x 375 px', () => {
  test.use({ viewport: { width: 667, height: 375 } })

  for (const city of [BERLIN, HAMBURG]) {
    test(`AC8: when a ${city.city} address is selected, then the disclaimer and at least two lines of each tab can be read without scrolling`, async ({ page }) => {
      test.skip(test.info().project.name !== 'phone', 'runs in the project phone')
      await selectAddress(page, city)

      for (const name of [HEAT, PHOTOVOLTAICS]) {
        await openTab(page, name)

        expect(await hiddenTexts(page.getByText(DISCLAIMER))).toEqual([])
        expect(await readableLines(shownPanel(page)), name).toBeGreaterThanOrEqual(2)
      }
    })
  }
})
