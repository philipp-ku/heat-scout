// Test data for the building check lookup: answers shaped like the generated OpenAPI types
// (ADR-0013), so a change of the API contract breaks the type check of the tests. The values are
// made up; the sources are the ones the API returns for DS-HH-01, DS-HH-03, DS-HH-06, DS-BER-01,
// DS-BER-03, DS-BER-04 and DS-BER-05.
import type {
  BuildingAge,
  BuildingCheckLookupResponse,
  BuildingType,
  FactSource,
  GeothermalPermission,
  GroundSourceYield,
  HeatingMix,
  HeatPumpHint,
  HeatPumpPotential,
  RoofSideGroup,
  SolarPotential,
} from '../api/types.ts'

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

export const HEATING_MIX_ATTRIBUTION = `${HAMBURG_ATTRIBUTION} / Aktuelle Wärmeversorgung - kommunale Wärmeplanung Hamburg`

const heatingMixSource: FactSource = {
  sourceId: 'DS-HH-01',
  attributionText: HEATING_MIX_ATTRIBUTION,
  licenseName: 'Datenlizenz Deutschland – Zero – Version 2.0',
  licenseUrl: 'https://www.govdata.de/dl-de/zero-2-0',
  dataDate: '2026-12-26',
  dataDateKind: 'IMPORT_DATE',
}

export type HeatingShares = Pick<
  HeatingMix,
  'heatNetworkPercent' | 'electricPercent' | 'biogenicPercent' | 'fossilPercent' | 'unknownPercent'
>

export const noHeatingMix: HeatingMix = { status: 'NO_INFORMATION' }

/** A heating mix with the given shares; the other shares are 0. By default of the area that contains the address. */
export function heatingMixOf(
  shares: HeatingShares,
  fields: Pick<HeatingMix, 'relation' | 'source'> = {},
): HeatingMix {
  return {
    status: 'AVAILABLE',
    heatNetworkPercent: 0,
    electricPercent: 0,
    biogenicPercent: 0,
    fossilPercent: 0,
    unknownPercent: 0,
    ...shares,
    relation: 'CONTAINS',
    source: heatingMixSource,
    ...fields,
  }
}

export const noSolarPotential: SolarPotential = { status: 'NO_INFORMATION' }

/** The answer for a Hamburg address, by default without a solar potential and without the field of the heating mix. */
export function hamburgPotentials(
  heatPumpGroundSource: HeatPumpPotential,
  heatPumpAirSource: HeatPumpPotential,
  heatingMix?: HeatingMix,
  solarPotential: SolarPotential = noSolarPotential,
): BuildingCheckLookupResponse {
  return {
    city: 'HAMBURG',
    heatPumpGroundSource,
    heatPumpAirSource,
    ...(heatingMix && { heatingMix }),
    solarPotential,
  }
}

/** The answer for a Hamburg address with the given heating mix; the heat pump potentials always have a value. */
export function hamburgHeatingMix(heatingMix: HeatingMix): BuildingCheckLookupResponse {
  return hamburgPotentials(potentialOf(64), potentialOf(100), heatingMix)
}

/** Four heating types; the shares differ from each other, so a mixed-up field is noticed. */
export const mixedHeatingResponse = hamburgHeatingMix(
  heatingMixOf({ heatNetworkPercent: 24, electricPercent: 9, fossilPercent: 62, unknownPercent: 5 }),
)

export const bothPotentialsResponse = hamburgPotentials(potentialOf(64), potentialOf(100))

export const onlyAirSourceResponse = hamburgPotentials(noPotential, potentialOf(100))

export const noPotentialsResponse = hamburgPotentials(noPotential, noPotential)

export const nearestPotentialsResponse = hamburgPotentials(
  potentialOf(64, { relation: 'NEAREST' }),
  potentialOf(100, { relation: 'NEAREST' }),
)

export const BERLIN_ATTRIBUTION =
  'Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz, restliche Daten: Geoportal / Wärmeplanung'

