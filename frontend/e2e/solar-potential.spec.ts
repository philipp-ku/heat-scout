// US-306, #141 and #147: the solar section at the end of the result of an address.
import { expect, type Locator, type Page } from '@playwright/test'
import type { SolarPotential } from '../src/api/types.ts'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import {
  berlinSolar,
  HAMBURG_SOLAR_ATTRIBUTION,
  HAMBURG_SOLAR_CALCULATOR_URL,
  hamburgSolar,
  hamburgSolarPotentialOf,
  hamburgSolarWithNote,
  noSolarPotential,
  noSuitableHamburgRoof,
  noSuitableRoof,
  SOLAR_ATTRIBUTION,
  SOLAR_CALCULATOR_URL,
  solarPotentialOf,
} from '../src/test/buildingCheckFixtures.ts'
import { hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { textContrast } from './support/contrast.ts'
import { overlaps } from './support/layout.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const CALCULATOR_LINK = 'Continue in the solar calculator of the city of Berlin'
const HAMBURG_CALCULATOR_LINK = 'Continue in the solar calculator of the city of Hamburg'
const NOTE = 'The city states a roof area for this building that does not match the possible power.'
const NO_INFORMATION =
  'No information is available for this address, for example because no building can be assigned to it with certainty.'

interface Case {
  readonly name: string
  readonly potential: SolarPotential
  readonly statement: string
  /** The last text of the section. */
  readonly end: string
  readonly calculatorLinks: number
}

const CASES: readonly Case[] = [
  {
    // The case with the longest text.
    name: 'a building with a potential that is a monument',
    potential: solarPotentialOf(1234.5, 8765.4, { monument: true }),
    statement: 'Up to 1,234.5 kWp possible',
    end: SOLAR_ATTRIBUTION,
    calculatorLinks: 1,
  },
  {
    name: 'a building without a suitable roof area',
    potential: noSuitableRoof,
    statement: 'The data show no suitable roof area for this building.',
    end: SOLAR_ATTRIBUTION,
    calculatorLinks: 0,
  },
  {
    name: 'no assigned building',
    potential: noSolarPotential,
    statement: NO_INFORMATION,
    end: NO_INFORMATION,
    calculatorLinks: 0,
  },
]

// #147. The texts are those of Berlin, but link, source and note are not.
const HAMBURG_CASES: readonly Case[] = [
  {
    name: 'a building with a potential',
    potential: hamburgSolarPotentialOf(1234.5, 8765.4),
    statement: 'Up to 1,234.5 kWp possible',
    end: HAMBURG_SOLAR_ATTRIBUTION,
    calculatorLinks: 1,
  },
  {
    name: 'a building with a note',
    potential: hamburgSolarWithNote,
    statement: 'Up to 12.5 kWp possible',
    end: HAMBURG_SOLAR_ATTRIBUTION,
    calculatorLinks: 1,
  },
  {
    name: 'a building without a suitable roof area',
    potential: noSuitableHamburgRoof,
    statement: 'The data show no suitable roof area for this building.',
    end: HAMBURG_SOLAR_ATTRIBUTION,
    calculatorLinks: 0,
  },
  {
    name: 'no assigned building',
    potential: noSolarPotential,
    statement: NO_INFORMATION,
    end: NO_INFORMATION,
    calculatorLinks: 0,
  },
]

function solarSection(page: Page): Locator {
  return page.getByRole('region', { name: 'Solar power from the roof' })
}

async function selectBerlinAddress(page: Page, potential: SolarPotential): Promise<void> {
  await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: berlinSolar(potential) }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
}

async function selectHamburgAddress(page: Page, potential: SolarPotential): Promise<void> {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: hamburgSolar(potential) }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()
}

function noteButton(page: Page): Locator {
  return solarSection(page).getByRole('button', { name: 'Note' })
}

/** Neither the cards nor the credits lie on each other, and no part of the page is wider than its place. */
async function expectNoOverlap(page: Page): Promise<void> {
  expect(
    await overlaps({
      result: page.locator('.app-card'),
      map: page.getByRole('region', { name: 'Map view' }),
      credits: page.locator('.maplibregl-ctrl-attrib'),
    }),
  ).toEqual([])
  for (const selector of ['.result-panel', 'html']) {
    const hiddenWidth = await page.locator(selector).evaluate((element) => element.scrollWidth - element.clientWidth)
    expect(hiddenWidth, selector).toBe(0)
  }
}

