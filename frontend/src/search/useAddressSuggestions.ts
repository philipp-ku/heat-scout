import { useEffect, useState } from 'react'
import { searchAddress, type SearchOutcome } from '../api/searchAddress.ts'
import type { AddressSearchResponse } from '../api/types.ts'

const DEBOUNCE_MS = 300
const MIN_QUERY_LENGTH = 3

export type SuggestionStatus = 'idle' | 'loading' | 'answer' | 'invalid' | 'failed'

export interface AddressSuggestions {
  readonly status: SuggestionStatus
  /** The answer to the query; while a newer query is loading, the answer to the previous one. */
  readonly response?: AddressSearchResponse
}

interface SettledSearch {
  readonly query: string
  readonly outcome: SearchOutcome
}

const IDLE: AddressSuggestions = { status: 'idle' }

/**
 * Searches addresses for the typed text: 300 ms after the last change and only from 3 characters
 * on. A new query aborts the previous request, so a late answer never replaces a newer one.
 */
export function useAddressSuggestions(query: string): AddressSuggestions {
  const [settled, setSettled] = useState<SettledSearch>()
  const searchable = isSearchable(query)

  if (!searchable && settled !== undefined) {
    setSettled(undefined)
  }

  useEffect(() => {
    if (!searchable) {
      return
    }
    const controller = new AbortController()
    const timer = setTimeout(() => {
      void search(query, controller.signal).then((outcome) => {
        if (!controller.signal.aborted) {
          setSettled({ query, outcome })
        }
      })
    }, DEBOUNCE_MS)
    return () => {
      clearTimeout(timer)
      controller.abort()
    }
  }, [query, searchable])

  if (!searchable) {
    return IDLE
  }
  return settled?.query === query ? toSuggestions(settled.outcome) : loading(settled)
}

function isSearchable(query: string): boolean {
  return query.trim().length >= MIN_QUERY_LENGTH
}

function search(query: string, signal: AbortSignal): Promise<SearchOutcome> {
  return searchAddress(query, signal).catch((): SearchOutcome => ({ kind: 'failed' }))
}

function toSuggestions(outcome: SearchOutcome): AddressSuggestions {
  return outcome.kind === 'answer' ? { status: 'answer', response: outcome.response } : { status: outcome.kind }
}

function loading(previous: SettledSearch | undefined): AddressSuggestions {
  return { status: 'loading', response: previous && toSuggestions(previous.outcome).response }
}
