import type { i18n as I18n } from 'i18next'
import type { RoofSideGroup } from '../api/types.ts'

type Texts = Pick<I18n, 'exists'>

/** Whether every direction has a text. A newer backend may send others, and a list with gaps would mislead. */
export function hasKnownDirections(groups: readonly RoofSideGroup[], texts: Texts): boolean {
  return groups.every(
    ({ direction }) => direction === undefined || texts.exists(`solar.roofSides.direction.${direction}`),
  )
}

/** The rating of a group; undefined if it has none or one of a newer backend. */
export function knownRatingOf({ rating }: RoofSideGroup, texts: Texts): RoofSideGroup['rating'] {
  return rating && texts.exists(`solar.roofSides.rating.${rating}`) ? rating : undefined
}
