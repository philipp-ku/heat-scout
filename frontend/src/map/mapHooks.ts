import type { TFunction } from 'i18next'
import { type ErrorEvent, type LayerSpecification, type LngLatLike, Map, Marker } from 'maplibre-gl'
import { type RefObject, useEffect, useState } from 'react'
import type { GeoJsonPoint } from '../api/types.ts'
import type { Language } from '../i18n/languages.ts'
import type { BaseYear } from './baseYears.ts'
import { HATCH_PIXEL_RATIO, hatchImage } from './hatchPattern.ts'
import {
  HATCH_IMAGE_ID,
  HEAT_SUPPLY_MIN_ZOOM,
  HEAT_SUPPLY_SOURCE_ID,
  heatSupplyLayers,
  heatSupplySource,
} from './heatSupplyLayers.ts'
import { setUpMapLibre } from './mapLibreSetup.ts'
import { mapOptions } from './mapOptions.ts'
import { currentMapPadding } from './mapPadding.ts'

const ADDRESS_ZOOM = 15
const MARKER_COLOR = '#111'

/**
 * Creates the map in the container and returns it as soon as its style can be changed.
 * Another language or `t` would replace the map under the other hooks, so both must stay the same
 * as long as the component is mounted.
 */
export function useMap(
  containerRef: RefObject<HTMLDivElement | null>,
  language: Language,
  t: TFunction,
): Map | undefined {
  const [loadedMap, setLoadedMap] = useState<Map>()

  useEffect(() => {
    const container = containerRef.current
    if (!container) {
      return
    }
    setUpMapLibre()
    const map = new Map({ container, ...mapOptions(language, t) })
    void map.once('style.load', () => setLoadedMap(map))
    return () => map.remove()
  }, [containerRef, language, t])

  return loadedMap
}

/**
 * Shows the heat supply areas of the year. Returns whether their tiles could not be loaded.
 * Relies on `useMap` to remove the map, and with it the listener, the image and the source.
 */
export function useHeatSupplyAreas(map: Map | undefined, year: BaseYear, t: TFunction): boolean {
  const [hasFailed, setHasFailed] = useState(false)

  useEffect(() => {
    if (!map) {
      return
    }
    const reportError = (event: ErrorEvent) => {
      if (isHeatSupplyError(event)) {
        setHasFailed(true)
      } else {
        // MapLibre logs errors only as long as nobody listens to them.
        console.error(event.error)
      }
    }
    map.on('error', reportError)
    map.addImage(HATCH_IMAGE_ID, hatchImage(), { pixelRatio: HATCH_PIXEL_RATIO })
    map.addSource(HEAT_SUPPLY_SOURCE_ID, heatSupplySource(window.location.origin))
  }, [map])

  useEffect(() => {
    if (map) {
      showHeatSupplyLayers(map, heatSupplyLayers(year, t))
    }
  }, [map, year, t])

  return hasFailed
}

/** Whether the zoom level is too low to show heat supply areas; false until the map has loaded. */
export function useIsBelowHeatSupplyZoom(map: Map | undefined): boolean {
  const [isBelow, setIsBelow] = useState(false)

  useEffect(() => {
    if (!map) {
      return
    }
    const update = () => setIsBelow(map.getZoom() < HEAT_SUPPLY_MIN_ZOOM)
    update()
    map.on('zoom', update)
  }, [map])

  return isBelow
}

/** Marks the location and moves the map there. Without a location the map stays where it is. */
export function useAddressMarker(
  map: Map | undefined,
  location: GeoJsonPoint | undefined,
  t: TFunction,
): void {
  useEffect(() => {
    if (!map || !location) {
      return
    }
    const center = location.coordinates as [number, number]
    const marker = addMarker(map, center, t('map.marker'))
    // Not essential, so MapLibre skips the animation for users who prefer reduced motion.
    map.flyTo({ center, zoom: ADDRESS_ZOOM, padding: currentMapPadding() })
    return () => {
      marker.remove()
    }
  }, [map, location, t])
}

function addMarker(map: Map, position: LngLatLike, name: string): Marker {
  const marker = new Marker({ color: MARKER_COLOR })
  marker.getElement().setAttribute('aria-label', name)
  return marker.setLngLat(position).addTo(map)
}

/** Replaces the layers of the previous year, if there are any. */
function showHeatSupplyLayers(map: Map, layers: LayerSpecification[]): void {
  layers.filter(({ id }) => map.getLayer(id)).forEach(({ id }) => map.removeLayer(id))
  const firstLabel = map.getStyle().layers.find(({ type }) => type === 'symbol')?.id
  for (const layer of layers) {
    // The areas lie below the labels of the base map, their own texts above everything.
    map.addLayer(layer, layer.type === 'symbol' ? undefined : firstLabel)
  }
}

function isHeatSupplyError(event: ErrorEvent): boolean {
  return 'sourceId' in event && event.sourceId === HEAT_SUPPLY_SOURCE_ID
}
