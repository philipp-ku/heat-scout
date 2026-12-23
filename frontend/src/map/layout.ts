// The layout of App.css for code that cannot read it from there; both must be changed together.

const PX_PER_REM = 16
const STACKED_MAX_WIDTH_REM = 50

/** Matches while the cards are stacked above each other, as on phones. */
export const STACKED_LAYOUT_QUERY = `(max-width: ${STACKED_MAX_WIDTH_REM}rem)`

export function isStackedLayout(viewportWidth: number): boolean {
  return viewportWidth <= rem(STACKED_MAX_WIDTH_REM)
}

export function rem(value: number): number {
  return value * PX_PER_REM
}
