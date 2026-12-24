import type { PaddingOptions } from 'maplibre-gl'
import type { GeoJsonPoint } from '../api/types.ts'
import { type City, HEAT_PLANS, type PlanBounds } from './heatPlans.ts'
import { HEAT_SUPPLY_MIN_ZOOM } from './heatSupplyLayers.ts'
import { freeMapPadding, type Viewport } from './mapPadding.ts'

/** What the map moves to. */
export type MapTarget =
  | { readonly kind: 'plan'; readonly city: City }
  | { readonly kind: 'address'; readonly location: GeoJsonPoint }
  // STUB (#124, test-writer): the kind has no behaviour yet.
  | { readonly kind: 'clickedAddress'; readonly location: GeoJsonPoint }

export interface TargetCamera {
  readonly center: [longitude: number, latitude: number]
  readonly zoom: number
  readonly padding: Required<PaddingOptions>
}

/** A position in Web Mercator; the world is a square with sides of length 1. */
interface WorldPoint {
  readonly x: number
  readonly y: number
}

const ADDRESS_ZOOM = 15
/** The size of the world at zoom level 0 in MapLibre. */
const WORLD_SIZE_PX = 512

/** The camera that shows the target in the part of the map that no card covers. */
export function targetCamera(target: MapTarget, viewport: Viewport, hasResult: boolean): TargetCamera {
  const padding = freeMapPadding(viewport, hasResult)
  if (target.kind === 'address') {
    return { center: target.location.coordinates as [number, number], zoom: ADDRESS_ZOOM, padding }
  }
  // STUB (#124, test-writer): replace with the camera of a clicked address.
  if (target.kind === 'clickedAddress') {
    throw new Error('The target clickedAddress is not implemented yet (#124)')
  }
  return { ...fitBounds(HEAT_PLANS[target.city].bounds, freeSize(viewport, padding)), padding }
}

function freeSize({ width, height }: Viewport, { top, right, bottom, left }: Required<PaddingOptions>): Viewport {
  return { width: width - left - right, height: height - top - bottom }
}

/**
 * Not done with MapLibre's cameraForBounds, which adds the padding that the map already has.
 * If the bounds do not fit at a zoom level with heat supply areas, only their middle is shown.
 */
function fitBounds([southWest, northEast]: PlanBounds, free: Viewport): Pick<TargetCamera, 'center' | 'zoom'> {
  const bottomLeft = toWorld(southWest)
  const topRight = toWorld(northEast)
  const scale = Math.min(
    free.width / (topRight.x - bottomLeft.x),
    free.height / (bottomLeft.y - topRight.y),
  )
  return {
    center: toLngLat({ x: (bottomLeft.x + topRight.x) / 2, y: (bottomLeft.y + topRight.y) / 2 }),
    zoom: Math.max(HEAT_SUPPLY_MIN_ZOOM, Math.log2(scale / WORLD_SIZE_PX)),
  }
}

function toWorld([longitude, latitude]: readonly [number, number]): WorldPoint {
  const radians = (latitude * Math.PI) / 180
  return { x: (longitude + 180) / 360, y: (1 - Math.asinh(Math.tan(radians)) / Math.PI) / 2 }
}

function toLngLat({ x, y }: WorldPoint): [longitude: number, latitude: number] {
  const radians = Math.atan(Math.sinh(Math.PI * (1 - 2 * y)))
  return [x * 360 - 180, (radians * 180) / Math.PI]
}
