// #170: the structured result of an address: answers at once, explanations in rows that open, icons and sources.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1, torstrasse1, torstrasse11 } from '../src/test/addressFixtures.ts'
import {
  BERLIN_ATTRIBUTION,
  berlinBuildingCheckResponse,
  GEOTHERMAL_ATTRIBUTION,
  GROUND_YIELD_ATTRIBUTION,
  HAMBURG_ATTRIBUTION,
  HAMBURG_SOLAR_ATTRIBUTION,
  hamburgPotentials,
  hamburgSolarWithNote,
  HEATING_MIX_ATTRIBUTION,
  heatingMixOf,
  potentialOf,
  SOLAR_ATTRIBUTION,
} from '../src/test/buildingCheckFixtures.ts'
import { berlinInsideResponse, hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { hiddenTexts } from './support/layout.ts'
import { expectTidyLayout, openAllDetails, openDetails, openTab, sectionOf, shownPanel, sourcesOf } from './support/result.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const BRAND_BLUE = 'rgb(23, 74, 140)'

const BERLIN = {
  city: 'Berlin',
  query: 'Torstr 1',
  address: torstrasse11,
  heatSupply: berlinInsideResponse,
  buildingCheck: berlinBuildingCheckResponse,
  lead: 'There is already a heat network in this area (district heating).',
  tabs: [
    {
      name: 'Heat',
      sections: ['Heat supply', 'Heat pump', 'Geothermal energy'],
      credits: [BERLIN_ATTRIBUTION, GEOTHERMAL_ATTRIBUTION, GROUND_YIELD_ATTRIBUTION],
    },
    { name: 'Photovoltaics', sections: ['Solar power from the roof'], credits: [SOLAR_ATTRIBUTION] },
  ],
}
const HAMBURG = {
  city: 'Hamburg',
  query: 'Jungfernstieg 1',
  address: jungfernstieg1,
  heatSupply: hamburgInsideResponse,
  // The case with the longest texts.
  buildingCheck: hamburgPotentials(
    potentialOf(64),
    potentialOf(100),
    heatingMixOf({ electricPercent: 40, heatNetworkPercent: 9, unknownPercent: 51 }),
    hamburgSolarWithNote,
  ),
  lead: 'There is already a heat network in this area (district heating, local heating or low-temperature local heating).',
  tabs: [
    {
      name: 'Heat',
      sections: ['Heat supply', 'Heating today', 'Heat pump'],
      credits: [HEATING_MIX_ATTRIBUTION, `Heat pump: ${HAMBURG_ATTRIBUTION}`],
    },
    { name: 'Photovoltaics', sections: ['Solar power from the roof'], credits: [HAMBURG_SOLAR_ATTRIBUTION] },
  ],
}
const CITIES = [BERLIN, HAMBURG]
// In both cities, every section but the heat supply has a row that opens.
const ROWS_IN_BOTH_TABS = 3

/** Selects the address and waits until the result is complete. */
async function selectAddress(page: Page, { query, address, heatSupply, buildingCheck }: typeof BERLIN): Promise<void> {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: heatSupply }))
  await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: buildingCheck }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill(query)
  await page.getByRole('option', { name: address.formatted }).click()
  await expect(sectionOf(page, 'Heat supply').getByRole('article')).toBeAttached()
  await expect(sourcesOf(page)).toBeAttached()
}

/** Role and state of an element as the browser reports them to a screen reader. */
async function accessibleState(element: Locator): Promise<{ role: unknown; name: unknown; expanded: unknown }> {
  const client = await element.page().context().newCDPSession(element.page())
  const attribute = 'data-e2e-accessible-state'
  await element.evaluate((node, name) => node.setAttribute(name, ''), attribute)
  const { result } = await client.send('Runtime.evaluate', { expression: `document.querySelector('[${attribute}]')` })
  const { nodes } = await client.send('Accessibility.getPartialAXTree', {
    objectId: result.objectId,
    fetchRelatives: false,
  })
  await element.evaluate((node, name) => node.removeAttribute(name), attribute)
  await client.detach()
  const [node] = nodes
  return {
    role: node.role?.value,
    name: node.name?.value,
    expanded: node.properties?.find(({ name }) => name === 'expanded')?.value.value,
  }
}