export const buildingSource: FactSource = {
  sourceId: 'DS-BER-01',
  attributionText: BERLIN_ATTRIBUTION,
  licenseName: 'Creative Commons Namensnennung 4.0 International Public License',
  licenseUrl: 'https://creativecommons.org/licenses/by/4.0/legalcode.de',
  dataDate: '2026-12-25',
  dataDateKind: 'IMPORT_DATE',
}

export type BuildingCategory = NonNullable<BuildingType['category']>
export type AgeClass = NonNullable<BuildingAge['ageClass']>

export const noBuildingType: BuildingType = { status: 'NO_INFORMATION' }

export const noBuildingAge: BuildingAge = { status: 'NO_INFORMATION' }

/** A building type with a value, by default of the block that contains the address. */
export function buildingTypeOf(
  category: BuildingCategory,
  fields: Pick<BuildingType, 'relation' | 'source'> = {},
): BuildingType {
  return { status: 'AVAILABLE', category, relation: 'CONTAINS', source: buildingSource, ...fields }
}

/** A building age with a value, by default of the block that contains the address. */
export function buildingAgeOf(
  ageClass: AgeClass,
  fields: Pick<BuildingAge, 'relation' | 'source'> = {},
): BuildingAge {
  return { status: 'AVAILABLE', ageClass, relation: 'CONTAINS', source: buildingSource, ...fields }
}

export const GEOTHERMAL_ATTRIBUTION =
  'Geoportal Berlin / Bohrtiefen der oberflächennahen Geothermie und Informationen zum wasserbehördlichen Vollzug'

export const geothermalSource: FactSource = {
  sourceId: 'DS-BER-03',
  attributionText: GEOTHERMAL_ATTRIBUTION,
  licenseName: 'Datenlizenz Deutschland – Zero – Version 2.0',
  licenseUrl: 'https://www.govdata.de/dl-de/zero-2-0',
  dataDate: '2026-12-25',
  dataDateKind: 'IMPORT_DATE',
}

export type GeothermalPermissionType = NonNullable<GeothermalPermission['permission']>

export const noGeothermalPermission: GeothermalPermission = { status: 'NO_INFORMATION' }

/** A geothermal permission with a value, by default of the area that contains the address. */
export function geothermalPermissionOf(
  permission: GeothermalPermissionType,
  fields: Pick<GeothermalPermission, 'relation' | 'source'> = {},
): GeothermalPermission {
  return { status: 'AVAILABLE', permission, relation: 'CONTAINS', source: geothermalSource, ...fields }
}

export const GROUND_YIELD_ATTRIBUTION = 'Geoportal Berlin / Geothermisches Potenzial (Umweltatlas)'

export const groundYieldSource: FactSource = {
  sourceId: 'DS-BER-05',
  attributionText: GROUND_YIELD_ATTRIBUTION,
  licenseName: 'Datenlizenz Deutschland – Zero – Version 2.0',
  licenseUrl: 'https://www.govdata.de/dl-de/zero-2-0',
  dataDate: '2026-12-25',
  dataDateKind: 'IMPORT_DATE',
}

export type GroundSourceYieldClass = NonNullable<GroundSourceYield['yieldClass']>

export const noGroundSourceYield: GroundSourceYield = { status: 'NO_INFORMATION' }

/** A ground-source yield with a value, by default of the area that contains the address. */
export function groundSourceYieldOf(
  yieldClass: GroundSourceYieldClass,
  fields: Pick<GroundSourceYield, 'relation' | 'source'> = {},
): GroundSourceYield {
  return {
    status: 'AVAILABLE',
    yieldClass,
    boreholeDepthMetres: 100,
    operatingHoursPerYear: 2400,
    relation: 'CONTAINS',
    source: groundYieldSource,
    ...fields,
  }
}

export const SOLAR_ATTRIBUTION = 'Geoportal Berlin / Solarpotenzial - Solarrechner (Umweltatlas)'

export const solarSource: FactSource = {
  sourceId: 'DS-BER-04',
  attributionText: SOLAR_ATTRIBUTION,
  licenseName: 'Datenlizenz Deutschland – Zero – Version 2.0',
  licenseUrl: 'https://www.govdata.de/dl-de/zero-2-0',
  dataDate: '2026-12-25',
  dataDateKind: 'IMPORT_DATE',
}

