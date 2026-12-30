// Helpers for the result of an address: its sections, the rows that open and the sources.
import { expect, type Locator, type Page } from '@playwright/test'
import { overlaps } from './layout.ts'

export function sectionOf(page: Page, name: string): Locator {
  return page.getByRole('region', { name, exact: true })
}

/** Selects a tab of the result with a click. */
export async function openTab(page: Page, name: string): Promise<void> {
  await page.getByRole('tab', { name, exact: true }).click()
  await expect(page.getByRole('tab', { selected: true })).toHaveAccessibleName(name)
}

/** The panel of the selected tab, which scrolls; the panel of the other tab is hidden. */
export function shownPanel(page: Page): Locator {
  return page.getByRole('tabpanel')
}

/** The part with the sources of the values in the selected tab, by default in English. */
export function sourcesOf(page: Page, name = 'Sources'): Locator {
  return sectionOf(page, name)
}

/** Opens the row of a section with a click on its summary. */
export async function openDetails(section: Locator): Promise<void> {
  await section.locator('summary').click()
  await expect(section.locator('details')).toHaveAttribute('open')
}

/** Opens every row of the selected tab. */
export async function openAllDetails(page: Page): Promise<void> {
  const summaries = shownPanel(page).locator('summary')
  await expect(summaries).not.toHaveCount(0)
  for (const summary of await summaries.all()) {
    await summary.click()
  }
  await expect(shownPanel(page).locator('details:not([open])')).toHaveCount(0)
}

/** Scrolls the result with the mouse wheel until the text can be read completely. */
export async function scrollTo(page: Page, text: Locator): Promise<void> {
  await shownPanel(page).hover()
  // Small steps, so that a text of a few lines is not skipped in the low result of a phone.
  await expect(async () => {
    await page.mouse.wheel(0, 40)
    await expect(text).toBeInViewport({ ratio: 0.99, timeout: 200 })
  }).toPass({ intervals: [50] })
}

/** The cards and the credits do not lie on each other, and neither the result nor the page scrolls sideways. */
export async function expectTidyLayout(page: Page, mapName = 'Map view'): Promise<void> {
  expect(
    await overlaps({
      result: page.locator('.app-card'),
      map: page.getByRole('region', { name: mapName }),
      credits: page.locator('.maplibregl-ctrl-attrib'),
    }),
  ).toEqual([])
  const parts = { result: shownPanel(page), tabs: page.getByRole('tablist'), page: page.locator('html') }
  for (const [name, part] of Object.entries(parts)) {
    const hiddenWidth = await part.evaluate((element) => element.scrollWidth - element.clientWidth)
    expect(hiddenWidth, name).toBe(0)
  }
}
