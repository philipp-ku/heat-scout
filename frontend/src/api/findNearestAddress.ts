import { type PostOutcome, postJson } from './postJson.ts'
import type { GeoJsonPoint, NearestAddressRequest, NearestAddressResponse } from './types.ts'

const NEAREST_URL = '/api/v1/addresses/nearest'

export type NearestAddressOutcome = PostOutcome<NearestAddressResponse>

/**
 * Finds the address nearest to a location with POST /api/v1/addresses/nearest. The location travels
 * only in the request body; it is never put into the URL, logged or stored (NFR-001/002).
 * Rejects with an AbortError when the signal aborts the request.
 */
export function findNearestAddress(location: GeoJsonPoint, signal: AbortSignal): Promise<NearestAddressOutcome> {
  const body: NearestAddressRequest = { location }
  return postJson<NearestAddressResponse>(NEAREST_URL, body, signal)
}
