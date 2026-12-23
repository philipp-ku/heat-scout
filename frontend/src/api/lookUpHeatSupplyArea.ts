import { type PostOutcome, postJson } from './postJson.ts'
import type { GeoJsonPoint, HeatSupplyAreaLookupRequest, HeatSupplyAreaLookupResponse } from './types.ts'

const LOOKUP_URL = '/api/v1/heat-supply-areas/lookup'

export type LookupOutcome = PostOutcome<HeatSupplyAreaLookupResponse>

/**
 * Looks up the heat supply areas at a location with POST /api/v1/heat-supply-areas/lookup. The
 * location travels only in the request body; it is never put into the URL, logged or stored
 * (ADR-0013, NFR-001/002). Rejects with an AbortError when the signal aborts the request.
 */
export function lookUpHeatSupplyArea(location: GeoJsonPoint, signal: AbortSignal): Promise<LookupOutcome> {
  const body: HeatSupplyAreaLookupRequest = { location }
  return postJson<HeatSupplyAreaLookupResponse>(LOOKUP_URL, body, signal)
}
