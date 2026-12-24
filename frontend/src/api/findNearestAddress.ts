import type { PostOutcome } from './postJson.ts'
import type { GeoJsonPoint, NearestAddressResponse } from './types.ts'

// STUB (#124, test-writer): no behaviour yet, only the signature for the tests.
export function findNearestAddress(
  _location: GeoJsonPoint,
  _signal: AbortSignal,
): Promise<PostOutcome<NearestAddressResponse>> {
  return Promise.reject(new Error('findNearestAddress is not implemented yet (#124)'))
}