for (const { name, potential, statement, end, calculatorLinks } of CASES) {
  test(`given a Berlin address with ${name}, when the user scrolls the result, then the solar section can be read to its end`, async ({ page }) => {
    await selectBerlinAddress(page, potential)
    await expect(solarSection(page).getByText(statement)).toBeAttached()
    await expect(solarSection(page).getByRole('link', { name: CALCULATOR_LINK })).toHaveCount(calculatorLinks)

    await page.locator('.result-panel').hover()
    await page.mouse.wheel(0, 5000)

    await expect(solarSection(page).getByText(end)).toBeInViewport({ ratio: 0.99 })
  })

  test(`given a Berlin address with ${name}, when the result is shown, then the cards and the credits do not overlap and nothing scrolls sideways`, async ({ page }) => {
    await selectBerlinAddress(page, potential)
    await expect(solarSection(page).getByText(statement)).toBeAttached()

    await expectNoOverlap(page)
  })
}

test('given a Berlin address with a potential, when the user looks at the calculator link, then it leads to the page of the building in a new tab', async ({ page }) => {
  await selectBerlinAddress(page, solarPotentialOf(12, 82.4))

  const link = solarSection(page).getByRole('link', { name: CALCULATOR_LINK })
  await expect(link).toHaveAttribute('href', SOLAR_CALCULATOR_URL)
  await expect(link).toHaveAttribute('target', '_blank')
})

for (const { name, potential, statement, end, calculatorLinks } of HAMBURG_CASES) {
  test(`#147: given a Hamburg address with ${name}, when the user scrolls the result, then the solar section can be read to its end`, async ({ page }) => {
    await selectHamburgAddress(page, potential)
    await expect(solarSection(page).getByText(statement)).toBeAttached()
    await expect(solarSection(page).getByRole('link', { name: HAMBURG_CALCULATOR_LINK })).toHaveCount(calculatorLinks)

    await page.locator('.result-panel').hover()
    await page.mouse.wheel(0, 5000)

    await expect(solarSection(page).getByText(end)).toBeInViewport({ ratio: 0.99 })
  })

  test(`#147: given a Hamburg address with ${name}, when the result is shown, then the cards and the credits do not overlap and nothing scrolls sideways`, async ({ page }) => {
    await selectHamburgAddress(page, potential)
    await expect(solarSection(page).getByText(statement)).toBeAttached()

    await expectNoOverlap(page)
  })
}

test('#147: given a Hamburg address with a potential, when the user looks at the calculator link, then it leads to the page of the building in a new tab', async ({ page }) => {
  await selectHamburgAddress(page, hamburgSolarPotentialOf(12, 82.4))

  const link = solarSection(page).getByRole('link', { name: HAMBURG_CALCULATOR_LINK })
  await expect(link).toHaveAttribute('href', HAMBURG_SOLAR_CALCULATOR_URL)
  await expect(link).toHaveAttribute('target', '_blank')
})

test('#147: given a building with a note, when the user clicks the note link twice, then the note can be read completely and disappears again', async ({ page }) => {
  await selectHamburgAddress(page, hamburgSolarWithNote)
  await expect(noteButton(page)).toBeAttached()
  await expect(solarSection(page).getByText(NOTE)).not.toBeVisible()

  await noteButton(page).click()

  await solarSection(page).getByText(NOTE).scrollIntoViewIfNeeded()
  await expect(solarSection(page).getByText(NOTE)).toBeInViewport({ ratio: 0.99 })
  await expectNoOverlap(page)

  await noteButton(page).click()

  await expect(solarSection(page).getByText(NOTE)).not.toBeVisible()
})

test('#147: given a building with a note, when the user looks at the note link, then it is red, underlined and has enough contrast', async ({ page }) => {
  await selectHamburgAddress(page, hamburgSolarWithNote)
  await expect(noteButton(page)).toBeAttached()

  const { colour, ratio } = await textContrast(noteButton(page))

  const [red, green, blue] = colour
  expect(red, `red channel of ${colour.join(', ')}`).toBeGreaterThan(2 * Math.max(green, blue))
  expect(ratio, `contrast of ${colour.join(', ')}`).toBeGreaterThanOrEqual(4.5)
  await expect(noteButton(page)).toHaveCSS('text-decoration-line', 'underline')
})

test('#147: given a building with a note, when the user reaches the note link with the keyboard, then the focus is visible', async ({ page }) => {
  await selectHamburgAddress(page, hamburgSolarWithNote)
  await expect(noteButton(page)).toBeAttached()
  await noteButton(page).focus()
  await page.keyboard.press('Shift+Tab')
  await expect(noteButton(page)).not.toBeFocused()

  await page.keyboard.press('Tab')

  await expect(noteButton(page)).toBeFocused()
  await expect(noteButton(page)).not.toHaveCSS('outline-style', 'none')
  await expect(noteButton(page)).not.toHaveCSS('outline-width', '0px')
})
