// Helper to check the colours of a text as the browser paints them.
import type { Locator } from '@playwright/test'
import { contrastRatio, type Rgb } from '../../src/test/contrastRatio.ts'

/** The painted colour of a text, that of the background behind it and their contrast ratio as defined by WCAG 2. */
export async function textContrast(text: Locator): Promise<{ colour: Rgb; background: Rgb; ratio: number }> {
  const { colour, background } = await text.evaluate((element) => {
    // Painting the colours resolves every CSS notation and every transparency.
    const context = new OffscreenCanvas(1, 1).getContext('2d')!
    const paint = (css: string): [number, number, number] => {
      context.fillStyle = css
      context.fillRect(0, 0, 1, 1)
      const [red, green, blue] = context.getImageData(0, 0, 1, 1).data
      return [red, green, blue]
    }
    const ancestors: Element[] = []
    for (let current: Element | null = element; current; current = current.parentElement) {
      ancestors.unshift(current)
    }
    paint('white')
    const backgrounds = ancestors.map((ancestor) => paint(getComputedStyle(ancestor).backgroundColor))
    return { background: backgrounds.at(-1)!, colour: paint(getComputedStyle(element).color) }
  })
  return { colour, background, ratio: contrastRatio(colour, background) }
}
