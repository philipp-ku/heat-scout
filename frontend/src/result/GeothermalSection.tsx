// STUB of the test-writer (#114): it only lets the tests load. The implementer replaces this file.
import type { BuildingCheckLookupResponse } from '../api/types.ts'
import type { Lookup } from './useLookup.ts'

interface GeothermalSectionProps {
  readonly lookup: Lookup<BuildingCheckLookupResponse>
}

export function GeothermalSection(_props: GeothermalSectionProps) {
  return null
}
