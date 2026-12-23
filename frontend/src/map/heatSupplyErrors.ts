import type { ErrorEvent, Map, VectorTileSource } from 'maplibre-gl'
import { HEAT_SUPPLY_SOURCE_ID } from './heatSupplyLayers.ts'

interface TileId {
  readonly x: number
  readonly y: number
  readonly z: number
}

/** An error of the heat supply source; without a tile, its TileJSON could not be loaded. */
interface HeatSupplyErrorEvent extends ErrorEvent {
  readonly sourceId: typeof HEAT_SUPPLY_SOURCE_ID
  readonly tile?: { readonly tileID: { readonly canonical: TileId } }
}

/**
 * Tells when heat supply data could not be loaded and when it could be loaded again. After an error,
 * the end of the next map movement starts another attempt. The listeners stay until the map is removed.
 */
export function watchHeatSupplyErrors(map: Map, onChange: (hasFailed: boolean) => void): void {
  let errorsOfLastAttempt: HeatSupplyErrorEvent[] = []

  map.on('error', (event) => {
    if (isHeatSupplyError(event)) {
      errorsOfLastAttempt.push(event)
      onChange(true)
    } else {
      // MapLibre logs errors only as long as nobody listens to them.
      console.error(event.error)
    }
  })
  map.on('moveend', () => {
    if (errorsOfLastAttempt.length > 0) {
      const errors = errorsOfLastAttempt
      errorsOfLastAttempt = []
      loadAgain(map, errors)
    }
  })
  // The map is idle only when nothing is loading any more.
  map.on('idle', () => {
    if (errorsOfLastAttempt.length === 0) {
      onChange(false)
    }
  })
}

function isHeatSupplyError(event: ErrorEvent): event is HeatSupplyErrorEvent {
  return 'sourceId' in event && event.sourceId === HEAT_SUPPLY_SOURCE_ID
}

/** Tiles are requested only after the TileJSON has loaded, so either it or tiles have failed. */
function loadAgain(map: Map, errors: readonly HeatSupplyErrorEvent[]): void {
  const failedTiles = errors.flatMap(({ tile }) => (tile ? [tile.tileID.canonical] : []))
  if (failedTiles.length > 0) {
    // Setting the URL again would leave failed tiles in the state "loading" forever (MapLibre 6.22).
    map.refreshTiles(HEAT_SUPPLY_SOURCE_ID, failedTiles)
  } else {
    const source = map.getSource<VectorTileSource>(HEAT_SUPPLY_SOURCE_ID)
    source?.setUrl(source.url)
  }
}
