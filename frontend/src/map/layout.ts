// The layout of App.css and Introduction.css for code that cannot read it from there; they must be
// changed together.

const PX_PER_REM = 16
const STACKED_MAX_WIDTH_REM = 50
// The cards stay side by side, but an open legend would cover most of the height, and there is no
// room for the introduction.
const LOW_MAX_HEIGHT_REM = 30
const SHORT_INTRODUCTION_MAX_HEIGHT_REM = 40

/** Matches while there is no room for an open legend, as on phones in both orientations. */
export const SMALL_VIEWPORT_QUERY = `(max-width: ${STACKED_MAX_WIDTH_REM}rem), (max-height: ${LOW_MAX_HEIGHT_REM}rem)`

/** Whether the cards are stacked above each other. */
export function isStackedLayout(viewportWidth: number): boolean {
  return viewportWidth <= rem(STACKED_MAX_WIDTH_REM)
}

export function isLowViewport(viewportHeight: number): boolean {
  return viewportHeight <= rem(LOW_MAX_HEIGHT_REM)
}

/** Whether the introduction in the stacked layout is only the claim, without the sentence. */
export function hasShortIntroduction(viewportHeight: number): boolean {
  return viewportHeight <= rem(SHORT_INTRODUCTION_MAX_HEIGHT_REM)
}

export function rem(value: number): number {
  return value * PX_PER_REM
}
