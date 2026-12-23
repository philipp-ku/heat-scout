// STUB (#77, test-writer): only what the tests need to compile. Replaced by the implementer.
import type { BaseYear } from './baseYears.ts'

export interface MapPanelProps {
  readonly baseYear: BaseYear
  readonly onBaseYearChange: (year: BaseYear) => void
}

export function MapPanel(_props: MapPanelProps) {
  return null
}
