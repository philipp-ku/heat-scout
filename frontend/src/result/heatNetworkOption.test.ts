import { describe, expect, it } from 'vitest'
import type { HeatSupplyAreaLookupResponse, LookedUpArea, SupplyStatement } from '../api/types.ts'
import {
  berlinAreaOf,
  berlinAreaWithUncoveredYear,
  berlinDecentralisedNearbyArea,
  berlinNearestResponse,
  berlinPlannedResponse,
  constantBerlinArea,
  noInformationResponse,
  type StatementFields,
} from '../test/lookupFixtures.ts'
import { type HeatNetworkOption, heatNetworkOptionOf } from './heatNetworkOption.ts'

type Category = SupplyStatement['category']

// The record names every value of the API, so a new value without a test breaks the type check.
const OPTIONS: Readonly<Record<Category, HeatNetworkOption | undefined>> = {
  HEAT_NETWORK_EXISTING: 'existing',
  HEAT_NETWORK_PLANNED: 'planned',
  HEAT_NETWORK_POSSIBLE: undefined,
  DECENTRALISED: undefined,
  NO_RELEVANT_HEAT_DEMAND: undefined,
  NO_INFORMATION: undefined,
  UNKNOWN: undefined,
}

const CASES = (Object.keys(OPTIONS) as Category[]).map((category) => ({ category, expected: OPTIONS[category] }))

const EXISTING: StatementFields = { category: 'HEAT_NETWORK_EXISTING' }
const PLANNED: StatementFields = { category: 'HEAT_NETWORK_PLANNED' }
const DECENTRALISED: StatementFields = { category: 'DECENTRALISED' }

/** An answer with the area of the address and the areas next to it. */
function insideAnswer(area: LookedUpArea, ...nearby: LookedUpArea[]): HeatSupplyAreaLookupResponse {
  return {
    result: 'INSIDE',
    boundary: nearby.length > 0,
    areas: [area, ...nearby.map((other): LookedUpArea => ({ ...other, relation: 'NEARBY' }))],
  }
}

describe('heatNetworkOptionOf (#109 AC7)', () => {
  it.each(CASES)('given an area with $category in all years, when asked for the network, then it is $expected', ({ category, expected }) => {
    expect(heatNetworkOptionOf(insideAnswer(constantBerlinArea({ category })))).toBe(expected)
  })

  describe('latest state of an area', () => {
    it('given a network planned only in later years, when asked for the network, then it is planned', () => {
      expect(heatNetworkOptionOf(berlinPlannedResponse)).toBe('planned')
    })

    it('given a planned network that exists in later years, when asked for the network, then it is existing', () => {
      const area = berlinAreaOf(PLANNED, PLANNED, EXISTING, EXISTING, EXISTING)

      expect(heatNetworkOptionOf(insideAnswer(area))).toBe('existing')
    })

    it.each([
      { name: 'an existing', network: EXISTING },
      { name: 'a planned', network: PLANNED },
    ])('given $name network only in an earlier state, when asked for the network, then there is none', ({ network }) => {
      const area = berlinAreaOf(network, network, DECENTRALISED, DECENTRALISED, DECENTRALISED)

      expect(heatNetworkOptionOf(insideAnswer(area))).toBeUndefined()
    })

    it('given a network but no statement for the last year, when asked for the network, then there is none', () => {
      const area = berlinAreaOf(EXISTING, EXISTING, EXISTING, EXISTING, undefined)

      expect(heatNetworkOptionOf(insideAnswer(area))).toBeUndefined()
    })

    it('given a missing year before the last one, when asked for the network, then the last year counts', () => {
      expect(heatNetworkOptionOf(insideAnswer(berlinAreaWithUncoveredYear))).toBe('existing')
    })
  })

  describe('several areas', () => {
    const existingArea = constantBerlinArea(EXISTING)
    const plannedArea = constantBerlinArea(PLANNED)

    it.each<{ name: string; nearby: LookedUpArea; expected: HeatNetworkOption }>([
      { name: 'an existing', nearby: existingArea, expected: 'existing' },
      { name: 'a planned', nearby: plannedArea, expected: 'planned' },
    ])('given $name network only in an adjacent area, when asked for the network, then it counts', ({ nearby, expected }) => {
      expect(heatNetworkOptionOf(insideAnswer(berlinDecentralisedNearbyArea, nearby))).toBe(expected)
    })

    it.each([
      { name: 'existing before planned', answer: insideAnswer(existingArea, plannedArea) },
      { name: 'planned before existing', answer: insideAnswer(plannedArea, existingArea) },
    ])('given two networks, $name, when asked for the network, then the existing one wins', ({ answer }) => {
      expect(heatNetworkOptionOf(answer)).toBe('existing')
    })

    it('given adjacent areas without a network, when asked for the network, then there is none', () => {
      const decentralised = constantBerlinArea(DECENTRALISED)

      expect(heatNetworkOptionOf(insideAnswer(decentralised, berlinDecentralisedNearbyArea))).toBeUndefined()
    })
  })

  it('given only the nearest area with a network, when asked for the network, then it counts', () => {
    expect(heatNetworkOptionOf(berlinNearestResponse)).toBe('existing')
  })

  it.each([
    { name: 'a heat plan without information', response: noInformationResponse },
    { name: 'no answer', response: undefined },
  ])('given $name, when asked for the network, then there is none', ({ response }) => {
    expect(heatNetworkOptionOf(response)).toBeUndefined()
  })
})
