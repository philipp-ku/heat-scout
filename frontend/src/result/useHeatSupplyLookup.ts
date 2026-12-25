import { lookUpHeatSupplyArea } from '../api/lookUpHeatSupplyArea.ts'
import type { GeoJsonPoint, HeatSupplyAreaLookupResponse } from '../api/types.ts'
import { type Lookup, useLookup } from './useLookup.ts'

/** Looks up the heat supply areas at the given location. */
export function useHeatSupplyLookup(location: GeoJsonPoint | undefined): Lookup<HeatSupplyAreaLookupResponse> {
  return useLookup(location, lookUpHeatSupplyArea)
}
