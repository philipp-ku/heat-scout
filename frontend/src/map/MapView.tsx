import 'maplibre-gl/dist/maplibre-gl.css'
import { useRef, useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { GeoJsonPoint } from '../api/types.ts'
import type { Language } from '../i18n/languages.ts'
import type { BaseYear } from './baseYears.ts'
import type { City } from './heatPlans.ts'
import { useAddressMarker, useHeatSupplyAreas, useIsBelowHeatSupplyZoom, useMap } from './mapHooks.ts'
import type { MapTarget } from './mapTarget.ts'
import './MapView.css'

interface MapViewProps {
  // STUB (#96): `city` and `target` are ignored; both become required.
  readonly city?: City
  readonly target?: MapTarget
  readonly location?: GeoJsonPoint
  readonly baseYear: BaseYear
}

/** The map with the heat supply areas of a year and the selected address. */
export function MapView(props: MapViewProps) {
  const { i18n } = useTranslation()
  // The language is part of the map style and the credits, so each language gets its own map.
  const language = i18n.resolvedLanguage as Language
  return <MapInOneLanguage key={language} language={language} {...props} />
}

interface MapInOneLanguageProps extends MapViewProps {
  readonly language: Language
}

function MapInOneLanguage({ language, location, baseYear }: MapInOneLanguageProps) {
  const { i18n } = useTranslation()
  // The `t` of useTranslation is also replaced when the language is set to the same value again.
  const [t] = useState(() => i18n.getFixedT(language))
  const containerRef = useRef<HTMLDivElement>(null)
  const map = useMap(containerRef, language, t)
  const hasFailed = useHeatSupplyAreas(map, baseYear, t)
  const isBelowHeatSupplyZoom = useIsBelowHeatSupplyZoom(map)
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
