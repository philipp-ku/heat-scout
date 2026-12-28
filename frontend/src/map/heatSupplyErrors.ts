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
 * the end of the next map movement starts another attempt. Tiles whose failure arrives only after that
 * are requested once more as soon as the map is idle, and so is the TileJSON if the movement has not
 * requested it again itself. What failed again waits for the next movement, so that a server that is
 * down is not asked in a loop. The listeners stay until the map is removed.
 */
export function watchHeatSupplyErrors(map: Map, onChange: (hasFailed: boolean) => void): void {
  let openErrors: HeatSupplyErrorEvent[] = []
  /** Undefined if no movement has started an attempt since the map was last idle. */
  let tilesRequestedAgain: TileId[] | undefined
  /** Whether the map has moved since it was last idle, without the last movement requesting the TileJSON. */
  let canRequestTileJson = false

  const finishAttempt = () => {
    const requestedTiles = tilesRequestedAgain
    const isTileJsonLate = canRequestTileJson && hasTileJsonFailed(openErrors)
    tilesRequestedAgain = undefined
    canRequestTileJson = false
    if (openErrors.length === 0) {
      onChange(false)
    } else if (isTileJsonLate) {
      openErrors = []
      requestTileJson(map)
    } else if (requestedTiles) {
      const lateErrors = openErrors.filter((error) => isLateTileFailure(error, requestedTiles))
      openErrors = openErrors.filter((error) => !lateErrors.includes(error))
      refreshTiles(map, failedTilesOf(lateErrors))
    }
  }

  map.on('error', (event) => {
    if (isHeatSupplyError(event)) {
      openErrors.push(event)
      onChange(true)
      if (!event.tile && map.loaded()) {
        // The failed TileJSON does not make a map idle again that has nothing else to load or draw.
        finishAttempt()
      }
    } else {
      // MapLibre logs errors only as long as nobody listens to them.
      console.error(event.error)
    }
  })
  map.on('moveend', () => {
    canRequestTileJson = !hasTileJsonFailed(openErrors)
    if (openErrors.length > 0) {
      const errors = openErrors
      openErrors = []
      tilesRequestedAgain = [...(tilesRequestedAgain ?? []), ...failedTilesOf(errors)]
      loadAgain(map, errors)
    }
  })
  // The map is idle only when nothing is loading any more.
  map.on('idle', finishAttempt)
}

function isHeatSupplyError(event: ErrorEvent): event is HeatSupplyErrorEvent {
  return 'sourceId' in event && event.sourceId === HEAT_SUPPLY_SOURCE_ID
}

/** Tiles are requested only after the TileJSON has loaded, so either it or tiles have failed. */
function hasTileJsonFailed(errors: readonly HeatSupplyErrorEvent[]): boolean {
  return errors.length > 0 && failedTilesOf(errors).length === 0
}

/** Whether a tile has failed that the attempt after the movement did not contain. */
function isLateTileFailure({ tile }: HeatSupplyErrorEvent, requestedTiles: readonly TileId[]): boolean {
  return tile !== undefined && !requestedTiles.some((requested) => isSameTile(requested, tile.tileID.canonical))
}

function isSameTile(a: TileId, b: TileId): boolean {
  return a.x === b.x && a.y === b.y && a.z === b.z
}

function failedTilesOf(errors: readonly HeatSupplyErrorEvent[]): TileId[] {
  return errors.flatMap(({ tile }) => (tile ? [tile.tileID.canonical] : []))
}

function loadAgain(map: Map, errors: readonly HeatSupplyErrorEvent[]): void {
  if (hasTileJsonFailed(errors)) {
    requestTileJson(map)
  } else {
    // Setting the URL again would leave failed tiles in the state "loading" forever (MapLibre 6.22).
    refreshTiles(map, failedTilesOf(errors))
  }
}

function requestTileJson(map: Map): void {
  const source = map.getSource<VectorTileSource>(HEAT_SUPPLY_SOURCE_ID)
  source?.setUrl(source.url)
}

function refreshTiles(map: Map, tiles: TileId[]): void {
  if (tiles.length > 0) {
    map.refreshTiles(HEAT_SUPPLY_SOURCE_ID, tiles)
  }
}
