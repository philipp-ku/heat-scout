import type { Locator } from '@playwright/test'

/** The names of the parts of the page that lie on each other. */
export async function overlaps(parts: Readonly<Record<string, Locator>>): Promise<string[]> {
  const boxes = await Promise.all(
    Object.entries(parts).map(async ([name, part]) => {
      const box = await part.boundingBox()
      if (box === null) {
        throw new Error(`${name} is not visible`)
      }
      return { name, ...box }
    }),
  )
  return boxes.flatMap((a, index) =>
    boxes
      .slice(index + 1)
      .filter((b) => a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height)
      .map((b) => `${a.name} and ${b.name}`),
  )
}
