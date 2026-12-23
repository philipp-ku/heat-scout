import type { PaddingOptions } from 'maplibre-gl'
import type { GeoJsonPoint } from '../api/types.ts'
import type { City } from './heatPlans.ts'
import type { Viewport } from './mapPadding.ts'

// STUB (#96): compile-only, without the calculation of the camera.

export type MapTarget =
  | { readonly kind: 'plan'; readonly city: City }
  | { readonly kind: 'address'; readonly location: GeoJsonPoint }

export interface TargetCamera {
  readonly center: [longitude: number, latitude: number]
  readonly zoom: number
  readonly padding: PaddingOptions
}

export function targetCamera(_target: MapTarget, _viewport: Viewport, _hasResult: boolean): TargetCamera {
  return { center: [0, 0], zoom: 0, padding: { top: 0, right: 0, bottom: 0, left: 0 } }
}
