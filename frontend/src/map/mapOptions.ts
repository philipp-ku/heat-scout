import type { LngLatBoundsLike, MapOptions } from 'maplibre-gl'
import type { Language } from '../i18n/languages.ts'
import { OPEN_STREET_MAP_CREDIT } from './attributions.ts'
import { baseMapStyle } from './baseMapStyle.ts'

// The tile file has no data outside this area and little detail below this zoom level.
const TILE_AREA: LngLatBoundsLike = [
  [5.5, 50.5],
  [18, 55.6],
]
// Low enough to show both cities completely on phones.
const MIN_ZOOM = 5.5

/** The base map; `useMap` sets the start view and `useCredits` adds the control with the credits. */
export function mapOptions(language: Language): Omit<MapOptions, 'container'> {
  const style = baseMapStyle(window.location.origin, language)
  // Replaces the credit in the metadata of the tile file, which would be shown a second time.
  style.sources.protomaps.attribution = OPEN_STREET_MAP_CREDIT
  return {
    style,
    minZoom: MIN_ZOOM,
    maxBounds: TILE_AREA,
    attributionControl: false,
  }
}
