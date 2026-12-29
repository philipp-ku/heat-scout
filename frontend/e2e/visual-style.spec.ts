// US-703, #176: one visual style with brand blue, Source Sans 3 and a light appearance on all pages.
import { expect, type Locator, type Page } from '@playwright/test'
import { torstrasse11 } from '../src/test/addressFixtures.ts'
import { textContrast } from './support/contrast.ts'
import { hiddenTexts } from './support/layout.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const BRAND_BLUE = 'rgb(23, 74, 140)'
const TYPEFACE = 'Source Sans 3 Variable'
const FONT_FAMILY = `${TYPEFACE}, system-ui, sans-serif`

const VIEWS = [
  { view: 'start view', open: openStartView, lineHeight: 1.25 },
  { view: 'address result', open: openAddressResult, lineHeight: 1.25 },
  { view: 'sources page', open: openSourcesPage, lineHeight: 1.4 },
] as const

/** Opens the start view and returns one of its texts in the normal size. */
async function openStartView(page: Page): Promise<Locator> {
  await page.goto('/')
  await expect(page.locator('.maplibregl-ctrl-attrib')).toBeVisible()
  return page.getByText('Heat plan', { exact: true })
}

/** Selects an address and returns a text of its result in the normal size. */
async function openAddressResult(page: Page): Promise<Locator> {
  await openStartView(page)
  await searchField(page).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  await expect(page.getByRole('region', { name: 'Heat supply at this address' })).toBeVisible()
  return page.locator('.area-summary__lead').first()
}

/** Opens the sources page and returns one of its texts in the normal size. */
async function openSourcesPage(page: Page): Promise<Locator> {
  await page.goto('/sources.html')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  return page.locator('.sources-page__entry p').first()
}

function searchField(page: Page): Locator {
  return page.getByRole('combobox', { name: 'Address' })
}

function planSelector(page: Page): Locator {
  return page.getByRole('combobox', { name: 'Heat plan' })
}

function sourcesLink(page: Page): Locator {
  return page.getByRole('link', { name: 'Data sources', exact: true })
}

/** The visible text of a year; the radio button itself is transparent. */
function yearText(page: Page, year: number): Locator {
  return page.locator('.year-selector__text', { hasText: String(year) })
}

/** The typefaces that the page declares, with their state. */
function declaredFonts(page: Page): Promise<{ family: string; status: string; display: string }[]> {
  return page.evaluate(() =>
    [...document.fonts].map(({ family, status, display }) => ({ family: family.replaceAll('"', ''), status, display })),
  )
}

/** The visible texts, including the credits, and form controls with text that use another font family. */
function otherFontFamilies(page: Page, expected: string): Promise<string[]> {
  return page.locator('body *').evaluateAll((elements, family) => {
    const hasText = (element: Element) =>
      [...element.childNodes].some((node) => node.nodeType === Node.TEXT_NODE && node.textContent?.trim())
    return elements
      .filter((element) => element.checkVisibility() && (hasText(element) || element.matches('input:not([type="radio"]), select, button')))
      .map((element) => ({ element, used: getComputedStyle(element).fontFamily.replaceAll('"', '') }))
      .filter(({ used }) => used !== family)
      .map(({ element, used }) => `${element.tagName} ${element.className}: ${used}`)
  }, expected)
}

for (const { view, open, lineHeight } of VIEWS) {
  test.describe(`given the ${view}`, () => {
    test('when it is shown, then all texts and controls use the self-hosted Source Sans 3 (AC3)', async ({ page, baseURL }) => {
      const foreignRequests: string[] = []
      page.on('request', (request) => {
        const { protocol, origin } = new URL(request.url())
        if (protocol.startsWith('http') && origin !== baseURL) {
          foreignRequests.push(request.url())
        }
      })

      await open(page)

      await expect
        .poll(() => declaredFonts(page), { message: 'the typeface is loaded' })
        .toContainEqual({ family: TYPEFACE, status: 'loaded', display: 'swap' })
      expect(await otherFontFamilies(page, FONT_FAMILY)).toEqual([])
      expect(foreignRequests).toEqual([])
    })

    test(`when its texts are shown, then their line height is ${lineHeight}`, async ({ page }) => {
      const text = await open(page)

      const used = await text.evaluate((element) => {
        const style = getComputedStyle(element)
        return parseFloat(style.lineHeight) / parseFloat(style.fontSize)
      })
      expect(used).toBeCloseTo(lineHeight, 2)
    })
  })
}

test('given the start view, when the selected year and the link are shown, then they are brand blue (AC2)', async ({ page }) => {
  await openStartView(page)

  await expect(yearText(page, 2040)).toHaveCSS('background-color', BRAND_BLUE)
  await expect(sourcesLink(page)).toHaveCSS('color', BRAND_BLUE)
})

