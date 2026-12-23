import { type PostOutcome, postJson } from './postJson.ts'
import type { AddressSearchRequest, AddressSearchResponse } from './types.ts'

const SEARCH_URL = '/api/v1/addresses/search'

export type SearchOutcome = PostOutcome<AddressSearchResponse>

/**
 * Searches addresses with POST /api/v1/addresses/search. The typed text travels only in the
 * request body; it is never put into the URL, logged or stored (US-201 AC4, NFR-001/002).
 * Rejects with an AbortError when the signal aborts the request.
 */
export function searchAddress(query: string, signal: AbortSignal): Promise<SearchOutcome> {
  const body: AddressSearchRequest = { query }
  return postJson<AddressSearchResponse>(SEARCH_URL, body, signal)
}
