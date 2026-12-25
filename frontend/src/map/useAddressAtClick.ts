import type { Map, MapMouseEvent } from 'maplibre-gl'
import { useEffect, useEffectEvent, useState } from 'react'
import { findNearestAddress, type NearestAddressOutcome } from '../api/findNearestAddress.ts'
import type { FoundAddress, GeoJsonPoint } from '../api/types.ts'
import { currentViewport } from './mapPadding.ts'
import { ADDRESS_ZOOM, type MapTarget, targetCamera } from './mapTarget.ts'

/** The text that tells why a click selected no address. */
export type PlaceMessageKey = 'map.noAddressNearby' | 'map.addressFailed'

/** How long a click waits for the second click of a double click, which only zooms. */
const DOUBLE_CLICK_MS = 300
// A flight to a zoom level may end slightly below it.
const ZOOM_TOLERANCE = 0.01
const SELECTABLE_CLASS = 'map-view--selectable'

/**
 * Selects the address nearest to a click at street level; a click further out moves the map there.
 * Returns the message for a place without an address. A new click, target or location and unmounting
 * drop everything that is still pending, so a late answer never counts.
 */
export function useAddressAtClick(
  map: Map | undefined,
  target: MapTarget,
  location: GeoJsonPoint | undefined,
  onAddressSelect: (address: FoundAddress) => void,
): PlaceMessageKey | undefined {
  const [message, setMessage] = useState<PlaceMessageKey>()

  const showOutcome = useEffectEvent((outcome: NearestAddressOutcome) => {
    const address = outcome.kind === 'answer' ? outcome.response.address : undefined
    if (address) {
      onAddressSelect(address)
    } else {
      setMessage(outcome.kind === 'answer' ? 'map.noAddressNearby' : 'map.addressFailed')
    }
  })

  useEffect(() => {
    if (!map) {
      return
    }
    let request: AbortController | undefined
    const abortRequest = () => request?.abort()
    const clearMessage = () => setMessage(undefined)

    const selectNearestAddress = async (place: GeoJsonPoint) => {
      request = new AbortController()
      const { signal } = request
      const outcome = await findAddress(place, signal)
      if (!signal.aborted) {
        showOutcome(outcome)
      }
    }
    const stopWatching = watchSingleClicks(map, (place) => {
      if (isAtStreetLevel(map)) {
        void selectNearestAddress(place)
      } else {
        const hasResult = location !== undefined
        // Not essential, like the movements to a target.
        map.easeTo(targetCamera({ kind: 'address', location: place }, currentViewport(), hasResult))
      }
    })
    const subscriptions = [
      map.on('click', abortRequest),
      map.on('click', clearMessage),
      map.on('movestart', clearMessage),
      // A slow double tap ends when the request is already pending, and only its zoom is reported.
      map.on('zoomstart', abortRequest),
    ]
    return () => {
      stopWatching()
      subscriptions.forEach((subscription) => subscription.unsubscribe())
      abortRequest()
      clearMessage()
    }
  }, [map, target, location])

  return message
}

/** Shows with the pointer whether a click selects an address. */
export function useSelectablePointer(map: Map | undefined): void {
  useEffect(() => {
    if (!map) {
      return
    }
    // Not with React, which would remove the classes that MapLibre adds to the container.
    const update = () => map.getContainer().classList.toggle(SELECTABLE_CLASS, isAtStreetLevel(map))
    update()
    map.on('zoom', update)
  }, [map])
}

/** Reports the place of each click that is not part of a double click. Returns a function to stop. */
function watchSingleClicks(map: Map, onClick: (place: GeoJsonPoint) => void): () => void {
  let waitingClick: ReturnType<typeof setTimeout> | undefined

  const dropWaitingClick = () => {
    clearTimeout(waitingClick)
    waitingClick = undefined
  }
  const handleClick = ({ lngLat }: MapMouseEvent) => {
    const isSecondClick = waitingClick !== undefined
    dropWaitingClick()
    if (!isSecondClick) {
      waitingClick = setTimeout(() => {
        waitingClick = undefined
        onClick({ type: 'Point', coordinates: lngLat.toArray() })
      }, DOUBLE_CLICK_MS)
    }
  }
  const subscriptions = [
    map.on('click', handleClick),
    map.on('dblclick', dropWaitingClick),
    // MapLibre reports no second click for a double tap, only the movement that it starts.
    map.on('movestart', dropWaitingClick),
  ]
  return () => {
    subscriptions.forEach((subscription) => subscription.unsubscribe())
    dropWaitingClick()
  }
}

function isAtStreetLevel(map: Map): boolean {
  return map.getZoom() >= ADDRESS_ZOOM - ZOOM_TOLERANCE
}

function findAddress(place: GeoJsonPoint, signal: AbortSignal): Promise<NearestAddressOutcome> {
  return findNearestAddress(place, signal).catch((): NearestAddressOutcome => ({ kind: 'failed' }))
}