export const SOLAR_CALCULATOR_URL = 'https://solarrechner.berlin.de/solarrechner?g=52.5,%2013.6'

/** The potential of a building with a suitable roof, by default not a monument. */
export function solarPotentialOf(
  peakPowerKilowatts: number,
  suitableAreaSquareMetres: number,
  fields: Pick<SolarPotential, 'monument' | 'calculatorUrl' | 'source'> = {},
): SolarPotential {
  return {
    status: 'AVAILABLE',
    suitableRoof: true,
    peakPowerKilowatts,
    suitableAreaSquareMetres,
    monument: false,
    calculatorUrl: SOLAR_CALCULATOR_URL,
    source: solarSource,
    ...fields,
  }
}

/** A building without a suitable roof area; the API gives its calculator page, but no numbers. */
export const noSuitableRoof: SolarPotential = {
  status: 'AVAILABLE',
  suitableRoof: false,
  monument: false,
  calculatorUrl: SOLAR_CALCULATOR_URL,
  source: solarSource,
}

export const HAMBURG_SOLAR_ATTRIBUTION =
  'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)'

const hamburgSolarSource: FactSource = {
  sourceId: 'DS-HH-06',
  attributionText: HAMBURG_SOLAR_ATTRIBUTION,
  licenseName: 'Datenlizenz Deutschland – Namensnennung – Version 2.0',
  licenseUrl: 'https://www.govdata.de/dl-de/by-2-0',
  dataDate: '2026-12-26',
  dataDateKind: 'IMPORT_DATE',
}

export const HAMBURG_SOLAR_CALCULATOR_URL = 'https://hamburg.o.geoplex.de/solar/app?building=5001'

/** The potential of a Hamburg building with a suitable roof; Hamburg never states whether it is a monument. */
export function hamburgSolarPotentialOf(
  peakPowerKilowatts: number,
  suitableAreaSquareMetres?: number,
  fields: Pick<SolarPotential, 'note' | 'yearlyYield' | 'roofSides'> = {},
): SolarPotential {
  return {
    status: 'AVAILABLE',
    suitableRoof: true,
    peakPowerKilowatts,
    ...(suitableAreaSquareMetres !== undefined && { suitableAreaSquareMetres }),
    calculatorUrl: HAMBURG_SOLAR_CALCULATOR_URL,
    source: hamburgSolarSource,
    ...fields,
  }
}

/** A Hamburg building whose area contradicts the power: the API gives a note instead of the area. */
export const hamburgSolarWithNote = hamburgSolarPotentialOf(12.5, undefined, { note: 'AREA_CONTRADICTS_POWER' })

/** Groups of roof sides (#193) in the order of the API: two slopes, one slope and a flat group with a tiny share. */
export const severalRoofSides: RoofSideGroup[] = [
  { direction: 'EAST', slopeFromDegrees: 28, slopeToDegrees: 35, powerSharePercent: 64, rating: 'GOOD' },
  { direction: 'SOUTH', slopeFromDegrees: 46, slopeToDegrees: 46, powerSharePercent: 36, rating: 'VERY_GOOD' },
  { slopeFromDegrees: 0, slopeToDegrees: 4, powerSharePercent: 0 },
]

/** The largest number of groups: every direction and a flat one. */
export const nineRoofSides: RoofSideGroup[] = [
  { direction: 'SOUTH_EAST', slopeFromDegrees: 12, slopeToDegrees: 47, powerSharePercent: 31, rating: 'VERY_GOOD' },
  { direction: 'SOUTH_WEST', slopeFromDegrees: 11, slopeToDegrees: 45, powerSharePercent: 22, rating: 'VERY_GOOD' },
  { slopeFromDegrees: 0, slopeToDegrees: 9, powerSharePercent: 15 },
  { direction: 'SOUTH', slopeFromDegrees: 35, slopeToDegrees: 35, powerSharePercent: 12, rating: 'VERY_GOOD' },
  { direction: 'EAST', slopeFromDegrees: 28, slopeToDegrees: 38, powerSharePercent: 9, rating: 'GOOD' },
  { direction: 'WEST', slopeFromDegrees: 27, slopeToDegrees: 27, powerSharePercent: 6, rating: 'GOOD' },
  { direction: 'NORTH_EAST', slopeFromDegrees: 14, slopeToDegrees: 21, powerSharePercent: 3, rating: 'LESS_GOOD' },
  { direction: 'NORTH_WEST', slopeFromDegrees: 13, slopeToDegrees: 19, powerSharePercent: 2, rating: 'LESS_GOOD' },
  { direction: 'NORTH', slopeFromDegrees: 10, slopeToDegrees: 10, powerSharePercent: 0, rating: 'LESS_GOOD' },
]

