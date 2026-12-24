import type { LookedUpArea, SupplyStatement } from '../api/types.ts'
import {
  type Category,
  describeStatement,
  type NetworkKind,
  periodPart,
  type Qualifier,
  type SummaryKey,
  type TextPart,
} from './statementText.ts'
import { statesOf, type SupplyState } from './supplyStates.ts'

type City = LookedUpArea['city']

/** A state before the latest one: a year label and the texts of the state. */
export interface EarlierState {
  readonly label: TextPart
  readonly texts: readonly TextPart[]
}

/** What the heat plan says about an area: the latest state first, then how it got there. */
export interface AreaSummary {
  readonly lead: readonly TextPart[]
  readonly earlier: readonly EarlierState[]
  readonly notes: readonly TextPart[]
}

interface CategoryRule {
  readonly lead: (statement: SupplyStatement, city: City) => TextPart[]
  /** Whether the lead names the year of the change to this category. */
  readonly namesChangeYear: boolean
  /** Whether a note says how long an unchanged state applies. */
  readonly hasValidity: boolean
}

// One entry per value of the API contract, so a new value fails the type check.
const EXISTING_KEYS: Readonly<Record<City, SummaryKey>> = {
  BERLIN: 'summary.lead.existing.BERLIN',
  HAMBURG: 'summary.lead.existing.HAMBURG',
}

const PLANNED_KEYS: Readonly<Record<NetworkKind, SummaryKey>> = {
  DISTRICT_HEATING_EXTENSION: 'summary.lead.planned.DISTRICT_HEATING_EXTENSION',
  NEW_HEAT_NETWORK: 'summary.lead.planned.NEW_HEAT_NETWORK',
}

const POSSIBLE_KEYS: Readonly<Record<Qualifier, SummaryKey>> = {
  HIGH_SUITABILITY: 'summary.lead.possible.HIGH_SUITABILITY',
  SUITABILITY_GIVEN: 'summary.lead.possible.SUITABILITY_GIVEN',
  OWN_INITIATIVE_REQUIRED: 'summary.lead.possible.OWN_INITIATIVE_REQUIRED',
  EQUALLY_SUITED_FOR_DECENTRALISED: 'summary.lead.possible.EQUALLY_SUITED_FOR_DECENTRALISED',
}

const NO_INFORMATION_LEAD: TextPart = { key: 'summary.lead.NO_INFORMATION' }

// Existing and planned networks do not name the year of the change, because it would read as the
// start of the network.
const CATEGORY_RULES: Readonly<Record<Category, CategoryRule>> = {
  HEAT_NETWORK_EXISTING: {
    lead: (_statement, city) => [{ key: EXISTING_KEYS[city] }],
    namesChangeYear: false,
    hasValidity: true,
  },
  HEAT_NETWORK_PLANNED: { lead: plannedLead, namesChangeYear: false, hasValidity: false },
  HEAT_NETWORK_POSSIBLE: { lead: possibleLead, namesChangeYear: true, hasValidity: true },
  DECENTRALISED: {
    lead: () => [{ key: 'summary.lead.DECENTRALISED' }],
    namesChangeYear: true,
    hasValidity: true,
  },
  NO_RELEVANT_HEAT_DEMAND: {
    lead: () => [{ key: 'summary.lead.NO_RELEVANT_HEAT_DEMAND' }],
    namesChangeYear: true,
    hasValidity: true,
  },
  NO_INFORMATION: { lead: () => [NO_INFORMATION_LEAD], namesChangeYear: true, hasValidity: false },
  UNKNOWN: { lead: () => [{ key: 'summary.lead.UNKNOWN' }], namesChangeYear: true, hasValidity: false },
}

/** Summarises an area as translatable parts: the latest state, the earlier states and the notes. */
export function summaryOf(area: LookedUpArea): AreaSummary {
  const states = statesOf(area)
  const latest = states.at(-1)
  if (!latest) {
    return { lead: [NO_INFORMATION_LEAD], earlier: [], notes: [] }
  }
  const hasChanged = states.length > 1
  return {
    lead: leadOf(latest, area.city, hasChanged),
    earlier: states.slice(0, -1).map(earlierStateOf),
    notes: notesOf(latest, area.city, hasChanged),
  }
}

function leadOf({ from, statement }: SupplyState, city: City, hasChanged: boolean): TextPart[] {
  const text = statement ? CATEGORY_RULES[statement.category].lead(statement, city) : [NO_INFORMATION_LEAD]
  return hasChanged && ruleOf(statement).namesChangeYear ? [sincePart(from), ...text] : text
}

function plannedLead({ networkKind, expectedPeriod }: SupplyStatement): TextPart[] {
  const plan: TextPart = { key: networkKind ? PLANNED_KEYS[networkKind] : 'summary.lead.planned.unspecified' }
  const period = expectedPeriod && periodPart('summary.lead.period', expectedPeriod)
  return period ? [plan, period] : [plan]
}

function possibleLead({ qualifier }: SupplyStatement): TextPart[] {
  return [{ key: qualifier ? POSSIBLE_KEYS[qualifier] : 'summary.lead.possible.unspecified' }]
}

function earlierStateOf({ from, statement }: SupplyState, index: number): EarlierState {
  return {
    label: index === 0 ? { key: 'summary.asOf', params: { year: from } } : sincePart(from),
    texts: statement ? earlierTextsOf(statement) : [{ key: 'category.NO_INFORMATION' }],
  }
}

/** A qualifier already says that a network is possible, so the category before it is left out. */
function earlierTextsOf(statement: SupplyStatement): TextPart[] {
  const parts = describeStatement(statement)
  return statement.qualifier ? parts.slice(1) : parts
}

function notesOf({ from, until, statement }: SupplyState, city: City, hasChanged: boolean): TextPart[] {
  const isTargetOnly = city === 'HAMBURG'
  const notes: (TextPart | false)[] = [
    !isTargetOnly &&
      !hasChanged &&
      ruleOf(statement).hasValidity && { key: 'summary.note.validity', params: { from, until } },
    statement?.category === 'HEAT_NETWORK_EXISTING' && { key: 'summary.note.connection' },
    isTargetOnly && { key: 'summary.note.hamburgTarget', params: { year: until } },
  ]
  return notes.filter((note) => note !== false)
}

function ruleOf(statement: SupplyStatement | undefined): CategoryRule {
  return CATEGORY_RULES[statement?.category ?? 'NO_INFORMATION']
}

function sincePart(year: number): TextPart {
  return { key: 'summary.since', params: { year } }
}
