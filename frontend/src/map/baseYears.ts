/** The years for which the heat supply areas have statements (ADR-0004). */
export const BASE_YEARS = [2025, 2030, 2035, 2040, 2045] as const

export type BaseYear = (typeof BASE_YEARS)[number]

/** The only year with a statement in the heat plan of Hamburg. */
export const HAMBURG_BASE_YEAR: BaseYear = 2040

/** The only year with statements for both cities. */
export const DEFAULT_BASE_YEAR: BaseYear = HAMBURG_BASE_YEAR
