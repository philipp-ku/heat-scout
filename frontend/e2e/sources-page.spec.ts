// US-502 AC2, #162: the page with all data sources, and the link to it in the address card.
import { expect, type Locator, type Page } from '@playwright/test'
import { torstrasse11 } from '../src/test/addressFixtures.ts'
import { hiddenTexts } from './support/layout.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const SOURCES_PAGE = '/sources.html'
/** Occurs in the script and the styles of the map library, whatever the built files are called. */
const MAP_LIBRARY = 'maplibregl-'

function sourcesLink(page: Page): Locator {
  return page.getByRole('link', { name: 'Data sources', exact: true })
}

function pageHeading(page: Page, name: string): Locator {
  return page.getByRole('heading', { level: 1, name, exact: true })
}

/** Opens a page and returns the addresses of all requests and of the files with the map library. */
async function loadedBy(page: Page, path: string, shown: Locator): Promise<{ requests: string[]; mapLibrary: string[] }> {
  const requests: string[] = []
  const files: Promise<{ url: string; text: string }>[] = []
  page.on('request', (request) => requests.push(request.url()))
  page.on('response', (response) => {
    if (['script', 'stylesheet'].includes(response.request().resourceType())) {
      files.push(response.text().then((text) => ({ url: response.url(), text })))
    }
  })
  await page.goto(path)
  await expect(shown).toBeVisible()
  await page.waitForLoadState('networkidle')
  const withMapLibrary = (await Promise.all(files)).filter(({ text }) => text.includes(MAP_LIBRARY))
  return { requests, mapLibrary: withMapLibrary.map(({ url }) => url) }
}

/** The texts of the elements that reach over the right edge of the page. */
function tooWide(page: Page): Promise<(string | null)[]> {
  return page.locator('body *').evaluateAll((elements) =>
    elements
      .filter((element) => element.getBoundingClientRect().right > document.documentElement.clientWidth)
      .map((element) => element.textContent),
  )
}

test('given a selected address, when the user opens the sources page, then it opens in a new tab and address and result stay (AC1, AC3)', async ({ page, context }) => {
  await page.goto('/')
  const search = page.getByRole('combobox', { name: 'Address' })
  await search.fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  const result = page.getByRole('region', { name: 'Heat supply at this address' })
  await expect(result).toBeVisible()
  await expect(sourcesLink(page)).toBeInViewport({ ratio: 0.99 })

  const newTab = context.waitForEvent('page')
  await sourcesLink(page).click()
  const sourcesPage = await newTab

  await expect(pageHeading(sourcesPage, 'Data sources')).toBeVisible()
  expect(new URL(sourcesPage.url()).pathname).toBe(SOURCES_PAGE)
  expect(new URL(page.url()).pathname).toBe('/')
  await expect(search).toHaveValue(torstrasse11.formatted)
  await expect(result).toBeVisible()
})

test('given the address of the sources page, when it is opened directly, then neither the API nor the map is requested (AC4)', async ({ page }) => {
  const { requests, mapLibrary } = await loadedBy(page, SOURCES_PAGE, pageHeading(page, 'Data sources'))

  await expect(page).toHaveTitle('Data sources – MyHeatPlan')
  expect(requests.filter((url) => /\/api\/|\/basemap\/|maplibre/.test(url))).toEqual([])
  expect(mapLibrary).toEqual([])
})

// Without this, the test above could pass only because the map library is no longer recognised.
test('given the start page, when it is opened, then the map library is recognised in its files', async ({ page }) => {
  const { mapLibrary } = await loadedBy(page, '/', page.getByTestId('map'))

  expect(mapLibrary).not.toEqual([])
})

test.describe('given German as language of the browser', () => {
  test.use({ locale: 'de-DE' })

  test('when the sources page is opened, then the document and its texts are German (AC6)', async ({ page }) => {
    await page.goto(SOURCES_PAGE)

    await expect(pageHeading(page, 'Datenquellen')).toBeVisible()
    await expect(page.locator('html')).toHaveAttribute('lang', 'de')
    await expect(page).toHaveTitle('Datenquellen – MyHeatPlan')
    await expect(page.getByRole('region')).toHaveCount(3)
    await expect(page.getByRole('region', { name: 'Karte' })).toBeVisible()
  })
})

test.describe('given a page of 320 x 568 px', () => {
  test.use({ viewport: { width: 320, height: 568 } })

  test.beforeEach(() => {
    test.skip(test.info().project.name !== 'phone', 'runs in the project phone')
  })

  test('when the start page is shown, then the link to the sources is completely visible (AC1)', async ({ page }) => {
    await page.goto('/')
    await expect(page.locator('.maplibregl-ctrl-attrib')).toBeVisible()

    await expect(sourcesLink(page)).toBeInViewport({ ratio: 0.99 })
    expect(await hiddenTexts(sourcesLink(page))).toEqual([])
  })

  for (const { locale, heading } of [
    { locale: 'en-US', heading: 'Data sources' },
    { locale: 'de-DE', heading: 'Datenquellen' },
  ]) {
    test.describe(`and the language ${locale}`, () => {
      test.use({ locale })

      test('when the sources page is shown, then nothing is wider than the page (AC2)', async ({ page }) => {
        await page.goto(SOURCES_PAGE)
        await expect(pageHeading(page, heading)).toBeVisible()

        expect(await tooWide(page)).toEqual([])
        expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(320)
      })
    })
  }
})
