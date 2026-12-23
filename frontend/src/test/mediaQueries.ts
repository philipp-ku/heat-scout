// Test double for window.matchMedia, which jsdom does not have. setup.ts installs it before every
// test with a wide and high viewport; a test chooses the size of a small screen explicitly.
const PX_PER_REM = 16

interface ViewportSize {
  readonly width: number
  readonly height: number
}

export function stubMatchMedia(viewport: ViewportSize): void {
  window.matchMedia = (query: string) =>
    Object.assign(new EventTarget(), {
      matches: query.split(',').some((condition) => matchesCondition(condition.trim(), viewport)),
      media: query,
      onchange: null,
      addListener: () => {},
      removeListener: () => {},
    }) as MediaQueryList
}

/** Understands only the conditions that the app uses, so that no other query is ignored silently. */
function matchesCondition(condition: string, { width, height }: ViewportSize): boolean {
  const [, dimension, limit] = /^\(max-(width|height): ([\d.]+)rem\)$/.exec(condition) ?? []
  if (dimension === undefined) {
    throw new Error(`The test double does not know the media query "${condition}".`)
  }
  return (dimension === 'width' ? width : height) <= Number(limit) * PX_PER_REM
}
