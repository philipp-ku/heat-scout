// Helpers to observe the map from outside: the app does not expose its MapLibre instance.
import { expect, type Page } from '@playwright/test'

// An empty map or one without tiles has one or two colours in its middle; land, water, roads and
// smoothed labels have many more.
const COLOURS_OF_A_DRAWN_MAP = 20

/** Waits until the middle of the page shows a drawn map, not only the background colour. */
export async function waitForDrawnMap(page: Page): Promise<void> {
  await expect
    .poll(() => coloursInTheMiddle(page), { message: 'number of colours in the middle of the map' })
    .toBeGreaterThan(COLOURS_OF_A_DRAWN_MAP)
}

/** Counts the colours in the middle of the page, away from the search card and the credits. */
async function coloursInTheMiddle(page: Page): Promise<number> {
  const viewport = page.viewportSize()
  if (viewport === null) {
    throw new Error('the page has no fixed viewport')
  }
  const { width, height } = viewport
  const clip = { x: width * 0.1, y: height * 0.35, width: width * 0.8, height: height * 0.25 }
  const screenshot = await page.screenshot({ clip })
  return page.evaluate(async (base64) => {
    const bytes = Uint8Array.from(atob(base64), (character) => character.charCodeAt(0))
    const bitmap = await createImageBitmap(new Blob([bytes], { type: 'image/png' }))
    const context = new OffscreenCanvas(bitmap.width, bitmap.height).getContext('2d')!
    context.drawImage(bitmap, 0, 0)
    const pixels = context.getImageData(0, 0, bitmap.width, bitmap.height).data
    return new Set(new Uint32Array(pixels.buffer)).size
  }, screenshot.toString('base64'))
}
