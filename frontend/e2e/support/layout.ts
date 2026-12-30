// Helpers to check what the user can see of the page.
import type { Locator } from '@playwright/test'

/**
 * Returns the parts of the text that a user cannot see: not rendered, outside the viewport or
 * covered by another element.
 */
export function hiddenTexts(container: Locator): Promise<string[]> {
  return container.evaluate((element) => {
    const isVisible = ({ x, y, width, height }: DOMRect) => {
      const top = document.elementFromPoint(x + width / 2, y + height / 2)
      const insideViewport = x >= 0 && y >= 0 && x + width <= innerWidth && y + height <= innerHeight
      return insideViewport && top !== null && element.contains(top)
    }
    const hidden: string[] = []
    const texts = document.createTreeWalker(element, NodeFilter.SHOW_TEXT)
    while (texts.nextNode()) {
      const text = texts.currentNode
      const range = document.createRange()
      range.selectNodeContents(text)
      const lines = [...range.getClientRects()]
      if (text.textContent?.trim() && (lines.length === 0 || !lines.every(isVisible))) {
        hidden.push(text.textContent)
      }
    }
    return hidden
  })
}

/** The number of text lines that a user can see completely, without parts that are cut off or covered. */
export function readableLines(container: Locator): Promise<number> {
  return container.evaluate((element) => {
    const isOnTop = (x: number, y: number) => {
      const top = document.elementFromPoint(x, y)
      return top !== null && element.contains(top)
    }
    const lines = new Set<number>()
    const texts = document.createTreeWalker(element, NodeFilter.SHOW_TEXT)
    while (texts.nextNode()) {
      const range = document.createRange()
      range.selectNodeContents(texts.currentNode)
      for (const { left, top, bottom, width } of range.getClientRects()) {
        const middle = left + width / 2
        if (width > 0 && isOnTop(middle, top + 1) && isOnTop(middle, bottom - 1)) {
          lines.add(Math.round(bottom))
        }
      }
    }
    return lines.size
  })
}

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
