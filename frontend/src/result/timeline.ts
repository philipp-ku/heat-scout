import type { LookedUpArea, SupplyStatement } from '../api/types.ts'

/** One year of the timeline; without a statement the heat plan says nothing about that year. */
export interface TimelineRow {
  readonly year: number
  readonly statement: SupplyStatement | undefined
}

/**
 * Rows of an area's timeline sorted by year: one per statement and, for areas without a target
 * statement (Berlin), one per uncovered year. Areas with a target statement (Hamburg) list their
 * uncovered years in the note instead (see {@link uncoveredNote}).
 */
export function timelineOf(area: LookedUpArea): TimelineRow[] {
  const statementRows = area.statements.map((statement) => ({ year: statement.referenceYear, statement }))
  const uncoveredYears = hasTargetStatement(area) ? [] : area.uncoveredYears
  const uncoveredRows = uncoveredYears.map((year) => ({ year, statement: undefined }))
  return [...statementRows, ...uncoveredRows].sort((first, second) => first.year - second.year)
}

/** The uncovered years to name below the timeline of an area with a target statement, if any. */
export function uncoveredNote(area: LookedUpArea): number[] | undefined {
  return hasTargetStatement(area) && area.uncoveredYears.length > 0 ? area.uncoveredYears : undefined
}

function hasTargetStatement(area: LookedUpArea): boolean {
  return area.statements.some((statement) => statement.kind === 'TARGET')
}
