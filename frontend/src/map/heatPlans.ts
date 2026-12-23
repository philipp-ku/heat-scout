import type { FoundAddress } from '../api/types.ts'

export type City = FoundAddress['city']

export type BaseYear = 2025 | 2030 | 2035 | 2040 | 2045

/** Southwest and northeast corner, each as [longitude, latitude]. */
export type PlanBounds = readonly [
  southWest: readonly [west: number, south: number],
  northEast: readonly [east: number, north: number],
]

export interface HeatPlan {
  /** The years for which the plan has statements (ADR-0004). */
  readonly years: readonly BaseYear[]
  readonly defaultYear: BaseYear
  /** The part of the map to show for the plan. */
  readonly bounds: PlanBounds
}

/** All heat plans that can be selected, in the order of the list in the map panel. */
export const HEAT_PLANS: Readonly<Record<City, HeatPlan>> = {
  BERLIN: {
    years: [2025, 2030, 2035, 2040, 2045],
    defaultYear: 2040,
    // The bounding box in the capabilities of the Berlin WFS (DS-BER-01).
    bounds: [
      [13.077, 52.33],
      [13.764, 52.679],
    ],
  },
  HAMBURG: {
    years: [2040],
    defaultYear: 2040,
    // Set by hand: the state also includes the island of Neuwerk, far away in the North Sea.
    bounds: [
      [9.73, 53.39],
      [10.33, 53.74],
    ],
  },
}

export const DEFAULT_CITY: City = 'BERLIN'

/** The year to select with the plan of the city: the given one if the plan has it. */
export function yearInPlan(city: City, year: BaseYear): BaseYear {
  const { years, defaultYear } = HEAT_PLANS[city]
  return years.includes(year) ? year : defaultYear
}