test('given the sources page, when its links are shown, then all are brand blue, also the focus (AC2)', async ({ page }) => {
  await openSourcesPage(page)
  const links = page.getByRole('link')

  const colours = await links.evaluateAll((elements) => elements.map((element) => getComputedStyle(element).color))
  expect([...new Set(colours)]).toEqual([BRAND_BLUE])

  await links.first().focus()
  expect(await outlineColour(links.first())).toBe(BRAND_BLUE)
})

test('given the start view, when a control has the keyboard focus, then its outline is brand blue (AC2)', async ({ page }) => {
  await openStartView(page)
  const outlineOfFocused = async (control: Locator, outlined = control) => {
    await control.focus()
    return outlineColour(outlined)
  }

  const outlines = {
    address: await outlineOfFocused(searchField(page)),
    plan: await outlineOfFocused(planSelector(page)),
    year: await outlineOfFocused(page.getByRole('radio', { name: '2040' }), yearText(page, 2040)),
    legend: await outlineOfFocused(page.locator('.map-legend__title')),
    link: await outlineOfFocused(sourcesLink(page)),
  }

  expect(outlines).toEqual({ address: BRAND_BLUE, plan: BRAND_BLUE, year: BRAND_BLUE, legend: BRAND_BLUE, link: BRAND_BLUE })
})

/** The painted colour of the outline, or `none` without an outline. */
function outlineColour(element: Locator): Promise<string> {
  return element.evaluate((outlined) => {
    const { outlineColor, outlineStyle } = getComputedStyle(outlined)
    return outlineStyle === 'none' ? outlineStyle : outlineColor
  })
}

test.describe('given a device with a dark appearance', () => {
  test.use({ colorScheme: 'dark' })

  test('when the start view is shown, then cards and controls stay light with dark text (AC6)', async ({ page }) => {
    await openStartView(page)

    await expectLightAppearance(page, [
      page.locator('.app-card'),
      page.getByRole('region', { name: 'Map view' }),
      searchField(page),
      planSelector(page),
    ])
  })

  test('when the sources page is shown, then it stays light with dark text (AC6)', async ({ page }) => {
    const text = await openSourcesPage(page)

    await expectLightAppearance(page, [text])
  })
})

async function expectLightAppearance(page: Page, elements: readonly Locator[]): Promise<void> {
  // Decides about the background of the page and the parts that the browser draws, e.g. scroll bars.
  await expect.soft(page.locator('html')).toHaveCSS('color-scheme', 'light')
  for (const element of elements) {
    const { colour, background, ratio } = await textContrast(element)
    expect(Math.min(...background), `background of ${element}`).toBeGreaterThan(230)
    expect(Math.max(...colour), `text of ${element}`).toBeLessThan(100)
    expect(ratio, `contrast of ${element}`).toBeGreaterThanOrEqual(4.5)
  }
}

test.describe('given a page of 320 x 568 px', () => {
  test.use({ viewport: { width: 320, height: 568 } })

  test('when the start view is shown, then all five years are completely visible in the map panel', async ({ page }) => {
    test.skip(test.info().project.name !== 'phone', 'runs in the project phone')
    await openStartView(page)
    const panel = page.getByRole('region', { name: 'Map view' })
    const years = page.locator('.year-selector__text')

    await expect(years).toHaveText(['2025', '2030', '2035', '2040', '2045'])
    expect(await clippedTexts(years, panel)).toEqual([])
    expect(await hiddenTexts(page.locator('.year-selector__years'))).toEqual([])
    for (const card of [panel, page.locator('.app-card')]) {
      expect(await card.evaluate(({ scrollWidth, clientWidth }) => scrollWidth - clientWidth)).toBe(0)
    }
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(320)
  })
})

/** The texts that reach over the sides of their element, or whose element reaches over those of the container. */
async function clippedTexts(texts: Locator, container: Locator): Promise<(string | null)[]> {
  const box = await container.boundingBox()
  return texts.evaluateAll((elements, outer) => {
    const isInside = (inner: DOMRect, { x, width }: { x: number; width: number }) =>
      inner.left >= x && inner.right <= x + width
    return elements
      .filter((element) => {
        const range = document.createRange()
        range.selectNodeContents(element)
        const cell = element.getBoundingClientRect()
        return !isInside(range.getBoundingClientRect(), cell) || !isInside(cell, outer!)
      })
      .map((element) => element.textContent)
  }, box)
}

test('given the served app, when the licence of the typeface is opened, then its text is shown (AC3)', async ({ request }) => {
  const response = await request.get('/licenses/source-sans-3.txt')

  expect(await response.text()).toMatch(/SIL OPEN FONT LICENSE Version 1\.1/i)
})
