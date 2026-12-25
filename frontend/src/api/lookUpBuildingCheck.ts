import { type PostOutcome, postJson } from './postJson.ts'
import type { BuildingCheckLookupRequest, BuildingCheckLookupResponse } from './types.ts'

const LOOKUP_URL = '/api/v1/building-check/lookup'

/**
 * Looks up the facts for the building check at a location with POST /api/v1/building-check/lookup.
 * Only the location and the city are sent, and only in the request body; they are never put into
 * the URL, logged or stored (ADR-0013, NFR-001/002). Rejects with an AbortError when the signal
 * aborts the request.
 */
export function lookUpBuildingCheck(
  { location, city }: BuildingCheckLookupRequest,
  signal: AbortSignal,
): Promise<PostOutcome<BuildingCheckLookupResponse>> {
  const body: BuildingCheckLookupRequest = { location, city }
  return postJson<BuildingCheckLookupResponse>(LOOKUP_URL, body, signal)
}
