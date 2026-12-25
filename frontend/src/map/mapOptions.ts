import type { TFunction } from 'i18next'
import type { LngLatBoundsLike, MapOptions } from 'maplibre-gl'
import type { Language } from '../i18n/languages.ts'
import { attributionHtml } from './attributions.ts'
import { baseMapStyle } from './baseMapStyle.ts'

// The tile file has no data outside this area and little detail below this zoom level.
const TILE_AREA: LngLatBoundsLike = [
  [5.5, 50.5],
  [18, 55.6],
]
// Low enough to show both cities completely on phones.
const MIN_ZOOM = 5.5

/** The base map with its credits; `useMap` sets the start view. */
export function mapOptions(language: Language, t: TFunction): Omit<MapOptions, 'container'> {
  const [openStreetMap, ...otherCredits] = attributionHtml(t, [])
  const style = baseMapStyle(window.location.origin, language)
  // Replaces the credit in the metadata of the tile file, which would be shown a second time.
  style.sources.protomaps.attribution = openStreetMap
  return {
    style,
    minZoom: MIN_ZOOM,
    maxBounds: TILE_AREA,
    attributionControl: { compact: false, customAttribution: otherCredits },
  }
}
