// US-304, #111: the heating mix section between the heat supply result and the heat pump section of
// a Hamburg address.
import { expect, type Locator, type Page } from '@playwright/test'
import { jungfernstieg1, torstrasse11 } from '../src/test/addressFixtures.ts'
import { HEATING_MIX_ATTRIBUTION, hamburgHeatingMix, heatingMixOf } from '../src/test/buildingCheckFixtures.ts'
import { hamburgInsideResponse } from '../src/test/lookupFixtures.ts'
import { overlaps } from './support/layout.ts'
import { test } from './support/test.ts'

// The map jumps to the address, so the tests do not wait for the flight.
test.use({ contextOptions: { reducedMotion: 'reduce' } })

const ENGLISH = {
  locale: 'en-US',
  title: 'How buildings in the area of your address are heated',
  address: 'Address',
  map: 'Map view',
  electric: 'Electricity, for example heat pump or night storage heater',
}
const GERMAN = {
  locale: 'de-DE',
  title: 'So wird im Gebiet Ihrer Adresse geheizt',
  address: 'Adresse',
  map: 'Kartenansicht',
  electric: 'Strom, zum Beispiel Wärmepumpe oder Nachtspeicherheizung',
}

// All types, and the largest share for the type with the longest name.
const response = hamburgHeatingMix(
  heatingMixOf({
    heatNetworkPercent: 24,
    electricPercent: 58,
    biogenicPercent: 3,
    fossilPercent: 10,
    unknownPercent: 5,
  }),
)
const SHOWN_SHARES = [58, 24, 10, 3, 5]

function heatingMixSection(page: Page, name = ENGLISH.title): Locator {
  return page.getByRole('region', { name })
}

async function selectHamburgAddress(page: Page, { title, address } = ENGLISH): Promise<void> {
  await page.route('**/api/v1/heat-supply-areas/lookup', (route) => route.fulfill({ json: hamburgInsideResponse }))
  await page.route('**/api/v1/building-check/lookup', (route) => route.fulfill({ json: response }))
  await page.goto('/')
  await page.getByRole('combobox', { name: address }).fill('Jungfernstieg 1')
  await page.getByRole('option', { name: jungfernstieg1.formatted }).click()
  await expect(heatingMixSection(page, title).getByRole('listitem')).toHaveCount(SHOWN_SHARES.length)
}

interface RowLayout {
  readonly label: string
  readonly percentage: string
  readonly percentageLines: number
  /** What is wrong with the place of the percentage. */
  readonly problems: string[]
}

/** Measures the text of a row character by character, so that it does not depend on the elements in it. */
function layoutOf(row: Locator): Promise<RowLayout> {
  return row.evaluate((element) => {
    const characters: { text: string; box: DOMRect }[] = []
    const texts = document.createTreeWalker(element, NodeFilter.SHOW_TEXT)
    while (texts.nextNode()) {
      const { currentNode } = texts
      const content = currentNode.textContent ?? ''
      for (let index = 0; index < content.length; index++) {
        const range = document.createRange()
        range.setStart(currentNode, index)
        range.setEnd(currentNode, index + 1)
        characters.push({ text: content[index], box: range.getBoundingClientRect() })
      }
    }
    const text = characters.map((character) => character.text).join('')
    const start = text.search(/\d+\u00a0%\s*$/)
    const label = characters.slice(0, start)
    const percentage = characters.slice(start).filter((character) => character.text.trim() !== '')
    const bar = element.querySelector('.heating-mix__bar')?.getBoundingClientRect()
    const rowBox = element.getBoundingClientRect()
    const touches = (a: DOMRect, b: DOMRect) =>
      a.width > 0 && b.width > 0 &&
      a.left < b.right - 0.5 && b.left < a.right - 0.5 && a.top < b.bottom - 0.5 && b.top < a.bottom - 0.5
    const problems: string[] = []
    if (percentage.some(({ box }) => label.some((character) => touches(box, character.box)))) {
      problems.push('covered by the name')
    }
    if (!bar || percentage.some(({ box }) => touches(box, bar))) {
      problems.push('covered by the bar')
    }
    if (percentage.some(({ box }) => box.left < rowBox.left - 0.5 || box.right > rowBox.right + 0.5)) {
      problems.push('outside of the row')
    }
    return {
      label: label.map((character) => character.text).join('').trim(),
      percentage: percentage.map((character) => character.text).join(''),
      percentageLines: new Set(percentage.map(({ box }) => Math.round(box.top))).size,
      problems,
    }
  })
}

