import type { AddressSearchRequest, AddressSearchResponse } from './types.ts'

const SEARCH_URL = '/api/v1/addresses/search'

export type SearchOutcome =
  | { readonly kind: 'answer'; readonly response: AddressSearchResponse }
  | { readonly kind: 'invalid' }
  | { readonly kind: 'failed' }

/**
 * Searches addresses with POST /api/v1/addresses/search. The typed text travels only in the
 * request body; it is never put into the URL, logged or stored (US-201 AC4, NFR-001/002).
 * Rejects with an AbortError when the signal aborts the request.
 */
export async function searchAddress(query: string, signal: AbortSignal): Promise<SearchOutcome> {
  const body: AddressSearchRequest = { query }
  try {
    const response = await fetch(SEARCH_URL, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify(body),
      signal,
    })
    return await toOutcome(response)
  } catch (error) {
    if (isAbortError(error)) {
      throw error
    }
    return { kind: 'failed' }
  }
}

async function toOutcome(response: Response): Promise<SearchOutcome> {
  if (response.ok) {
    return { kind: 'answer', response: (await response.json()) as AddressSearchResponse }
  }
  return response.status === 400 ? { kind: 'invalid' } : { kind: 'failed' }
}

function isAbortError(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'AbortError'
}