for (const city of CITIES) {
  test(`given a ${city.city} address, when the result is shown, then every section has a visible icon in brand blue and starts closed`, async ({ page }) => {
    await selectAddress(page, city)

    for (const tab of city.tabs) {
      await openTab(page, tab.name)
      for (const name of tab.sections) {
        const icon = sectionOf(page, name).getByRole('heading', { level: 2, name, exact: true }).locator('.section-icon')
        await icon.scrollIntoViewIfNeeded()
        await expect(icon).toBeInViewport({ ratio: 0.99 })
        await expect(icon).toHaveCSS('stroke', BRAND_BLUE)
      }
    }
    await expect(page.locator('.result-panel details')).toHaveCount(ROWS_IN_BOTH_TABS)
    await expect(page.locator('.result-panel details[open]')).toHaveCount(0)
  })

  test(`given a ${city.city} address (NFR-006), when no row is opened, then every required credit can be read in its tab`, async ({ page }) => {
    await selectAddress(page, city)

    for (const tab of city.tabs) {
      await openTab(page, tab.name)
      for (const credit of tab.credits) {
        const note = sourcesOf(page).locator('.source-note', { hasText: credit })
        await note.scrollIntoViewIfNeeded()
        await expect(note).toBeInViewport({ ratio: 0.99 })
        expect(await hiddenTexts(note)).toEqual([])
      }
    }
    await expect(page.locator('.result-panel details[open]')).toHaveCount(0)
  })

  test(`given a ${city.city} address, when all rows are open, then the cards and the credits do not overlap and nothing scrolls sideways`, async ({ page }) => {
    await selectAddress(page, city)

    for (const tab of city.tabs) {
      await openTab(page, tab.name)
      await openAllDetails(page)

      await expectTidyLayout(page)
    }
  })

  test.describe(`given a page of 375 x 667 px and a ${city.city} address`, () => {
    test.use({ viewport: { width: 375, height: 667 } })

    test('when the result is shown, then the answer about the heat supply is visible without scrolling', async ({ page }) => {
      test.skip(test.info().project.name !== 'phone', 'runs in the project phone')
      await selectAddress(page, city)

      const lead = sectionOf(page, 'Heat supply').getByText(city.lead)
      await expect(lead).toBeInViewport({ ratio: 0.99 })
      expect(await hiddenTexts(lead)).toEqual([])
      expect(await shownPanel(page).evaluate((panel) => panel.scrollTop)).toBe(0)
    })
  })

  test.describe(`given a page of 320 x 568 px and a ${city.city} address`, () => {
    test.use({ viewport: { width: 320, height: 568 } })

    test('when all rows are open, then nothing scrolls sideways', async ({ page }) => {
      test.skip(test.info().project.name !== 'phone', 'runs in the project phone')
      await selectAddress(page, city)

      for (const tab of city.tabs) {
        await openTab(page, tab.name)
        await openAllDetails(page)

        await expectTidyLayout(page)
      }
    })
  })
}

test.describe('given a row of the result', () => {
  const REASON = 'For apartment buildings built before 1979 or in various years, a heat pump is possible'

  function row(page: Page): { summary: Locator; details: Locator; reason: Locator } {
    const section = sectionOf(page, 'Heat pump')
    return { summary: section.locator('summary'), details: section.locator('details'), reason: section.getByText(REASON) }
  }

  test('when its answer or its right edge is clicked, then it opens and closes', async ({ page }) => {
    await selectAddress(page, BERLIN)
    const { summary, details, reason } = row(page)
    await expect(reason).not.toBeVisible()

    await summary.getByText('Possible, but usually more complex').click()
    await expect(reason).toBeVisible()

    // The arrow is drawn at the right edge.
    const box = await summary.boundingBox()
    await summary.click({ position: { x: (box?.width ?? 0) - 8, y: (box?.height ?? 0) / 2 } })
    await expect(details).not.toHaveAttribute('open')
    await expect(reason).not.toBeVisible()
  })

  test.describe('on a touch screen', () => {
    test.use({ hasTouch: true })

    test('when it is tapped twice, then it opens and closes', async ({ page }) => {
      await selectAddress(page, BERLIN)
      const { summary, reason } = row(page)

      await summary.tap()
      await expect(reason).toBeVisible()

      await summary.tap()
      await expect(reason).not.toBeVisible()
    })
  })

  for (const key of ['Enter', 'Space']) {
    test(`when it is reached with the Tab key and ${key} is pressed twice, then the focus is visible and the row opens and closes`, async ({ page }) => {
      await selectAddress(page, BERLIN)
      const { summary, reason } = row(page)
      await summary.focus()
      await page.keyboard.press('Shift+Tab')
      await expect(summary).not.toBeFocused()

      await page.keyboard.press('Tab')
      await expect(summary).toBeFocused()
      await expect(summary).not.toHaveCSS('outline-style', 'none')
      await expect(summary).not.toHaveCSS('outline-width', '0px')

      await page.keyboard.press(key)
      await expect(reason).toBeVisible()
      await page.keyboard.press(key)
      await expect(reason).not.toBeVisible()
    })
  }

  test('when a screen reader reads it, then it names the answer and whether the row is open', async ({ page }) => {
    await selectAddress(page, BERLIN)
    const { summary } = row(page)
    const name = expect.stringContaining('Possible, but usually more complex')

    expect(await accessibleState(summary)).toEqual({ role: 'DisclosureTriangle', name, expanded: false })

    await openDetails(sectionOf(page, 'Heat pump'))

    expect(await accessibleState(summary)).toEqual({ role: 'DisclosureTriangle', name, expanded: true })
  })
})

test('given opened rows, when another address is selected, then all rows of its result start closed', async ({ page }) => {
  await selectAddress(page, BERLIN)
  for (const tab of BERLIN.tabs) {
    await openTab(page, tab.name)
    await openAllDetails(page)
  }
  await expect(page.locator('.result-panel details[open]')).toHaveCount(ROWS_IN_BOTH_TABS)
  const searchField = page.getByRole('combobox', { name: 'Address' })

  const lookup = page.waitForResponse('**/api/v1/building-check/lookup')
  await searchField.fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse1.formatted }).click()
  await lookup

  await expect(searchField).toHaveValue(torstrasse1.formatted)
  await expect(page.locator('.result-panel details')).toHaveCount(ROWS_IN_BOTH_TABS)
  await expect(page.locator('.result-panel details[open]')).toHaveCount(0)
})

test('#187 AC1, AC2: given a selected address, when the result is shown, then its only main heading names the address and takes no visible space', async ({ page }) => {
  await selectAddress(page, BERLIN)

  const heading = page.getByRole('heading', { level: 1 })
  await expect(heading).toHaveCount(1)
  await expect(heading).toHaveAccessibleName(`Result for ${torstrasse11.formatted}`)
  const box = await heading.boundingBox()
  expect(box?.width).toBeLessThanOrEqual(1)
  expect(box?.height).toBeLessThanOrEqual(1)
  await expectTidyLayout(page)
})
