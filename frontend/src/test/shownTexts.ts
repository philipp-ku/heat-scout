// Reads the texts of a result section the way a user gets them: at once or after opening the details.

interface ShownTexts {
  /** The text below the heading that is shown without opening anything. */
  readonly visible: string
  /** The text that is only shown after opening; undefined if there is nothing to open. */
  readonly details: string | undefined
}

/** The complete texts of a section in reading order, independent of the elements that hold them. */
export function shownTextsOf(section: HTMLElement): ShownTexts {
  const copy = section.cloneNode(true) as HTMLElement
  copy.querySelector('h2')?.remove()
  for (const block of copy.querySelectorAll('h3, p, div, li, span, br')) {
    block.after(' ')
  }
  const [row, ...others] = copy.querySelectorAll('details')
  if (others.length > 0) {
    throw new Error('the section has more than one row that opens')
  }
  if (row === undefined) {
    return { visible: plainText(copy), details: undefined }
  }
  const summary = row.querySelector('summary')
  if (summary === null) {
    throw new Error('the row has no summary')
  }
  row.before(summary, ' ')
  row.remove()
  return { visible: plainText(copy), details: plainText(row) }
}

/** The text without a sentence that has to occur exactly once, wherever it stands. */
export function withoutSentence(text: string, sentence: string): string {
  const parts = text.split(sentence)
  if (parts.length !== 2) {
    throw new Error(`"${sentence}" occurs ${parts.length - 1} times in "${text}"`)
  }
  return parts.map((part) => part.trim()).filter(Boolean).join(' ')
}

/** The text of an element with every white space, also a non-breaking one, as a single space. */
export function plainText(element: Element): string {
  return (element.textContent ?? '').replace(/\s+/g, ' ').trim()
}
