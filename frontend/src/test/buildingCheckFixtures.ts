// Test data for the building check lookup: answers shaped like the generated OpenAPI types
// (ADR-0013), so a change of the API contract breaks the type check of the tests. The values are
// made up; the source is the one the API returns for DS-HH-03.
import type { BuildingCheckLookupResponse, FactSource, HeatPumpPotential } from '../api/types.ts'

export const HAMBURG_ATTRIBUTION =
  'Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft'

export const heatPumpSource: FactSource = {
  sourceId: 'DS-HH-03',
  attributionText: HAMBURG_ATTRIBUTION,
  licenseName: 'Datenlizenz Deutschland – Namensnennung – Version 2.0',
  licenseUrl: 'https://www.govdata.de/dl-de/by-2-0',
  dataDate: '2026-12-24',
  dataDateKind: 'IMPORT_DATE',
}

export const noPotential: HeatPumpPotential = { status: 'NO_INFORMATION' }

/** A potential with a value, by default of the area that contains the address. */
export function potentialOf(
  buildingSharePercent: number,
  fields: Pick<HeatPumpPotential, 'relation' | 'source'> = {},
): HeatPumpPotential {
  return { status: 'AVAILABLE', buildingSharePercent, relation: 'CONTAINS', source: heatPumpSource, ...fields }
}

/** The answer for a Hamburg address. */
export function hamburgPotentials(
  heatPumpGroundSource: HeatPumpPotential,
  heatPumpAirSource: HeatPumpPotential,
): BuildingCheckLookupResponse {
  return { city: 'HAMBURG', heatPumpGroundSource, heatPumpAirSource }
}

export const bothPotentialsResponse = hamburgPotentials(potentialOf(64), potentialOf(100))

export const onlyAirSourceResponse = hamburgPotentials(noPotential, potentialOf(100))

export const noPotentialsResponse = hamburgPotentials(noPotential, noPotential)

export const nearestPotentialsResponse = hamburgPotentials(
  potentialOf(64, { relation: 'NEAREST' }),
  potentialOf(100, { relation: 'NEAREST' }),
)

export const berlinBuildingCheckResponse: BuildingCheckLookupResponse = {
  city: 'BERLIN',
  buildingType: { status: 'NO_INFORMATION' },
  buildingAge: { status: 'NO_INFORMATION' },
}
