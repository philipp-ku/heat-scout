// US-306, #141 and #147: the solar section of an address, in its own tab since #196.
import { expect, type Locator, type Page } from '@playwright/test'
import type { SolarPotential } from '../src/api/types.ts'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import {
  berlinSolar,
  HAMBURG_SOLAR_ATTRIBUTION,
  HAMBURG_SOLAR_CALCULATOR_URL,
  hamburgSolar,
  hamburgSolarPotentialOf,
  hamburgSolarWithNineRoofSides,
  hamburgSolarWithNote,
  noSolarPotential,
  noSuitableHamburgRoof,
  noSuitableRoof,
  SOLAR_ATTRIBUTION,
  SOLAR_CALCULATOR_URL,
  solarPotentialOf,
} from '../src/test/buildingCheckFixtures.ts'
import { hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { expectTidyLayout, openDetails, openTab, scrollTo, sectionOf, shownPanel, sourcesOf } from './support/result.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const CALCULATOR_LINK = 'Continue in the solar calculator of the city of Berlin'
const HAMBURG_CALCULATOR_LINK = 'Continue in the solar calculator of the city of Hamburg'
const NOTE = 'The city states a roof area for this building that does not match the possible power.'
const NO_INFORMATION =
  'The data have no information for this address, for example because no building can be assigned to it with certainty. A specialist company can answer questions.'

interface Case {
  readonly name: string
  readonly potential: SolarPotential
  readonly statement: string
  /** The credit of the source; undefined if no value is shown. */
  readonly credit?: string
  /** Only a suitable roof has details, which hold the link. */
  readonly calculatorLinks: number
}

const CASES: readonly Case[] = [
  {
    // The case with the longest text.
    name: 'a building with a potential that is a monument',
    potential: solarPotentialOf(1234.5, 8765.4, { monument: true }),
    statement: 'Up to 1,234.5 kWp possible',
    credit: SOLAR_ATTRIBUTION,
    calculatorLinks: 1,
  },
  {
    name: 'a building without a suitable roof area',
    potential: noSuitableRoof,
    statement: 'The data show no suitable roof area for this building.',
    credit: SOLAR_ATTRIBUTION,
    calculatorLinks: 0,
  },
  {
    name: 'no assigned building',
    potential: noSolarPotential,
    statement: NO_INFORMATION,
    calculatorLinks: 0,
  },
]

// #147. The texts are those of Berlin, but link, source and note are not.
const HAMBURG_CASES: readonly Case[] = [
  {
    name: 'a building with a potential',
    potential: hamburgSolarPotentialOf(1234.5, 8765.4),
    statement: 'Up to 1,234.5 kWp possible',
    credit: HAMBURG_SOLAR_ATTRIBUTION,
    calculatorLinks: 1,
  },
  {
    name: 'a building with nine groups of roof sides',
    potential: hamburgSolarWithNineRoofSides,
    statement: 'North, 10° slope: less good (less than 1 % of the power)',
    credit: HAMBURG_SOLAR_ATTRIBUTION,
    calculatorLinks: 1,
  },
  {
    name: 'a building with a note',
    potential: hamburgSolarWithNote,
    statement: 'Up to 12.5 kWp possible',
    credit: HAMBURG_SOLAR_ATTRIBUTION,
    calculatorLinks: 1,
  },
  {
    name: 'a building without a suitable roof area',
    potential: noSuitableHamburgRoof,
    statement: 'The data show no suitable roof area for this building.',
    credit: HAMBURG_SOLAR_ATTRIBUTION,
    calculatorLinks: 0,
  },
  {
    name: 'no assigned building',
    potential: noSolarPotential,
    statement: NO_INFORMATION,
    calculatorLinks: 0,
  },
]

function solarSection(page: Page): Locator {
  return sectionOf(page, 'Solar power from the roof')
}

async function selectBerlinAddress(page: Page, potential: SolarPotential): Promise<void> {
  await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: berlinSolar(potential) }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()
  await openTab(page, 'Photovoltaics')
}

async function selectHamburgAddress(page: Page, potential: SolarPotential): Promise<void> {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: hamburgSolar(potential) }))
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()
  await openTab(page, 'Photovoltaics')
}

for (const { name, potential, statement, credit, calculatorLinks } of CASES) {
  test(`given a Berlin address with ${name}, when the user scrolls the result, then statement and source can be read without opening anything`, async ({ page }) => {
    await selectBerlinAddress(page, potential)

    await scrollTo(page, solarSection(page).getByText(statement))
    const notes = sourcesOf(page).locator('.source-note', { hasText: 'Solar power:' })
    await expect(notes).toHaveCount(credit === undefined ? 0 : 1)
    if (credit !== undefined) {
      await expect(notes).toContainText(credit)
      await scrollTo(page, notes)
    }
  })

  test(`given a Berlin address with ${name}, when all details are open, then the cards and the credits do not overlap and nothing scrolls sideways`, async ({ page }) => {
    await selectBerlinAddress(page, potential)
    await expect(solarSection(page).getByText(statement)).toBeAttached()
    await expect(solarSection(page).locator('details')).toHaveCount(calculatorLinks)
    if (calculatorLinks > 0) {
      await openDetails(solarSection(page))
    }

    await expect(solarSection(page).getByRole('link', { name: CALCULATOR_LINK })).toHaveCount(calculatorLinks)
    await expectTidyLayout(page)
  })
}

