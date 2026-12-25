// US-205 AC4, NFR-006, #76 criterion 3: all credits are visible without interaction.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import { berlinBoundaryResponse } from '../src/test/lookupFixtures.ts'
import { waitForDrawnMap } from './support/map.ts'
import { test } from './support/test.ts'

const LICENSE_URL = 'https://www.govdata.de/dl-de/by-2-0'

/**
 * Returns the parts of the text that a user cannot see: not rendered, outside the viewport or
 * covered by another element.
 */
function hiddenTexts(container: Locator): Promise<string[]> {
  return container.evaluate((element) => {
    const isVisible = ({ x, y, width, height }: DOMRect) => {
      const top = document.elementFromPoint(x + width / 2, y + height / 2)
      const insideViewport = x >= 0 && y >= 0 && x + width <= innerWidth && y + height <= innerHeight
      return insideViewport && top !== null && element.contains(top)
    }
    const hidden: string[] = []
    const texts = document.createTreeWalker(element, NodeFilter.SHOW_TEXT)
    while (texts.nextNode()) {
      const text = texts.currentNode
      const range = document.createRange()
      range.selectNodeContents(text)
      const lines = [...range.getClientRects()]
      if (text.textContent?.trim() && (lines.length === 0 || !lines.every(isVisible))) {
        hidden.push(text.textContent)
      }
    }
    return hidden
  })
}

test.describe('given the start page, when the map has drawn', () => {
  test.beforeEach(async ({ page }) => {
    await page.goto('/')
    // The tile file carries an OpenStreetMap credit of its own; it is known once tiles are drawn.
    await waitForDrawnMap(page)
  })

  test('then all credits are visible without interaction', async ({ page }) => {
    const credits = page.locator('.maplibregl-ctrl-attrib')

    await expect(credits).toContainText('© OpenStreetMap')
    await expect(credits).toContainText(
      'Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft',
    )
    await expect(credits).toContainText(
      'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung',
    )
    expect((await credits.innerText()).match(/data modified/g)).toHaveLength(2)
    expect(await hiddenTexts(credits)).toEqual([])
  })

  test('then no map label shows through the credits', async ({ page }) => {
    await expect(page.locator('.maplibregl-ctrl-attrib')).toHaveCSS('background-color', 'rgba(255, 255, 255, 0.95)')
  })

  test('then OpenStreetMap is credited exactly once', async ({ page }) => {
    const pageText = await page.locator('body').innerText()

    expect(pageText.match(/OpenStreetMap/g)).toHaveLength(1)
  })

  test('then the credits do not overlap the search', async ({ page }) => {
    const search = await page.getByRole('search').boundingBox()
    const credits = await page.locator('.maplibregl-ctrl-attrib').boundingBox()

    expect(search).not.toBeNull()
    expect(credits).not.toBeNull()
    const apart =
      search!.y + search!.height <= credits!.y ||
      credits!.y + credits!.height <= search!.y ||
      search!.x + search!.width <= credits!.x ||
      credits!.x + credits!.width <= search!.x
    expect(apart, JSON.stringify({ search, credits })).toBe(true)
  })

  test('then the credits link to the copyright page, the license and the datasets', async ({ page }) => {
    const links = page.locator('.maplibregl-ctrl-attrib').getByRole('link')
    const targets = await links.evaluateAll((elements) =>
      elements.map((element) => [element.textContent, element.getAttribute('href')]),
    )

    // The order of the sources on the map is up to MapLibre.
    expect(targets).toHaveLength(5)
    expect(targets).toEqual(
      expect.arrayContaining([
        ['OpenStreetMap', 'https://www.openstreetmap.org/copyright'],
        ['Dataset', 'https://metaver.de/trefferanzeige?docuuid=a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0'],
        ['Dataset', 'https://metaver.de/trefferanzeige?docuuid=965FE8FF-6A47-403D-B252-C545DCC2A7E0'],
      ]),
    )
    expect(targets.filter(([text, href]) => text === 'dl-de/by-2-0' && href === LICENSE_URL)).toHaveLength(2)
  })
})

async function showLongResult(page: Page): Promise<void> {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: berlinBoundaryResponse }))
  await page.goto('/')
  await waitForDrawnMap(page)

  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  await expect(page.getByText('Adjacent area', { exact: true })).toBeAttached()
}

test('given a long result, when it is shown, then all credits stay visible', async ({ page }) => {
  await showLongResult(page)

  expect(await hiddenTexts(page.locator('.maplibregl-ctrl-attrib'))).toEqual([])
})

test('given a long result, when the legend is open as well, then all credits stay visible', async ({ page }) => {
  await showLongResult(page)

  await expect(page.getByRole('combobox', { name: 'Heat plan' })).toBeAttached()
  const legend = page.locator('details', { hasText: 'Legend' })
  if ((await legend.getAttribute('open')) === null) {
    await page.getByText('Legend', { exact: true }).click()
  }
  await expect(legend).toHaveAttribute('open')

  expect(await hiddenTexts(page.locator('.maplibregl-ctrl-attrib'))).toEqual([])
})

test('given a Hamburg result with heat pump values, when it is shown, then all credits stay visible', async ({ page }) => {
  await page.goto('/')
  await waitForDrawnMap(page)

  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()
  await expect(page.getByText('64 % of the buildings')).toBeAttached()

  expect(await hiddenTexts(page.locator('.maplibregl-ctrl-attrib'))).toEqual([])
})
