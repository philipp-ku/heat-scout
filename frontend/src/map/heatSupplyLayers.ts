// STUB (#77, test-writer): only what the tests need to compile. Replaced by the implementer.
import type { TFunction } from 'i18next'
import type { LayerSpecification, VectorSourceSpecification } from 'maplibre-gl'
import type { BaseYear } from './baseYears.ts'

export const HEAT_SUPPLY_SOURCE_ID = 'heat-supply'
export const HEAT_SUPPLY_MIN_ZOOM = 9
export const HATCH_IMAGE_ID = 'heat-supply-hatch'

export function heatSupplySource(_origin: string): VectorSourceSpecification {
  return { type: 'vector' }
}

export function heatSupplyLayers(_year: BaseYear, _t: TFunction): LayerSpecification[] {
  return []
}