test('given a Berlin address with a potential, when the user looks at the calculator link, then it leads to the page of the building in a new tab', async ({ page }) => {
  await selectBerlinAddress(page, solarPotentialOf(12, 82.4))

  await openDetails(solarSection(page))
  const link = solarSection(page).getByRole('link', { name: CALCULATOR_LINK })
  await expect(link).toHaveAttribute('href', SOLAR_CALCULATOR_URL)
  await expect(link).toHaveAttribute('target', '_blank')
})

for (const { name, potential, statement, credit, calculatorLinks } of HAMBURG_CASES) {
  test(`#147: given a Hamburg address with ${name}, when the user scrolls the result, then statement and source can be read without opening anything`, async ({ page }) => {
    await selectHamburgAddress(page, potential)

    await scrollTo(page, solarSection(page).getByText(statement))
    const notes = sourcesOf(page).locator('.source-note', { hasText: 'Solar power:' })
    await expect(notes).toHaveCount(credit === undefined ? 0 : 1)
    if (credit !== undefined) {
      await expect(notes).toContainText(credit)
      await scrollTo(page, notes)
    }
  })

  test(`#147: given a Hamburg address with ${name}, when all details are open, then the cards and the credits do not overlap and nothing scrolls sideways`, async ({ page }) => {
    await selectHamburgAddress(page, potential)
    await expect(solarSection(page).getByText(statement)).toBeAttached()
    await expect(solarSection(page).locator('details')).toHaveCount(calculatorLinks)
    if (calculatorLinks > 0) {
      await openDetails(solarSection(page))
    }

    await expect(solarSection(page).getByRole('link', { name: HAMBURG_CALCULATOR_LINK })).toHaveCount(calculatorLinks)
    await expectTidyLayout(page)
  })
}

test('#147: given a Hamburg address with a potential, when the user looks at the calculator link, then it leads to the page of the building in a new tab', async ({ page }) => {
  await selectHamburgAddress(page, hamburgSolarPotentialOf(12, 82.4))

  await openDetails(solarSection(page))
  const link = solarSection(page).getByRole('link', { name: HAMBURG_CALCULATOR_LINK })
  await expect(link).toHaveAttribute('href', HAMBURG_SOLAR_CALCULATOR_URL)
  await expect(link).toHaveAttribute('target', '_blank')
})

test('#147: given a building with a note, when the user opens and closes the details, then the note can be read completely and disappears again', async ({ page }) => {
  await selectHamburgAddress(page, hamburgSolarWithNote)
  const note = solarSection(page).getByText(NOTE)
  await expect(solarSection(page).locator('summary')).toBeAttached()
  await expect(note).not.toBeVisible()

  await openDetails(solarSection(page))

  await note.scrollIntoViewIfNeeded()
  await expect(note).toBeInViewport({ ratio: 0.99 })

  await solarSection(page).locator('summary').click()

  await expect(note).not.toBeVisible()
})

// #193, US-308: the roof sides and the yearly yield.
const YEARLY_YIELD = 'About 892,300 to 1,207,200 kWh of electricity per year if all suitable areas are covered'
const LAST_ROOF_SIDE = 'North, 10° slope: less good (less than 1 % of the power)'
const RATING_EXPLANATION = 'The rating compares the yield of a roof side with the best placed roof side in the city'

for (const viewport of [undefined, { width: 667, height: 375 }]) {
  test.describe(`#193: given nine groups of roof sides ${viewport ? 'on a phone in landscape' : 'on the page of the project'}`, () => {
    test.use(viewport ? { viewport } : {})
    // The landscape replaces the viewport of the project, so it runs in one project only.
    test.beforeEach(() => test.skip(viewport !== undefined && test.info().project.name !== 'phone', 'runs in the project phone'))

    test('when the user scrolls the result, then the yearly yield and each group can be read without opening anything and nothing scrolls sideways', async ({ page }) => {
      await selectHamburgAddress(page, hamburgSolarWithNineRoofSides)

      await scrollTo(page, solarSection(page).getByText(YEARLY_YIELD))
      const groups = solarSection(page).getByRole('listitem')
      await expect(groups).toHaveCount(9)
      // Not with scrollTo: its steps skip a line, because the result in landscape has only two of them.
      for (const group of await groups.all()) {
        await group.scrollIntoViewIfNeeded()
        await expect(group).toBeInViewport({ ratio: 0.99 })
      }
      await expect(groups.last()).toHaveText(LAST_ROOF_SIDE)
      await expectTidyLayout(page)
    })

    test('when only the keyboard is used, then the panel scrolls to the last group and the row opens with the explanation of the rating', async ({ page }) => {
      await selectHamburgAddress(page, hamburgSolarWithNineRoofSides)
      const lastGroup = solarSection(page).getByRole('listitem').last()
      await expect(lastGroup).toBeAttached()

      await page.keyboard.press('Tab')
      await expect(shownPanel(page)).toBeFocused()
      await expect(async () => {
        await page.keyboard.press('ArrowDown')
        await expect(lastGroup).toBeInViewport({ ratio: 0.99, timeout: 200 })
      }).toPass({ intervals: [50] })

      await page.keyboard.press('Tab')
      await expect(solarSection(page).locator('summary')).toBeFocused()
      await page.keyboard.press('Enter')
      await expect(solarSection(page).getByText(RATING_EXPLANATION)).toBeVisible()
    })
  })
}
