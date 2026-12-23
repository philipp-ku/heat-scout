// STUB (#97): types and signature only, so that the tests compile. To be implemented.
import type { LookedUpArea } from '../api/types.ts'
import type { TextPart } from './statementText.ts'

/** A state before the latest one: a year label and the texts of the state. */
export interface EarlierState {
  readonly label: TextPart
  readonly texts: readonly TextPart[]
}

/** What the heat plan says about an area: the latest state first, then how it got there. */
export interface AreaSummary {
  readonly lead: readonly TextPart[]
  readonly earlier: readonly EarlierState[]
  readonly notes: readonly TextPart[]
}

export function summaryOf(_area: LookedUpArea): AreaSummary {
  throw new Error('STUB (#97): summaryOf is not implemented')
}