/** A large Hamburg building with nine groups of roof sides and the longest numbers. */
export const hamburgSolarWithNineRoofSides = hamburgSolarPotentialOf(1234.5, 8765.4, {
  yearlyYield: { fromKilowattHours: 892_300, toKilowattHours: 1_207_200 },
  roofSides: nineRoofSides,
})

/** A Hamburg building without a suitable roof area; the source has no calculator page for it. */
export const noSuitableHamburgRoof: SolarPotential = {
  status: 'AVAILABLE',
  suitableRoof: false,
  source: hamburgSolarSource,
}

/** The answer for a Hamburg address with the given solar potential; the heat pump potentials always have a value. */
export function hamburgSolar(solarPotential: SolarPotential): BuildingCheckLookupResponse {
  return hamburgPotentials(potentialOf(64), potentialOf(100), undefined, solarPotential)
}

export type HeatPumpHintLevel = NonNullable<HeatPumpHint['level']>
export type HeatPumpHintReason = HeatPumpHint['reason']

/** The hint of the API for apartment buildings built before 1979 or in various years. */
export const olderApartmentsHint: HeatPumpHint = { level: 'MORE_COMPLEX', reason: 'APARTMENTS_OLDER_OR_MIXED_AGE' }

/** The hint of the API for a building type that is unknown or missing. */
export const unknownTypeHint: HeatPumpHint = { reason: 'BUILDING_TYPE_UNKNOWN' }

/**
 * The answer for a Berlin address, by default without a geothermal permission, a solar potential and a ground-source
 * yield. The hint is not derived from the values, so a test that shows one passes the hint that the API gives for them.
 */
export function berlinBuildings(
  buildingType: BuildingType,
  buildingAge: BuildingAge,
  geothermalPermission: GeothermalPermission = noGeothermalPermission,
  heatPumpHint?: HeatPumpHint,
  solarPotential: SolarPotential = noSolarPotential,
  groundSourceYield: GroundSourceYield = noGroundSourceYield,
): BuildingCheckLookupResponse {
  return {
    city: 'BERLIN',
    buildingType,
    buildingAge,
    geothermalPermission,
    groundSourceYield,
    solarPotential,
    ...(heatPumpHint && { heatPumpHint }),
  }
}

/**
 * The answer for a Berlin address with the given permission, by default without a ground-source yield; type, age and
 * hint always have a value.
 */
export function berlinGeothermal(
  geothermalPermission: GeothermalPermission,
  groundSourceYield: GroundSourceYield = noGroundSourceYield,
): BuildingCheckLookupResponse {
  return berlinBuildings(
    buildingTypeOf('LARGE_APARTMENT_BUILDING'),
    buildingAgeOf('FROM_1949_TO_1978'),
    geothermalPermission,
    olderApartmentsHint,
    noSolarPotential,
    groundSourceYield,
  )
}

/** The answer for a Berlin address with the given solar potential; the other facts always have a value. */
export function berlinSolar(solarPotential: SolarPotential): BuildingCheckLookupResponse {
  return berlinBuildings(
    buildingTypeOf('LARGE_APARTMENT_BUILDING'),
    buildingAgeOf('FROM_1949_TO_1978'),
    geothermalPermissionOf('FIRST_BOREHOLE_SUPERVISED'),
    olderApartmentsHint,
    solarPotential,
    groundSourceYieldOf('FROM_30_TO_35'),
  )
}

export const berlinBuildingCheckResponse = berlinSolar(solarPotentialOf(12, 82.4))
