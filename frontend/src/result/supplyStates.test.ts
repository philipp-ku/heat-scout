import { describe, expect, it } from 'vitest'
import type { LookedUpArea } from '../api/types.ts'
import {
  berlinAreaOf,
  berlinAreaWithUncoveredYear,
  berlinPlannedArea,
  rathausmarktArea,
  type StatementFields,
  unterDenLindenArea,
} from '../test/lookupFixtures.ts'
import { statesOf } from './supplyStates.ts'

const EXISTING: StatementFields = { category: 'HEAT_NETWORK_EXISTING' }
const DECENTRALISED: StatementFields = { category: 'DECENTRALISED' }
const HIGH_SUITABILITY: StatementFields = { category: 'HEAT_NETWORK_POSSIBLE', qualifier: 'HIGH_SUITABILITY' }
const SUITABILITY_GIVEN: StatementFields = { category: 'HEAT_NETWORK_POSSIBLE', qualifier: 'SUITABILITY_GIVEN' }
const PLANNED_UNTIL_2035: StatementFields = {
  category: 'HEAT_NETWORK_PLANNED',
  expectedPeriod: { from: 2030, until: 2035 },
}
const PLANNED_UNTIL_2040: StatementFields = {
  category: 'HEAT_NETWORK_PLANNED',
  expectedPeriod: { from: 2035, until: 2040 },
}

/** The years of the states, for tests that are only about the grouping. */
function yearsOf(area: LookedUpArea): [number, number][] {
  return statesOf(area).map(({ from, until }) => [from, until])
}

describe('statesOf', () => {
  it('given the same statement in all five years (AC1), when grouped, then it is one state from 2025 to 2045', () => {
    expect(statesOf(unterDenLindenArea)).toEqual([
      { from: 2025, until: 2045, statement: unterDenLindenArea.statements[4] },
    ])
  })

  it('given one change in 2035 (AC2), when grouped, then there are two states in order of time', () => {
    const area = berlinAreaOf(HIGH_SUITABILITY, HIGH_SUITABILITY, EXISTING, EXISTING, EXISTING)

    expect(statesOf(area)).toEqual([
      { from: 2025, until: 2030, statement: area.statements[1] },
      { from: 2035, until: 2045, statement: area.statements[4] },
    ])
  })

  it('given two changes (AC2), when grouped, then there are three states in order of time', () => {
    const area = berlinAreaOf(DECENTRALISED, HIGH_SUITABILITY, HIGH_SUITABILITY, EXISTING, EXISTING)

    expect(statesOf(area)).toEqual([
      { from: 2025, until: 2025, statement: area.statements[0] },
      { from: 2030, until: 2035, statement: area.statements[2] },
      { from: 2040, until: 2045, statement: area.statements[4] },
    ])
  })

  it('given the same category with another qualifier, when grouped, then a new state starts', () => {
    const area = berlinAreaOf(
      HIGH_SUITABILITY,
      HIGH_SUITABILITY,
      SUITABILITY_GIVEN,
      SUITABILITY_GIVEN,
      SUITABILITY_GIVEN,
    )

    expect(yearsOf(area)).toEqual([
      [2025, 2030],
      [2035, 2045],
    ])
  })

  it('given the same category with another expected period, when grouped, then a new state starts', () => {
    const area = berlinAreaOf(
      PLANNED_UNTIL_2035,
      PLANNED_UNTIL_2035,
      PLANNED_UNTIL_2035,
      PLANNED_UNTIL_2040,
      PLANNED_UNTIL_2040,
    )

    expect(yearsOf(area)).toEqual([
      [2025, 2035],
      [2040, 2045],
    ])
  })

  it('given a network kind only in 2045, when grouped, then 2045 belongs to the same state and the network kind is kept', () => {
    const states = statesOf(berlinPlannedArea)

    expect(states).toHaveLength(3)
    expect(states[2]).toEqual({ from: 2035, until: 2045, statement: berlinPlannedArea.statements[4] })
    expect(states[2].statement?.networkKind).toBe('NEW_HEAT_NETWORK')
  })

  it('given an uncovered year in the middle (AC6), when grouped, then it is a state without a statement between two others', () => {
    const { statements } = berlinAreaWithUncoveredYear

    expect(statesOf(berlinAreaWithUncoveredYear)).toEqual([
      { from: 2025, until: 2030, statement: statements[1] },
      { from: 2035, until: 2035, statement: undefined },
      { from: 2040, until: 2045, statement: statements[3] },
    ])
  })

  it('given two uncovered years in a row (AC6), when grouped, then they are one state without a statement', () => {
    const area = berlinAreaOf(EXISTING, undefined, undefined, EXISTING, EXISTING)

    expect(statesOf(area)[1]).toEqual({ from: 2030, until: 2035, statement: undefined })
    expect(yearsOf(area)).toEqual([
      [2025, 2025],
      [2030, 2035],
      [2040, 2045],
    ])
  })

  it('given NO_INFORMATION in 2025 (AC6), when grouped, then 2025 is a state of its own with its statement', () => {
    expect(statesOf(berlinPlannedArea)[0]).toEqual({
      from: 2025,
      until: 2025,
      statement: berlinPlannedArea.statements[0],
    })
  })

  it('given statements out of order, when grouped, then the states are the same as in order of time', () => {
    const shuffled: LookedUpArea = {
      ...berlinAreaWithUncoveredYear,
      statements: [...berlinAreaWithUncoveredYear.statements].reverse(),
    }

    expect(statesOf(shuffled)).toEqual([
      { from: 2025, until: 2030, statement: berlinAreaWithUncoveredYear.statements[1] },
      { from: 2035, until: 2035, statement: undefined },
      { from: 2040, until: 2045, statement: berlinAreaWithUncoveredYear.statements[3] },
    ])
  })

  it('given a Hamburg area with uncovered years (AC5), when grouped, then it is only the state of the target year 2040', () => {
    expect(statesOf(rathausmarktArea)).toEqual([
      { from: 2040, until: 2040, statement: rathausmarktArea.statements[0] },
    ])
  })

  it('given an area without statements and uncovered years, when grouped, then there is no state', () => {
    expect(statesOf({ ...unterDenLindenArea, statements: [], uncoveredYears: [] })).toEqual([])
  })
})
