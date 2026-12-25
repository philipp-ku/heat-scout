import type { HeatSupplyAreaLookupResponse } from '../api/types.ts'
import { statesOf } from './supplyStates.ts'

export type HeatNetworkOption = 'existing' | 'planned'

/**
 * The heat network that the latest state of any shown area names; an existing one wins. Adjacent
 * areas count too, because at a boundary it is uncertain which area the address belongs to.
 */
export function heatNetworkOptionOf(response: HeatSupplyAreaLookupResponse | undefined): HeatNetworkOption | undefined {
  const categories = response?.areas.map((area) => statesOf(area).at(-1)?.statement?.category) ?? []
  if (categories.includes('HEAT_NETWORK_EXISTING')) {
    return 'existing'
  }
  return categories.includes('HEAT_NETWORK_PLANNED') ? 'planned' : undefined
}
