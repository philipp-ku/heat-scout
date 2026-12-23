import type { TFunction } from 'i18next'
import { type LngLatBoundsLike, Map, type MapOptions } from 'maplibre-gl'
import 'maplibre-gl/dist/maplibre-gl.css'
import { useEffect, useRef } from 'react'
import { useTranslation } from 'react-i18next'
import type { GeoJsonPoint } from '../api/types.ts'
import type { Language } from '../i18n/languages.ts'
import { attributionHtml } from './attributions.ts'
import { baseMapStyle } from './baseMapStyle.ts'
import type { BaseYear } from './baseYears.ts'
import { setUpMapLibre } from './mapLibreSetup.ts'
import './MapView.css'

const BERLIN_AND_HAMBURG: LngLatBoundsLike = [
  [9.65, 52.3],
  [13.85, 53.8],
]
const START_VIEW_PADDING_PX = 20

// The tile file has no data outside this area and little detail below this zoom level.
const TILE_AREA: LngLatBoundsLike = [
  [5.5, 50.5],
  [18, 55.6],
]
const MIN_ZOOM = 6

interface MapViewProps {
  readonly location?: GeoJsonPoint
  readonly baseYear: BaseYear
}

// STUB (#77, test-writer): the props are declared so that the tests compile, but not used yet.
export function MapView(_props: MapViewProps) {
  const containerRef = useRef<HTMLDivElement>(null)
  const { t, i18n } = useTranslation()
  const language = i18n.resolvedLanguage as Language

  useEffect(() => {
    const container = containerRef.current
    if (!container) {
      return
    }
    setUpMapLibre()
    const map = new Map({ container, ...mapOptions(language, t) })
    return () => map.remove()
  }, [language, t])

  return <div ref={containerRef} className="map-view" data-testid="map" />
}

function mapOptions(language: Language, t: TFunction): Omit<MapOptions, 'container'> {
  const [openStreetMap, ...otherCredits] = attributionHtml(t)
  const style = baseMapStyle(window.location.origin, language)
  // Replaces the credit in the metadata of the tile file, which would be shown a second time.
  style.sources.protomaps.attribution = openStreetMap
  return {
    style,
    bounds: BERLIN_AND_HAMBURG,
    fitBoundsOptions: { padding: START_VIEW_PADDING_PX },
    minZoom: MIN_ZOOM,
    maxBounds: TILE_AREA,
    attributionControl: { compact: false, customAttribution: otherCredits },
  }
}
