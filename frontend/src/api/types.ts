// Names for the API types generated from api/openapi.json (ADR-0013). No hand-written copies.
import type { components } from './schema.d.ts'

type Schemas = components['schemas']

export type AddressSearchRequest = Schemas['AddressSearchRequest']
export type AddressSearchResponse = Schemas['AddressSearchResponse']
export type BuildingAge = Schemas['BuildingAgeResponse']
export type BuildingCheckLookupRequest = Schemas['BuildingCheckLookupRequest']
export type BuildingCheckLookupResponse = Schemas['BuildingCheckLookupResponse']
export type BuildingType = Schemas['BuildingTypeResponse']
export type FactSource = Schemas['FactSourceResponse']
export type FoundAddress = Schemas['FoundAddressResponse']
export type GeoJsonPoint = Schemas['GeoJsonGeometry']
export type GeothermalPermission = Schemas['GeothermalPermissionResponse']
export type GroundSourceYield = Schemas['GroundSourceYieldResponse']
export type HeatingMix = Schemas['HeatingMixResponse']
export type HeatPumpHint = Schemas['HeatPumpHintResponse']
export type HeatPumpPotential = Schemas['HeatPumpPotentialResponse']
export type HeatSupplyAreaLookupRequest = Schemas['HeatSupplyAreaLookupRequest']
export type HeatSupplyAreaLookupResponse = Schemas['HeatSupplyAreaLookupResponse']
export type LookedUpArea = Schemas['LookedUpAreaResponse']
export type NearestAddressRequest = Schemas['NearestAddressRequest']
export type NearestAddressResponse = Schemas['NearestAddressResponse']
export type SolarPotential = SolarPotentialWithRoofSides
export type SupplyStatement = Schemas['SupplyStatementResponse']

// TDD stub (#193): the implementer replaces everything below by the types generated from api/openapi.json.
export interface RoofSideGroup {
  direction?: 'NORTH' | 'NORTH_EAST' | 'EAST' | 'SOUTH_EAST' | 'SOUTH' | 'SOUTH_WEST' | 'WEST' | 'NORTH_WEST'
  slopeFromDegrees: number
  slopeToDegrees: number
  powerSharePercent: number
  rating?: 'VERY_GOOD' | 'GOOD' | 'LESS_GOOD'
}
interface YearlySolarYield {
  fromKilowattHours: number
  toKilowattHours: number
}
type SolarPotentialWithRoofSides = Schemas['SolarPotentialResponse'] & {
  yearlyYield?: YearlySolarYield
  roofSides?: RoofSideGroup[]
}
