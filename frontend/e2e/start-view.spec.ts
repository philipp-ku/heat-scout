// US-704, #178: the start view introduces the app below the search field until an address is selected.
import { expect, type Locator, type Page } from '@playwright/test'
import { freeMapPadding } from '../src/map/mapPadding.ts'
import { torstrasse11 } from '../src/test/addressFixtures.ts'
import { hiddenTexts, overlaps } from './support/layout.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const QUESTION = 'District heating or heat pump?'
const ANSWER = 'The heat plan at a glance.'
const TEXT =
  'For addresses in Berlin and Hamburg, MyHeatPlan shows whether and from when a heat network is planned and what is known about heat pumps.'

const MIN_MAP_BETWEEN_CARDS_PX = 100
// The height of a marker and a gap; more would waste space of the map.
const MAX_SPACE_BELOW_CARD_PX = 41 + 24

const PHONE = { width: 375, height: 667 }
const SMALL_PHONE = { width: 320, height: 568 }

// Every size runs in one project only, because it replaces the viewport of the project.
// The lower the page, the less it shows of the introduction.
const VIEWPORTS = [
  { project: 'desktop', viewport: { width: 1280, height: 800 }, introduction: 'claim and sentence', hidden: [] },
  { project: 'phone', viewport: PHONE, introduction: 'claim and sentence', hidden: [] },
  { project: 'phone', viewport: SMALL_PHONE, introduction: 'only the claim', hidden: [TEXT] },
  { project: 'phone', viewport: { width: 667, height: 375 }, introduction: 'nothing', hidden: [QUESTION, ANSWER, TEXT] },
]

function addressCard(page: Page): Locator {
  return page.locator('.app-card')
}

function mapPanel(page: Page): Locator {
  return page.getByRole('region', { name: 'Map view' })
}

function credits(page: Page): Locator {
  return page.locator('.maplibregl-ctrl-attrib')
}

function searchField(page: Page): Locator {
  return page.getByRole('combobox', { name: 'Address' })
}

/** Also finds the claim while the page is too low to show it. */
function claim(page: Page): Locator {
  return page.getByRole('heading', { level: 1, name: `${QUESTION} ${ANSWER}`, includeHidden: true })
}

async function openStartView(page: Page): Promise<void> {
  await page.goto('/')
  await expect(claim(page)).toBeAttached()
  await expect(credits(page)).toBeVisible()
  // The typeface changes the size of the texts, so positions are stable only once it is loaded.
  await page.evaluate(async () => {
    await document.fonts.ready
  })
}

async function edgesOf(element: Locator): Promise<{ top: number; bottom: number }> {
  return element.evaluate((shown) => {
    const { top, bottom } = shown.getBoundingClientRect()
    return { top, bottom }
  })
}

for (const { project, viewport, introduction, hidden } of VIEWPORTS) {
  test.describe(`given a page of ${viewport.width} x ${viewport.height} px`, () => {
    test.use({ viewport })

    test.beforeEach(async ({ page }) => {
      test.skip(test.info().project.name !== project, `runs in the project ${project}`)
      await openStartView(page)
    })

    test(`when the start view is shown, then the search field is visible, the introduction shows ${introduction} and nothing is cut off or covered (AC1, AC2)`, async ({ page }) => {
      await expect(searchField(page)).toBeInViewport({ ratio: 0.99 })
      expect(await hiddenTexts(addressCard(page))).toEqual(hidden)
      expect(await hiddenTexts(credits(page))).toEqual([])
      expect(await addressCard(page).evaluate(({ scrollHeight, clientHeight }) => scrollHeight - clientHeight)).toBe(0)
      expect(await overlaps({ address: addressCard(page), map: mapPanel(page), credits: credits(page) })).toEqual([])
    })

    test('when a suggestion is selected, then the introduction makes room for the result and the search field stays in place (AC3)', async ({ page }) => {
      const before = await edgesOf(searchField(page))
      await searchField(page).fill('Torstr 1')
      const suggestion = page.getByRole('option', { name: torstrasse11.formatted })
      await expect(suggestion).toBeVisible()
      await expect(claim(page)).toBeVisible({ visible: !hidden.includes(QUESTION) })

      await suggestion.click()

      await expect(page.getByRole('region', { name: 'Heat supply at this address' })).toBeVisible()
      await expect(page.locator('.introduction')).toHaveCount(0)
      await expect(page.locator('.brand')).toBeInViewport({ ratio: 0.99 })
      expect(await edgesOf(searchField(page))).toEqual(before)
    })
  })
}

test.describe('given a phone', () => {
  test.beforeEach(() => {
    test.skip(test.info().project.name !== 'phone', 'runs in the project phone')
  })

  test('when the start view is shown, then each sentence of the claim has its own line and enough of the map is free between the cards (AC1, AC2)', async ({ page }) => {
    await page.setViewportSize(PHONE)
    await openStartView(page)

    const question = await edgesOf(page.getByText(QUESTION, { exact: true }))
    const answer = await edgesOf(page.getByText(ANSWER, { exact: true }))
    expect(answer.top).toBeGreaterThanOrEqual(question.bottom)
    const freeHeight = (await edgesOf(mapPanel(page))).top - (await edgesOf(addressCard(page))).bottom
    expect(freeHeight).toBeGreaterThanOrEqual(MIN_MAP_BETWEEN_CARDS_PX)
  })

  // The camera shows the city in the part of the map that this padding leaves free.
  for (const viewport of [PHONE, SMALL_PHONE]) {
    test(`when the start view is shown on ${viewport.width} x ${viewport.height} px, then the padding of the map fits the height of the address card (AC2)`, async ({ page }) => {
      await page.setViewportSize(viewport)
      await openStartView(page)

      const cardEnd = (await edgesOf(addressCard(page))).bottom
      const { top } = freeMapPadding(viewport, false)
      expect(top).toBeGreaterThanOrEqual(cardEnd)
      expect(top).toBeLessThanOrEqual(cardEnd + MAX_SPACE_BELOW_CARD_PX)
    })
  }
})
