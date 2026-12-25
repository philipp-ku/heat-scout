// US-205 AC4, NFR-006, #76 criterion 3, #130 criterion 4: the credits of the shown data are visible
// without interaction, and only those.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import { berlinBoundaryResponse, hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { hiddenTexts, overlaps } from './support/layout.ts'
import { waitForDrawnMap } from './support/map.ts'
import { test } from './support/test.ts'

// The map jumps to a new target, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const BERLIN_CREDITS = [
  'Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz, restliche Daten: Geoportal / Wärmeplanung',
]
const HAMBURG_CREDITS = [
  'Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft',
  'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung',
]

const OPEN_STREET_MAP_LINK = ['OpenStreetMap', 'https://www.openstreetmap.org/copyright']
const BERLIN_LINKS = [
  ['CC BY 4.0', 'https://creativecommons.org/licenses/by/4.0/legalcode.de'],
  [
    'Dataset',
    'https://gdi.berlin.de/geonetwork/srv/ger/catalog.search#/metadata/84450c5b-5e02-4b26-8478-5afbf34ecf89',
  ],
]
const HAMBURG_LINKS = [
  ['dl-de/by-2-0', 'https://www.govdata.de/dl-de/by-2-0'],
  ['Dataset', 'https://metaver.de/trefferanzeige?docuuid=a530d3f6-5bf5-44b2-bb9f-be8c03e3c2b0'],
  ['dl-de/by-2-0', 'https://www.govdata.de/dl-de/by-2-0'],
  ['Dataset', 'https://metaver.de/trefferanzeige?docuuid=965FE8FF-6A47-403D-B252-C545DCC2A7E0'],
]

// Every size runs in one project only, because it replaces the viewport of the project.
const VIEWPORTS = [
  { project: 'desktop', width: 1280, height: 800 },
  { project: 'desktop', width: 801, height: 800 },
  { project: 'phone', width: 375, height: 700 },
  { project: 'phone', width: 320, height: 568 },
] as const

function creditsOf(page: Page): Locator {
  return page.locator('.maplibregl-ctrl-attrib')
}

async function openStartPage(page: Page): Promise<void> {
  await page.goto('/')
  // The tile file carries an OpenStreetMap credit of its own; it is known once tiles are drawn.
  await waitForDrawnMap(page)
}

async function selectPlan(page: Page, city: 'Berlin' | 'Hamburg'): Promise<void> {
  await page.getByRole('combobox', { name: 'Heat plan' }).selectOption(city)
}

async function selectHamburgAddress(page: Page): Promise<void> {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()
  await expect(page.getByText('64 % of the buildings')).toBeAttached()
}

/** Checks that exactly the credits of OpenStreetMap and the given providers are shown, each once. */
async function expectOnlyCredits(page: Page, providers: readonly string[]): Promise<void> {
  const credits = creditsOf(page)
  await expect(credits).toHaveCount(1)
  for (const provider of [...BERLIN_CREDITS, ...HAMBURG_CREDITS]) {
    // Not toContainText alone: a credit that is shown twice would be a mistake as well.
    await expect
      .poll(async () => (await credits.innerText()).split(provider).length - 1, { message: `credits of ${provider}` })
      .toBe(providers.includes(provider) ? 1 : 0)
  }
  const text = await credits.innerText()
  expect(text.match(/© OpenStreetMap/g)).toHaveLength(1)
  expect(text.match(/data modified/g)).toHaveLength(providers.length)
}

/** Checks that no part of the credits is covered or cut off and that no card lies on them. */
async function expectCreditsInFreeSpace(page: Page): Promise<void> {
  expect(await hiddenTexts(creditsOf(page))).toEqual([])
  expect(
    await overlaps({
      address: page.locator('.app-card'),
      map: page.getByRole('region', { name: 'Map view' }),
      credits: creditsOf(page),
    }),
  ).toEqual([])
}

for (const { project, width, height } of VIEWPORTS) {
  test.describe(`given a page of ${width} x ${height} px`, () => {
    test.use({ viewport: { width, height } })

    test.beforeEach(async ({ page }) => {
      test.skip(test.info().project.name !== project, `runs in the project ${project}`)
      await openStartPage(page)
    })

    test('when the start page is shown, then only OpenStreetMap and Berlin are credited, completely visible', async ({ page }) => {
      await expectOnlyCredits(page, BERLIN_CREDITS)
      await expectCreditsInFreeSpace(page)
    })

    test('when the Hamburg plan is selected, then only OpenStreetMap and Hamburg are credited, completely visible', async ({ page }) => {
      await selectPlan(page, 'Hamburg')

      await expectOnlyCredits(page, HAMBURG_CREDITS)
      await expectCreditsInFreeSpace(page)
    })

    test('when a Hamburg address is selected, then only OpenStreetMap and Hamburg are credited, completely visible', async ({ page }) => {
      await selectHamburgAddress(page)

      await expectOnlyCredits(page, HAMBURG_CREDITS)
      await expectCreditsInFreeSpace(page)
    })

    test('when the Berlin plan is selected after a Hamburg address, then both cities are credited, completely visible', async ({ page }) => {
      await selectHamburgAddress(page)
      await selectPlan(page, 'Berlin')

      await expectOnlyCredits(page, [...BERLIN_CREDITS, ...HAMBURG_CREDITS])
      await expectCreditsInFreeSpace(page)
    })
  })
}

test.describe('given the start page, when the map has drawn', () => {
  test.beforeEach(async ({ page }) => {
    await openStartPage(page)
  })

  test('then no map label shows through the credits', async ({ page }) => {
    await expect(creditsOf(page)).toHaveCSS('background-color', 'rgba(255, 255, 255, 0.95)')
  })

  test('then OpenStreetMap is credited exactly once', async ({ page }) => {
    const pageText = await page.locator('body').innerText()

    expect(pageText.match(/OpenStreetMap/g)).toHaveLength(1)
  })

  test('then the credits link to the copyright page, the licenses and the datasets of the shown plan', async ({ page }) => {
    // The order of the sources on the map is up to MapLibre.
    await expect.poll(() => creditLinks(page)).toEqual([OPEN_STREET_MAP_LINK, ...BERLIN_LINKS].toSorted())

    await selectPlan(page, 'Hamburg')

    await expect.poll(() => creditLinks(page)).toEqual([OPEN_STREET_MAP_LINK, ...HAMBURG_LINKS].toSorted())
  })
})

/** Text and address of every link in the credits, sorted. */
async function creditLinks(page: Page): Promise<(string | null)[][]> {
  const links = await creditsOf(page)
    .getByRole('link')
    .evaluateAll((elements) => elements.map((element) => [element.textContent, element.getAttribute('href')]))
  return links.toSorted()
}

async function showLongResult(page: Page): Promise<void> {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: berlinBoundaryResponse }))
  await openStartPage(page)

  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  await expect(page.getByText('Adjacent area', { exact: true })).toBeAttached()
}

test('given a long result, when it is shown, then all credits stay visible', async ({ page }) => {
  await showLongResult(page)

  expect(await hiddenTexts(creditsOf(page))).toEqual([])
})

test('given a long result, when the legend is open as well, then all credits stay visible', async ({ page }) => {
  await showLongResult(page)

  await expect(page.getByRole('combobox', { name: 'Heat plan' })).toBeAttached()
  const legend = page.locator('details', { hasText: 'Legend' })
  if ((await legend.getAttribute('open')) === null) {
    await page.getByText('Legend', { exact: true }).click()
  }
  await expect(legend).toHaveAttribute('open')

  expect(await hiddenTexts(creditsOf(page))).toEqual([])
})
