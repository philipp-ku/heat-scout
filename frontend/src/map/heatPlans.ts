import type { FoundAddress } from '../api/types.ts'

// STUB (#96): compile-only, without real plans. It replaces baseYears.ts.

export type City = FoundAddress['city']

export type BaseYear = 2025 | 2030 | 2035 | 2040 | 2045

/** Southwest and northeast corner, each as [longitude, latitude]. */
export type PlanBounds = readonly [
  southWest: readonly [west: number, south: number],
  northEast: readonly [east: number, north: number],
]

export interface HeatPlan {
  readonly years: readonly BaseYear[]
  readonly defaultYear: BaseYear
  readonly bounds: PlanBounds
}

const STUB_PLAN: HeatPlan = {
  years: [],
  defaultYear: 2025,
  bounds: [
    [0, 0],
    [0, 0],
  ],
}

export const HEAT_PLANS: Readonly<Record<City, HeatPlan>> = { BERLIN: STUB_PLAN, HAMBURG: STUB_PLAN }

export const DEFAULT_CITY: City = 'BERLIN'

export function yearInPlan(_city: City, _year: BaseYear): BaseYear {
  return 2025
}
