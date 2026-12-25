import type { HeatSupplyAreaLookupResponse } from '../api/types.ts'

export type HeatNetworkOption = 'existing' | 'planned'

// STUB for the tests of #109, to be replaced by the implementation.
export function heatNetworkOptionOf(_response: HeatSupplyAreaLookupResponse | undefined): HeatNetworkOption | undefined {
  throw new Error('heatNetworkOptionOf is not implemented')
}
