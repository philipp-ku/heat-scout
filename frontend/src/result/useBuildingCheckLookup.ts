import { lookUpBuildingCheck } from '../api/lookUpBuildingCheck.ts'
import type { BuildingCheckLookupResponse, FoundAddress } from '../api/types.ts'
import { type Lookup, useLookup } from './useLookup.ts'

/** Looks up the facts for the building check at the given address. */
export function useBuildingCheckLookup(address: FoundAddress | undefined): Lookup<BuildingCheckLookupResponse> {
  return useLookup(address, lookUpBuildingCheck)
}
