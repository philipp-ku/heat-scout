// Test data for the heat supply area lookup: statements, areas and API answers shaped like the
// generated OpenAPI types (ADR-0013), so a change of the API contract breaks the type check of the
// tests. The Berlin and Hamburg INSIDE answers are copies of real answers of the local API on the
// real imports (2026-12-23); the other answers are built in the same shape (plan for #74).
import type { GeoJsonPoint, HeatSupplyAreaLookupResponse, LookedUpArea, SupplyStatement } from '../api/types.ts'

/** Location of "Unter den Linden 1, 10117 Berlin". */
export const unterDenLinden1Location: GeoJsonPoint = { type: 'Point', coordinates: [13.3969, 52.5172] }

/** Location of "Rathausmarkt 1, 20095 Hamburg". */
export const rathausmarkt1Location: GeoJsonPoint = { type: 'Point', coordinates: [9.9925, 53.5503] }

/** Berlin years of the planning horizon: 2025 is the status quo, 2030 to 2045 are base years. */
export const PLANNING_YEARS = [2025, 2030, 2035, 2040, 2045] as const

function berlinStatement(referenceYear: number, fields: Omit<SupplyStatement, 'kind' | 'referenceYear'>): SupplyStatement {
  return { kind: referenceYear === 2025 ? 'STATUS_QUO' : 'BASE_YEAR', referenceYear, ...fields }
}

function berlinStatements(category: SupplyStatement['category']): SupplyStatement[] {
  return PLANNING_YEARS.map((year) => berlinStatement(year, { category }))
}

// Real answer for "Unter den Linden 1": a heat network exists in all five years.
export const unterDenLindenArea: LookedUpArea = {
  areaKey: '0101036331000000',
  city: 'BERLIN',
  relation: 'CONTAINS',
  sourceId: 'DS-BER-01',
  statements: berlinStatements('HEAT_NETWORK_EXISTING'),
  uncoveredYears: [],
}

export const berlinInsideResponse: HeatSupplyAreaLookupResponse = {
  result: 'INSIDE',
  boundary: false,
  areas: [unterDenLindenArea],
}

// Real answer for "Rathausmarkt 1": one target statement for 2040, the other years are uncovered.
export const rathausmarktArea: LookedUpArea = {
  areaKey: 'BG21266',
  city: 'HAMBURG',
  relation: 'CONTAINS',
  sourceId: 'DS-HH-04',
  statements: [{ kind: 'TARGET', referenceYear: 2040, category: 'HEAT_NETWORK_EXISTING' }],
  uncoveredYears: [2025, 2030, 2035, 2045],
}

export const hamburgInsideResponse: HeatSupplyAreaLookupResponse = {
  result: 'INSIDE',
  boundary: false,
  areas: [rathausmarktArea],
}

// Built: a Berlin area without a value in 2025, a review area in 2030, a network planned between
// 2030 and 2035 from 2035 on, and a new heat network as network kind in 2045.
export const berlinPlannedArea: LookedUpArea = {
  areaKey: '0103012411000000',
  city: 'BERLIN',
  relation: 'CONTAINS',
  sourceId: 'DS-BER-01',
  statements: [
    berlinStatement(2025, { category: 'NO_INFORMATION' }),
    berlinStatement(2030, { category: 'HEAT_NETWORK_POSSIBLE', qualifier: 'HIGH_SUITABILITY' }),
    berlinStatement(2035, { category: 'HEAT_NETWORK_PLANNED', expectedPeriod: { from: 2030, until: 2035 } }),
    berlinStatement(2040, { category: 'HEAT_NETWORK_PLANNED', expectedPeriod: { from: 2030, until: 2035 } }),
    berlinStatement(2045, {
      category: 'HEAT_NETWORK_PLANNED',
      expectedPeriod: { from: 2030, until: 2035 },
      networkKind: 'NEW_HEAT_NETWORK',
    }),
  ],
  uncoveredYears: [],
}

export const berlinPlannedResponse: HeatSupplyAreaLookupResponse = {
  result: 'INSIDE',
  boundary: false,
  areas: [berlinPlannedArea],
}

// Built: a decentralised Berlin area next to another area.
export const berlinDecentralisedNearbyArea: LookedUpArea = {
  areaKey: '0101036332000000',
  city: 'BERLIN',
  relation: 'NEARBY',
  sourceId: 'DS-BER-01',
  statements: berlinStatements('DECENTRALISED'),
  uncoveredYears: [],
}

// Built: the address lies inside an area with a heat network and within the boundary tolerance of
// a decentralised area.
export const berlinBoundaryResponse: HeatSupplyAreaLookupResponse = {
  result: 'INSIDE',
  boundary: true,
  areas: [unterDenLindenArea, berlinDecentralisedNearbyArea],
}

// Built: no area contains the address; the nearest area within the tolerance is returned.
export const berlinNearestArea: LookedUpArea = { ...unterDenLindenArea, relation: 'NEAREST' }

export const berlinNearestResponse: HeatSupplyAreaLookupResponse = {
  result: 'NEAREST',
  boundary: false,
  areas: [berlinNearestArea],
}

// Built: the nearest area and a nearby area of a different category.
export const berlinNearestBoundaryResponse: HeatSupplyAreaLookupResponse = {
  result: 'NEAREST',
  boundary: true,
  areas: [berlinNearestArea, berlinDecentralisedNearbyArea],
}

// Built: a Berlin area that lacks the 2035 statement, which the API then lists as uncovered.
export const berlinAreaWithUncoveredYear: LookedUpArea = {
  ...unterDenLindenArea,
  statements: unterDenLindenArea.statements.filter((statement) => statement.referenceYear !== 2035),
  uncoveredYears: [2035],
}

export const noInformationResponse: HeatSupplyAreaLookupResponse = {
  result: 'NO_INFORMATION',
  boundary: false,
  areas: [],
}

/** What a statement says, without its year and kind. */
export type StatementFields = Omit<SupplyStatement, 'kind' | 'referenceYear'>

type PerPlanningYear<T> = readonly [T, T, T, T, T]

/** Builds a Berlin area from its values in 2025, 2030, 2035, 2040 and 2045; `undefined` is an uncovered year. */
export function berlinAreaOf(...values: PerPlanningYear<StatementFields | undefined>): LookedUpArea {
  return {
    ...unterDenLindenArea,
    statements: PLANNING_YEARS.flatMap((year, index) => {
      const fields = values[index]
      return fields ? [berlinStatement(year, fields)] : []
    }),
    uncoveredYears: PLANNING_YEARS.filter((_year, index) => values[index] === undefined),
  }
}

/** Builds a Berlin area that has the same value in all five years. */
export function constantBerlinArea(fields: StatementFields): LookedUpArea {
  return berlinAreaOf(fields, fields, fields, fields, fields)
}

/** Builds a Hamburg area with one target statement for 2040. */
export function hamburgAreaOf(fields: StatementFields): LookedUpArea {
  return { ...rathausmarktArea, statements: [{ kind: 'TARGET', referenceYear: 2040, ...fields }] }
}
