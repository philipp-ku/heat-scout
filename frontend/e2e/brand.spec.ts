// US-702, #177: the logo on both pages and the icons for the browser tab and the home screen.
import { expect, type Locator, type Page } from '@playwright/test'
import { torstrasse11 } from '../src/test/addressFixtures.ts'
import { H_PATH, M_PATH } from '../src/test/symbolShape.ts'
import { hiddenTexts, overlaps } from './support/layout.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const BRAND_BLUE = 'rgb(23, 74, 140)'
const LOGO_ORANGE = 'rgb(255, 155, 99)'
const WHITE = 'rgb(255, 255, 255)'

// Every size runs in one project only, because it replaces the viewport of the project.
const VIEWPORTS = [
  { project: 'desktop', width: 1280, height: 800, expectPlacement: expectOwnRowAboveLabel, expectResultPlacement: expectOwnRowAboveLabel },
  { project: 'phone', width: 375, height: 700, expectPlacement: expectRowOfLabel, expectResultPlacement: expectRowOfLabel },
  { project: 'phone', width: 320, height: 568, expectPlacement: expectRowOfLabel, expectResultPlacement: expectRowOfLabel },
  // Here the tabs stand next to the search field (#196), so the field ends before the logo.
  { project: 'phone', width: 667, height: 375, expectPlacement: expectRowOfLabel, expectResultPlacement: expectInRowOfLabel },
] as const

function brandOf(page: Page): Locator {
  return page.locator('.brand')
}

function searchLabel(page: Page): Locator {
  return page.locator('.app-card').getByText('Address', { exact: true })
}

function searchField(page: Page): Locator {
  return page.getByRole('combobox', { name: 'Address' })
}

async function openStartView(page: Page): Promise<void> {
  await page.goto('/')
  await expect(page.locator('.maplibregl-ctrl-attrib')).toBeVisible()
  await expectLoadedFonts(page)
}

async function selectAddress(page: Page): Promise<void> {
  await searchField(page).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  await expect(page.getByRole('region', { name: 'Heat supply' })).toBeVisible()
}

/** The typeface changes the size of the texts, so positions are stable only once it is loaded. */
async function expectLoadedFonts(page: Page): Promise<void> {
  await expect.poll(() => page.evaluate(() => document.fonts.status)).toBe('loaded')
}

async function edgesOf(element: Locator): Promise<{ left: number; right: number; top: number; bottom: number }> {
  return element.evaluate((shown) => {
    const { left, right, top, bottom } = shown.getBoundingClientRect()
    return { left, right, top, bottom }
  })
}

/** Checks that symbol and name are completely visible. */
async function expectVisibleBrand(page: Page): Promise<void> {
  await expect(brandOf(page)).toBeVisible()
  await expect(brandOf(page).locator('svg')).toBeInViewport({ ratio: 0.99 })
  await expect(brandOf(page).getByText('MyHeatPlan', { exact: true })).toBeInViewport({ ratio: 0.99 })
  expect(await hiddenTexts(brandOf(page))).toEqual([])
}

async function expectBrandInFreeSpaceOfCard(page: Page, otherParts: Readonly<Record<string, Locator>> = {}): Promise<void> {
  await expectVisibleBrand(page)
  const brand = await edgesOf(brandOf(page))
  const card = await edgesOf(page.locator('.app-card'))
  expect(brand.left).toBeGreaterThanOrEqual(card.left)
  expect(brand.right).toBeLessThanOrEqual(card.right)
  expect(brand.top).toBeGreaterThanOrEqual(card.top)
  expect(brand.bottom).toBeLessThanOrEqual(card.bottom)
  expect(
    await overlaps({
      logo: brandOf(page),
      label: searchLabel(page),
      input: searchField(page),
      credits: page.locator('.maplibregl-ctrl-attrib'),
      ...otherParts,
    }),
  ).toEqual([])
}

async function expectOwnRowAboveLabel(page: Page): Promise<void> {
  expect((await edgesOf(brandOf(page))).bottom).toBeLessThanOrEqual((await edgesOf(searchLabel(page))).top)
}

/** Checks that the logo is above the right end of the search field, in the row of its label. */
async function expectRowOfLabel(page: Page): Promise<void> {
  expect(Math.abs((await edgesOf(brandOf(page))).right - (await edgesOf(searchField(page))).right)).toBeLessThanOrEqual(1)
  await expectInRowOfLabel(page)
}

/** Checks that the logo is at the right of the label and does not move the search field down. */
async function expectInRowOfLabel(page: Page): Promise<void> {
  const brand = await edgesOf(brandOf(page))
  const label = await edgesOf(searchLabel(page))
  const input = await edgesOf(searchField(page))
  const middle = (brand.top + brand.bottom) / 2
  expect(middle).toBeGreaterThan(label.top)
  expect(middle).toBeLessThan(label.bottom)
  expect(brand.left).toBeGreaterThan(label.right)

  await brandOf(page).evaluate((element) => element.style.setProperty('display', 'none', 'important'))
  expect(Math.abs((await edgesOf(searchField(page))).top - input.top)).toBeLessThan(1)
}

