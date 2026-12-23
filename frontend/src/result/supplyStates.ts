import type { LookedUpArea, SupplyStatement } from '../api/types.ts'

/** Consecutive reference years with the same state; without a statement the heat plan says nothing. */
export interface SupplyState {
  readonly from: number
  readonly until: number
  readonly statement: SupplyStatement | undefined
}

interface YearEntry {
  readonly year: number
  readonly statement: SupplyStatement | undefined
}

/**
 * Groups the years of an area into states in order of time. A state keeps the statement of its last
 * year, because Berlin gives the network kind only for 2045.
 */
export function statesOf(area: LookedUpArea): SupplyState[] {
  return yearEntriesOf(area).reduce<SupplyState[]>(appendYear, [])
}

function appendYear(states: SupplyState[], { year, statement }: YearEntry): SupplyState[] {
  const current = states.at(-1)
  return current && isSameState(current.statement, statement)
    ? [...states.slice(0, -1), { from: current.from, until: year, statement }]
    : [...states, { from: year, until: year, statement }]
}

function isSameState(first: SupplyStatement | undefined, second: SupplyStatement | undefined): boolean {
  return (
    first?.category === second?.category &&
    first?.qualifier === second?.qualifier &&
    first?.expectedPeriod?.from === second?.expectedPeriod?.from &&
    first?.expectedPeriod?.until === second?.expectedPeriod?.until
  )
}

/** One entry per statement and, unless the heat plan only describes a target year, per uncovered year. */
function yearEntriesOf(area: LookedUpArea): YearEntry[] {
  const statementEntries = area.statements.map((statement) => ({ year: statement.referenceYear, statement }))
  const uncoveredYears = hasTargetStatement(area) ? [] : area.uncoveredYears
  const uncoveredEntries = uncoveredYears.map((year) => ({ year, statement: undefined }))
  return [...statementEntries, ...uncoveredEntries].sort((first, second) => first.year - second.year)
}

function hasTargetStatement(area: LookedUpArea): boolean {
  return area.statements.some((statement) => statement.kind === 'TARGET')
}
