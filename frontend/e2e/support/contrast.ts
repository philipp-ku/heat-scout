// Helper to check the colours of a text as the browser paints them.
import type { Locator } from '@playwright/test'

type Rgb = readonly [red: number, green: number, blue: number]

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
  const [darker, lighter] = [luminance(colour), luminance(background)].toSorted((a, b) => a - b)
  return { colour, background, ratio: (lighter + 0.05) / (darker + 0.05) }
}

/** The relative luminance of an sRGB colour, from 0 for black to 1 for white. */
function luminance(colour: Rgb): number {
  const [red, green, blue] = colour.map((channel) => {
    const value = channel / 255
    return value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * red + 0.7152 * green + 0.0722 * blue
}
