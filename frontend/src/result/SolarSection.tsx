import type { BuildingCheckLookupResponse } from '../api/types.ts'
import type { Lookup } from './useLookup.ts'

interface SolarSectionProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

/** STUB for #141: will show the solar potential of the building at a Berlin address. */
export function SolarSection(_props: SolarSectionProps) {
  return null
}
