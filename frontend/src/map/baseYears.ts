// STUB (#77, test-writer): only what the tests need to compile. Replaced by the implementer.
export const BASE_YEARS = [2025, 2030, 2035, 2040, 2045] as const
export type BaseYear = (typeof BASE_YEARS)[number]
export const DEFAULT_BASE_YEAR: BaseYear = 2040
export const HAMBURG_BASE_YEAR: BaseYear = 2040
