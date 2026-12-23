import { describe, expect, it } from 'vitest'
import type { LookedUpArea } from '../api/types.ts'
import {
  berlinAreaWithUncoveredYear,
  berlinPlannedArea,
  PLANNING_YEARS,
  rathausmarktArea,
  unterDenLindenArea,
} from '../test/lookupFixtures.ts'
import { timelineOf, uncoveredNote } from './timeline.ts'

describe('timelineOf', () => {
  it('given a Berlin area with five statements, when the timeline is built, then it has one row per year 2025 to 2045 with its statement', () => {
    const rows = timelineOf(unterDenLindenArea)

    expect(rows.map((row) => row.year)).toEqual([...PLANNING_YEARS])
    expect(rows.map((row) => row.statement)).toEqual(unterDenLindenArea.statements)
  })

  it('given a Berlin year with category NO_INFORMATION, when the timeline is built, then that year stays a row with its statement', () => {
    const rows = timelineOf(berlinPlannedArea)

    expect(rows).toHaveLength(5)
    expect(rows[0]).toEqual({ year: 2025, statement: berlinPlannedArea.statements[0] })
    expect(rows[0].statement?.category).toBe('NO_INFORMATION')
  })

  it('given a Berlin area with 2035 only in uncoveredYears, when the timeline is built, then 2035 is a row without a statement in its place', () => {
    const rows = timelineOf(berlinAreaWithUncoveredYear)

    expect(rows.map((row) => row.year)).toEqual([...PLANNING_YEARS])
    expect(rows[2]).toEqual({ year: 2035, statement: undefined })
    expect(rows.filter((row) => row.statement === undefined)).toHaveLength(1)
  })

  it('given a Hamburg area with one 2040 target statement, when the timeline is built, then it has exactly one row 2040 with that statement', () => {
    const rows = timelineOf(rathausmarktArea)

    expect(rows).toEqual([{ year: 2040, statement: rathausmarktArea.statements[0] }])
  })

  it('given statements and uncovered years out of order, when the timeline is built, then the rows are sorted by year', () => {
    const shuffled: LookedUpArea = {
      ...berlinAreaWithUncoveredYear,
      statements: [...berlinAreaWithUncoveredYear.statements].reverse(),
    }

    expect(timelineOf(shuffled).map((row) => row.year)).toEqual([...PLANNING_YEARS])
  })
})

describe('uncoveredNote', () => {
  it('given a Hamburg area with a target statement, when the note is built, then it names the uncovered years 2025, 2030, 2035 and 2045', () => {
    expect(uncoveredNote(rathausmarktArea)).toEqual([2025, 2030, 2035, 2045])
  })

  it('given a Berlin area with five statements, when the note is built, then there is no note', () => {
    expect(uncoveredNote(unterDenLindenArea)).toBeUndefined()
  })

  it('given a Berlin area with an uncovered year but no target statement, when the note is built, then there is no note (the year is a timeline row instead)', () => {
    expect(uncoveredNote(berlinAreaWithUncoveredYear)).toBeUndefined()
  })
})
