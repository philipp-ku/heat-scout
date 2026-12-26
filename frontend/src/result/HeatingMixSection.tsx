import type { BuildingCheckLookupResponse } from '../api/types.ts'
import type { Lookup } from './useLookup.ts'

interface HeatingMixSectionProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

// STUB for the tests of #111, written before the implementation: replace the whole component.
export function HeatingMixSection(_props: HeatingMixSectionProps) {
  return null
}
