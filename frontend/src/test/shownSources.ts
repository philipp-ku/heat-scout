// Reads the rendered sources page the way a user sees it.
import { screen, within } from '@testing-library/react'

interface ShownSource {
  /** What the source is used for, the heading of the entry. */
  readonly content: string
  /** The texts below the heading, from the owner to the license. */
  readonly paragraphs: readonly string[]
  /** Text and address of every link. */
  readonly links: readonly (readonly [text: string, url: string | null])[]
}

/** The entries of one group of the sources page in the shown order. */
export function shownSources(group: string): ShownSource[] {
  const items = within(screen.getByRole('region', { name: group })).getAllByRole('listitem')
  return items.map((item) => ({
    content: textOf(within(item).getByRole('heading', { level: 3 })),
    paragraphs: within(item).getAllByRole('paragraph').map(textOf),
    links: within(item)
      .getAllByRole('link')
      .map((link) => [textOf(link), link.getAttribute('href')]),
  }))
}

function textOf(element: HTMLElement): string {
  return (element.textContent ?? '').replace(/\s+/g, ' ').trim()
}
