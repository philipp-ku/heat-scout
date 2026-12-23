import { useEffect, useState } from 'react'
import { type LookupOutcome, lookUpHeatSupplyArea } from '../api/lookUpHeatSupplyArea.ts'
import type { GeoJsonPoint, HeatSupplyAreaLookupResponse } from '../api/types.ts'

export type LookupStatus = 'idle' | 'loading' | 'answer' | 'failed'

export interface HeatSupplyLookup {
  readonly status: LookupStatus
  readonly response?: HeatSupplyAreaLookupResponse
}

interface SettledLookup {
  readonly location: GeoJsonPoint
  readonly outcome: LookupOutcome
}

const IDLE: HeatSupplyLookup = { status: 'idle' }
const LOADING: HeatSupplyLookup = { status: 'loading' }
const FAILED: HeatSupplyLookup = { status: 'failed' }

/**
 * Looks up the heat supply areas at the given location. A new location or unmounting aborts the
 * pending request, so a late answer never replaces the answer for the current location.
 */
export function useHeatSupplyLookup(location: GeoJsonPoint | undefined): HeatSupplyLookup {
  const [settled, setSettled] = useState<SettledLookup>()

  if (location === undefined && settled !== undefined) {
    setSettled(undefined)
  }

  useEffect(() => {
    if (location === undefined) {
      return
    }
    const controller = new AbortController()
    void lookUp(location, controller.signal).then((outcome) => {
      if (!controller.signal.aborted) {
        setSettled({ location, outcome })
      }
    })
    return () => controller.abort()
  }, [location])

  if (location === undefined) {
    return IDLE
  }
  return settled?.location === location ? toLookup(settled.outcome) : LOADING
}

function lookUp(location: GeoJsonPoint, signal: AbortSignal): Promise<LookupOutcome> {
  return lookUpHeatSupplyArea(location, signal).catch((): LookupOutcome => ({ kind: 'failed' }))
}

function toLookup(outcome: LookupOutcome): HeatSupplyLookup {
  return outcome.kind === 'answer' ? { status: 'answer', response: outcome.response } : FAILED
}