test('given a Hamburg address (AC1), when the user scrolls the result, then the heating mix can be read to its source and the heat pumps follow', async ({ page }) => {
  await selectHamburgAddress(page)
  const source = heatingMixSection(page).getByText(HEATING_MIX_ATTRIBUTION)

  await page.locator('.result-panel').hover()
  // The heat pump section follows, so the end of the result is not the end of this section.
  await expect(async () => {
    await page.mouse.wheel(0, 100)
    await expect(source).toBeInViewport({ ratio: 0.99, timeout: 200 })
  }).toPass({ intervals: [50] })

  await expect(heatingMixSection(page).getByRole('link', { name: 'Dataset' })).toBeInViewport({ ratio: 0.99 })
  const sourceBox = await source.boundingBox()
  const heatPumps = await page.getByRole('region', { name: 'Heat pumps in the area of your address' }).boundingBox()
  expect(heatPumps?.y).toBeGreaterThan((sourceBox?.y ?? Infinity) + (sourceBox?.height ?? 0))
})

for (const language of [ENGLISH, GERMAN]) {
  test.describe(`given a page in ${language.locale}`, () => {
    test.use({ locale: language.locale })

    test('when the heating mix of a Hamburg address is shown, then the cards and the credits do not overlap and nothing scrolls sideways', async ({ page }) => {
      await selectHamburgAddress(page, language)

      expect(
        await overlaps({
          result: page.locator('.app-card'),
          map: page.getByRole('region', { name: language.map }),
          credits: page.locator('.maplibregl-ctrl-attrib'),
        }),
      ).toEqual([])
      for (const selector of ['.result-panel', 'html']) {
        const hiddenWidth = await page
          .locator(selector)
          .evaluate((element) => element.scrollWidth - element.clientWidth)
        expect(hiddenWidth, selector).toBe(0)
      }
    })

    test('when the heating mix of a Hamburg address is shown, then every percentage stands in one line and no name covers it', async ({ page }) => {
      await selectHamburgAddress(page, language)

      const layouts = await Promise.all((await heatingMixSection(page, language.title).getByRole('listitem').all()).map(layoutOf))

      expect(layouts[0].label).toBe(language.electric)
      expect(
        layouts.map(({ percentage, percentageLines, problems }) => ({ percentage, percentageLines, problems })),
      ).toEqual(SHOWN_SHARES.map((share) => ({ percentage: `${share}%`, percentageLines: 1, problems: [] })))
    })
  })
}

test('given a Hamburg address, when the heating mix is shown, then all bars have the same length and are filled as far as the share', async ({ page }) => {
  await selectHamburgAddress(page)

  const bars = await heatingMixSection(page)
    .locator('.heating-mix__bar')
    .evaluateAll((elements) =>
      elements.map((bar) => {
        const fill = bar.querySelector('.heating-mix__fill')
        const { width, height } = bar.getBoundingClientRect()
        const filled = fill?.getBoundingClientRect()
        return {
          width,
          height,
          filledShare: (filled?.width ?? 0) / width,
          filledHeight: filled?.height ?? 0,
          visible: fill !== null && getComputedStyle(fill).backgroundColor !== getComputedStyle(bar).backgroundColor,
        }
      }),
    )

  expect(bars).toHaveLength(SHOWN_SHARES.length)
  for (const [index, bar] of bars.entries()) {
    expect(bar.width).toBeCloseTo(bars[0].width, 0)
    expect(bar.height).toBeGreaterThan(0)
    expect(bar.filledHeight).toBeGreaterThan(0)
    expect(bar.visible).toBe(true)
    expect(bar.filledShare).toBeCloseTo(SHOWN_SHARES[index] / 100, 2)
  }
})

test('given a Berlin address (AC4), when the result is shown, then there is no heating mix section', async ({ page }) => {
  await page.goto('/')
  await page.getByRole('combobox', { name: 'Address' }).fill('Torstr 1')
  await page.getByRole('option', { name: torstrasse11.formatted }).click()

  await expect(page.getByText('Mostly large apartment buildings')).toBeAttached()
  await expect(heatingMixSection(page)).toHaveCount(0)
})
