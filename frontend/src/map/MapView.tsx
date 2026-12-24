import 'maplibre-gl/dist/maplibre-gl.css'
import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { FoundAddress, GeoJsonPoint } from '../api/types.ts'
import type { Language } from '../i18n/languages.ts'
import type { BaseYear, City } from './heatPlans.ts'
import {
  useAddressMarker,
  useHeatSupplyAreas,
  useIsBelowHeatSupplyZoom,
  useMap,
  useMapTarget,
} from './mapHooks.ts'
import type { MapTarget } from './mapTarget.ts'
import './MapView.css'

interface MapViewProps {
  readonly city: City
  readonly baseYear: BaseYear
  /** The map moves whenever this is another object, even one with the same content. */
  readonly target: MapTarget
  /** The selected address; its result covers a part of the map. */
  readonly location?: GeoJsonPoint
  /** STUB (#124, test-writer): never called yet. */
  readonly onAddressSelect: (address: FoundAddress) => void
}

/** The map with the heat supply areas of a heat plan for one year and the selected address. */
export function MapView(props: MapViewProps) {
  const { i18n } = useTranslation()
  // The language is part of the map style and the credits, so each language gets its own map.
  const language = i18n.resolvedLanguage as Language
  return <MapInOneLanguage key={language} language={language} {...props} />
}

interface MapInOneLanguageProps extends MapViewProps {
  readonly language: Language
}

function MapInOneLanguage({ language, city, baseYear, target, location }: MapInOneLanguageProps) {
  const { i18n } = useTranslation()
  // The `t` of useTranslation is also replaced when the language is set to the same value again.
  const [t] = useState(() => i18n.getFixedT(language))
  const containerRef = useRef<HTMLDivElement>(null)
  const hasResult = location !== undefined
  const map = useMap(containerRef, language, t, target, hasResult)
  const hasFailed = useHeatSupplyAreas(map, city, baseYear, t)
  const isBelowHeatSupplyZoom = useIsBelowHeatSupplyZoom(map)
  useMapTarget(map, target, hasResult)
  useAddressMarker(map, location, t)

  return (
    <>
      <div ref={containerRef} className="map-view" data-testid="map" />
      <MapMessage hasFailed={hasFailed} isBelowHeatSupplyZoom={isBelowHeatSupplyZoom} />
    </>
  )
}

interface MapMessageProps {
  readonly hasFailed: boolean
  readonly isBelowHeatSupplyZoom: boolean
}

function MapMessage({ hasFailed, isBelowHeatSupplyZoom }: MapMessageProps) {
  const { t } = useTranslation()
  if (hasFailed) {
    return (
      <p role="alert" className="map-message">
        {t('map.failed')}
      </p>
    )
  }
  if (isBelowHeatSupplyZoom) {
    return (
      <p role="status" className="map-message">
        {t('map.zoomHint')}
      </p>
    )
  }
  return null
}