for (const { project, width, height, expectPlacement, expectResultPlacement } of VIEWPORTS) {
  test.describe(`given a page of ${width} x ${height} px`, () => {
    test.use({ viewport: { width, height } })

    test.beforeEach(() => {
      test.skip(test.info().project.name !== project, `runs in the project ${project}`)
    })

    test('when the start view is shown, then the logo has its place in the address card and covers nothing (AC1)', async ({ page }) => {
      await openStartView(page)

      await expectBrandInFreeSpaceOfCard(page)
      await expectPlacement(page)
    })

    test('when a result is shown, then the logo stays at its place in the address card and covers nothing (AC1)', async ({ page }) => {
      await openStartView(page)
      const placeBefore = await edgesOf(brandOf(page))
      await selectAddress(page)

      expect(await edgesOf(brandOf(page))).toEqual(placeBefore)
      await expectBrandInFreeSpaceOfCard(page, { tabs: page.getByRole('tablist') })
      await expectResultPlacement(page)
    })

    test('when the sources page is shown, then the logo is at its top and nothing is wider than the page (AC1)', async ({ page }) => {
      await page.goto('/sources.html')
      await expectLoadedFonts(page)
      const heading = page.getByRole('heading', { level: 1 })

      await expectVisibleBrand(page)
      expect((await edgesOf(brandOf(page))).bottom).toBeLessThanOrEqual((await edgesOf(heading)).top)
      expect(await hiddenTexts(page.getByRole('link').first())).toEqual([])
      expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
    })
  })
}

/** The painted colours of the two letters of a symbol. */
async function letterColours(symbol: Locator): Promise<{ m: string; h: string }> {
  const colourOf = (path: string) => symbol.locator(`path[d="${path}"]`).evaluate((letter) => getComputedStyle(letter).stroke)
  return { m: await colourOf(M_PATH), h: await colourOf(H_PATH) }
}

test('given the start view, when the logo is shown, then the M is brand blue and the H orange (AC1)', async ({ page }) => {
  await openStartView(page)
  await expect(brandOf(page)).toBeVisible()

  expect(await letterColours(brandOf(page))).toEqual({ m: BRAND_BLUE, h: LOGO_ORANGE })
})

for (const { colorScheme, m } of [
  { colorScheme: 'light', m: BRAND_BLUE },
  { colorScheme: 'dark', m: WHITE },
] as const) {
  test.describe(`given a browser with a ${colorScheme} appearance`, () => {
    test.use({ colorScheme })

    test('when the icon of the browser tab is shown, then it is the symbol in fitting colours (AC2)', async ({ page }) => {
      await page.goto('/favicon.svg')
      await expect(page.locator(`path[d="${M_PATH}"]`)).toBeAttached()

      expect(await letterColours(page.locator('svg'))).toEqual({ m, h: LOGO_ORANGE })
    })
  })
}

for (const { path, contentType } of [
  { path: '/favicon.svg', contentType: /^image\/svg\+xml/ },
  { path: '/apple-touch-icon.png', contentType: /^image\/png/ },
  { path: '/icon-192.png', contentType: /^image\/png/ },
  { path: '/icon-512.png', contentType: /^image\/png/ },
  { path: '/site.webmanifest', contentType: /^application\/(?:manifest\+)?json/ },
]) {
  test(`given the served app, when ${path} is requested, then it has a fitting content type (AC2, AC3)`, async ({ request }) => {
    const response = await request.get(path)

    expect(response.ok()).toBe(true)
    expect(response.headers()['content-type']).toMatch(contentType)
  })
}

/**
 * Describes the pixels of an icon. The motif is everything that is not brand blue; its distances
 * are shares of the icon size.
 */
function describeIcon(page: Page, path: string) {
  return page.evaluate(async (url) => {
    const bitmap = await createImageBitmap(await (await fetch(url)).blob())
    const { width, height } = bitmap
    const context = new OffscreenCanvas(width, height).getContext('2d')!
    context.drawImage(bitmap, 0, 0)
    const { data } = context.getImageData(0, 0, width, height)
    const pixels = Array.from({ length: width * height }, (_, index) => ({
      x: (index % width) + 0.5,
      y: Math.floor(index / width) + 0.5,
      colour: [...data.subarray(index * 4, index * 4 + 3)].join(),
      alpha: data[index * 4 + 3],
    }))
    const motif = pixels.filter(({ colour }) => colour !== '23,74,140')
    const colours = new Set(motif.map(({ colour }) => colour))
    return {
      isOpaque: pixels.every(({ alpha }) => alpha === 255),
      hasWhiteAndOrange: colours.has('255,255,255') && colours.has('255,155,99'),
      radius: motif.reduce((largest, { x, y }) => Math.max(largest, Math.hypot(x - width / 2, y - height / 2)), 0) / width,
      margin: motif.reduce((smallest, { x, y }) => Math.min(smallest, x, y, width - x, height - y), width) / width,
    }
  }, path)
}

test.describe('given an icon for the home screen', () => {
  test.beforeEach(async ({ page }) => {
    test.skip(test.info().project.name !== 'phone', 'does not depend on the viewport')
    await page.goto('/sources.html')
  })

  for (const path of ['/icon-192.png', '/icon-512.png']) {
    test(`when Android cuts ${path} to a circle, then the symbol stays complete on brand blue (AC3)`, async ({ page }) => {
      const icon = await describeIcon(page, path)

      expect(icon).toMatchObject({ isOpaque: true, hasWhiteAndOrange: true })
      // The safe zone of maskable icons: https://www.w3.org/TR/appmanifest/#icon-masks
      expect(icon.radius).toBeLessThanOrEqual(0.4)
    })
  }

  test('when an iPhone rounds the corners of the Apple icon, then the symbol stays complete on brand blue (AC3)', async ({ page }) => {
    const icon = await describeIcon(page, '/apple-touch-icon.png')

    expect(icon).toMatchObject({ isOpaque: true, hasWhiteAndOrange: true })
    expect(icon.margin).toBeGreaterThanOrEqual(0.1)
  })
})
