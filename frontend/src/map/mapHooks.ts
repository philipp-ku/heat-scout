import type { TFunction } from 'i18next'
import { AttributionControl, type LayerSpecification, type LngLatLike, Map, Marker } from 'maplibre-gl'
import { type RefObject, useEffect, useRef, useState } from 'react'
import type { GeoJsonPoint } from '../api/types.ts'
import type { Language } from '../i18n/languages.ts'
import { attributionHtml } from './attributions.ts'
import { BUILDING_OUTLINES_LAYER_ID } from './baseMapStyle.ts'
import type { BaseYear, City } from './heatPlans.ts'
import { HATCH_PIXEL_RATIO, hatchImage } from './hatchPattern.ts'
import { watchHeatSupplyErrors } from './heatSupplyErrors.ts'
import {
  HATCH_IMAGE_ID,
  HEAT_SUPPLY_MIN_ZOOM,
  HEAT_SUPPLY_SOURCE_ID,
  heatSupplyLayers,
  heatSupplySource,
} from './heatSupplyLayers.ts'
import { setUpMapLibre } from './mapLibreSetup.ts'
import { mapOptions } from './mapOptions.ts'
import { currentViewport, isMarkerCovered } from './mapPadding.ts'
import { type MapTarget, type TargetCamera, targetCamera } from './mapTarget.ts'

const MARKER_COLOR = '#111'

/**
 * Creates the map in the container at the first target and returns it as soon as its style can be
 * changed. Another language would replace the map under the other hooks, so it must stay the same as
 * long as the component is mounted.
 */
export function useMap(
  containerRef: RefObject<HTMLDivElement | null>,
  language: Language,
  target: MapTarget,
  hasResult: boolean,
): Map | undefined {
  const [loadedMap, setLoadedMap] = useState<Map>()
  const [startCamera] = useState(() => currentCamera(target, hasResult))

  useEffect(() => {
    const container = containerRef.current
    if (!container) {
      return
    }
    setUpMapLibre()
    const map = new Map({ container, ...mapOptions(language) })
    // The options of the map have no padding.
    map.jumpTo(startCamera)
    void map.once('style.load', () => setLoadedMap(map))
    return () => map.remove()
  }, [containerRef, language, startCamera])

  return loadedMap
}

/**
 * Moves the map to each new target, to a clicked address only if its marker would be covered. It
 * does not move to the first target, where `useMap` places it, unless the target changes before the
 * map has loaded.
 */
export function useMapTarget(map: Map | undefined, target: MapTarget, hasResult: boolean): void {
  const shownTarget = useRef(target)

  useEffect(() => {
    if (!map || shownTarget.current === target) {
      return
    }
    shownTarget.current = target
    // Not essential, so MapLibre skips the animation for users who prefer reduced motion.
    if (target.kind !== 'clickedAddress') {
      map.flyTo(currentCamera(target, hasResult))
    } else if (isMarkerCovered(map.project(target.location.coordinates as [number, number]), currentViewport())) {
      map.easeTo({ ...currentCamera(target, true), zoom: map.getZoom() })
    }
  }, [map, target, hasResult])
}

/**
 * Shows the heat supply areas of the city's heat plan for the year. Returns whether the last
 * attempt to load them failed; the next movement of the map starts another one.
 * Relies on `useMap` to remove the map, and with it the listeners, the image and the source.
 */
export function useHeatSupplyAreas(
  map: Map | undefined,
  city: City,
  year: BaseYear,
  t: TFunction,
): boolean {
  const [hasFailed, setHasFailed] = useState(false)

  useEffect(() => {
    if (!map) {
      return
    }
    watchHeatSupplyErrors(map, setHasFailed)
    map.addImage(HATCH_IMAGE_ID, hatchImage(), { pixelRatio: HATCH_PIXEL_RATIO })
    map.addSource(HEAT_SUPPLY_SOURCE_ID, heatSupplySource(window.location.origin))
  }, [map])

  useEffect(() => {
    if (map) {
      showHeatSupplyLayers(map, heatSupplyLayers(city, year, t))
    }
  }, [map, city, year, t])

  return hasFailed
}

/** Shows the credits of the base map and of the city's heat plan. */
export function useCredits(
  map: Map | undefined,
  city: City,
  t: TFunction,
): void {
  useEffect(() => {
    if (!map) {
      return
    }
    const control = new AttributionControl({ compact: false, customAttribution: attributionHtml(t, city) })
    map.addControl(control)
    return () => {
      // When the component unmounts, `useMap` has already removed the map with its controls.
      if (map.hasControl(control)) {
        map.removeControl(control)
      }
    }
  }, [map, city, t])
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
    // Not on 'zoom', because a flight between the cities passes low zoom levels.
    map.on('zoomend', update)
    // A flight that interrupts another one ends it first, maybe at a low zoom level.
    map.on('zoomstart', ({ originalEvent }) => {
      const isFlight = !originalEvent
      if (isFlight) {
        setIsBelow(false)
      }
    })
  }, [map])

  return isBelow
}

/** Marks the location, if there is one. */
export function useAddressMarker(
  map: Map | undefined,
  location: GeoJsonPoint | undefined,
  t: TFunction,
): void {
  useEffect(() => {
    if (!map || !location) {
      return
    }
    const marker = addMarker(map, location.coordinates as [number, number], t('map.marker'))
    return () => {
      marker.remove()
    }
  }, [map, location, t])
}

/** The camera for the target at the current size of the page. */
function currentCamera(target: MapTarget, hasResult: boolean): TargetCamera {
  return targetCamera(target, currentViewport(), hasResult)
}

function addMarker(map: Map, position: LngLatLike, name: string): Marker {
  const marker = new Marker({ color: MARKER_COLOR })
  const element = marker.getElement()
  element.setAttribute('aria-label', name)
  // The pin stands above its location, so the map would take the click for a different place.
  element.addEventListener('click', (event) => event.stopPropagation())
  return marker.setLngLat(position).addTo(map)
}

/** Replaces the layers of the previous heat plan and year, if there are any. */
function showHeatSupplyLayers(map: Map, layers: LayerSpecification[]): void {
  layers.filter(({ id }) => map.getLayer(id)).forEach(({ id }) => map.removeLayer(id))
  const firstLabel = map.getStyle().layers.find(({ type }) => type === 'symbol')?.id
  for (const layer of layers) {
    map.addLayer(layer, layerAbove(layer, firstLabel))
  }
}

/** The layer of the base map that a heat supply layer lies directly below; undefined puts it on top. */
function layerAbove({ type }: LayerSpecification, firstLabel: string | undefined): string | undefined {
  switch (type) {
    case 'fill':
      // The areas would cover the building outlines.
      return BUILDING_OUTLINES_LAYER_ID
    case 'symbol':
      return undefined
    default:
      return firstLabel
  }
}
