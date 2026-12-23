// STUB (#97): types and signature only, so that the tests compile. To be implemented.
import type { LookedUpArea, SupplyStatement } from '../api/types.ts'

/** Consecutive reference years with the same state; without a statement the heat plan says nothing. */
export interface SupplyState {
  readonly from: number
  readonly until: number
  readonly statement: SupplyStatement | undefined
}

export function statesOf(_area: LookedUpArea): SupplyState[] {
  throw new Error('STUB (#97): statesOf is not implemented')
}
