import type { SupplyStatement } from '../api/types.ts'

export type Category = SupplyStatement['category']

export interface SolidStyle {
  readonly kind: 'solid'
  readonly color: string
  readonly opacity: number
}

export type CategoryStyle = SolidStyle | { readonly kind: 'hatched' }

// Below this opacity the colours are hard to tell apart with a colour vision deficiency.
const MAIN_OPACITY = 0.75

/** How areas of each category look, on the map and in the legend; in the order of the legend. */
export const CATEGORY_STYLES: Readonly<Record<Category, CategoryStyle>> = {
  HEAT_NETWORK_EXISTING: { kind: 'solid', color: '#a50f3c', opacity: MAIN_OPACITY },
  HEAT_NETWORK_PLANNED: { kind: 'solid', color: '#ef6c1a', opacity: MAIN_OPACITY },
  HEAT_NETWORK_POSSIBLE: { kind: 'solid', color: '#f4c20d', opacity: MAIN_OPACITY },
  DECENTRALISED: { kind: 'solid', color: '#5b4bb5', opacity: MAIN_OPACITY },
  NO_RELEVANT_HEAT_DEMAND: { kind: 'solid', color: '#8c8c8c', opacity: 0.3 },
  NO_INFORMATION: { kind: 'hatched' },
  UNKNOWN: { kind: 'hatched' },
}
